package dev.ide.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.semantics.*
import dev.ide.ui.backend.*
import dev.ide.ui.theme.Ca
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.time.Clock

@Composable
internal fun FixHistoryDialog(log: FixLog, tools: PocketTools, running: Boolean, close: (String?) -> Unit) {
    var selectedId by remember { mutableStateOf<String?>(null) }
    var clearing by remember(log.revision) { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val selected = log.entries.find { it.id == selectedId }
    fun back() {
        if (busy) return
        error = null
        when {
            clearing -> clearing = false
            selected != null -> selectedId = null
            else -> close(null)
        }
    }
    fun commit() {
        if (busy || running) return
        error = null
        busy = true
        scope.launch {
            try {
                if (clearing) {
                    tools.clearHistory(log.revision)
                    close("History cleared")
                } else if (selected != null) {
                    if (selected.batchId == null) tools.restoreFix(selected) else tools.restoreEdits(log.group(selected))
                    close("Restored · build to check")
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = e.message ?: "Check the file and try again." }
            finally { busy = false }
        }
    }
    Dialog(onDismissRequest = ::back, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.padding(12.dp).widthIn(max = 860.dp), shape = RoundedCornerShape(Ca.radius.xl), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            HistoryContent(log, selected, clearing, running, busy, error,
                open = { selectedId = it.id }, clear = { clearing = true }, commit = ::commit, back = ::back)
        }
    }
}

@Composable
internal fun HistoryContent(
    log: FixLog, selected: FixEntry?, clearing: Boolean, running: Boolean, busy: Boolean, error: String?,
    open: (FixEntry) -> Unit, clear: () -> Unit, commit: () -> Unit, back: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Column(Modifier.widthIn(max = 860.dp).fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(when {
                clearing -> "Clear history?"
                selected != null -> "Review restore"
                else -> "Fix history"
            }, Modifier.weight(1f), style = type.titleLarge, color = colors.onSurface)
            TextButton(back, enabled = !busy) { Text(if (selected == null && !clearing) "Close" else "Back") }
        }
        key(selected?.id, clearing) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    clearing -> {
                        Text("Delete all reviewed edit and Auto-Fix records for this project? Your source files will stay as they are. You won’t be able to undo these fixes here.",
                            style = type.bodyMedium)
                    }
                    selected != null -> {
                        val group = log.group(selected)
                        CheckLabel(selected)
                        selected.task?.let { Text(it, style = type.bodySmall, color = colors.onSurfaceVariant) }
                        group.forEach { item ->
                            HorizontalDivider()
                            Text(item.path, style = type.titleSmall, color = colors.primary)
                            PocketComparison(item.after, item.before, item.startLine, restoring = true)
                        }
                        Text(if (group.size > 1) "Restore all ${group.size} files together. If any changed, review your edits first."
                            else "Restoring removes this record. If you’ve edited the file since this fix, the app will leave it untouched.",
                            style = type.bodySmall, color = colors.onSurfaceVariant)
                    }
                    log.damaged -> Text("Fix history is unreadable. Clear it to start a new history.", color = colors.error)
                    else -> {
                        Text("Up to $FIX_LOG_LIMIT fixes on this device, newest first. Choose a fix to compare the code.",
                            style = type.bodySmall, color = colors.onSurfaceVariant)
                        for (entry in log.entries.distinctBy { it.batchId ?: it.id }) {
                            val count = log.group(entry).size
                            Surface(onClick = { open(entry) }, shape = RoundedCornerShape(Ca.radius.md),
                                color = colors.surfaceContainerHighest) {
                                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(if (count > 1) "Multi-file edit · $count files" else entry.path.substringAfterLast('/'), style = type.titleSmall,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    entry.path.substringBeforeLast('/', "").takeIf { it.isNotEmpty() }?.let {
                                        Text(it, style = type.bodySmall, color = colors.onSurfaceVariant, maxLines = 2,
                                            overflow = TextOverflow.Ellipsis)
                                    }
                                    Text(if (count > 1) age(entry.appliedAt) else "Line ${entry.startLine} · ${age(entry.appliedAt)}", style = type.bodySmall)
                                    CheckLabel(entry)
                                }
                            }
                        }
                    }
                }
                if (running) Text("Wait for the current build to finish.", style = type.bodySmall)
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let { Text(it, style = type.bodyMedium, color = colors.error) }
                if (clearing || selected != null) {
                    Button(commit, Modifier.fillMaxWidth(), enabled = !busy && !running,
                        colors = ButtonDefaults.buttonColors(containerColor = if (clearing) colors.error else colors.primary,
                            contentColor = if (clearing) colors.onError else colors.onPrimary)) {
                        Text(when {
                            clearing -> "Delete fix history"
                            selected != null && log.group(selected).size > 1 -> "Restore ${log.group(selected).size} files"
                            else -> "Restore previous code"
                        })
                    }
                } else {
                    TextButton(clear, enabled = !running) { Text("Clear history", color = colors.error) }
                }
            }
        }
    }
}

@Composable
private fun CheckLabel(entry: FixEntry) {
    val colors = MaterialTheme.colorScheme
    val label = when (entry.check) {
        FixCheck.Passed -> "Rebuild passed"
        FixCheck.Stopped -> "Rebuild stopped"
        FixCheck.Failed -> when (val count = entry.errors) {
            null, 0 -> "Rebuild failed"
            1 -> "Rebuild failed · 1 error"
            else -> "Rebuild failed · $count errors"
        }
        FixCheck.Unverified -> if (entry.task == null) "Applied without a rebuild" else "No rebuild result recorded"
    }
    Text(label, style = MaterialTheme.typography.labelLarge, color = when (entry.check) {
        FixCheck.Passed -> colors.primary
        FixCheck.Failed -> colors.error
        else -> colors.onSurfaceVariant
    })
}

private fun age(timestamp: Long): String {
    val minutes = (Clock.System.now().toEpochMilliseconds() - timestamp) / 60_000L
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "$minutes min ago"
        minutes < 1440 -> "${minutes / 60} h ago"
        minutes < 2880 -> "yesterday"
        else -> "${minutes / 1440} days ago"
    }
}
