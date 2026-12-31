package dev.ide.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.ide.ui.EditorViewMode
import dev.ide.ui.IdeUiState
import dev.ide.ui.NavPlace
import dev.ide.ui.backend.UiFileSymbol
import dev.ide.ui.backend.UiUsageHighlight
import dev.ide.ui.components.BottomSheet
import dev.ide.ui.components.PaletteFilter
import dev.ide.ui.editor.core.EditorDocument
import dev.ide.ui.icons.CaIcons
import dev.ide.ui.platform.PlatformBackHandler
import kotlinx.coroutines.CancellationException

internal enum class CodePage { Outline, Usages, Recent }
internal enum class Trail { Back, Forward, LastEdit }
internal data class Visit(val place: NavPlace, val title: String, val excerpt: String?)
internal data class CodeResults(
    val symbols: List<UiFileSymbol> = emptyList(),
    val uses: List<UiUsageHighlight> = emptyList(),
    val local: LocalSymbol? = null,
    val loading: Boolean = false,
    val notice: String? = null,
)

internal class CodePanelState(initialPage: CodePage = CodePage.Outline) {
    var page by mutableStateOf(initialPage)
    var query by mutableStateOf("")
    var input by mutableStateOf("")
    var preview by mutableStateOf<LocalRename?>(null)
    var problem by mutableStateOf<String?>(null)

    fun back(close: () -> Unit) {
        if (preview != null) preview = null else close()
    }
}

