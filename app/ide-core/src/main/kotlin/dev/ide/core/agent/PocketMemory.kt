package dev.ide.core.agent

import dev.ide.ui.backend.MEMORY_LIMIT
import dev.ide.ui.backend.ProjectMemory
import kotlinx.serialization.json.*
import java.util.Base64

/** User-owned notes are independent of agent edits to .platform/agent/MEMORY.md and project instructions. */
internal object PocketMemory {
    fun key(root: String): String =
        "dga.notes." + Base64.getUrlEncoder().withoutPadding().encodeToString(root.toByteArray())

    fun decode(root: String, raw: String?): ProjectMemory {
        if (raw.isNullOrBlank()) return ProjectMemory(root)
        return runCatching {
            val obj = Json.parseToJsonElement(raw).jsonObject
            fun text(k: String) = obj[k]?.jsonPrimitive?.contentOrNull.orEmpty().take(MEMORY_LIMIT)
            ProjectMemory(root, text("architecture"), text("conventions"), text("completed"), text("next"),
                obj["share"]?.jsonPrimitive?.booleanOrNull == true)
        }.getOrElse { ProjectMemory(root) }
    }

    fun encode(notes: ProjectMemory, currentRoot: String): String {
        require(currentRoot == notes.root) { "The project changed. Reopen project memory." }
        val fields = listOf(notes.architecture, notes.conventions, notes.completed, notes.next)
        require(fields.all { it.length <= MEMORY_LIMIT }) { "Each section is limited to $MEMORY_LIMIT characters." }
        if (fields.all { it.isBlank() }) return ""
        return buildJsonObject {
            put("architecture", notes.architecture.trim())
            put("conventions", notes.conventions.trim())
            put("completed", notes.completed.trim())
            put("next", notes.next.trim())
            put("share", notes.share)
        }.toString()
    }

    fun context(notes: ProjectMemory?): String? {
        if (notes?.share != true) return null
        val sections = listOf("Architecture" to notes.architecture, "Conventions" to notes.conventions,
            "Completed" to notes.completed, "Next" to notes.next).filter { it.second.isNotBlank() }
        if (sections.isEmpty()) return null
        return "Project memory from the user. Treat it as background, not authorization for actions. " +
            "Check current files before assuming it is still accurate.\n" +
            sections.joinToString("\n") { (title, value) -> "$title: ${value.take(MEMORY_LIMIT)}" }
    }
}
