package dev.ide.android.e2e

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import org.junit.Test
import org.junit.runner.RunWith

/** Black-box Git flow. Supply the identity in the review so no seeded preferences are required. */
@RunWith(AndroidJUnit4::class)
class GitTest : E2eTest() {
    override fun seed(): Map<String, String> = emptyMap()

    @Test fun initStageAndCommit() {
        createProject("Kotlin Console App", uniqueName("Git"))
        poll(90_000, 4000) {
            findNow("Create repository") ?: run {
                Interruptions.dismissAll(this)
                val tab = device.findObjects(By.desc("Source")).maxByOrNull { it.visibleBounds.bottom }
                    ?: findNow("Source") ?: findNow("Git")
                tab?.let { clickObject(it) }
                null
            }
        } ?: failWithScreen("Git panel unavailable")
        click("Create repository")
        click("Stage all", 60_000)
        click("Review commit", 60_000)
        await("Commit locally")
        awaitTextContains("staged ·")
        click("Cancel")
        await("Unstage all")
        click("Review commit")
        await("Commit locally")
        val field = By.clazz("android.widget.EditText")
        fun enter(index: Int, value: String) {
            retryStale {
                val inputs = device.findObjects(field).sortedBy { it.visibleBounds.top }
                val target = inputs.getOrNull(index) ?: failWithScreen("Missing input $index")
                target.text = value
            }
            hideKeyboard()
        }
        await(field)
        enter(0, "Initial commit from e2e")
        if (findNow("Identity for this commit") != null) {
            enter(1, "Test User")
            enter(2, "test@example.org")
        }
        click("Commit locally")
        await(Regex("^[0-9a-f]{7,} Initial commit from e2e$"), 60_000)
        await("Your working tree matches the last commit.")
    }
}
