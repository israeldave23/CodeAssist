package dev.ide.ui.backend

private val headings = listOf("Architecture", "Coding conventions", "Completed work", "Next steps")
const val HANDOFF_LIMIT = 13_000 // Four fields plus headings, including Windows line endings.

/** Only the original project owns its path. Import always starts private and preserves omitted fields. */
fun ProjectMemory.withHandoff(markdown: String): ProjectMemory {
    require(markdown.length <= HANDOFF_LIMIT) { "Paste one handoff of up to $HANDOFF_LIMIT characters." }
    val fields = mutableMapOf<String, MutableList<String>>()
    var current: MutableList<String>? = null
    for (line in markdown.removePrefix("\uFEFF").lines()) {
        if (line.startsWith("## ")) {
            val title = line.removePrefix("## ").trim()
            require(title in headings) { "Use only the four section headings from Copy handoff." }
            require(title !in fields) { "Each heading can appear only once." }
            val lines = mutableListOf<String>()
            fields[title] = lines
            current = lines
        } else if (current != null) {
            current.add(line)
        } else {
            require(line.isBlank()) { "Start with a heading such as ## Architecture." }
        }
    }
    require(fields.isNotEmpty()) { "Paste notes from Copy handoff." }
    val values = fields.mapValues { (title, lines) ->
        val value = lines.joinToString("\n").trim()
        require(value.isNotEmpty()) { "Add text under $title or remove that heading." }
        require(value.length <= MEMORY_LIMIT) { "$title exceeds $MEMORY_LIMIT characters." }
        value
    }
    return copy(
        architecture = values[headings[0]] ?: architecture,
        conventions = values[headings[1]] ?: conventions,
        completed = values[headings[2]] ?: completed,
        next = values[headings[3]] ?: next,
        share = false,
    )
}
