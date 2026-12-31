package dev.ide.ui.screens

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Density
import dev.ide.ui.NavPlace
import dev.ide.ui.NavigationHistory
import dev.ide.ui.backend.UiFileSymbol
import dev.ide.ui.backend.UiRenameTarget
import dev.ide.ui.backend.UiUsageHighlight
import dev.ide.ui.editor.CodeLanguage
import dev.ide.ui.editor.core.EditorDocument
import dev.ide.ui.editor.core.EditorSession
import dev.ide.ui.theme.CodeAssistTheme
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.*

@OptIn(ExperimentalComposeUiApi::class)
class PocketCodeToolsTest {
    private val source = "fun price() {\n    val qty = 2\n    total(qty, qty)\n    // qty\n}"
    private val first = source.indexOf("qty")
    private val caret = source.indexOf("qty,") + 1
    private val uses = Regex("qty").findAll(source).take(3).map {
        UiUsageHighlight(it.range.first, it.range.last + 1, it.range.first == first)
    }.toList()
    private val target = UiRenameTarget("qty", "variable")
    private fun symbol(doc: EditorDocument) =
        assertNotNull(resolveLocal("Cart.kt", doc, caret, target, uses.reversed()))
    private fun plan(doc: EditorDocument) =
        assertNotNull(LocalRename.preview(doc, caret, symbol(doc), "quantity"))

    @Test fun oneBasedPositionsRespectCrlfAndEmptyLines() {
        val doc = EditorDocument.of("abc\r\n\nq😀\n")
        assertEquals(CodePlace(3, 1, 4), doc.destination("1:4"))
        assertEquals(CodePlace(5, 2, 1), doc.destination(" 2 "))
        assertEquals(CodePlace(7, 3, 2), doc.destination("3:2"))
        assertEquals(CodePlace(9, 3, 4), doc.destination("3:4"))
        assertEquals(CodePlace(10, 4, 1), doc.destination("4"))
        assertEquals(0, EditorDocument.of("").destination("1:1")?.offset)
        for (q in listOf("0", "0:1", "1:0", "2:2", "1:5", "5", "3:3", "-1", "1:", ":3", "x", "1:2:3", "2147483648", "2:2147483647"))
            assertNull(doc.destination(q), q)
    }

    @Test fun filtersLiveOutlineAndIgnoresInvalidOffsets() {
        val a = UiFileSymbol("openCart", "Order", "function", 4, 8, 1)
        val b = a.copy(name = "cartSize", nameOffset = 12)
        val input = listOf(b, a.copy(nameOffset = -1), a, a.copy(nameOffset = 25))
        assertEquals(listOf(a, b), matchingSymbols(input, " cART ", 25))
        assertEquals(listOf(a, b), matchingSymbols(input, "orDER", 25))
        assertEquals(listOf(b), matchingSymbols(input, "size", 25))
        assertTrue(matchingSymbols(input, "absent", 25).isEmpty())
    }

    @Test fun jumpsAllowBackForwardAndBranching() {
        val trail = NavigationHistory()
        val a = NavPlace("/one/Main.kt", 6, 0)
        val b = NavPlace("/two/Main.kt", 20, 1)
        val c = NavPlace(a.path, 33, 2)
        trail.record(a)
        trail.record(a.copy(offset = 7))
        trail.record(b)
        assertEquals(listOf(b, a), trail.recent())
        assertEquals(b, trail.back(c))
        assertEquals(c, trail.forward(b))
        assertEquals(b, trail.back(c))
        trail.record(b)
        assertFalse(trail.canGoForward)
    }

    @Test fun verifiesLocalKindBoundariesAndCompleteRanges() {
        val doc = EditorDocument.of(source)
        assertNotNull(resolveLocal("Cart.java", doc, caret, UiRenameTarget("qty", "local variable"), uses))
        assertNull(resolveLocal("Cart.kt", doc, caret, target.copy(kind = "property"), uses))
        assertNull(resolveLocal("Cart.kt", doc, caret, target.copy(kind = "parameter"), uses))
        assertNull(resolveLocal("Cart.xml", doc, caret, target, uses))
        assertNull(resolveLocal("Cart.java", doc, caret, target, uses))
        assertNull(resolveLocal("Cart.kt", doc, 0, target, uses))
        assertNull(resolveLocal("Cart.kt", doc, caret, null, uses))
        for (bad in listOf(emptyList(), uses.drop(1), uses + uses[0], uses + UiUsageHighlight(-1, 2, true),
            uses + UiUsageHighlight(100, 103, false), uses + UiUsageHighlight(0, 3, true),
            listOf(uses[0].copy(endOffset = first + 4)) + uses.drop(1), List(501) { uses.first() }))
            assertNull(resolveLocal("Cart.kt", doc, caret, target, bad))
        val longer = EditorDocument.of(source.replace("qty =", "qty2="))
        assertNull(resolveLocal("Cart.kt", longer, caret, target, uses))
    }

    @Test fun rejectsCollisionsKeywordsUnchangedAndStalePlans() {
        val d = EditorDocument.of(source)
        val local = symbol(d)
        for (name in listOf("qty", "price", "total", "class", "this", "fun", "9x", "", "x y", "x".repeat(81), "_", "a.b"))
            assertNull(LocalRename.preview(d, caret, local, name), name)
        assertNull(LocalRename.preview(EditorDocument.of(source), caret, local, "pieces"))
        assertNotNull(LocalRename.preview(d, caret, local, "price2"))
    }

