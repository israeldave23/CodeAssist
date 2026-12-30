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
}
