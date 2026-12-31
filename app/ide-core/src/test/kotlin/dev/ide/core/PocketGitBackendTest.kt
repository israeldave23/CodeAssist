package dev.ide.core

import dev.ide.core.project.ProjectManager
import dev.ide.testkit.withTempDir
import dev.ide.ui.backend.*
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import java.nio.file.Files
import kotlin.io.path.writeText
import kotlin.test.*

class PocketGitBackendTest {
    @Test fun reviewedChangesStayLocalAndAnOldApprovalCannotFollowAReplacedIndexOrBranch() {
        withTempDir("git-review") { temp ->
            val manager = ProjectManager.desktop(temp.toRealPath().resolve("projects"))
            val project = Files.createDirectories(manager.projectsRoot.resolve("Sample"))
            val src = project.resolve("Main.kt")
            src.writeText("val a = 1\n")
            manager.adoptFolderInPlace(project)
            val backend = IdeServicesBackend(manager.open(project.toString()), manager = manager)
            try {
                runBlocking {
                    val vcs = backend.vcs
                    val pocket = assertIs<PocketGit>(vcs)
                    val author = UiVcsIdentity("Example", "dev@example.org")
                    val paths = listOf("Main.kt")
                    assertTrue(vcs.initRepository().ok)
                    assertTrue(vcs.stage(paths).ok)
                    val stale = assertNotNull(pocket.review(GitAction.Commit))
                    assertNull(stale.diff("unselected.txt"))
                    src.writeText("val a = 22\n")
                    assertTrue(vcs.stage(paths).ok)
                    assertNull(stale.diff("Main.kt"))
                    assertFalse(stale.confirm("wrong version", false, author).ok)
                    assertTrue(vcs.status.value.unborn)
                    val first = assertNotNull(pocket.review(GitAction.Commit))
                    assertContains(assertNotNull(first.diff("Main.kt")).text, "val a = 22")
                    assertFalse(first.confirm("test", false, UiVcsIdentity()).ok)
                    assertFalse(first.confirm(" ", false, author).ok)
                    val committed = first.confirm("Initial work", false, author)
                    assertTrue(committed.ok, committed.message)
                    assertFalse(first.confirm("repeat", false, author).ok)
                    assertEquals("Initial work", vcs.status.value.headSummary)
                    assertTrue(vcs.status.value.remotes.isEmpty())
                    assertNull(pocket.review(GitAction.Push))
                    src.writeText("val a = 333\n")
                    assertTrue(vcs.stage(paths).ok)
                    val before = assertNotNull(pocket.review(GitAction.Commit))
                    assertTrue(vcs.createBranch("feature", checkout = true).ok)
                    assertFalse(before.confirm("wrong branch", false, author).ok)
                    assertEquals("Initial work", vcs.status.value.headSummary)
                    assertTrue(vcs.addRemote("origin", "https://example.invalid/demo.git").ok)
                    val push = assertNotNull(pocket.review(GitAction.Push))
                    assertEquals("origin/feature", push.target)
                    assertTrue(vcs.checkoutBranch("main").ok)
                    assertFalse(push.confirm("", false, author).ok)
                }
            } finally {
                backend.close()
            }
        }
    }
}
