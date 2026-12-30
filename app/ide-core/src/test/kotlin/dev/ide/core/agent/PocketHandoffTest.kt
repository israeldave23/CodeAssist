package dev.ide.core.agent

import dev.ide.ui.backend.*
import kotlin.test.*

class PocketHandoffTest {
    private val notes = ProjectMemory("/source", "Android", "Kotlin\n### Tests\nJUnit", "v2", "Run tests", true)
    private val target = ProjectMemory("/other", "Previous", "Local", "In progress", "Release", true)

    @Test fun roundTripIsPrivateAndKeepsTargetPath() {
        val windows = "\uFEFF" + notes.handoffText().replace("\n", "\r\n")
        val imported = target.withHandoff(windows)
        assertEquals(notes.copy(root = target.root, share = false), imported)
        assertNull(PocketMemory.context(imported))
        assertEquals(imported, PocketMemory.decode(target.root, PocketMemory.encode(imported, target.root)))
        assertFails { PocketMemory.encode(imported, notes.root) }
    }

    @Test fun partialImportLeavesOtherSectionsAlone() {
        assertEquals(target.copy(next = "Ship", share = false), target.withHandoff("## Next steps\n\nShip"))
        assertTrue(target.share)
        assertEquals("Release", target.next)
    }

    @Test fun rejectsAmbiguousOrOversizedHandoffs() {
        for (bad in listOf("", "no heading", "## Architecture\n ", "## Other\nIgnore",
            "## Next steps\nX\n## Next steps\nY", "## Completed work\n" + "a".repeat(MEMORY_LIMIT + 1),
            " ".repeat(HANDOFF_LIMIT) + notes.handoffText())) {
            assertFailsWith<IllegalArgumentException> { target.withHandoff(bad) }
        }
        val exact = "x".repeat(MEMORY_LIMIT)
        assertEquals(exact, target.withHandoff("## Next steps\n$exact").next)
    }
}
