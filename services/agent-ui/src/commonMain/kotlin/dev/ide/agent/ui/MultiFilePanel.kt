package dev.ide.agent.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.ide.ui.backend.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The UI holds display data and opaque approval IDs. The backend owns all snapshots and edits. */
@Composable
internal fun MultiFilePanel(tools: PocketTools, backend: IdeBackend, close: () -> Unit) {
    val scope = rememberCoroutineScope()
    var catalog by remember { mutableStateOf<SourceCatalog?>(null) }
    var goal by remember { mutableStateOf("") }
    var chosen by remember { mutableStateOf(listOf<String>()) }
    var includeGuide by remember { mutableStateOf(false) }
    var request by remember { mutableStateOf<EditRequest?>(null) }
    var edits by remember { mutableStateOf(listOf<SourceChange>()) }
    var approved by remember { mutableStateOf(setOf<String>()) }
    var targets by remember { mutableStateOf(listOf<String>()) }
    var target by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<String?>(null) }
    val planOnly = remember(backend, edits) { backend.agent.config().mode == UiAgentPermissionMode.PLAN_ONLY }
    val preview = request
    val saving = busy != null && edits.isNotEmpty()
    val step = when {
        result != null -> 4
        edits.isNotEmpty() -> 3
        preview != null -> 2
        else -> 1
    }
    fun discard() {
        request?.let { tools.discardEdits(it.id) }
        request = null
        edits = emptyList()
        approved = emptySet()
        target = null
        error = null
    }
    DisposableEffect(tools) { onDispose { request?.let { tools.discardEdits(it.id) } } }
    LaunchedEffect(tools) {
        try {
            catalog = tools.sourceCatalog()
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { error = e.message ?: "Could not list project files." }
    }
    fun next() {
        if (busy != null) return
        error = null
        busy = when (step) {
            1 -> "Checking saved files…"
            2 -> "Waiting for the model…"
            else -> "Saving approved changes…"
        }
        scope.launch {
            try {
                when (step) {
                    1 -> {
                        targets = withContext(Dispatchers.Default) {
                            if (backend.build.supported()) verificationTargets(backend.build.runTasks(), "") else emptyList()
                        }
                        request = tools.prepareEdits(goal, chosen, includeGuide)
                    }
                    2 -> edits = tools.proposeEdits(checkNotNull(preview).id)
                    3 -> {
                        val submitted = tools.applyEdits(checkNotNull(preview).id, approved, target)
                        result = when {
                            submitted -> "Build requested. Check the build console for the result."
                            target != null -> "Couldn’t start the build. Rebuild manually."
                            else -> "Build the project to check your changes."
                        }
                    }
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = e.message ?: "Could not complete the request." }
            finally { busy = null }
        }
    }
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Dialog(onDismissRequest = { if (!saving) close() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.imePadding().padding(12.dp).widthIn(max = 540.dp).fillMaxWidth().fillMaxHeight(.94f),
            shape = RoundedCornerShape(22.dp), color = colors.surfaceContainer) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (step < 4) "MULTI-FILE EDIT   ·   $step / 3" else "MULTI-FILE EDIT",
                            style = type.labelSmall, color = colors.primary)
                        Text(when (step) {
                            1 -> "Choose files"
                            2 -> "Check request"
                            3 -> "Review edits"
                            else -> "Changes saved"
                        }, style = type.titleLarge)
                    }
                    TextButton(close, enabled = !saving) { Text(if (busy != null) "Cancel" else "Close") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    for (index in 1..3) Spacer(Modifier.weight(1f).height(3.dp)
                        .background(if (index <= step) colors.primary else colors.outlineVariant, RoundedCornerShape(2.dp)))
                }
                key(step) {
                    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        when (step) {
                            1 -> {
                                val files = catalog
                                if (files == null) {
                                    if (error == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                                } else {
                                    OutlinedTextField(goal, { goal = it.take(REVIEW_GOAL) }, enabled = busy == null,
                                        modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 5,
                                        label = { Text("What should change?") },
                                        placeholder = { Text("Rename the title in code and resources") })
                                    SourcePicker(files, chosen, includeGuide, busy == null,
                                        choose = { file -> chosen = if (file in chosen) chosen - file else chosen + file },
                                        toggleGuide = { includeGuide = !includeGuide })
                                }
                            }
                            2 -> if (preview != null) RequestPreview(preview)
                            3 -> {
                                Text("${approved.size} of ${edits.size} selected", style = type.titleMedium)
                                Text("Check related changes together. Only the files you approve will be saved.",
                                    style = type.bodySmall)
                                edits.forEach { change ->
                                    val id = change.edit.id
                                    ChangeCard(change, id in approved, !saving && !planOnly) {
                                        approved = if (id in approved) approved - id else approved + id
                                    }
                                }
                                if (planOnly) Text("Plan only is on. Switch modes and start a new review to save edits.",
                                    style = type.bodyMedium, color = colors.primary)
                                else {
                                    if (targets.isNotEmpty()) BuildChoice(targets, target, !saving) { target = it }
                                    Text("Undo the set together in Build → Fix history. Each file uses one of the ten local history slots.",
                                        style = type.bodySmall)
                                }
                            }
                            else -> {
                                Text(result.orEmpty(), style = type.bodyLarge)
                                edits.filter { it.edit.id in approved }.forEach { Text(it.path, style = type.titleSmall) }
                                Text("To undo, open Build → Fix history and review the saved set.",
                                    style = type.bodyMedium, color = colors.onSurfaceVariant)
                            }
                        }
                    }
                }
                error?.let { Text(it, color = colors.error, style = type.bodySmall, maxLines = 4) }
                busy?.let {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(it, style = type.bodySmall)
                }
                if (step == 4) Button(close, Modifier.fillMaxWidth()) { Text("Done") }
                else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (step > 1) TextButton(::discard, enabled = busy == null) { Text("Edit request") }
                    Button(::next, modifier = Modifier.weight(1f), enabled = busy == null && when (step) {
                        1 -> chosen.isNotEmpty() && goal.isNotBlank()
                        2 -> true
                        else -> approved.isNotEmpty() && !planOnly
                    }) {
                        Text(when (step) {
                            1 -> "Preview request"
                            2 -> "Send to model"
                            else -> if (target == null) "Apply selected" else "Apply and build"
                        })
                    }
                }
            }
        }
    }
}

