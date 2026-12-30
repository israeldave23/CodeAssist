package dev.ide.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.semantics.*
import dev.ide.ui.backend.*
import dev.ide.ui.theme.Ca
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** This workflow has no agent tools. A separate confirmation is required before sharing and before writing. */
@Composable
internal fun PocketFixBar(backend: IdeBackend, state: BuildState) {
    val pocket = (backend.agent as? PocketAgent)?.pocket ?: return
    val epoch by backend.projects.projectEpoch.collectAsState()
    key(backend, epoch) { PocketFixControls(backend, state, pocket) }
}

@Composable
private fun PocketFixControls(backend: IdeBackend, state: BuildState, pocket: PocketTools) {
    val errors = remember(state.status, state.stopped, if (state.status == RunStatus.Failed) state.diagnostics else null) {
        if (state.stopped || state.status != RunStatus.Failed) emptyList()
        else state.diagnostics.filter { d ->
            d.severity == UiSeverity.Error && d.line > 0 &&
                d.file?.substringAfterLast('.')?.lowercase() in setOf("kt", "java", "xml")
        }
    }
    val revision by pocket.historyChanges.collectAsState()
    var log by remember { mutableStateOf<FixLog?>(null) }
    var review by remember { mutableStateOf(false) }
    var historyOpen by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val running = state.status == RunStatus.Running
    LaunchedEffect(revision) {
        try { log = pocket.fixHistory() }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { log = null; message = "Could not read fix history" }
    }
    val history = log
    val hasHistory = history != null && (history.damaged || history.entries.isNotEmpty())
    if (!running && (errors.isNotEmpty() || hasHistory || message != null)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (errors.isNotEmpty()) FilledTonalButton({ review = true; message = null }) {
                Text("AI Auto-Fix")
            }
            if (hasHistory) TextButton({ historyOpen = true; message = null }) {
                Text(if (history.damaged) "Fix history" else "Fix history · ${history.entries.size}")
            }
            message?.let { TextButton({ message = null }) { Text(it) } }
        }
    }
    if (review && errors.isNotEmpty()) {
        FixReview(backend, pocket, state.moduleName, errors, close = { review = false }) { task ->
            review = false
            if (task == null) message = "Applied · build to check"
        }
    }
    LaunchedEffect(state.status) {
        if (state.status != RunStatus.Failed) review = false
        if (running) message = null
    }
    if (historyOpen && history != null) {
        FixHistoryDialog(history, pocket, running) { result ->
            historyOpen = false
            message = result
        }
    }
}

@Composable
private fun FixReview(backend: IdeBackend, tools: PocketTools, module: String, errors: List<BuildDiagnosticUi>,
                      close: () -> Unit, applied: (String?) -> Unit) {
    var index by remember(errors) { mutableStateOf(0) }
    val diagnostic = errors[index]
    var input by remember(diagnostic) { mutableStateOf<FixInput?>(null) }
    var edit by remember(diagnostic) { mutableStateOf<FixProposal?>(null) }
    var error by remember(diagnostic) { mutableStateOf<String?>(null) }
    var busy by remember(diagnostic) { mutableStateOf(true) }
    var applying by remember { mutableStateOf(false) }
    var targets by remember { mutableStateOf(emptyList<String>()) }
    var target by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val scroll = rememberScrollState()
    LaunchedEffect(module) {
        targets = withContext(Dispatchers.Default) { verificationTargets(backend.build.runTasks(), module) }
        target = targets.firstOrNull()
    }
    LaunchedEffect(diagnostic) {
        scroll.scrollTo(0)
        try { input = tools.prepareFix(diagnostic) }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { error = e.message ?: "Cannot prepare this error." }
        finally { busy = false }
    }
    val ticket = input?.id
    DisposableEffect(ticket) { onDispose { if (ticket != null) tools.discardFix(ticket) } }

    Dialog(onDismissRequest = { if (!applying) close() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.padding(12.dp).widthIn(max = 860.dp), shape = RoundedCornerShape(Ca.radius.xl), color = colors.surfaceContainerHigh) {
            Column(Modifier.widthIn(max = 860.dp).fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("AI Auto-Fix", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    TextButton({ close() }, enabled = !applying) { Text("Close") }
                }
                Column(Modifier.weight(1f, fill = false).verticalScroll(scroll),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (errors.size > 1) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton({ index-- }, enabled = index > 0 && !busy) { Text("Previous") }
                        Text("${index + 1} / ${errors.size}", style = MaterialTheme.typography.labelMedium)
                        TextButton({ index++ }, enabled = index < errors.lastIndex && !busy) { Text("Next") }
                    }
                    Text("${input?.path ?: diagnostic.file?.substringAfterLast('/')} · line ${diagnostic.line}",
                        style = MaterialTheme.typography.titleSmall, color = colors.primary)
                    Text(input?.message ?: diagnostic.message.take(900), style = MaterialTheme.typography.bodySmall)
                    val source = input
                    val fix = edit
                    if (source != null && fix == null) {
                        Text("Share with ${source.provider}?", style = MaterialTheme.typography.titleMedium)
                        Text("Only this error, relative file path and excerpt will go to the selected model. Provider charges may apply.",
                            style = MaterialTheme.typography.bodySmall)
                        CodeBlock("Starting at line ${source.startLine}", source.excerpt)
                    }
                    if (fix != null) {
                        if (fix.explanation.isNotBlank()) Text(fix.explanation, style = MaterialTheme.typography.bodyMedium)
                        PocketComparison(fix.before, fix.after, fix.startLine)
                        if (targets.isNotEmpty()) {
                            Text("Build after approval", style = MaterialTheme.typography.labelLarge)
                            var choosing by remember { mutableStateOf(false) }
                            Box {
                                OutlinedButton({ choosing = true }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                                    Text(target ?: "Apply only", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
                                    (targets + listOf<String?>(null)).forEach { id ->
                                        DropdownMenuItem(text = { Text(id ?: "Apply only") },
                                            onClick = { target = id; choosing = false })
                                    }
                                }
                            }
                        }
                        Text("Changed lines are kept locally in Fix history for undo.", style = MaterialTheme.typography.bodySmall)
                        Text(if (target == null) "Apply only. You can rebuild manually." else
                            "Runs this build once. No installation or automatic retries.",
                            style = MaterialTheme.typography.bodySmall)
                    }
                    error?.let { Text(it, color = colors.error, style = MaterialTheme.typography.bodyMedium) }
                    if (busy) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(when {
                            applying -> "Saving the approved change…"
                            source == null -> "Checking the source…"
                            else -> "Asking the model…"
                        }, style = MaterialTheme.typography.bodySmall)
                    } else if (source != null) {
                        Button(onClick = {
                            busy = true
                            applying = fix != null
                            error = null
                            scope.launch {
                                try {
                                    if (fix == null) {
                                        edit = tools.proposeFix(source.id)
                                        scroll.scrollTo(0)
                                    } else {
                                        val submitted = tools.applyFix(fix.id, target)
                                        applied(if (submitted) target else null)
                                    }
                                } catch (e: CancellationException) { throw e }
                                catch (e: Exception) { error = e.message ?: "Could not complete the request." }
                                finally { busy = false; applying = false }
                            }
                        }, modifier = Modifier.fillMaxWidth()) {
                            Text(if (fix == null) "Request a fix" else if (target == null) "Apply change" else "Apply and rebuild")
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CodeBlock(label: String, text: String) {
    Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    SelectionContainer {
        Text(text.ifEmpty { "(empty line)" }, Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(10.dp)).padding(10.dp),
            style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurface)
    }
}
