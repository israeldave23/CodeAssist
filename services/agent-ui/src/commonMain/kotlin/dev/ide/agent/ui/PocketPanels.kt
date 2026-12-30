package dev.ide.agent.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import dev.ide.ui.backend.*
import dev.ide.ui.theme.Ca
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
private fun PocketPanel(title: String, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = close) {
        Surface(shape = RoundedCornerShape(Ca.radius.xl), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.widthIn(max = 510.dp).fillMaxWidth().imePadding().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = close) { Text("Close") }
                }
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
            }
        }
    }
}

@Composable
private fun PocketHint(text: String, error: Boolean = false) {
    Text(text, style = MaterialTheme.typography.bodySmall,
        color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun RouterPanel(tools: PocketTools, selected: Boolean, expanded: Boolean, toggle: () -> Unit, changed: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(Ca.radius.md)
    var profiles by remember(tools, expanded) { mutableStateOf(tools.profiles()) }
    var editing by remember { mutableStateOf<RouterProfile?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }
    val active = profiles.find { it.id == tools.activeProfile() && selected }
    Column(Modifier.fillMaxWidth().clip(shape).background(colors.surfaceContainerHigh)
        .border(1.dp, if (selected) colors.primary else colors.outlineVariant, shape)) {
        Row(Modifier.fillMaxWidth().clickable(onClick = toggle).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text("9Router", color = colors.onSurface, style = MaterialTheme.typography.titleMedium)
                PocketHint(active?.let { "In use · ${it.name} · ${it.model}" }
                    ?: if (profiles.isEmpty()) "Local or hosted gateway" else "Saved profiles · ${profiles.size}")
            }
            Text(if (expanded) "Hide" else "Manage", color = colors.primary, style = MaterialTheme.typography.labelLarge)
        }
        if (expanded) Column(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            profiles.forEach { p ->
                HorizontalDivider()
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(p.name, color = colors.onSurface, style = MaterialTheme.typography.titleSmall,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        PocketHint(p.model)
                    }
                    TextButton(onClick = { editing = p }) { Text("Edit") }
                    if (p.id != active?.id) TextButton(onClick = {
                        runCatching { tools.selectProfile(p.id) }.onSuccess { failure = null; changed() }
                            .onFailure { failure = it.message }
                    }) { Text("Use") }
                }
            }
            failure?.let { PocketHint(it, true) }
            OutlinedButton(onClick = { editing = RouterProfile() }, modifier = Modifier.fillMaxWidth()) {
                Text("Add 9Router profile")
            }
            PocketHint("Start 9Router separately. Use the local address for Termux on this phone, or HTTPS for a remote server.")
        }
    }
    editing?.let { profile ->
        RouterEditor(tools, profile, close = { editing = null }) {
            editing = null
            profiles = tools.profiles()
            changed()
        }
    }
}

