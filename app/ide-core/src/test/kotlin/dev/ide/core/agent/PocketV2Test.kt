package dev.ide.core.agent

import dev.ide.ui.backend.*
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.*

class PocketV2Test {
    private val profile = RouterProfile(name = "Phone", model = "test/model")
    private val local = "http://127.0.0.1:20128/v1"

    @Test fun normalizesRouterEndpoints() {
        for (url in listOf(local, "$local/", "$local/models", "$local/chat/completions", local.removeSuffix("/v1"))) {
            assertEquals(local, RouterVault.endpoint(url))
        }
        assertEquals("https://router.example/gateway/v1", RouterVault.endpoint("https://router.example/gateway"))
    }

    @Test fun noRemotePlaintextOrCredentialsInUrls() {
        for (url in listOf("http://router.example", "http://localhost.example", "https://u:k@host",
            "https://host:90000", "https://host?a=b", "file:///etc", "https://host#fragment",
            "https://host/../path", "https://host\nkey", "http://192.168.1.2", "https://api.openai.com/v1")) {
            assertFails("Must reject $url") { RouterVault.endpoint(url) }
        }
    }

    @Test fun separateKeysSurviveReloadAndDeletion() {
        var raw: String? = null
        fun vault() = RouterVault({ raw }, { raw = it })
        val a = vault().save(profile, "first-secret-key")
        val b = vault().save(profile.copy(name = "Cloud", url = "https://ai.example"), "other-token")
        val reloaded = vault()
        assertEquals(2, reloaded.list().size)
        assertEquals("first-secret-key", reloaded.route(a)?.key)
        assertFalse(reloaded.list().toString().contains("first-secret-key"))
        assertEquals("other-token", reloaded.route(b)?.key)
        reloaded.delete(a)
        assertNull(vault().route(a))
        reloaded.delete(b)
        assertNull(raw)
    }

    @Test fun noSilentKeyTransferToAnotherHost() {
        var raw: String? = null
        val routes = RouterVault({ raw }, { raw = it })
        val id = routes.save(profile, "first-secret-key")
        val original = routes.list().single()
        val changed = original.copy(url = "https://another.example")
        assertFails { routes.credentials(changed, null) }
        assertFails { routes.save(changed, null) }
        assertEquals(id, routes.save(original.copy(model = "another/model"), null))
        assertEquals("first-secret-key", routes.route(id)?.key)
        assertEquals(id, routes.save(changed, ""))
        assertEquals("", routes.route(id)?.key)
        assertFalse(routes.list().single().hasKey)
    }

    @Test fun badProfilesAndFailedStorageAreNeverReportedAsSaved() {
        val unavailable = RouterVault({ null }, {})
        assertFails { unavailable.save(profile, "") }
        assertTrue(unavailable.list().isEmpty())
        var raw: String? = null
        val routes = RouterVault({ raw }, { raw = it })
        routes.save(profile, null)
        assertFails { routes.save(profile.copy(name = "phone"), null) }
        assertFails { routes.save(profile.copy(name = " "), null) }
        assertFails { routes.save(profile.copy(model = ""), null) }
        assertFails { routes.save(profile.copy(name = "Beta"), "a\nkey") }
        assertEquals(1, routes.list().size)
    }

    @Test fun staleProfileListCannotOverwriteANewerRevision() {
        var raw: String? = null
        val first = RouterVault({ raw }, { raw = it })
        val second = RouterVault({ raw }, { raw = it })
        val id = first.save(profile, "sample")
        val current = raw
        assertFailsWith<IllegalStateException> { second.save(profile.copy(name = "Other"), "unrelated") }
        assertEquals(current, raw)
        first.save(first.list().single().copy(name = "Renamed"), null)
        assertEquals("sample", first.route(id)?.key)
        first.delete(id)
        assertNull(raw)
    }

    @Test fun unreadableProfileDataSurvivesSaveAndDeleteAttempts() {
        var raw: String? = "[truncated"
        val vault = RouterVault({ raw }, { raw = it })
        assertTrue(vault.list().isEmpty())
        assertFailsWith<IllegalStateException> { vault.save(profile, "") }
        assertFailsWith<IllegalStateException> { vault.delete("unavailable") }
        assertEquals("[truncated", raw)
    }

    @Test fun optInOnlyAndNoCrossProjectMemory() {
        val one = ProjectMemory("/one", "Kotlin", "snake_case", "v1", "backup")
        assertNull(PocketMemory.context(one))
        assertNotEquals(PocketMemory.key("/one"), PocketMemory.key("/two"))
        assertFails { PocketMemory.encode(one, "/two") }
        val shared = one.copy(share = true)
        val restored = PocketMemory.decode("/one", PocketMemory.encode(shared, "/one"))
        assertEquals(shared, restored)
        val context = assertNotNull(PocketMemory.context(restored))
        for (token in listOf("Kotlin","snake_case","v1","backup")) assertContains(context, token)
        assertNull(PocketMemory.context(restored.copy(share = false)))
        assertNull(PocketMemory.context(null))
    }

    @Test fun handoffLeavesOutRootAndSharingPreference() {
        val notes = ProjectMemory("/home/private", " Kotlin ", completed = "Initial build", share = true)
        assertEquals("## Architecture\n\nKotlin\n\n## Completed work\n\nInitial build", notes.handoffText())
        assertEquals(notes.handoffText(), notes.copy(share = false).handoffText())
        assertEquals("", ProjectMemory("example").handoffText())
    }

