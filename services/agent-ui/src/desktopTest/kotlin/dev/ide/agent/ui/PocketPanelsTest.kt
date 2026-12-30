package dev.ide.agent.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.ide.ui.backend.PocketTools
import dev.ide.ui.backend.EditRequest
import dev.ide.ui.backend.FixProposal
import dev.ide.ui.backend.ReviewSource
import dev.ide.ui.backend.SourceChange
import dev.ide.ui.backend.ProjectMemory
import dev.ide.ui.backend.RouterProfile
import dev.ide.ui.theme.CodeAssistTheme
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertTrue

/** Opening either panel may read local state, but may never probe, save or send a request. */
class PocketPanelsTest {
    private val reads = mutableSetOf<String>()
    private val tools = Proxy.newProxyInstance(PocketTools::class.java.classLoader, arrayOf(PocketTools::class.java)) {
        proxy, method, args ->
        when (method.name) {
            "equals" -> proxy === args?.firstOrNull()
            "hashCode" -> System.identityHashCode(proxy)
            "toString" -> "PanelTest"
            "profiles" -> listOf(
                RouterProfile("phone", "My phone", model = "local/kotlin", hasKey = true),
                RouterProfile("remote", "Development server", "https://example.org/v1", "sample/model"),
            ).also { reads += "profiles" }
            "activeProfile" -> "phone"
            "memory" -> ProjectMemory("/projects/Sample", architecture = "Kotlin", next = "Check release build")
                .also { reads += "memory" }
            else -> error("Unexpected action on opening the panel: ${method.name}")
        }
    } as PocketTools

    @Test
    fun profilesOnNarrowPhone() {
        render("router", dark = true, width = 320) {
            RouterPanel(tools, selected = true, expanded = true, toggle = {}, changed = {})
        }
        assertTrue("profiles" in reads)
    }

    @Test
    fun editingAProfileDoesNotSendAProbe() {
        render("draft", dark = true, width = 360) {
            RouterEditor(tools, RouterProfile("1", "Termux", model = "local/kotlin", hasKey = true), {}, {})
        }
        assertTrue(reads.isEmpty())
    }

    @Test
    fun memoryWithSharingDisabled() {
        render("memory", dark = false, width = 380) { ProjectMemoryPanel(tools) {} }
        assertTrue("memory" in reads)
    }

    @Test
    fun reviewDoesNotSaveOrShare() {
        render("review", dark = true, width = 320) {
            androidx.compose.foundation.layout.Column {
                HandoffReview(ProjectMemory("/p", share = true), "## Next steps\n\nRun tests",
                    {}, {}, { error("Unexpected import") })
            }
        }
        assertTrue(reads.isEmpty())
    }

    @Test fun multiFileRequestIsLocalUntilConfirmation() {
        render("request-preview", dark = false, width = 340) {
            androidx.compose.foundation.layout.Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                RequestPreview(EditRequest("draft", "9Router · Local", "Show the item count", listOf(
                    ReviewSource("app/src/main/java/Cart.kt", "val count = 1"),
                    ReviewSource("app/src/main/res/values/strings.xml", "<resources/>")
                ), "Use local resources"))
            }
        }
        assertTrue(reads.isEmpty())
    }

    @Test fun multiFileDiffDoesNotAutoApprove() {
        render("edit-review", dark = true, width = 340) {
            androidx.compose.foundation.layout.Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
                listOf("Cart.kt", "CartTest.kt").forEachIndexed { i, file ->
                    ChangeCard(SourceChange("app/src/$file",
                        FixProposal("$i", "Use the current count", "val total = 0", "val total = count", 14, 14)),
                        selected = i == 0, enabled = true) { error("Unexpected approval") }
                }
            }
        }
        assertTrue(reads.isEmpty())
    }

    @Test fun switchingFilesPreservesApprovalsWithoutWriting() {
        val changes = listOf("Cart.kt", "CartTest.kt").map { name ->
            SourceChange("app/src/$name", FixProposal(name, "Use the current count",
                "val total = 0", "val total = count", 14, 14))
        }
        val selected = setOf("Cart.kt")
        val index = androidx.compose.runtime.mutableIntStateOf(0)
        val view = ImageComposeScene(width = 680, height = 1600, density = Density(2f)) {
            CodeAssistTheme(dark = true) {
                Surface(Modifier.fillMaxSize()) {
                    androidx.compose.foundation.layout.Column(Modifier.padding(16.dp),
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
                        ReviewFiles(changes, index.intValue, selected, true, true, { index.intValue = it },
                            { error("Switching files must not approve a change") })
                    }
                }
            }
        }
        fun tap(x: Float) {
            val p = androidx.compose.ui.geometry.Offset(x, 140f)
            view.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Press, p)
            view.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Release, p)
            view.render().close()
        }
        try {
            repeat(4) { view.render().close() }
            tap(193f)
            kotlin.test.assertEquals(1, index.intValue)
            System.getenv("SNAPSHOT_DIR")?.let { folder ->
                File(folder).mkdirs()
                view.render().use { image ->
                    File(folder, "pocket-file-review.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
                }
            }
            tap(80f)
            kotlin.test.assertEquals(0, index.intValue)
            assertTrue(reads.isEmpty())
        } finally { view.close() }
    }

    private fun render(name: String, dark: Boolean, width: Int, content: @Composable () -> Unit) {
        val scene = ImageComposeScene(width = width * 2, height = 1600, density = Density(2f)) {
            CodeAssistTheme(dark = dark) {
                // Supply the same foreground content color as the actual dialog, including in dark mode.
                Surface(Modifier.fillMaxSize()) {
                    Box(Modifier.padding(16.dp)) { content() }
                }
            }
        }
        try {
            scene.render().close()
            for (frame in 1..4) scene.render(frame * 16_666_667L).close()
            scene.render(500_000_000L).use { image ->
                System.getenv("SNAPSHOT_DIR")?.let { folder ->
                    File(folder).mkdirs()
                    File(folder, "pocket-$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
                }
            }
        } finally {
            scene.close()
        }
    }
}
