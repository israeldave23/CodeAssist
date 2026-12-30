package dev.ide.core.agent

import dev.ide.testkit.withTempDir
import dev.ide.ui.backend.*
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.*

class PocketEditsTest {
    private class Fixture(val temp: Path) {
        val root = Files.createDirectory(temp.resolve("demo"))
        val a = root.resolve("First.kt")
        val b = root.resolve("Second.java")
        val guide = root.resolve("AGENTS.md")
        val first = "// keep 😀\r\nval a = 1\r\nval b = a\r\n"
        val second = "class Second { int n = 1; }\n"
        val files = listOf("First.kt", "Second.java")
        val store = temp.resolve("private")
        val history = FixHistory(store)
        val read: (Path) -> String = { it.readText() }
        val save: (Path, String) -> Unit = { file, text -> file.writeText(text) }
        init {
            a.writeText(first)
            b.writeText(second)
            guide.writeText("Use short names")
            root.resolve("local.properties").writeText("DO_NOT_SEND")
        }
        fun session(paths: List<String> = files, share: Boolean = false, goal: String = "Add one") =
            ReviewedEdits.prepare(this, root, goal, paths, share, "Demo", "private-route", read)
        val one = """{"slot":1,"before":"val a = 1\nval b = a","after":"val a = 2\nval b = a","reason":"Set initial value"}"""
        val two = """{"slot":2,"before":"n = 1","after":"n = 2"}"""
        fun edits(input: String = "$one,$two") = ReviewedEdits.parse(session(), """{"edits":[$input]}""")
        fun apply(writer: (Path, String) -> Unit = save) =
            history.applyBatch("group", edits(), "assemble:app:debug", read, writer) {}
    }
    private fun scenario(block: Fixture.() -> Unit) = withTempDir("review") { Fixture(it.toRealPath()).block() }

    @Test fun previewDisclosesOnlySelectedTextAndOptionalGuidance() = scenario {
        val normal = session(listOf("First.kt"))
        val prompt = normal.prompt()
        assertTrue("First.kt" in prompt && "val a = 1" in prompt)
        for (word in listOf("Second", "DO_NOT_SEND", "private-route", root.toString(), "Use short names"))
            assertFalse(word in prompt)
        val explicit = session(share = true)
        assertContains(explicit.prompt(), "Use short names")
        guide.writeText("Changed")
        assertFails { explicit.verify(this, read) }
        normal.verify(this, read)
    }

    @Test fun rejectsSensitiveTextAndOversizedRequests() = scenario {
        val credential = """val password = "do-not-share""""
        assertFails { session(goal = credential) }
        guide.writeText(credential)
        assertFails { session(share = true) }
        session()
        a.writeText(credential)
        assertFails { session() }
        a.writeText("a".repeat(REVIEW_CHARS))
        assertFails { session() }
        assertFails { session(emptyList()) }
        assertFails { session(files + files) }
        assertFails { session(goal = " ") }
    }

    @Test fun catalogOmitsLinksGeneratedAndUnsupportedFiles() = scenario {
        val outside = temp.resolve("Secret.kt")
        outside.writeText("val x = 5")
        Files.createSymbolicLink(root.resolve("Alias.kt"), outside)
        Files.createDirectories(root.resolve("app/build")).resolve("Gen.kt").writeText("val n = 2")
        Files.createDirectories(root.resolve(".config")).resolve("file.xml").writeText("<a/>")
        val xml = root.resolve("strings.xml")
        xml.writeText("<resources/>")
        assertEquals((files + "strings.xml").sorted(), ReviewedEdits.catalog(root).paths)
        for (path in listOf("app/build/Gen.kt", ".config/file.xml", "Alias.kt", "../Secret.kt", "local.properties", a.toString()))
            assertFails(path) { session(listOf(path)) }
        Files.delete(guide)
        Files.createSymbolicLink(guide, outside)
        assertFalse(ReviewedEdits.catalog(root).hasGuide)
        assertFails { session(share = true) }
    }

