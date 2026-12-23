package dev.ide.core.agent

import dev.ide.platform.ServiceKey
import dev.ide.ui.backend.*
import kotlinx.serialization.json.*
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Base64
import kotlin.io.path.readText
import kotlin.io.path.writeText

val FIX_HISTORY = ServiceKey<FixHistory>("dga.fixHistory")

/**
 * An undo journal per physical project directory, outside version control and Android backups.
 * Store the two changed spans, never the model request, its explanation, or a provider identity.
 * Full-file fingerprints tie a reversal to the exact bytes on both sides of the original save.
 */
class FixHistory(private val directory: Path?) {
    private val temporary = mutableMapOf<String, String>()

    private fun digest(text: String): String = Base64.getUrlEncoder().withoutPadding().encodeToString(
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
    )

    private data class Record(val entry: FixEntry, val offset: Int, val oldHash: String, val newHash: String) {
        fun json() = buildJsonObject {
            put("id", entry.id)
            put("path", entry.path)
            put("line", entry.startLine)
            put("time", entry.appliedAt)
            put("before", entry.before)
            put("after", entry.after)
            put("offset", offset)
            put("original", oldHash)
            put("updated", newHash)
            entry.task?.let { put("task", it) }
            put("check", entry.check.name)
            entry.errors?.let { put("errors", it) }
        }
    }

    private fun decode(obj: JsonObject): Record {
        fun field(name: String) = obj.getValue(name).jsonPrimitive
        val entry = FixEntry(field("id").content, field("path").content, field("line").int, field("time").long,
            field("before").content, field("after").content, obj["task"]?.jsonPrimitive?.content,
            FixCheck.valueOf(field("check").content), obj["errors"]?.jsonPrimitive?.int)
        return Record(entry, field("offset").int, field("original").content, field("updated").content)
    }

    private data class Journal(val key: String, val revision: String, val records: List<Record>, val damaged: Boolean) {
        fun checked(): List<Record> {
            check(!damaged) { "Fix history is unreadable. Clear it before applying another fix." }
            return records
        }
    }

    private fun read(root: Path): Journal {
        val key = digest(root.toRealPath().toString())
        val file = directory?.resolve("$key.json")
        val raw = when {
            file == null -> temporary[key]
            Files.notExists(file) -> null
            else -> file.readText()
        }
        val revision = digest(key + raw.orEmpty())
        if (raw == null) return Journal(key, revision, emptyList(), false)
        return try {
            val records = Json.parseToJsonElement(raw).jsonArray.map { decode(it.jsonObject) }
            require(records.size in 1..FIX_LOG_LIMIT && records.distinctBy { it.entry.id }.size == records.size)
            Journal(key, revision, records, false)
        } catch (_: Exception) {
            Journal(key, revision, emptyList(), true)
        }
    }

    private fun write(key: String, records: List<Record>) {
        val raw = if (records.isEmpty()) null else JsonArray(records.map { it.json() }).toString()
        if (directory == null) {
            if (raw == null) temporary.remove(key) else temporary[key] = raw
            return
        }
        val file = directory.resolve("$key.json")
        if (raw == null) {
            Files.deleteIfExists(file)
            return
        }
        Files.createDirectories(directory)
        val tmp = Files.createTempFile(directory, "fix-", ".tmp")
        try {
            tmp.writeText(raw)
            Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(tmp)
        }
    }

    @Synchronized
    internal fun list(root: Path): FixLog {
        val journal = read(root)
        return FixLog(journal.revision, journal.records.map { it.entry }, journal.damaged)
    }

    /** Write ahead of the source save. If storage fails the approved edit must not be applied. */
    @Synchronized
    internal fun apply(edit: BuildRepair.Edit, task: String?, save: () -> Unit) {
        val snap = edit.snapshot
        val journal = read(snap.root)
        val previous = journal.checked()
        val entry = FixEntry(edit.proposal.id, snap.input.path, edit.proposal.startLine, System.currentTimeMillis(),
            edit.proposal.before, edit.inserted, task)
        val record = Record(entry, edit.offset, digest(snap.original), digest(edit.updated))
        write(journal.key, (listOf(record) + previous).take(FIX_LOG_LIMIT))
        try {
            save()
        } catch (e: Exception) {
            // Leave a usable recovery record if saving succeeded but a subsequent notification failed.
            if (runCatching { snap.file.readText() == snap.original }.getOrDefault(false)) {
                write(journal.key, previous)
            }
            throw e
        }
    }

    @Synchronized
    internal fun finish(root: Path, id: String, state: BuildState): Boolean {
        val journal = read(root)
        val records = journal.checked()
        val record = records.firstOrNull() ?: return false
        val entry = record.entry
        val task = entry.task ?: return false
        if (entry.id != id || entry.check != FixCheck.Unverified || state.moduleName != task.split(':').getOrNull(1)) return false
        val result = when (state.status) {
            RunStatus.Succeeded -> FixCheck.Passed
            RunStatus.Failed -> if (state.stopped) FixCheck.Stopped else FixCheck.Failed
            else -> return false
        }
        if (digest(BuildRepair.restoreTarget(root, entry.path).readText()) != record.newHash) return false
        val errors = if (result == FixCheck.Failed) state.diagnostics.count { it.severity == UiSeverity.Error } else null
        val updated = record.copy(entry = entry.copy(check = result, errors = errors))
        write(journal.key, listOf(updated) + records.drop(1))
        return true
    }

    @Synchronized
    internal fun restore(root: Path, entry: FixEntry, current: (Path) -> String, save: (Path, String) -> Unit) {
        val journal = read(root)
        val records = journal.checked()
        val record = checkNotNull(records.find { it.entry == entry }) { "History changed. Reopen the fix." }
        val file = BuildRepair.restoreTarget(root, entry.path)
        val text = file.readText()
        check('\uFFFD' !in text && text == current(file) && digest(text) == record.newHash) {
            "This file changed after the fix. Restore newer fixes in this file first or review your edits."
        }
        check(record.offset >= 0 && text.startsWith(entry.after, record.offset)) { "Cannot verify this change." }
        val original = text.replaceRange(record.offset, record.offset + entry.after.length, entry.before)
        check(digest(original) == record.oldHash) { "Cannot verify the previous source." }
        save(file, original)
        write(journal.key, records - record)
    }

    @Synchronized
    internal fun clear(root: Path, revision: String) {
        val journal = read(root)
        check(journal.revision == revision) { "History changed. Reopen the list." }
        write(journal.key, emptyList())
    }
}
