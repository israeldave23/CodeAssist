package dev.ide.core.agent

import com.sun.net.httpserver.HttpServer
import dev.ide.core.IdeServicesBackend
import dev.ide.core.build.BuildRunner
import kotlinx.coroutines.flow.MutableStateFlow
import dev.ide.core.project.ProjectManager
import dev.ide.testkit.withTempDir
import dev.ide.ui.backend.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonPrimitive
import org.junit.jupiter.api.Test
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.*

/** Exercises the real provider, local project services and approval boundary with a loopback SSE server. */
class PocketIntegrationTest {
    @Test
    fun routerMemoryReviewAndUndo() {
        val calls = CopyOnWriteArrayList<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val answer = """{"start":2,"end":2,"replacement":"    println(1)","reason":"Correct a typo"}"""
        server.createContext("/") { exchange ->
            exchange.use { e ->
                val status = if (e.requestHeaders.getFirst("Authorization") != "Bearer demo") 401 else 200
                val body = when {
                    status != 200 -> """{"error":"credentials"}"""
                    e.requestMethod == "GET" && e.requestURI.path == "/v1/models" ->
                        """{"data":[{"id":"local/test"}]}"""
                    e.requestMethod == "POST" && e.requestURI.path == "/v1/chat/completions" -> {
                        val request = e.requestBody.bufferedReader().use { it.readText() }
                        calls.add(request)
                        val content = JsonPrimitive(when {
                            "one Git commit title" in request -> if ("bad.kt" in request) "bad\nextra" else "Update Main.kt"
                            "coordinated source edits" in request -> """{"edits":[{"slot":1,"before":"printl(1)","after":"println(1)"},{"slot":2,"before":"val n = 0","after":"val n = 1"}]}"""
                            "ONE compiler error" in request -> answer
                            else -> "done"
                        })
                        e.responseHeaders.set("Content-Type", "text/event-stream")
                        """data: {"choices":[{"index":0,"delta":{"content":$content},"finish_reason":"stop"}]}""" +
                            "\n\ndata: [DONE]\n\n"
                    }
                    else -> """{"error":"unexpected request"}"""
                }.toByteArray()
                e.sendResponseHeaders(status, body.size.toLong())
                e.responseBody.use { it.write(body) }
            }
        }
        server.start()
        try {
            withTempDir("pocket") { temp ->
                val manager = ProjectManager.desktop(temp.toRealPath().resolve("projects"))
                var raw: String? = null
                val vault = RouterVault({ raw }, { raw = it })
                manager.applicationContainer.registerServiceIfAbsent(ROUTER_VAULT) { vault }
                val directory = temp.resolve("private-fixes")
                manager.applicationContainer.registerServiceIfAbsent(FIX_HISTORY) { FixHistory(directory) }
                val project = Files.createDirectories(manager.projectsRoot.resolve("Sample"))
                val src = project.resolve("Main.kt")
                val original = "fun main() {\n    printl(1)\n}\n"
                src.writeText(original)
                val second = project.resolve("Counter.kt")
                second.writeText("val n = 0")
                project.resolve("AGENTS.md").writeText("example-project-guidance")
                manager.adoptFolderInPlace(project)
                val started = CopyOnWriteArrayList<String>()
                val state = MutableStateFlow(BuildState(RunStatus.Failed, "app"))
                val backend = IdeServicesBackend(manager.open(project.toString()), manager = manager,
                    buildRunnerFactory = { engine ->
                        object : BuildRunner by engine.buildRunner {
                            override val buildState = state
                            override fun runTasks() = listOf(RunTaskOption("androidRun:app:debug", "Run", "android"))
                            override fun startTask(id: String) {
                                started += id
                                state.value = BuildState(RunStatus.Running, "app")
                            }
                        }
                    })
                try {
                    val agent = backend.agent
                    val tools = (agent as PocketAgent).pocket
                    val local = RouterProfile(name = "Local", url = "http://127.0.0.1:${server.address.port}/v1", model = "local/test")
                    runBlocking {
                        assertFails { tools.probe(local, "bad") }
                        assertEquals(listOf("local/test"), tools.probe(local, "demo"))
                        tools.saveAndSelect(local, "demo")
                        assertTrue(agent.config().configured)
                        assertEquals(ROUTER_ID, agent.config().selectedProvider)
                        assertEquals("", agent.config().providers.single { it.id == ROUTER_ID }.apiKey)
                        assertEquals(local.model, agent.config().model)
                        val notes = assertNotNull(tools.memory()).copy(next = "private-demo-task")
                        suspend fun chat(share: Boolean) {
                            tools.saveMemory(notes.copy(share = share))
                            assertEquals(share, tools.memory()?.share)
                            val count = calls.size
                            agent.send("Reply with done")
                            withTimeout(60_000) { agent.chatState.first { !it.busy } }
                            assertTrue(calls.size > count, "Chat must reach the server")
                            val prompt = calls.drop(count).first { "Reply with done" in it }
                            assertEquals(share, "private-demo-task" in prompt)
                        }
                        chat(false)
                        chat(true)
                        chat(false)
                        tools.saveMemory(notes.copy(share = true))
                        val active = tools.activeProfile()
                        val draft = local.copy(model = "local/draft")
                        assertFails { tools.testModel(draft.copy(model = ""), "demo") }
                        assertFails { tools.testModel(draft, "bad") }
                        tools.testModel(draft, "demo")
                        // This server replies with text only. It must never pass the separate tool check.
                        val beforeCheck = calls.size
                        assertFails { tools.testTools(draft.copy(model = ""), "demo") }
                        assertFails { tools.testTools(draft, "bad") }
                        assertEquals(beforeCheck, calls.size)
                        assertFailsWith<IllegalStateException> { tools.testTools(draft, "demo") }
                        val toolProbe = calls.drop(beforeCheck).single()
                        assertContains(toolProbe, "pocket_ping")
                        assertContains(toolProbe, "local/draft")
                        val probe = calls.single { "Reply with OK." in it }
                        assertContains(probe, "local/draft")
                        for (text in listOf("private-demo-task", "Reply with done", "Main.kt", "printl(1)")) {
                            assertFalse(text in probe)
                            assertFalse(text in toolProbe)
                        }
                        assertEquals(active, tools.activeProfile())
                        assertEquals(local.model, agent.config().model)
                        assertEquals(1, tools.profiles().size)
                        val staged = UiVcsChange("src/Main.kt", "Main.kt", "src", "modified", true)
                        val pending = calls.size
                        assertNull(tools.prepareCommitTitle(listOf(staged.copy(staged = false))))
                        assertNull(tools.prepareCommitTitle(listOf(staged.copy(path = "line\nfeed"))))
                        assertNull(tools.prepareCommitTitle(List(41) { staged }))
                        val title = assertNotNull(tools.prepareCommitTitle(listOf(staged)))
                        assertContains(title.destination, local.model)
                        assertEquals("modified  src/Main.kt", title.prompt)
                        agent.setModel("other/model")
                        assertFails { title.send() }
                        assertEquals(pending, calls.size)
                        agent.setModel(local.model)
                        assertEquals("Update Main.kt", title.send())
                        val payload = calls.drop(pending).single()
                        assertContains(payload, title.prompt)
                        for (secret in listOf("printl(1)", "example-project-guidance", "private-demo-task",
                                "Reply with done", "Counter.kt", project.toString())) assertFalse(secret in payload)
                        val bad = assertNotNull(tools.prepareCommitTitle(listOf(staged.copy(path = "bad.kt"))))
                        assertFails { bad.send() }
                        assertEquals(original, src.readText())
                        val paths = listOf("Main.kt", "Counter.kt")
                        assertTrue(tools.sourceCatalog().paths.containsAll(paths))
                        val priorCalls = calls.size
                        val discarded = tools.prepareEdits("Please update", paths, false)
                        tools.discardEdits(discarded.id)
                        assertFails { tools.proposeEdits(discarded.id) }
                        val batch = tools.prepareEdits("Fix the typo and increment", paths, false)
                        assertEquals(priorCalls, calls.size)
                        agent.setModel("other/model")
                        assertFails { tools.proposeEdits(batch.id) }
                        assertEquals(priorCalls, calls.size)
                        agent.setModel(local.model)
                        val changes = tools.proposeEdits(batch.id)
                        assertEquals(paths, changes.map { it.path })
                        val sent = calls.drop(priorCalls).single()
                        assertContains(sent, "local/test")
                        assertContains(sent, "Counter.kt")
                        assertFalse("example-project-guidance" in sent || "private-demo-task" in sent || "Reply with done" in sent)
                        assertEquals(original, src.readText())
                        val both = changes.map { it.edit.id }.toSet()
                        agent.setPermissionMode(UiAgentPermissionMode.PLAN_ONLY)
                        assertFails { tools.applyEdits(batch.id, both) }
                        agent.setPermissionMode(UiAgentPermissionMode.ASK_EACH)
                        assertFails { tools.applyEdits(batch.id, emptySet()) }
                        assertFails { tools.applyEdits(batch.id, both + "forged") }
                        assertFails { tools.applyEdits(batch.id, both, "androidRun:app:debug") }
                        assertFalse(tools.applyEdits(batch.id, setOf(changes.first().edit.id)))
                        assertEquals("val n = 0", second.readText())
                        assertContains(src.readText(), "println(1)")
                        assertFails { tools.applyEdits(batch.id, both) }
                        tools.restoreEdits(tools.fixHistory().entries)
                        val next = tools.prepareEdits("Fix both", paths, true)
                        val ids = tools.proposeEdits(next.id).map { it.edit.id }.toSet()
                        assertContains(calls.last(), "example-project-guidance")
                        assertFalse(tools.applyEdits(next.id, ids))
                        assertContains(src.readText(), "println(1)")
                        assertEquals("val n = 1", second.readText())
                        val saved = tools.fixHistory().entries
                        assertEquals(2, saved.size)
                        agent.setPermissionMode(UiAgentPermissionMode.PLAN_ONLY)
                        assertFails { tools.restoreEdits(saved) }
                        agent.setPermissionMode(UiAgentPermissionMode.ASK_EACH)
                        tools.restoreEdits(saved)
                        assertEquals(original, src.readText())
                        assertEquals("val n = 0", second.readText())
                        assertTrue(started.isEmpty())
                        val diagnostic = BuildDiagnosticUi(UiSeverity.Error, "Unresolved reference printl", file = "Main.kt", line = 2)
                        val preview = tools.prepareFix(diagnostic)
                        assertTrue("printl(1)" in preview.excerpt)
                        assertTrue(calls.none { "ONE compiler error" in it })
                        val fix = tools.proposeFix(preview.id)
                        val request = calls.single { "ONE compiler error" in it }
                        assertFalse("private-demo-task" in request)
                        assertFalse("Reply with done" in request)
                        assertTrue("printl(1)" in request)
                        assertEquals(original, src.readText())
                        agent.setPermissionMode(UiAgentPermissionMode.PLAN_ONLY)
                        assertFails { tools.applyFix(fix.id) }
                        assertEquals(original, src.readText())
                        agent.setPermissionMode(UiAgentPermissionMode.ASK_EACH)
                        assertFails { tools.applyFix(fix.id, "androidRun:app:debug") }
                        assertFails { tools.applyFix(fix.id, "build:missing") }
                        assertEquals(original, src.readText())
                        assertFalse(tools.applyFix(fix.id))
                        assertTrue(started.isEmpty())
                        assertEquals(original.replace("printl(", "println("), src.readText())
                        val entry = tools.fixHistory().entries.single()
                        assertEquals("Main.kt", entry.path)
                        assertEquals(FixCheck.Unverified, entry.check)
                        assertEquals(2, entry.startLine)
                        agent.setPermissionMode(UiAgentPermissionMode.PLAN_ONLY)
                        assertFails { tools.restoreFix(entry) }
                        agent.setPermissionMode(UiAgentPermissionMode.ASK_EACH)
                        tools.restoreFix(entry)
                        assertEquals(original, src.readText())
                        assertTrue(tools.fixHistory().entries.isEmpty())
                        assertFails { tools.restoreFix(entry) }
                        val stale = tools.prepareFix(diagnostic)
                        agent.setModel("other/model")
                        assertFails { tools.proposeFix(stale.id) }
                        assertEquals(1, calls.count { "ONE compiler error" in it })
                        agent.setModel(local.model)
                        val persist = tools.proposeFix(tools.prepareFix(diagnostic).id)
                        assertTrue(tools.applyFix(persist.id, "assemble:app:debug"))
                        withTimeout(10_000) { backend.build.buildState.first { it.status == RunStatus.Running } }
                        val revision = tools.historyChanges.value
                        val inProgress = tools.fixHistory().entries.single()
                        assertEquals(FixCheck.Unverified, inProgress.check)
                        assertFails { tools.restoreFix(inProgress) }
                        state.value = BuildState(RunStatus.Succeeded, "app")
                        withTimeout(10_000) { tools.historyChanges.first { it != revision } }
                        assertEquals(FixCheck.Passed, tools.fixHistory().entries.single().check)
                        assertEquals(listOf("assemble:app:debug"), started.toList())
                        tools.deleteProfile(assertNotNull(tools.activeProfile()))
                        assertFalse(agent.config().configured)
                        assertTrue(tools.profiles().isEmpty())
                    }
                } finally {
                    backend.close()
                }
                // Recreate the host and journal. A restore must work offline with no saved AI profile.
                val nextSession = ProjectManager.desktop(manager.projectsRoot)
                nextSession.applicationContainer.registerServiceIfAbsent(FIX_HISTORY) { FixHistory(directory) }
                val reopened = IdeServicesBackend(nextSession.open(project.toString()), manager = nextSession)
                try {
                    val count = calls.size
                    val tools = (reopened.agent as PocketAgent).pocket
                    runBlocking {
                        val previous = tools.fixHistory().entries.single()
                        assertEquals("    printl(1)", previous.before)
                        assertEquals(FixCheck.Passed, previous.check)
                        val changed = src.readText()
                        src.writeText(changed + "// my edit")
                        assertFails { tools.restoreFix(previous) }
                        assertTrue(src.readText().endsWith("// my edit"))
                        src.writeText(changed)
                        tools.restoreFix(previous)
                        assertEquals(original, src.readText())
                        assertTrue(tools.fixHistory().entries.isEmpty())
                        assertEquals(count, calls.size)
                    }
                } finally {
                    reopened.close()
                }
            }
        } finally {
            server.stop(0)
        }
    }
}
