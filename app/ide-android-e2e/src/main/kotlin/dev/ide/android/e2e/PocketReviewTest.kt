package dev.ide.android.e2e

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import org.junit.Test
import org.junit.runner.RunWith

/** No provider or credentials. Opening the picker must work offline before any request. */
@RunWith(AndroidJUnit4::class)
class PocketReviewTest : E2eTest() {
    override fun seed(): Map<String, String> = emptyMap()

    @Test fun openLocalReviewFromChat() {
        createProject("Kotlin Console App", uniqueName("Review"))
        poll(60_000, 5000) {
            findNow("Send") ?: run { clickIfPresent("AI"); null }
        } ?: failWithScreen("AI drawer unavailable")
        clickObject(device.findObjects(By.desc("More")).minByOrNull { it.visibleBounds.top }
            ?: failWithScreen("Missing chat menu"))
        click("Multi-file edit")
        await("Choose files")
        awaitTextContains("Kotlin, Java or XML")
        await("Preview request")
        click("Close")
    }

    @Test fun workspaceButtonsOpenToolsAndBackReturnsToCode() {
        createProject("Kotlin Console App", uniqueName("Workspace"))
        val density = instrumentation.targetContext.resources.displayMetrics.density
        // The editor's top bar can have another button with the same name.
        fun open(label: String, marker: String) {
            poll(45_000, 3_000) {
                if (findNow(marker) != null) true else {
                    Interruptions.dismissAll(this)
                    val tab = device.findObjects(By.desc(label)).maxByOrNull { it.visibleBounds.bottom }
                    if (tab != null && tab.visibleBounds.centerY() > device.displayHeight / 2) {
                        val rect = tab.visibleBounds
                        if (minOf(rect.width(), rect.height()) + 1 < 48 * density)
                            failWithScreen("Small touch target for $label")
                        clickObject(tab)
                    }
                    null
                }
            } ?: failWithScreen("Did not open $label from the workspace bar")
            device.pressBack()
            poll(15_000) { true.takeIf { findNow(marker) == null } }
                ?: failWithScreen("Back left $label open")
        }
        open("Files", "Hide")
        open("Build", "Problems")
        open("More", "Notifications")
    }

    @Test fun openCodeToolsAndInspectRecentLocations() {
        createProject("Kotlin Console App", uniqueName("Navigate"))
        poll(45_000, 3000) {
            if (findNow("Code tools") != null) true else {
                Interruptions.dismissAll(this)
                device.findObjects(By.desc("More")).maxByOrNull { it.visibleBounds.bottom }
                    ?.takeIf { it.visibleBounds.centerY() > device.displayHeight / 2 }?.let { clickObject(it) }
                null
            }
        } ?: failWithScreen("Code tools entry unavailable")
        click("Code tools")
        await("Outline")
        await("Usages")
        click("Recent")
        await("Last edit")
        device.pressBack()
        poll(15_000) { true.takeIf { findNow("Close code tools") == null && findNow("Last edit") == null } }
            ?: failWithScreen("Back did not dismiss Code tools")
        await("Build")
    }
}
