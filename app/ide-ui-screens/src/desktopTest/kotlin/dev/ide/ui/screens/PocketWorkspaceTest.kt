package dev.ide.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.ide.ui.RailDestination
import dev.ide.ui.backend.BuildState
import dev.ide.ui.backend.RunStatus
import dev.ide.ui.icons.CaIcons
import dev.ide.ui.theme.CodeAssistTheme
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.*

@OptIn(ExperimentalComposeUiApi::class)
class PocketWorkspaceTest {
    @Test fun layoutReservesTargetsWhenTextGrows() {
        assertEquals(1, workspaceLayout(320.dp, 640.dp, 1f, 6).rows)
        assertEquals(2, workspaceLayout(320.dp, 640.dp, 2f, 6).rows)
        assertEquals(1, workspaceLayout(320.dp, 240.dp, 2f, 6).rows)
        for (width in listOf(240, 320, 384, 520)) for (scale in listOf(1f, 1.4f, 2f)) {
            val spec = workspaceLayout(width.dp, 680.dp, scale, 6)
            assertTrue(spec.minWidth >= 48.dp && spec.itemHeight >= 48.dp)
            assertEquals(spec.itemHeight * spec.rows + 10.dp, spec.height)
        }
    }

    @Test fun compactButtonsRouteOnce() = exercise("compact", 1f, true, RunStatus.Idle)
    @Test fun largeTextRoutesFromBothRows() = exercise("large", 2f, true, RunStatus.Failed)
    @Test fun doubleDigitCountLeavesMoreReachable() = exercise("large-count", 2f, true, RunStatus.Idle, badge = 14)
    @Test fun disabledPluginsLeaveNoDeadButtons() = exercise("minimal", 1f, false, RunStatus.Succeeded)

    private fun exercise(name: String, scale: Float, plugins: Boolean, status: RunStatus, badge: Int = 3) {
        val expected = if (plugins) listOf("Files", "Search", "Source", "AI", "Build", "More")
            else listOf("Files", "Search", "Build", "More")
        val layout = workspaceLayout(320.dp, 640.dp, scale, expected.size)
        val taps = mutableListOf<String>()
        val scene = ImageComposeScene(640, (layout.height.value * 2).toInt(), density = Density(2f, scale)) {
            CodeAssistTheme(dark = scale == 1f) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainer) {
                    BottomNav(RailDestination.Files, { taps += it.name }, layout, BuildState(status, "app"),
                        { taps += "Build" }, showSource = plugins,
                        rightTool = if (!plugins) null else RightToolNavItem(CaIcons.sparkle, "AI", false, { taps += "AI" }),
                        moreBadge = badge)
                }
            }
        }
        try {
            repeat(4) { scene.render().close() }
            System.getenv("SNAPSHOT_DIR")?.let { folder ->
                File(folder).mkdirs()
                scene.render().use {
                    File(folder, "workspace-$name.png").writeBytes(it.encodeToData(EncodedImageFormat.PNG)!!.bytes)
                }
            }
            val columns = expected.size / layout.rows
            assertTrue(taps.isEmpty())
            for (i in expected.indices) {
                val x = (i % columns + .5f) * 640 / columns
                val y = 20f + (i / columns + .5f) * layout.itemHeight.value * 2
                scene.sendPointerEvent(PointerEventType.Press, Offset(x, y))
                scene.sendPointerEvent(PointerEventType.Release, Offset(x, y))
                scene.render().close()
            }
            assertEquals(expected, taps)
        } finally { scene.close() }
    }
}