    @Test fun previewGroupsLinesThenRenameUndoesAndRedoesInOneStep() {
        val editor = EditorSession(source, CodeLanguage.Kotlin, TextRange(caret))
        val plan = plan(editor.doc)
        assertEquals(listOf(2, 3), plan.lines.map { it.number })
        assertEquals("    total(quantity, quantity)", plan.lines.last().after)
        assertEquals(source, editor.doc.text)
        assertTrue(plan.applyTo(editor))
        val result = "fun price() {\n    val quantity = 2\n    total(quantity, quantity)\n    // qty\n}"
        assertEquals(result, editor.doc.text)
        assertEquals(result.indexOf("quantity,") + "quantity".length, editor.selection.start)
        assertFalse(plan.applyTo(editor))
        assertTrue(editor.undo())
        assertEquals(source, editor.doc.text)
        assertEquals(caret, editor.selection.start)
        assertFalse(editor.undo())
        assertTrue(editor.redo())
        assertEquals(result, editor.doc.text)
    }

    @Test fun blocksMovedCaretDifferentTabReadOnlyOrInterveningEdit() {
        fun editor(write: Boolean = true) = EditorSession(source, CodeLanguage.Kotlin, TextRange(caret), editable = write)
        val session = editor()
        val rename = plan(session.doc)
        val locked = editor(false)
        assertFalse(plan(locked.doc).applyTo(locked))
        assertFalse(rename.applyTo(editor()))
        session.engineSyncHeld = true
        assertFalse(rename.applyTo(session))
        session.engineSyncHeld = false
        session.setCaret(0)
        assertFalse(rename.applyTo(session))
        session.replaceRange(0, 0, " ", TextRange(caret))
        assertFalse(rename.applyTo(session))
        assertEquals(" $source", session.doc.text)
    }

    @Test fun startsFromAnyReferenceAndKeepsShorterNamesAtTheRightOffset() {
        val text = "int count = 1; print(count); // count"
        val offset = text.indexOf("count)")
        val editor = EditorSession(text, CodeLanguage.Java, TextRange(offset))
        val refs = listOf(UiUsageHighlight(4, 9, true), UiUsageHighlight(offset, offset + 5, false))
        val local = assertNotNull(resolveLocal("A.java", editor.doc, offset, UiRenameTarget("count", "local variable"), refs))
        assertTrue(assertNotNull(LocalRename.preview(editor.doc, offset, local, "n")).applyTo(editor))
        assertEquals("int n = 1; print(n); // count", editor.doc.text)
        assertEquals(editor.doc.text.indexOf(");"), editor.selection.start)
    }

    @Test fun backFromReviewDoesNotApply() {
        val d = EditorDocument.of(source)
        val state = CodePanelState(CodePage.Usages)
        state.input = "quantity"
        state.preview = plan(d)
        var closed = false
        state.back { closed = true }
        assertFalse(closed)
        assertNull(state.preview)
        assertEquals("quantity", state.input)
        assertEquals(source, d.text)
        state.back { closed = true }
        assertTrue(closed)
    }

    @Test fun rendersPhoneNavigationAndReviewAtLargeText() {
        val d = EditorDocument.of(source)
        val result = CodeResults(listOf(UiFileSymbol("price", "price()", "function", 4, source.length, 0)), uses, symbol(d))
        val visit = Visit(NavPlace("/shop/Order.kt", 40, 5), "shop/Order.kt", "val item = cart.first()")
        val tabs = listOf("outline", "jump", "usages", "review", "recent", "large")
        for (tab in tabs) {
            val large = tab == "large"
            val ui = CodePanelState(when (tab) {
                "outline", "jump" -> CodePage.Outline
                "recent" -> CodePage.Recent
                else -> CodePage.Usages
            })
            if (tab == "review" || large) ui.preview = plan(d)
            if (tab == "jump") ui.query = "3:5"
            ui.input = "quantity"
            val jumps = mutableListOf<Int>()
            val applied = mutableListOf<LocalRename>()
            val scene = ImageComposeScene(640, if (large) 2200 else 1290, density = Density(2f, if (large) 2f else 1f)) {
                CodeAssistTheme(dark = tab in listOf("outline", "usages", "recent")) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                        CodeToolsPanel(ui, "Cart.kt", d, caret, result, listOf(visit), true, false, true, true,
                            {}, {}, { jumps += it }, {}, {}, { applied += it })
                    }
                }
            }
            try {
                repeat(4) { scene.render().close() }
                System.getenv("SNAPSHOT_DIR")?.let { folder ->
                    File(folder).mkdirs()
                    scene.render().use { image ->
                        File(folder, "code-$tab.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
                    }
                }
                fun tap(x: Float, y: Float) {
                    scene.sendPointerEvent(PointerEventType.Press, Offset(x, y))
                    scene.sendPointerEvent(PointerEventType.Release, Offset(x, y))
                    scene.render().close()
                }
                assertTrue(applied.isEmpty())
                when (tab) {
                    "jump" -> {
                        tap(300f, 445f)
                        assertEquals(listOf(d.lineStart(2) + 4), jumps)
                    }
                    "outline" -> {
                        tap(295f, 165f)
                        assertEquals(CodePage.Usages, ui.page)
                    }
                    "usages" -> {
                        tap(300f, 510f)
                        assertEquals("quantity", ui.preview?.name)
                        assertTrue(applied.isEmpty())
                    }
                    "review" -> {
                        tap(300f, 840f)
                        assertEquals(listOf(assertNotNull(ui.preview)), applied)
                    }
                }
            } finally { scene.close() }
        }
    }
}
