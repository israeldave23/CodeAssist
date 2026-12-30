package dev.ide.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp

/** A proposal is one contiguous substitution. Keep all its context visible and mark the inner
 * range that differs. String.commonPrefixWith / commonSuffixWith keep surrogate pairs intact. */
internal data class ChangeWindow(val start: Int, val oldEnd: Int, val newEnd: Int)

internal fun comparisonWindow(old: String, new: String): ChangeWindow {
    val start = old.commonPrefixWith(new).length
    val suffix = old.drop(start).commonSuffixWith(new.drop(start)).length
    return ChangeWindow(start, old.length - suffix, new.length - suffix)
}

internal fun displayWhitespace(text: String): String = buildString {
    for (c in text) when (c) {
        ' ' -> append('·')
        '\t' -> append('→')
        '\n' -> append("↵\n")
        else -> append(c)
    }
}

/** Shared by Auto-Fix, multi-file approval and undo. Only display text is transformed. */
@Composable
fun PocketComparison(before: String, after: String, startLine: Int, restoring: Boolean = false) {
    val old = remember(before) { before.replace("\r\n", "\n") }
    val new = remember(after) { after.replace("\r\n", "\n") }
    val range = remember(old, new) { comparisonWindow(old, new) }
    var marks by remember(old, new) { mutableStateOf(false) }
    val type = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val wide = maxWidth >= 560.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
            val left: @Composable (Modifier) -> Unit = { modifier ->
                ComparisonSide(if (restoring) "Applied" else "Before", old, startLine, range.start, range.oldEnd,
                    false, marks, modifier)
            }
            val right: @Composable (Modifier) -> Unit = { modifier ->
                ComparisonSide(if (restoring) "Restore" else "After", new, startLine, range.start, range.newEnd,
                    true, marks, modifier)
            }
            if (wide) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    left(Modifier.weight(1f))
                    right(Modifier.weight(1f))
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    left(Modifier.fillMaxWidth())
                    right(Modifier.fillMaxWidth())
                }
            }
        }
        Row(Modifier.fillMaxWidth().toggleable(marks, role = Role.Checkbox, onValueChange = { marks = it })
            .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(marks, onCheckedChange = null, modifier = Modifier.padding(horizontal = 10.dp))
            Text("Show whitespace", style = type.labelLarge, color = colors.onSurfaceVariant)
        }
        if (marks) Text("· space     → tab     ↵ line break", style = type.bodySmall, color = colors.onSurfaceVariant)
    }
}

@Composable
private fun ComparisonSide(label: String, text: String, line: Int, start: Int, end: Int,
                           incoming: Boolean, marks: Boolean, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val background = if (incoming) colors.primaryContainer else colors.errorContainer
    val foreground = if (incoming) colors.onPrimaryContainer else colors.onErrorContainer
    val mark = if (incoming) "+" else "−"
    val last = line + text.count { it == '\n' }
    val location = if (line == last) "line $line" else "lines $line–$last"
    val code = remember(text, start, end, marks, foreground, background) {
        buildAnnotatedString {
            fun part(value: String) = if (marks) displayWhitespace(value) else value
            append(part(text.take(start)))
            val from = length
            append(part(text.substring(start, end)))
            if (length > from) addStyle(SpanStyle(color = foreground, background = background,
                fontWeight = FontWeight.SemiBold), from, length)
            append(part(text.drop(end)))
        }
    }
    Column(modifier.background(colors.surface, RoundedCornerShape(12.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(mark, Modifier.clearAndSetSemantics { }.background(background, RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 1.dp), color = foreground, style = type.labelLarge)
            Text("$label · $location", Modifier.semantics { heading() }, style = type.labelLarge,
                color = colors.onSurface)
        }
        if (text.isEmpty()) {
            Text(if (incoming) "Remove this text" else "No text", style = type.bodyMedium, color = colors.onSurfaceVariant)
        } else SelectionContainer {
            Text(code, Modifier.fillMaxWidth(), style = type.bodyMedium.copy(
                fontFamily = FontFamily.Monospace, textDirection = TextDirection.Ltr), color = colors.onSurface)
        }
    }
}