    @Test fun clearCorruptAndOversizedNotes() {
        val blank = ProjectMemory("demo")
        assertEquals("", PocketMemory.encode(blank.copy(share = true), "demo"))
        assertEquals(blank, PocketMemory.decode("demo", "invalid"))
        assertFails { PocketMemory.encode(blank.copy(next = "a".repeat(MEMORY_LIMIT + 1)), "demo") }
    }

    private fun source(body: (Path, Path, BuildRepair.Snapshot) -> Unit) {
        val temp = Files.createTempDirectory("pocket-fix").toRealPath()
        try {
            val file = temp.resolve("Main.kt")
            file.writeText("fun main() {\r\n    printn(1)\r\n}\r\n")
            val error = BuildDiagnosticUi(UiSeverity.Error, "Failure at $file", file = "Main.kt", line = 2)
            val s = BuildRepair.prepare(Any(), temp, error, "fake", "local") { it.readText() }
            body(temp, file, s)
        } finally { temp.toFile().deleteRecursively() }
    }

    @Test fun suggestionIsAnExactPreviewAndPreservesLineEndings() = source { root, file, s ->
        val answer = """{"start":2,"end":2,"replacement":"    println(1)","reason":"Typo"}"""
        val edit = BuildRepair.parse(s, answer)
        assertEquals("    printn(1)", edit.proposal.before)
        assertEquals("    println(1)", edit.proposal.after)
        assertEquals("fun main() {\r\n    println(1)\r\n}\r\n", edit.updated)
        assertEquals(s.original, file.readText())
        assertFalse(s.prompt().contains(root.toString()))
        assertContains(s.prompt(), "Main.kt")
        BuildRepair.verify(s, s.project, s.original) { it.readText() }
    }

    @Test fun rejectsEditsOutsideSelectionAndMalformedAnswers() = source { _, _, s ->
        for (answer in listOf("not JSON", """{"start":1,"end":1,"replacement":"overwrite"}""",
            """{"start":2,"end":99,"replacement":"overwrite"}""", """{"reason":"no fix"}""",
            """{"start":2,"end":2,"replacement":"    printn(1)"}""",
            """{"start":2,"end":2,"replacement":null}""")) assertFails { BuildRepair.parse(s, answer) }
    }

    @Test fun blocksStaleDiskBuffersAndSwitchedProjects() = source { _, file, s ->
        assertFails { BuildRepair.verify(s, Any(), s.original) { it.readText() } }
        assertFails { BuildRepair.verify(s, s.project, s.original) { "unsaved typing" } }
        file.writeText("a newer change")
        assertFails { BuildRepair.verify(s, s.project, s.original) { s.original } }
        assertEquals("a newer change", file.readText())
    }

    @Test fun credentialAndPathGuards() = source { root, file, _ ->
        val other = Files.createTempFile("other", ".kt")
        try {
            Files.createSymbolicLink(root.resolve("Link.kt"), other)
            Files.createDirectories(root.resolve("build"))
            root.resolve("build/Gen.kt").writeText("generated")
            fun request(path: String) = BuildRepair.prepare(Any(), root,
                BuildDiagnosticUi(UiSeverity.Error, "Oops", file = path, line = 1), "fake", "id") { it.readText() }
            for (path in listOf(other.toString(), "Link.kt", "build/Gen.kt", "../other.kt")) assertFails { request(path) }
            file.writeText("val apiKey = \"fake-credential-here\"")
            assertFails { request("Main.kt") }
        } finally { Files.deleteIfExists(other) }
    }

    @Test fun recognizesAnAndroidStorageAliasButRejectsARetargetedDirectory() = source { root, file, _ ->
        val parent = Files.createTempDirectory("pocket-alias")
        val alias = parent.resolve("app")
        try {
            Files.createSymbolicLink(alias, root)
            val diagnostic = BuildDiagnosticUi(UiSeverity.Error, "Error in $file", file = file.toString(), line = 2)
            val snap = BuildRepair.prepare(Any(), alias, diagnostic, "test", "local") { it.readText() }
            assertEquals(alias.resolve("Main.kt"), snap.file)
            assertFalse(snap.prompt().contains(root.toString()))
            BuildRepair.verify(snap, snap.project, snap.original) { it.readText() }
            Files.delete(alias)
            Files.createDirectory(alias)
            alias.resolve("Main.kt").writeText(snap.original)
            assertFails { BuildRepair.verify(snap, snap.project, snap.original) { it.readText() } }
        } finally {
            if (Files.isSymbolicLink(alias)) Files.delete(alias)
            parent.toFile().deleteRecursively()
        }
    }

    @Test fun sendsOnlyTheLocalWindow() = source { root, file, _ ->
        file.writeText((1..100).joinToString("\n") { "line_$it" })
        val snap = BuildRepair.prepare(Any(), root, BuildDiagnosticUi(UiSeverity.Error, "Bad line",
            file = file.toString(), line = 62), "fake", "id") { it.readText() }
        assertEquals(17, snap.input.excerpt.lines().size)
        assertEquals(54, snap.input.startLine)
        assertFalse(snap.prompt().contains("line_71"))
        assertFails { BuildRepair.parse(snap, """{"start":2,"end":62,"replacement":"changed"}""") }
    }

    @Test fun rebuildTargetsNeverInstallOrRunUserCode() {
        val ids = listOf("androidRun:app:debug:phone", "androidRun:app:release", "run:lib", "assemble:app:debug",
            "test:lib", "build:lib", "pluginSandbox:app:debug", "androidRun:app")
        val options = ids.map { RunTaskOption(it, "", "") }
        assertEquals(listOf("assemble:app:debug", "assemble:app:release", "build:lib"), verificationTargets(options, "app"))
        assertEquals("build:lib", verificationTargets(options, "lib").first())
        assertTrue(verificationTargets(emptyList(), "").isEmpty())
    }
}
