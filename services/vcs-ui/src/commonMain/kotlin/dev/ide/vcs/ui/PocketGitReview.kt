package dev.ide.vcs.ui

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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.ide.ui.backend.*
import dev.ide.ui.icons.CaIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal fun GitReview.blocker(): String? = when {
    !status.present || status.error.isNotBlank() -> "Refresh the repository and try again."
    status.conflicted.isNotEmpty() -> "Resolve and save the conflicted files before continuing."
    action == GitAction.Commit -> null
    status.detached -> "Check out a branch before syncing."
    status.operation != UiVcsStatus.OP_NONE -> "Finish the current Git operation before syncing."
    target.isBlank() -> "Set up a remote first."
    action == GitAction.Push && status.unborn -> "Create the first commit before pushing."
    action == GitAction.Pull && !status.clean -> "Commit or stash changes first, then pull."
    else -> null
}

internal fun localSubject(files: List<UiVcsChange>): String {
    val first = files.firstOrNull() ?: return ""
    val verb = when (files.map { it.status }.distinct().singleOrNull()) {
        UiVcsChange.STATUS_ADDED -> "Add"
        UiVcsChange.STATUS_DELETED -> "Remove"
        UiVcsChange.STATUS_RENAMED -> "Rename"
        else -> "Update"
    }
    val name = first.name.takeIf { it.isNotBlank() && it.none(Char::isISOControl) } ?: "file"
    val more = files.size - 1
    val suffix = when (more) { 0 -> ""; 1 -> " and 1 other file"; else -> " and $more other files" }
    return "$verb ${name.take(72 - verb.length - suffix.length - 1)}$suffix"
}

/** A proposed title never erases the body of the user's draft. */
internal fun replaceSubject(draft: String, title: String): String = title + draft.substringAfter(
    '\n', "").let { if ('\n' in draft) "\n$it" else "" }

@Composable
internal fun PocketGitDialog(
    git: PocketGit, action: GitAction, root: String, tools: PocketTools?,
    draft: String, onDraft: (String) -> Unit, onClose: () -> Unit,
    onConfirm: (GitReview, Boolean, UiVcsIdentity) -> Unit,
) {
    var review by remember(git, action, root) { mutableStateOf<GitReview?>(null) }
    var failed by remember(git, action, root) { mutableStateOf(false) }
    LaunchedEffect(git, action, root) {
        review = git.review(action)?.takeIf { it.status.root == root }
        failed = review == null
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.widthIn(max = 560.dp).fillMaxWidth().fillMaxHeight(if (action == GitAction.Commit) 0.94f else 0.72f).imePadding(),
            shape = RoundedCornerShape(20.dp)) {
            val ready = review
            if (ready != null) {
                val request = remember(ready, tools) {
                    if (action == GitAction.Commit) tools?.prepareCommitTitle(ready.status.staged) else null
                }
                GitReviewPanel(ready, request, draft, onDraft, onClose) { amend, author ->
                    onConfirm(ready, amend, author)
                }
            } else Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (failed) Text("Review unavailable. Check the project and remote, then refresh Source.")
                else LinearProgressIndicator(Modifier.fillMaxWidth())
                TextButton(onClick = onClose) { Text("Cancel") }
            }
        }
    }
}