    @Test fun failsClosedForMalformedOrAmbiguousEdits() = scenario {
        for (bad in listOf(one, two.replace("\"slot\":2", "\"slot\":7"), two.replace("n = 1", "not there"),
            two.replace("n = 2", "n = 1"), two.replace("n = 2", "token=abcde12345"),
            two.dropLast(1) + ""","path":"Other.java"}""", two.replace("n = 2", "\\u0000"))) {
            assertFails(bad) { edits("$one,$bad") }
        }
        assertFails { ReviewedEdits.parse(session(), "bad") }
        assertFails { ReviewedEdits.parse(session(), "a".repeat(48001)) }
        assertFails { edits("") }
        b.writeText(second + second)
        assertFails { edits() }
        assertEquals(first, a.readText())
    }

    @Test fun rejectsStaleProjectEditorAndDisk() = scenario {
        val before = session()
        assertFails { before.verify(Any(), read) }
        assertFails { before.verify(this) { if (it == b) "typing" else read(it) } }
        val changes = edits()
        b.writeText("new code")
        assertFails { before.verify(this, read) }
        var writes = 0
        assertFails { history.applyBatch("id", changes, null, read, { _, _ -> writes++ }) {} }
        assertEquals(0, writes)
        assertEquals(first, a.readText())
        assertEquals("new code", b.readText())
    }

    @Test fun writesOnlyApprovedFileAndPreservesMixedLineEndings() = scenario {
        val edit = edits().first()
        assertEquals(2, edit.proposal.startLine)
        history.applyBatch("approved", listOf(edit), null, read, save) {}
        assertEquals(first.replace("a = 1", "a = 2"), a.readText())
        assertEquals(second, b.readText())
        history.restoreBatch(root, history.list(root).entries, read, save) {}
        assertEquals(first, a.readText())
    }

    @Test fun rollsBackEarlierSaveWhenNextWriteFails() = scenario {
        assertFails { apply { path, text -> if (path == b) error("disk full") else save(path, text) } }
        assertEquals(first, a.readText())
        assertEquals(second, b.readText())
        assertTrue(history.list(root).entries.isEmpty())
    }

    @Test fun recoversWhenSaveFailsAfterDiskWrite() = scenario {
        assertFails { apply { path, text ->
            save(path, text)
            if (path == b && text != second) error("notification failed")
        } }
        assertEquals(first, a.readText())
        assertEquals(second, b.readText())
        assertTrue(history.list(root).entries.isEmpty())
    }

    @Test fun reopensAndRestoresOnlyWholeUnmodifiedGroup() = scenario {
        apply()
        val reopened = FixHistory(store)
        val state = BuildState(RunStatus.Succeeded, "app")
        assertTrue(reopened.finish(root, reopened.list(root).entries.first().id, state))
        val entries = reopened.list(root).entries
        assertEquals(2, entries.size)
        assertTrue(entries.all { it.check == FixCheck.Passed })
        assertFails { reopened.restore(root, entries.first(), read, save) }
        assertFails { reopened.restoreBatch(root, entries.take(1), read, save) {} }
        val changed = b.readText()
        b.writeText("// newer edit")
        assertFails { reopened.restoreBatch(root, entries, read, save) {} }
        assertContains(a.readText(), "a = 2")
        b.writeText(changed)
        reopened.restoreBatch(root, entries, read, save) {}
        assertEquals(first, a.readText())
        assertEquals(second, b.readText())
        assertTrue(history.list(root).entries.isEmpty())
    }

    @Test fun batchEvictionDoesNotLeaveHalfAChange() = scenario {
        apply()
        for (n in 1..9) {
            val edit = edits(one.replace("a = 1", "a = ${n+1}").replace("\"after\":\"val a = 2", "\"after\":\"val a = ${n+2}")).single()
            history.applyBatch("set$n", listOf(edit), null, read, save) {}
        }
        val entries = history.list(root).entries
        assertEquals(9, entries.size)
        assertTrue(entries.none { it.batchId == "group" })
    }
}