/** The sheet only operates on the tab and revision visible when it was opened. */
@Composable
internal fun CodeToolsSheet(state: IdeUiState, close: () -> Unit) {
    val tab = remember { state.active }
    val doc = remember { tab?.takeIf { it.viewMode == EditorViewMode.Text }?.session?.doc }
    val caret = remember { tab?.session?.selection?.start ?: 0 }
    val panel = remember { CodePanelState() }
    val editor = state.backend.editor
    fun current() = state.active === tab && (doc == null || tab != null && tab.session.doc === doc &&
        tab.viewMode == EditorViewMode.Text && tab.session.selection.start == caret)
    fun writable() = tab != null && !tab.readOnly && !tab.staleOnDisk &&
        !tab.session.engineSyncHeld && tab.session.composing == null
    var results by remember(panel.page) { mutableStateOf(CodeResults(loading = true)) }
    LaunchedEffect(panel.page) {
        results = when {
            panel.page == CodePage.Recent -> CodeResults()
            tab == null || doc == null -> CodeResults(notice = "Open a file in the text editor to use this tool.")
            doc.length > CODE_ANALYSIS_LIMIT -> CodeResults(notice = "This file is too large for analysis. Use a line number or Recent.")
            else -> try {
                val source = doc.awaitText()
                if (panel.page == CodePage.Outline) {
                    CodeResults(symbols = editor.fileStructure(tab.path, source))
                } else {
                    val uses = editor.usageHighlights(tab.path, source, caret).orEmpty()
                    val target = if (uses.isNotEmpty() && writable()) editor.prepareRename(tab.path, source, caret) else null
                    val local = resolveLocal(tab.path, doc, caret, target, uses)
                    CodeResults(uses = uses.filter { it.startOffset in 0 until it.endOffset && it.endOffset <= doc.length }
                        .sortedBy { it.startOffset }, local = local)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                CodeResults(notice = "Analysis unavailable. Check indexing and reopen Code tools.")
            }
        }
    }
    val root = state.backend.project.rootPath.trimEnd('/') + "/"
    val visits = remember(panel.page) {
        if (panel.page != CodePage.Recent) emptyList() else state.recentPlaces().map {
            Visit(it, it.path.removePrefix(root), state.placeSnippet(it))
        }
    }
    PlatformBackHandler(enabled = true) { panel.back(close) }
    BottomSheet(visible = true, onDismiss = close, heightFraction = .91f) {
        CodeToolsPanel(
            panel, tab?.name, doc, caret, results, visits,
            state.navHistory.canGoBack, state.navHistory.canGoForward, current(), writable(),
            onClose = close,
            onProject = {
                close()
                state.paletteFilter = if (tab == null) PaletteFilter.Files.name else PaletteFilter.Symbols.name
                state.paletteOpen = true
            },
            onJump = { at ->
                if (tab != null && current() && state.jumpInEditor(tab, at)) close()
            },
            onVisit = { visit ->
                if (current()) {
                    close()
                    state.openAt(visit.path, visit.offset)
                }
            },
            onTrail = { direction ->
                val moved = when (direction) {
                    Trail.Back -> state.navigateBack()
                    Trail.Forward -> state.navigateForward()
                    Trail.LastEdit -> state.goToLastEdit()
                }
                if (moved) close() else panel.problem = "No other location in that direction."
            },
            onApply = { plan ->
                if (tab != null && current() && writable() && panel.preview === plan && plan.applyTo(tab.session)) {
                    close()
                } else panel.problem = "The editor changed. Reopen Code tools and review again."
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CodeToolsPanel(
    panel: CodePanelState, file: String?, doc: EditorDocument?, caret: Int, results: CodeResults,
    visits: List<Visit>, canBack: Boolean, canForward: Boolean, current: Boolean, writable: Boolean,
    onClose: () -> Unit, onProject: () -> Unit, onJump: (Int) -> Unit, onVisit: (NavPlace) -> Unit,
    onTrail: (Trail) -> Unit, onApply: (LocalRename) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val focus = LocalFocusManager.current
    val review = panel.preview
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (review == null) "Code tools" else "Review rename", Modifier.semantics { heading() },
                    style = type.titleLarge, color = colors.onSurface)
                if (file != null) {
                    val place = doc?.place(caret)
                    Text(file + (place?.let { "  ·  ${it.line}:${it.column}" } ?: ""),
                        color = colors.onSurfaceVariant, style = type.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            IconButton(onClick = onClose) { Icon(CaIcons.close, "Close code tools", tint = colors.onSurface) }
        }
        if (!current) {
            Text("The file or cursor changed. Reopen Code tools.", color = colors.error, modifier = Modifier.padding(top = 12.dp))
            return@Column
        }
        key(panel.page, review) {
            LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(top = 10.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (review != null) {
                    item {
                        Text("${review.symbol.name}  →  ${review.name}", style = type.titleMedium,
                            color = colors.primary, fontFamily = FontFamily.Monospace)
                        Text("${review.symbol.hits.size} occurrences in this file. Undo reverses the whole rename.",
                            style = type.bodyMedium, color = colors.onSurfaceVariant)
                    }
                    items(review.lines) { ChangedLine(it) }
                    item {
                        if (panel.problem != null || !writable) Text(panel.problem ?: "This tab can no longer be edited.", color = colors.error)
                        Button({ onApply(review) }, Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            enabled = writable && panel.problem == null) { Text("Apply rename") }
                        TextButton({ panel.preview = null; panel.problem = null }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                            Text("Edit name")
                        }
                    }
                    return@LazyColumn
                }
                item {
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (page in CodePage.entries) {
                            FilterChip(panel.page == page, {
                                focus.clearFocus()
                                panel.problem = null
                                panel.page = page
                            }, label = { Text(page.name) }, modifier = Modifier.heightIn(min = 48.dp))
                        }
                    }
                }
                if (panel.page == CodePage.Recent) {
                    item {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (direction in Trail.entries) {
                                val enabled = when (direction) {
                                    Trail.Back -> canBack
                                    Trail.Forward -> canForward
                                    Trail.LastEdit -> true
                                }
                                OutlinedButton({ onTrail(direction) }, Modifier.heightIn(min = 48.dp), enabled,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                                    Text(if (direction == Trail.LastEdit) "Last edit" else direction.name)
                                }
                            }
                        }
                        panel.problem?.let { Text(it, color = colors.error) }
                    }
                    if (visits.isEmpty()) item { Hint("Jump to a line or switch files to start a history.") }
                    items(visits) { visit ->
                        ToolRow("Line ${visit.place.line + 1}", visit.title, visit.excerpt) { onVisit(visit.place) }
                    }
                    return@LazyColumn
                }
                if (panel.page == CodePage.Outline) {
                    val request = panel.query.trim()
                    val byLine = request.firstOrNull()?.let { it in '0'..'9' || it == ':' } == true
                    val target = if (byLine) doc?.destination(request) else null
                    if (doc != null) item {
                        OutlinedTextField(panel.query, { panel.query = it.take(160) }, Modifier.fillMaxWidth(),
                            label = { Text("Symbol or line:column") }, placeholder = { Text("main or 12:3") },
                            singleLine = true, isError = byLine && target == null)
                    }
                    if (byLine && doc != null) {
                        item {
                            if (target == null) Text("Use a line from 1 to ${doc.lineCount} and a valid column, such as 1:1.",
                                color = colors.error, style = type.bodyMedium)
                            else ToolRow("Go to line ${target.line}", "Column ${target.column}", doc.near(target.offset)) {
                                onJump(target.offset)
                            }
                        }
                        return@LazyColumn
                    }
                    item {
                        TextButton(onProject, Modifier.heightIn(min = 48.dp)) {
                            Text(if (file == null) "Go to file" else "Search project symbols")
                        }
                    }
                    when {
                        results.loading -> item { Hint("Reading declarations…") }
                        results.notice != null -> item { Hint(results.notice) }
                        doc != null -> {
                            val matches = matchingSymbols(results.symbols, request, doc.length)
                            if (matches.isEmpty()) item {
                                Hint(if (request.isEmpty()) "No declarations found. Enter a line number to jump."
                                    else "No matches in this file. Try a shorter name.")
                            }
                            items(matches) { hit ->
                                val line = doc.place(hit.nameOffset).line
                                ToolRow("${hit.kind}  ·  Line $line", hit.name, hit.detail, hit.depth) { onJump(hit.nameOffset) }
                            }
                        }
                    }
                    return@LazyColumn
                }
                when {
                    results.loading -> item { Hint("Resolving this name…") }
                    results.notice != null -> item { Hint(results.notice) }
                    doc == null || results.uses.isEmpty() -> item {
                        Hint("Put the cursor on a variable or symbol, then reopen Usages. Wait for indexing if needed.")
                    }
                    else -> {
                        val local = results.local
                        if (local != null && writable) item {
                            RenameField(panel, local, caret) { focus.clearFocus() }
                        } else item {
                            Hint("Jump to a use in this file. Rename is available for resolved local variables in editable Kotlin and Java files.")
                        }
                        items(results.uses) { hit ->
                            val at = doc.place(hit.startOffset)
                            ToolRow(if (hit.write) "Declaration or write" else "Read",
                                "Line ${at.line}  ·  Column ${at.column}", doc.near(hit.startOffset)) { onJump(hit.startOffset) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RenameField(panel: CodePanelState, local: LocalSymbol, caret: Int, clear: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().background(colors.surfaceContainerHigh, RoundedCornerShape(16.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Rename ${local.name}", color = colors.onSurface, style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(panel.input, { panel.input = it; panel.problem = null }, Modifier.fillMaxWidth(),
            label = { Text("New variable name") }, singleLine = true, isError = panel.problem != null)
        panel.problem?.let { Text(it, color = colors.error, style = MaterialTheme.typography.bodyMedium) }
        Button({
            val name = panel.input.trim()
            val doc = local.doc
            panel.problem = nameProblem(doc.text, local.name, name)
            if (panel.problem == null) {
                clear()
                panel.preview = LocalRename.preview(doc, caret, local, name)
            }
        }, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = panel.input.isNotBlank()) { Text("Preview rename") }
    }
}

@Composable
private fun ToolRow(meta: String, title: String, detail: String?, depth: Int = 0, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Column(Modifier.fillMaxWidth().padding(start = (depth.coerceIn(0, 4) * 8).dp)
        .clip(RoundedCornerShape(12.dp)).background(colors.surfaceContainerHigh)
        .clickable(role = Role.Button, onClick = onClick).heightIn(min = 54.dp).padding(12.dp)) {
        Text(meta, color = colors.primary, style = type.labelMedium)
        Text(title, color = colors.onSurface, style = type.titleSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
        if (!detail.isNullOrBlank()) Text(detail, color = colors.onSurfaceVariant, style = type.bodySmall,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun ChangedLine(edit: RenameLine) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.surfaceContainerHigh)) {
        Text("Line ${edit.number}", Modifier.padding(10.dp), style = type.labelMedium, color = colors.onSurfaceVariant)
        for (before in listOf(true, false)) {
            val bg = if (before) colors.errorContainer else colors.primaryContainer
            val fg = if (before) colors.onErrorContainer else colors.onPrimaryContainer
            val label = if (before) "−  " else "+  "
            val line = if (before) edit.before else edit.after
            Text(label + line, Modifier.fillMaxWidth().background(bg).padding(10.dp), color = fg,
                style = type.bodyMedium, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium)
        }
    }
}
