package dev.ide.core.agent

import dev.ide.testkit.withTempDir
import dev.ide.ui.backend.*
import kotlinx.serialization.json.JsonPrimitive
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.*

class PocketHistoryTest {
    private class Fixture(temp: Path) {
        val project: Path = Files.createDirectories(temp.toRealPath().resolve("sample"))
        val file: Path = project.resolve("Main.kt")
        val directory: Path = temp.resolve("private")
        val journal = FixHistory(directory)
        val source = "// outside the change\r\nval n = 0\r\n// keep 😀\r\n"

        init { file.writeText(source) }

        fun edit(text: String, target: Path = file): BuildRepair.Edit {
            val problem = BuildDiagnosticUi(UiSeverity.Error, "my diagnostic", file = target.toString(), line = 2)
            val snapshot = BuildRepair.prepare(this, project, problem, "my provider", "private profile") { it.readText() }
            return BuildRepair.parse(snapshot, """{"start":2,"end":2,"replacement":${JsonPrimitive(text)},"reason":"my reason"}""")
        }

        fun apply(text: String, task: String? = null, target: Path = file): FixEntry {
            val edit = edit(text, target)
            journal.apply(edit, task) { target.writeText(edit.updated) }
            return journal.list(project).entries.first()
        }

        fun restore(entry: FixEntry, store: FixHistory = journal) {
            store.restore(project, entry, { it.readText() }) { path, text -> path.writeText(text) }
        }

        fun record() = Files.list(directory).use { it.iterator().asSequence().single() }
    }

    private fun scenario(test: Fixture.() -> Unit) {
        withTempDir("pocket-undo") { Fixture(it).test() }
    }

    @Test fun persistsOnlyTheDiffAndRestoresExactLineEndings() = scenario {
        val old = file.readText()
        val entry = apply("val n = 1\nval x = 2")
        val data = record().readText()
        for (token in listOf("outside the change", "keep", "my diagnostic", "my reason", "private profile",
            "my provider", project.toString())) assertFalse(token in data)
        assertContains(data, "val n = 1")
        assertEquals("val n = 1\r\nval x = 2", entry.after)
        val restarted = FixHistory(directory)
        assertEquals(entry, restarted.list(project).entries.single())
        restore(entry, restarted)
        assertEquals(old, file.readText())
        assertTrue(journal.list(project).entries.isEmpty())
        assertFails { restore(entry) }
    }

    @Test fun newestTenOnlyAndOldestFirstUndoIsRejected() = scenario {
        val changes = (1..12).map { apply("val n = $it") }
        assertEquals(changes.takeLast(10).reversed(), journal.list(project).entries)
        assertFails { restore(changes[1]) }
        assertFails { restore(changes[5]) }
        for (entry in changes.takeLast(10).reversed()) restore(entry)
        assertEquals(source.replace("n = 0", "n = 2"), file.readText())
    }

    @Test fun editsInOtherFilesCanBeRestoredIndependently() = scenario {
        val second = project.resolve("Other.kt")
        second.writeText(source)
        val first = apply("val n = 1")
        val other = apply("val n = 2", target = second)
        restore(first)
        assertEquals(source, file.readText())
        assertTrue("n = 2" in second.readText())
        restore(other)
        assertEquals(source, second.readText())
    }

    @Test fun protectsUnsavedEditsDiskChangesAndReplacedFiles() = scenario {
        val entry = apply("val n = 1")
        val edited = file.readText()
        assertFails { journal.restore(project, entry, { "$edited// typing…" }) { _, _ -> fail("wrote changes") } }
        assertFails { restore(entry.copy(before = "different")) }
        file.writeText("$edited// new edit")
        assertFails { restore(entry) }
        assertTrue(file.readText().endsWith("// new edit"))
        val other = Files.createDirectory(project.parent.resolve("other"))
        val linkTarget = other.resolve("Main.kt")
        linkTarget.writeText(edited)
        Files.delete(file)
        Files.createSymbolicLink(file, linkTarget)
        assertFails { restore(entry) }
        assertEquals(edited, linkTarget.readText())
        assertTrue(journal.list(other).entries.isEmpty())
        assertFails { journal.restore(other, entry, { it.readText() }) { _, _ -> fail("wrong project") } }
    }