@Composable
internal fun GitReviewPanel(
    review: GitReview, request: CommitTitleRequest?, draft: String, onDraft: (String) -> Unit,
    onClose: () -> Unit, onConfirm: (Boolean, UiVcsIdentity) -> Unit,
) {
    val state = review.status
    val commit = review.action == GitAction.Commit
    val push = review.action == GitAction.Push
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val block = review.blocker()
    val canAmend = !state.unborn && state.operation == UiVcsStatus.OP_NONE
    var amend by remember(review) { mutableStateOf(canAmend && state.staged.isEmpty()) }
    var identity by remember(review) { mutableStateOf(review.author) }
    var preview by remember(request) { mutableStateOf(false) }
    var sending by remember(request) { mutableStateOf(false) }
    var suggestion by remember(request) { mutableStateOf("") }
    var problem by remember(request) { mutableStateOf("") }
    var expanded by remember(review) { mutableStateOf<String?>(null) }
    val label = when {
        push -> "Push"
        !commit -> "Pull"
        amend -> "Amend commit"
        else -> "Commit locally"
    }
    val enabled = block == null && !sending && (!commit || (identity.configured && draft.isNotBlank() &&
        (state.staged.isNotEmpty() || amend || state.operation == UiVcsStatus.OP_MERGE)))
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp, top = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            val largeText = LocalDensity.current.fontScale > 1.3f
            Text(when (review.action) {
                GitAction.Commit -> "Review commit"
                GitAction.Push -> "Review push"
                GitAction.Pull -> "Review pull"
            }, Modifier.weight(1f), fontWeight = FontWeight.Bold,
                style = if (largeText) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge)
            if (largeText) {
                IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
                    Icon(CaIcons.close, contentDescription = "Cancel")
                }
            } else TextButton(onClick = onClose) { Text("Cancel") }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Column(Modifier.fillMaxWidth().background(colors.secondaryContainer, RoundedCornerShape(14.dp))
                    .padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val branch = state.branch.ifBlank { "Detached HEAD" }
                    Text(when {
                        commit -> branch
                        push -> "$branch → ${review.target}"
                        else -> "${review.target} → $branch"
                    }, color = colors.onSecondaryContainer, fontWeight = FontWeight.Bold)
                    Text(when {
                        commit -> "${state.staged.size} staged · ${state.unstaged.size} unstaged"
                        state.upstream.isBlank() -> "First sync on this branch"
                        else -> "${state.ahead} ahead · ${state.behind} behind ${state.upstream}"
                    }, color = colors.onSecondaryContainer, style = MaterialTheme.typography.bodyMedium)
                    if (!commit && state.headShortId.isNotEmpty())
                        Text("${state.headShortId}  ${state.headSummary}", color = colors.onSecondaryContainer,
                            style = MaterialTheme.typography.bodySmall, maxLines = 3)
                }
            }
            if (block != null) item { Text(block, color = colors.error) }
            if (!commit) {
                item {
                    Text(if (push) "Send committed changes only. Staged and unstaged edits stay on this device."
                    else "Fetch and integrate remote changes into the current branch. You may need to resolve conflicts.")
                }
                if (push && state.behind > 0) item {
                    Text("The tracked branch has newer commits. Fetch and integrate them before retrying a rejected push.",
                        color = colors.error)
                }
                if (push && state.upstream.isNotBlank() && review.target != state.upstream) item {
                    Text("This push targets ${review.target}. Your tracked branch is ${state.upstream}.", color = colors.error)
                }
                item { Text("Counts reflect the last fetch." + if (push) " Push never forces an overwrite." else "",
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant) }
            } else {
                item {
                    OutlinedTextField(value = draft, onValueChange = onDraft, modifier = Modifier.fillMaxWidth()
                        .semantics { contentDescription = "Commit message" }, label = { Text("Commit message") },
                        minLines = 2, maxLines = 5)
                }
                if (!review.author.configured) item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Identity for this commit", style = MaterialTheme.typography.titleSmall)
                        OutlinedTextField(identity.name, { identity = identity.copy(name = it) },
                            Modifier.fillMaxWidth().semantics { contentDescription = "Git name" },
                            label = { Text("Name") }, singleLine = true)
                        OutlinedTextField(identity.email, { identity = identity.copy(email = it) },
                            Modifier.fillMaxWidth().semantics { contentDescription = "Git email" },
                            label = { Text("Email") }, singleLine = true)
                        Text("Save a default in Git accounts.", style = MaterialTheme.typography.bodySmall)
                    }
                } else item {
                    Text("${if (amend) "Committer" else "Author"}  ·  ${identity.name} <${identity.email}>",
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
                if (state.staged.isNotEmpty()) item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (draft.lineSequence().first().isBlank()) {
                            OutlinedButton({ onDraft(replaceSubject(draft, localSubject(state.staged))) },
                                Modifier.fillMaxWidth()) { Text("Suggest offline") }
                        }
                        if (request != null) {
                            TextButton({ preview = !preview }, Modifier.fillMaxWidth(), enabled = !sending) {
                                Text(if (preview) "Hide AI preview" else "Preview AI request")
                            }
                            if (preview) {
                                Text(request.destination, fontWeight = FontWeight.Bold)
                                Text("Only these paths and change types will be sent. Check filenames for private information.",
                                    style = MaterialTheme.typography.bodySmall)
                                Text(request.prompt, Modifier.fillMaxWidth().background(colors.surfaceContainerHigh,
                                    RoundedCornerShape(10.dp)).padding(10.dp), fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.bodySmall)
                                OutlinedButton(onClick = {
                                    if (!sending) {
                                        sending = true
                                        problem = ""
                                        suggestion = ""
                                        scope.launch {
                                            try { suggestion = request.send() }
                                            catch (e: CancellationException) { throw e }
                                            catch (_: Exception) { problem = "No title received. Check your AI settings or draft offline." }
                                            finally { sending = false }
                                        }
                                    }
                                }, enabled = !sending, modifier = Modifier.fillMaxWidth()) {
                                    Text(if (sending) "Drafting…" else "Send to model")
                                }
                                if (problem.isNotBlank()) Text(problem, color = colors.error)
                                if (suggestion.isNotBlank()) {
                                    Text(suggestion, fontWeight = FontWeight.Medium)
                                    TextButton({
                                        onDraft(replaceSubject(draft, suggestion))
                                        preview = false
                                    }) { Text(if (draft.isBlank()) "Use title" else "Replace title") }
                                }
                            }
                        }
                    }
                }
                if (canAmend) item {
                    Row(Modifier.fillMaxWidth().clickable(role = Role.Checkbox) { amend = !amend },
                        verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(amend, onCheckedChange = null, modifier = Modifier.padding(12.dp))
                        Text("Amend ${state.headShortId}", style = MaterialTheme.typography.bodyMedium)
                    }
                    if (amend) Text("Replaces the last commit and retains its original author. Avoid amending shared commits.",
                        color = colors.error, style = MaterialTheme.typography.bodySmall)
                }
                item {
                    Text("Staged files", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Tap a file for its staged diff. Push is a separate step.", style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant)
                }
                items(state.staged, key = { it.path }) { file ->
                    Column(Modifier.fillMaxWidth().background(colors.surfaceContainerLow, RoundedCornerShape(12.dp))) {
                        Column(Modifier.fillMaxWidth().clickable(role = Role.Button) {
                            expanded = file.path.takeUnless { expanded == it }
                        }.padding(12.dp)) {
                            Text(file.status.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelMedium,
                                color = colors.primary)
                            Text(file.path, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (file.path == expanded) ReviewPatch(review, file.path)
                    }
                }
            }
        }
        if (block == null) Button({ onConfirm(amend, identity) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).heightIn(min = 48.dp),
            enabled = enabled) { Text(label) }
    }
}

@Composable
private fun ReviewPatch(review: GitReview, path: String) {
    var patch by remember(review, path) { mutableStateOf("Loading staged changes…") }
    LaunchedEffect(review, path) {
        val diff = review.diff(path)
        patch = when {
            diff == null -> "Cannot read this staged diff. Close and review again."
            diff.binary -> "Binary file"
            diff.text.isBlank() -> "No text changes"
            else -> "+${diff.insertions}  −${diff.deletions}\n" + diff.text.take(6000) +
                if (diff.text.length > 6000) "\nPreview shortened. Open the file in Source for the full diff." else ""
        }
    }
    Text(patch, Modifier.padding(12.dp), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
}
