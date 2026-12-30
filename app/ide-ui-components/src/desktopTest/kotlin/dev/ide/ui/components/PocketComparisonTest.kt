package dev.ide.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.ide.ui.theme.CodeAssistTheme
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.*

@OptIn(ExperimentalComposeUiApi::class)
class PocketComparisonTest {
    @Test fun limitsHighlightToTheChangedSpan() {
        val old = "val cost = 20 * count"
        val new = "val cost = 45 * count"
        val r = comparisonWindow(old, new)
        assertEquals("20", old.substring(r.start, r.oldEnd))
        assertEquals("45", new.substring(r.start, r.newEnd))
        assertEquals(ChangeWindow(2, 2, 2), comparisonWindow("xy", "xy"))
    }

    @Test fun handlesInsertionDeletionAndSharedSurrogate() {
        assertEquals(ChangeWindow(1, 1, 2), comparisonWindow("ab", "axb"))
        assertEquals(ChangeWindow(1, 2, 1), comparisonWindow("axb", "ab"))
        assertEquals(ChangeWindow(0, 0, 3), comparisonWindow("", "add"))
        assertEquals(ChangeWindow(0, 3, 0), comparisonWindow("del", ""))
        assertEquals(ChangeWindow(1, 3, 3), comparisonWindow("x😀!", "x😁!"))
    }

    @Test fun whitespaceIsVisibleOnlyInTheDisplayCopy() {
        val source = "  a\tb\n\n"
        assertEquals("··a→b↵\n↵\n", displayWhitespace(source))
        assertEquals("  a\tb\n\n", source)
        assertEquals(ChangeWindow(1, 2, 1), comparisonWindow("  a", " a"))
    }

    @Test fun wideComparisonAndLargeText() {
        for ((width, scale) in listOf(760 to 1f, 320 to 2f)) {
            val scene = ImageComposeScene(width = width * 2, height = if (width > 500) 490 else 1720,
                density = Density(2f, scale)) {
                CodeAssistTheme(dark = width > 500) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainer) {
                        Box(Modifier.padding(12.dp)) {
                            PocketComparison("val n = 0\r\nreturn n", "val n = 42\nreturn n", 34)
                        }
                    }
                }
            }
            try {
                repeat(3) { scene.render().close() }
                System.getenv("SNAPSHOT_DIR")?.let { folder ->
                    File(folder).mkdirs()
                    scene.render().use {
                        File(folder, "comparison-$width.png").writeBytes(it.encodeToData(EncodedImageFormat.PNG)!!.bytes)
                    }
                }
            } finally { scene.close() }
        }
    }
}