    @Test fun clearingChecksTheReviewedRevisionAndNeverTouchesFiles() = scenario {
        apply("val n = 1")
        val stale = journal.list(project)
        apply("val n = 2")
        assertFails { journal.clear(project, stale.revision) }
        assertEquals(2, journal.list(project).entries.size)
        val edited = file.readText()
        journal.clear(project, journal.list(project).revision)
        assertTrue(journal.list(project).entries.isEmpty())
        assertEquals(edited, file.readText())
    }

    @Test fun tamperedOrUnreadableHistoryCannotRewriteSource() = scenario {
        apply("val n = 1")
        val path = record()
        val changed = file.readText()
        path.writeText(path.readText().replace("val n = 0", "val n = 8"))
        assertFails { restore(journal.list(project).entries.single()) }
        path.writeText("truncated")
        val broken = journal.list(project)
        assertTrue(broken.damaged)
        assertFails { apply("val n = 2") }
        journal.clear(project, broken.revision)
        assertEquals(changed, file.readText())
        assertFalse(journal.list(project).damaged)
    }

    @Test fun neverAppliesWithoutStorageAndRollsBackOnSaveFailure() = scenario {
        val first = apply("val n = 1")
        val next = edit("val n = 2")
        assertFails { journal.apply(next, null) { error("disk full") } }
        assertEquals(first, journal.list(project).entries.single())
        val blocked = FixHistory(file.resolve("not-a-folder"))
        var wrote = false
        assertFails { blocked.apply(next, null) { wrote = true } }
        assertFalse(wrote)
        assertFails { edit("val password = \"sample-secret\"") }
    }

    @Test fun onlyFirstMatchingTerminalResultIsRecordedForTheUnchangedFile() = scenario {
        val entry = apply("val n = 1", "assemble:app:debug")
        val success = BuildState(RunStatus.Succeeded, "app")
        assertFalse(journal.finish(project, entry.id, success.copy(status = RunStatus.Running)))
        assertFalse(journal.finish(project, entry.id, success.copy(moduleName = "other")))
        assertFalse(journal.finish(project, "stale", success))
        assertTrue(journal.finish(project, entry.id, success))
        assertFalse(journal.finish(project, entry.id, success.copy(status = RunStatus.Failed)))
        val verified = FixHistory(directory).list(project).entries.single()
        assertEquals(FixCheck.Passed, verified.check)
        restore(verified)
        val next = apply("val n = 2", "build:app")
        file.writeText(file.readText() + "// edited")
        assertFalse(journal.finish(project, next.id, success))
        assertEquals(FixCheck.Unverified, journal.list(project).entries.single().check)
    }

    @Test fun recordsFailuresAndStoppedBuildsSeparately() = scenario {
        val failed = BuildState(RunStatus.Failed, "app", diagnostics = listOf(
            BuildDiagnosticUi(UiSeverity.Error, "do not store this"),
            BuildDiagnosticUi(UiSeverity.Warning, "warning")))
        val first = apply("val n = 1", "build:app")
        assertTrue(journal.finish(project, first.id, failed))
        val second = apply("val n = 2", "build:app")
        assertTrue(journal.finish(project, second.id, failed.copy(stopped = true)))
        val manual = apply("val n = 3")
        assertFalse(journal.finish(project, manual.id, failed))
        val entries = journal.list(project).entries
        assertEquals(listOf(FixCheck.Unverified, FixCheck.Stopped, FixCheck.Failed), entries.map { it.check })
        assertEquals(1, entries.last().errors)
        assertFalse("do not store this" in record().readText())
    }
}
