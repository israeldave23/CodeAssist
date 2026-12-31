package dev.ide.vcs.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import dev.ide.ui.backend.*
import dev.ide.ui.theme.CodeAssistTheme
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.*

@OptIn(ExperimentalComposeUiApi::class)
class PocketGitReviewTest {
    private val file = UiVcsChange("src/Search.kt", "Search.kt", "src", "modified", true)
    private val state = UiVcsStatus(present = true, branch = "feature/search", headShortId = "314def9",
        headSummary = "Add search history", staged = listOf(file, file.copy(path = "test/SearchTest.kt", status = "added")),
        upstream = "origin/feature/search", ahead = 2, behind = 1)
    private val author = UiVcsIdentity("Alex", "alex@example.org")

    private fun review(action: GitAction, status: UiVcsStatus = state, identity: UiVcsIdentity = author) =
        GitReview(action, status, identity, state.upstream, { null }) { _, _, _ -> error("Unexpected write") }

    @Test fun offlineSubjectPreservesMessageBody() {
        assertEquals("Update Search.kt and 1 other file", localSubject(state.staged))
        assertEquals("Add Search.kt", localSubject(listOf(file.copy(status = "added"))))
        assertEquals("Remove Search.kt", localSubject(listOf(file.copy(status = "deleted"))))
        assertEquals("New title\n\nKeep this", replaceSubject("Old title\n\nKeep this", "New title"))
        assertEquals("Title", replaceSubject("", "Title"))
        assertTrue(localSubject(listOf(file.copy(name = "x".repeat(200)))).length <= 72)
    }

    @Test fun unsafeActionsAreBlocked() {
        assertNull(review(GitAction.Commit).blocker())
        assertNotNull(review(GitAction.Commit, state.copy(conflicted = listOf(file))).blocker())
        assertNotNull(review(GitAction.Pull).blocker())
        assertNull(review(GitAction.Pull, state.copy(staged = emptyList())).blocker())
        assertNull(review(GitAction.Push).blocker())
        assertNotNull(review(GitAction.Push, state.copy(detached = true)).blocker())
        assertNotNull(review(GitAction.Push, state.copy(unborn = true)).blocker())
    }

    @Test fun phoneReviewNeedsExplicitConfirmation() {
        for (mode in listOf("commit", "identity", "push", "pull", "large")) {
            val action = when (mode) {
                "push" -> GitAction.Push
                "pull" -> GitAction.Pull
                else -> GitAction.Commit
            }
            val review = review(action, identity = if (mode == "identity") UiVcsIdentity() else author)
            var calls = 0
            var sends = 0
            val request = CommitTitleRequest("Local · demo", "modified  src/Search.kt") { sends++; "Title" }
            val large = mode == "large"
            val height = if (large) 2060 else if (action == GitAction.Commit) 1320 else 1000
            val scene = ImageComposeScene(640, height, density = Density(2f, if (large) 2f else 1f)) {
                CodeAssistTheme(dark = mode in listOf("commit", "pull")) {
                    var draft by remember { mutableStateOf(if (mode == "identity") "" else "Keep search history offline") }
                    Surface(Modifier.fillMaxSize()) {
                        GitReviewPanel(review, request, draft, { draft = it }, {}, { _, _ -> calls++ })
                    }
                }
            }
            try {
                repeat(4) { scene.render().close() }
                System.getenv("SNAPSHOT_DIR")?.let { folder ->
                    File(folder).mkdirs()
                    scene.render().use { image ->
                        File(folder, "git-$mode.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
                    }
                }
                assertEquals(0, calls)
                val point = Offset(320f, height - 68f)
                scene.sendPointerEvent(PointerEventType.Press, point)
                scene.sendPointerEvent(PointerEventType.Release, point)
                scene.render().close()
                assertEquals(if (mode == "pull" || mode == "identity") 0 else 1, calls, mode)
                assertEquals(0, sends)
            } finally { scene.close() }
        }
    }
}