@Composable
private fun SourcePicker(files: SourceCatalog, chosen: List<String>, guide: Boolean, enabled: Boolean,
                         choose: (String) -> Unit, toggleGuide: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var limit by remember(query) { mutableIntStateOf(15) }
    val matches = remember(files, query, chosen) {
        files.paths.filter { it !in chosen && it.contains(query.trim(), ignoreCase = true) }
    }
    val type = MaterialTheme.typography
    Text("${chosen.size} / $REVIEW_FILES files  ·  Kotlin, Java or XML", style = type.labelLarge)
    Text("Choose saved files with up to 24,000 characters combined. You’ll see the content before sending.",
        style = type.bodySmall)
    if (files.hasGuide) SelectLine("Include AGENTS.md as guidance", guide, enabled, toggleGuide)
    if (files.limited) Text("Some folders could not be listed. Open a smaller project to see more files.", style = type.bodySmall)
    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), enabled = enabled, singleLine = true,
        label = { Text("Filter by file or folder") })
    chosen.forEach { path -> SelectLine(path, true, enabled) { choose(path) } }
    if (chosen.size < REVIEW_FILES) {
        if (chosen.isNotEmpty()) HorizontalDivider()
        matches.take(limit).forEach { path -> SelectLine(path, false, enabled) { choose(path) } }
        if (matches.isEmpty()) Text(if (files.paths.isEmpty()) "No eligible source files." else "No more matching files.")
        if (matches.size > limit) TextButton({ limit += 15 }) { Text("Show more files") }
    }
}

@Composable
private fun SelectLine(label: String, checked: Boolean, enabled: Boolean, toggle: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(10.dp), color = if (checked) colors.secondaryContainer else colors.surfaceContainerHigh) {
        Row(Modifier.fillMaxWidth().toggleable(checked, enabled = enabled, role = Role.Checkbox,
            onValueChange = { toggle() }).padding(end = 10.dp).heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked, onCheckedChange = null, enabled = enabled, modifier = Modifier.padding(12.dp))
            Text(label, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
internal fun RequestPreview(request: EditRequest) {
    val type = MaterialTheme.typography
    Text(request.provider, style = type.titleMedium, color = MaterialTheme.colorScheme.primary)
    Text(request.goal, style = type.bodyLarge)
    Text("Only this task and the content below go to the selected model. No tools, chat history or saved notes. Provider charges may apply.",
        style = type.bodySmall)
    val items = request.sources + listOfNotNull(request.guide?.let { ReviewSource("AGENTS.md", it) })
    items.forEach { file ->
        var expanded by remember(file.path) { mutableStateOf(false) }
        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(12.dp)) {
                    Text(file.path, style = type.titleSmall)
                    Text("${file.code.length} characters  ·  " + if (expanded) "Hide" else "View source",
                        style = type.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                if (expanded) SourceBlock(file.code)
            }
        }
    }
}

@Composable
internal fun ChangeCard(change: SourceChange, selected: Boolean, enabled: Boolean, toggle: () -> Unit) {
    val edit = change.edit
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Surface(color = colors.surfaceContainerHigh, shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(change.path, style = type.titleSmall)
            if (edit.explanation.isNotBlank()) Text(edit.explanation, style = type.bodyMedium)
            val range = if (edit.startLine == edit.endLine) "line ${edit.startLine}" else "lines ${edit.startLine}–${edit.endLine}"
            Text("Before · $range", style = type.labelLarge, color = colors.error)
            SourceBlock(edit.before)
            Text("After", style = type.labelLarge, color = colors.primary)
            SourceBlock(edit.after.ifEmpty { "(remove this text)" })
            SelectLine("Apply this change", selected, enabled, toggle)
        }
    }
}

@Composable
private fun SourceBlock(text: String) {
    SelectionContainer {
        Text(text, Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
            .padding(10.dp), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun BuildChoice(targets: List<String>, selected: String?, enabled: Boolean, pick: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Text("After approval", style = MaterialTheme.typography.labelLarge)
    Box {
        OutlinedButton({ open = true }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
            Text(selected ?: "Apply only")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            (listOf<String?>(null) + targets).forEach { id ->
                DropdownMenuItem(text = { Text(id ?: "Apply only") }, onClick = { pick(id); open = false })
            }
        }
    }
}
