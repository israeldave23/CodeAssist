package dev.ide.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.ide.ui.backend.*
import dev.ide.ui.theme.CodeAssistTheme
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.*
import kotlin.time.Clock

@OptIn(ExperimentalComposeUiApi::class)
class PocketHistoryUiTest {
    private val entry = FixEntry("1", "app/src/main/java/sample/MainActivity.kt", 14,
        Clock.System.now().toEpochMilliseconds() - 900_000, "    printl(1)", "    println(1)",
        "assemble:app:debug", FixCheck.Passed)
    private val history = FixLog("initial", listOf(entry,
        entry.copy(id = "2", path = "library/Preview.kt", check = FixCheck.Failed, errors = 2),
        entry.copy(id = "3", path = "res/layout/main.xml", check = FixCheck.Unverified, task = null)))

    private fun scene(dark: Boolean, content: @Composable () -> Unit) =
        ImageComposeScene(width = 640, height = 1400, density = Density(2f)) {
            CodeAssistTheme(dark = dark) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Box(Modifier.fillMaxSize().padding(4.dp)) { content() }
                }
            }
        }

    private fun snapshot(scene: ImageComposeScene, name: String) {
        repeat(4) { scene.render().close() }
        System.getenv("SNAPSHOT_DIR")?.let { folder ->
            File(folder).mkdirs()
            scene.render().use { image ->
                File(folder, "pocket-$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            }
        }
    }

    @Test fun tapOpensComparisonAndOnlyConfirmationCommits() {
        var selected by mutableStateOf<FixEntry?>(null)
        var commits = 0
        val view = scene(true) {
            HistoryContent(history, selected, false, false, false, null,
                { selected = it }, { fail("Unexpected clear") }, { commits++ }, { selected = null })
        }
        fun tap(y: Float) {
            val at = Offset(310f, y)
            view.sendPointerEvent(PointerEventType.Press, at)
            view.sendPointerEvent(PointerEventType.Release, at)
            view.render().close()
        }
        try {
            snapshot(view, "history")
            assertNull(selected)
            tap(355f)
            assertEquals(entry, selected)
            snapshot(view, "restore")
            assertEquals(0, commits)
            // Scan the central column of the preview for its one commit button.
            for (y in 400..1360 step 24) {
                tap(y.toFloat())
                if (commits != 0) break
            }
            assertEquals(1, commits)
        } finally { view.close() }
    }

    @Test fun groupedHistoryRequiresExplicitRestore() {
        val first = entry.copy(batchId = "group")
        val log = FixLog("set", listOf(first, entry.copy(id = "2", path = "Second.kt", batchId = "group")))
        assertEquals(2, log.group(first).size)
        val view = scene(false) {
            HistoryContent(log, first, false, false, false, null, {}, {}, { fail("Unexpected restore") }, {})
        }
        try { snapshot(view, "group-restore") } finally { view.close() }
    }

    @Test fun runningBuildDisablesClearConfirmation() {
        var commits = 0
        val view = scene(false) {
            HistoryContent(history, null, true, true, false, null,
                { fail("Unexpected open") }, { fail("Unexpected clear") }, { commits++ }, {})
        }
        try {
            snapshot(view, "clear")
            for (y in 200..1200 step 32) {
                val at = Offset(300f, y.toFloat())
                view.sendPointerEvent(PointerEventType.Press, at)
                view.sendPointerEvent(PointerEventType.Release, at)
                view.render().close()
            }
            assertEquals(0, commits)
        } finally { view.close() }
    }
}
