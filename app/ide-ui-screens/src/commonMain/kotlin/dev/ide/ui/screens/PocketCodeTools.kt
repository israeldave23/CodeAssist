package dev.ide.ui.screens

import androidx.compose.ui.text.TextRange
import dev.ide.ui.backend.UiFileSymbol
import dev.ide.ui.backend.UiRenameTarget
import dev.ide.ui.backend.UiUsageHighlight
import dev.ide.ui.editor.core.EditorDocument
import dev.ide.ui.editor.core.EditorSession

internal const val CODE_ANALYSIS_LIMIT = 300_000
internal data class CodePlace(val offset: Int, val line: Int, val column: Int)

internal fun EditorDocument.place(offset: Int): CodePlace {
    val line = lineForOffset(offset)
    return CodePlace(offset, line + 1, offset - lineStart(line) + 1)
}

/** Editor coordinates are one-based UTF-16 positions. Neither half of CRLF is a visible column. */
internal fun EditorDocument.destination(input: String): CodePlace? {
    val parts = input.trim().split(':', limit = 2)
    if (parts.any { s -> s.isEmpty() || s.any { it !in '0'..'9' } }) return null
    val line = parts.first().toIntOrNull()?.takeIf { it in 1..lineCount } ?: return null
    val column = if (parts.size == 1) 1 else parts.last().toIntOrNull() ?: return null
    val start = lineStart(line - 1)
    var end = lineEnd(line - 1)
    if (end > start && end < length && charAt(end - 1) == '\r') end--
    if (column < 1 || column - 1 > end - start) return null
    val at = start + (column - 1)
    if (at > start && at < end && charAt(at - 1).isHighSurrogate() && charAt(at).isLowSurrogate()) return null
    return CodePlace(at, line, column)
}

internal fun EditorDocument.near(offset: Int): String {
    val line = lineForOffset(offset)
    return substring(maxOf(lineStart(line), offset - 38), minOf(lineEnd(line), offset + 82)).trim()
}

internal fun matchingSymbols(symbols: List<UiFileSymbol>, filter: String, length: Int): List<UiFileSymbol> {
    val value = filter.trim()
    return symbols.filter {
        it.nameOffset in 0 until length &&
            (value.isEmpty() || it.name.contains(value, ignoreCase = true) || it.detail?.contains(value, ignoreCase = true) == true)
    }.sortedBy { it.nameOffset }
}

internal data class LocalSymbol(val doc: EditorDocument, val name: String, val hits: List<UiUsageHighlight>)

private val plainName = Regex("[A-Za-z_][A-Za-z_0-9]*")
private val reserved = ("""
    abstract as assert boolean break byte case catch char class const continue default do double else enum
    extends false final finally float for fun goto if implements import in instanceof int interface is long
    native new null object package private protected public return short static strictfp super switch synchronized
    this throw throws transient true try typealias typeof val var void volatile when while yield record sealed
""").trim().split(Regex("\\s+")).toSet()

// Treat '$' as part of a Java identifier, but allow Kotlin string templates such as "$" followed by a name.
private fun Char.nameChar(java: Boolean) = isLetterOrDigit() || this == '_' || java && this == '$'

/** Only precise local-variable results from the language service qualify. Never use a word search as edits. */
internal fun resolveLocal(
    path: String, doc: EditorDocument, caret: Int, target: UiRenameTarget?, uses: List<UiUsageHighlight>,
): LocalSymbol? {
    if (doc.length > CODE_ANALYSIS_LIMIT) return null
    val source = doc.text
    val java = path.endsWith(".java")
    if (target == null || !(java && target.kind == "local variable" ||
            path.endsWith(".kt") && target.kind == "variable")) return null
    val name = target.oldName
    if (!plainName.matches(name) || uses.size !in 1..500) return null
    val sorted = uses.sortedBy { it.startOffset }
    if (!sorted.first().write || sorted.none { caret in it.startOffset..it.endOffset }) return null
    var end = 0
    for (hit in sorted) {
        val at = hit.startOffset
        if (at < end || at > source.length - name.length || hit.endOffset != at + name.length ||
            !source.startsWith(name, at) || source.getOrNull(at - 1)?.nameChar(java) == true ||
            source.getOrNull(hit.endOffset)?.nameChar(java) == true ||
            source.getOrNull(at - 1) == '`' || source.getOrNull(hit.endOffset) == '`') return null
        end = hit.endOffset
    }
    return LocalSymbol(doc, name, sorted)
}

private fun containsName(source: String, name: String): Boolean {
    var from = 0
    while (true) {
        val at = source.indexOf(name, from)
        if (at < 0) return false
        if (source.getOrNull(at - 1)?.nameChar(false) != true &&
            source.getOrNull(at + name.length)?.nameChar(false) != true) return true
        from = at + 1
    }
}

internal fun nameProblem(source: String, old: String, name: String): String? {
    return when {
        name == old -> "Choose a different name."
        name.length > 80 || !plainName.matches(name) || name.all { it == '_' } ->
            "Use up to 80 letters, digits or underscores. Start with a letter or underscore."
        name in reserved -> "Choose a name that is not a reserved word."
        // Deliberately conservative. Even an occurrence in a comment needs a different name.
        containsName(source, name) ->
            "This name already appears in this file. Choose another name."
        else -> null
    }
}

internal data class RenameLine(val number: Int, val before: String, val after: String)

/** One preview per line, including all uses on that line. Offsets refer to the original revision. */
internal class LocalRename private constructor(
    val doc: EditorDocument, val caret: Int, val symbol: LocalSymbol, val name: String,
) {
    companion object {
        fun preview(doc: EditorDocument, caret: Int, symbol: LocalSymbol, name: String): LocalRename? {
            if (doc !== symbol.doc || symbol.hits.none { caret in it.startOffset..it.endOffset } ||
                nameProblem(doc.text, symbol.name, name) != null) return null
            return LocalRename(doc, caret, symbol, name)
        }
    }

    val lines = symbol.hits.groupBy { doc.lineForOffset(it.startOffset) }.map { (line, hits) ->
        val start = doc.lineStart(line)
        val end = doc.lineEnd(line)
        val after = buildString {
            var at = start
            for (hit in hits) {
                append(doc.substring(at, hit.startOffset))
                append(name)
                at = hit.endOffset
            }
            append(doc.substring(at, end))
        }
        RenameLine(line + 1, doc.substring(start, end).trimEnd('\r'), after.trimEnd('\r'))
    }

    /** Check the snapshot again at confirmation. Reverse order preserves the original offsets.
     * Each small edit uses the normal editor path, with one undo group for the whole rename. */
    fun applyTo(session: EditorSession): Boolean {
        if (!session.editable || session.engineSyncHeld || session.composing != null ||
            session.doc !== doc || session.selection.start != caret) return false
        val index = symbol.hits.indexOfFirst { caret in it.startOffset..it.endOffset }
        if (index < 0) return false
        val destination = symbol.hits[index].startOffset + index * (name.length - symbol.name.length) + name.length
        session.beginBatch()
        try {
            for (hit in symbol.hits.asReversed()) {
                session.replaceRange(hit.startOffset, hit.endOffset, name, TextRange(hit.startOffset + name.length))
            }
            session.setCaret(destination)
        } finally {
            session.endBatch()
        }
        return true
    }
}