@Composable
internal fun RouterEditor(tools: PocketTools, initial: RouterProfile, close: () -> Unit, changed: () -> Unit) {
    var profile by remember { mutableStateOf(initial) }
    var password by remember { mutableStateOf("") }
    var keepKey by remember { mutableStateOf(initial.hasKey) }
    var models by remember { mutableStateOf(emptyList<String>()) }
    var filter by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember(profile.model, keepKey) { mutableStateOf<String?>(null) }
    var tested by remember(profile.url, profile.model, password, keepKey) { mutableStateOf(false) }
    var toolsPassed by remember(profile.url, profile.model, password, keepKey) { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var request by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var checkingTools by remember { mutableStateOf(false) }
    var delete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun run(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        request = scope.launch {
            try { block() } catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = if (e is IllegalArgumentException || e is IllegalStateException) e.message else "Could not contact this server." }
            finally { busy = false }
        }
    }
    val key = if (keepKey && password.isEmpty()) null else password
    PocketPanel("9Router", { if (!busy || testing || checkingTools) close() }) {
        OutlinedTextField(profile.name, { profile = profile.copy(name = it.take(48)) }, Modifier.fillMaxWidth(),
            enabled = !busy, label = { Text("Profile name") }, placeholder = { Text("Termux") }, singleLine = true)
        OutlinedTextField(profile.url, { profile = profile.copy(url = it); models = emptyList(); error = null },
            Modifier.fillMaxWidth(), enabled = !busy, label = { Text("Base URL") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
        OutlinedTextField(password, { password = it; models = emptyList(); error = null },
            Modifier.fillMaxWidth(), enabled = !busy, label = { Text(if (keepKey) "Replace saved key" else "API key (optional)") },
            singleLine = true, visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
        if (initial.hasKey && password.isEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(keepKey, { keepKey = it; models = emptyList() }, enabled = !busy)
                Text("Keep saved key", style = MaterialTheme.typography.bodyMedium)
            }
        }
        PocketHint("Test connection reads the model list. No code or chat is sent.")
        OutlinedButton(modifier = Modifier.fillMaxWidth(), enabled = !busy,
            onClick = { run { models = emptyList(); models = tools.probe(profile, key); filter = "" } }) {
            Text("Test connection")
        }
        if (busy && !testing && !checkingTools) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (models.isNotEmpty()) {
            Text("Connected · ${models.size} models", color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelLarge)
            if (models.size > 6) OutlinedTextField(filter, { filter = it }, Modifier.fillMaxWidth(),
                label = { Text("Filter models") }, singleLine = true)
            val matches = models.filter { it.contains(filter.trim(), ignoreCase = true) }
            if (matches.isEmpty()) PocketHint("No matching model.")
            Column(Modifier.fillMaxWidth().heightIn(max = 192.dp).verticalScroll(rememberScrollState())) {
                matches.take(80).forEach { id ->
                    Text(id, Modifier.fillMaxWidth().clickable(enabled = !busy) { profile = profile.copy(model = id) }
                        .heightIn(min = 46.dp).padding(10.dp),
                        color = if (id == profile.model) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (matches.size > 80) PocketHint("Showing 80 results. Type to narrow the list.")
        }
        OutlinedTextField(profile.model, { profile = profile.copy(model = it) }, Modifier.fillMaxWidth(),
            enabled = !busy, label = { Text("Model ID") }, singleLine = true)
        PocketHint("Test model sends a short sample prompt without project files, notes or chat. Provider charges may apply.")
        OutlinedButton(modifier = Modifier.fillMaxWidth(), enabled = !busy && profile.model.isNotBlank(),
            onClick = {
                run {
                    tested = false
                    testing = true
                    try {
                        tools.testModel(profile, key)
                        tested = true
                    } finally { testing = false }
                }
            }) { Text(if (testing) "Waiting for model…" else "Test model") }
        if (tested) Text("Model replied successfully", color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelLarge)
        PocketHint("Test tool calling uses two sample turns. No IDE action runs or project data is sent. Charges may apply.")
        OutlinedButton(modifier = Modifier.fillMaxWidth(), enabled = !busy && profile.model.isNotBlank(),
            onClick = {
                run {
                    toolsPassed = false
                    checkingTools = true
                    try {
                        tools.testTools(profile, key)
                        toolsPassed = true
                    } finally { checkingTools = false }
                }
            }) { Text(if (checkingTools) "Checking tool calling…" else "Test tool calling") }
        if (testing || checkingTools) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            TextButton({ request?.cancel() }, modifier = Modifier.fillMaxWidth()) { Text("Cancel test") }
        }
        if (toolsPassed) Text("Tool call and result verified", color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelLarge)
        error?.let { PocketHint(it, true) }
        Button(onClick = { run { tools.saveAndSelect(profile, key); changed() } }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text("Save and use")
        }
        if (initial.id.isNotEmpty()) {
            if (delete) {
                PocketHint("Delete this profile and its saved key?", true)
                Row {
                    TextButton({ delete = false }, enabled = !busy) { Text("Cancel") }
                    TextButton({ run { tools.deleteProfile(initial.id); changed() } }, enabled = !busy) { Text("Delete") }
                }
            } else TextButton({ delete = true }, enabled = !busy) { Text("Delete profile", color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
internal fun ProjectMemoryPanel(tools: PocketTools, close: () -> Unit) {
    val original = remember(tools) { tools.memory() }
    PocketPanel("Project memory", close) {
        if (original == null) {
            Text("Open a project to create notes for it.")
            return@PocketPanel
        }
        var note by remember { mutableStateOf(original) }
        var error by remember { mutableStateOf<String?>(null) }
        var clearing by remember { mutableStateOf(false) }
        var importText by remember { mutableStateOf<String?>(null) }
        val paste = importText
        if (paste != null) {
            HandoffReview(note, paste, update = { importText = it }, cancel = { importText = null }) { draft ->
                note = draft
                importText = null
                error = null
                clearing = false
            }
            return@PocketPanel
        }
        Text(original.root.substringAfterLast('/'), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        PocketHint("Saved locally for this project across chat sessions. Leave credentials out of your notes.")
        OutlinedButton(onClick = { importText = "" }, modifier = Modifier.fillMaxWidth()) {
            Text("Import handoff")
        }
        NoteField("Architecture", note.architecture) { note = note.copy(architecture = it) }
        NoteField("Coding conventions", note.conventions) { note = note.copy(conventions = it) }
        NoteField("Completed work", note.completed) { note = note.copy(completed = it) }
        NoteField("Next steps", note.next) { note = note.copy(next = it) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Share with AI chat", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Switch(note.share, { note = note.copy(share = it) })
        }
        PocketHint(if (note.share) "Future chat requests include these notes with the selected provider. Turning this off won't retract earlier requests."
            else "Private notes. AI chat won't receive them.")
        error?.let { PocketHint(it, true) }
        Button(onClick = {
            runCatching { tools.saveMemory(note) }.onSuccess { close() }.onFailure { error = it.message }
        }, modifier = Modifier.fillMaxWidth()) { Text("Save memory") }
        val handoff = remember(note) { note.handoffText() }
        val clipboard = LocalClipboardManager.current
        var copied by remember(handoff) { mutableStateOf(false) }
        if (handoff.isNotEmpty()) {
            OutlinedButton(onClick = {
                clipboard.setText(AnnotatedString(handoff))
                copied = true
            }, modifier = Modifier.fillMaxWidth()) { Text(if (copied) "Notes copied" else "Copy handoff") }
            PocketHint("Copies these notes as Markdown to your clipboard, without the project path or sharing setting.")
        }
        if (clearing) {
            PocketHint("Clear all four sections for this project?", true)
            Row {
                TextButton({ clearing = false }) { Text("Cancel") }
                TextButton({
                    runCatching { tools.saveMemory(ProjectMemory(original.root)) }
                        .onSuccess { close() }.onFailure { error = it.message }
                }) { Text("Clear now") }
            }
        } else TextButton({ clearing = true }) { Text("Clear memory", color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun NoteField(title: String, text: String, update: (String) -> Unit) {
    OutlinedTextField(text, { update(it.take(MEMORY_LIMIT)) }, Modifier.fillMaxWidth(), minLines = 2, maxLines = 6,
        label = { Text(title) }, supportingText = if (text.length > MEMORY_LIMIT - 200) {
            { Text("${text.length} / $MEMORY_LIMIT") }
        } else null)
}

@Composable
internal fun HandoffReview(note: ProjectMemory, paste: String, update: (String) -> Unit,
                           cancel: () -> Unit, useDraft: (ProjectMemory) -> Unit) {
    Text("Import handoff", style = MaterialTheme.typography.titleMedium)
    PocketHint("Paste Markdown from Copy handoff. Included sections replace your draft. Other sections stay as they are.")
    OutlinedTextField(paste, update, Modifier.fillMaxWidth(), minLines = 3, maxLines = 6,
        label = { Text("Handoff Markdown") }, placeholder = { Text("## Next steps") })
    val parsed = remember(note, paste) { runCatching { note.withHandoff(paste) } }
    val draft = parsed.getOrNull()
    if (draft == null) {
        if (paste.isNotBlank()) PocketHint(parsed.exceptionOrNull()?.message ?: "Check the handoff format.", true)
    } else {
        Text("Review notes for ${note.root.substringAfterLast('/')}", style = MaterialTheme.typography.titleSmall)
        listOf("Architecture" to draft.architecture, "Coding conventions" to draft.conventions,
            "Completed work" to draft.completed, "Next steps" to draft.next).forEach { (title, value) ->
            if (value.isNotBlank()) {
                Text(title, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                Text(value, style = MaterialTheme.typography.bodyMedium)
            }
        }
        PocketHint("Sharing will be off. Tap Save memory on the next screen to keep these notes.")
        Button({ useDraft(draft) }, modifier = Modifier.fillMaxWidth()) { Text("Use draft") }
    }
    TextButton(cancel, modifier = Modifier.fillMaxWidth()) { Text("Cancel import") }
}
