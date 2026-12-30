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
            entry.batchId?.let { put("batch", it) }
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
            FixCheck.valueOf(field("check").content), obj["errors"]?.jsonPrimitive?.int, obj["batch"]?.jsonPrimitive?.content)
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

    /** Keep or evict a whole approval. Never leave half a group at the history limit. */
    private fun retain(new: List<Record>, previous: List<Record>): List<Record> {
        val all = new + previous
        val result = all.take(FIX_LOG_LIMIT)
        val split = all.getOrNull(FIX_LOG_LIMIT)?.entry?.batchId ?: return result
        return result.filterNot { it.entry.batchId == split }
    }

    private data class Change(val path: Path, val before: String, val after: String)

    /** Preflight all files, recheck each at the point of use and compensate only our own writes. */
    private fun transfer(root: Path, changes: List<Change>, current: (Path) -> String,
                         save: (Path, String) -> Unit, guard: () -> Unit) {
        fun checkSource(change: Change, expected: String) {
            check(BuildRepair.restoreTarget(root, root.relativize(change.path).toString()) == change.path &&
                current(change.path) == expected && change.path.readText() == expected) {
                "A file changed. Save or reload it and review the edits again."
            }
        }
        changes.forEach { checkSource(it, it.before) }
        val attempted = mutableListOf<Change>()
        try {
            for (change in changes) {
                guard()
                checkSource(change, change.before)
                attempted.add(change)
                save(change.path, change.after)
                checkSource(change, change.after)
            }
        } catch (failure: Exception) {
            var incomplete = false
            for (change in attempted.asReversed()) {
                try {
                    val path = change.path
                    check(BuildRepair.restoreTarget(root, root.relativize(path).toString()) == path)
                    val disk = path.readText()
                    val buffer = current(path)
                    if (disk == change.before && buffer == change.before) continue
                    // A failed save can leave the buffer updated before the disk write.
                    check(buffer == change.after && (disk == change.after || disk == change.before))
                    save(path, change.before)
                    checkSource(change, change.before)
                } catch (_: Exception) { incomplete = true }
            }
            if (incomplete) throw IllegalStateException("Save interrupted. Check your files and Fix history before retrying.", failure)
            throw failure
        }
    }

    @Synchronized
    internal fun applyBatch(id: String, edits: List<BuildRepair.Edit>, task: String?,
                            current: (Path) -> String, save: (Path, String) -> Unit, guard: () -> Unit) {
        require(edits.size in 1..REVIEW_FILES && edits.distinctBy { it.snapshot.file }.size == edits.size)
        val root = edits.first().snapshot.root
        val journal = read(root)
        val previous = journal.checked()
        val time = System.currentTimeMillis()
        val records = edits.map {
            val snap = it.snapshot
            require(snap.root == root)
            val entry = FixEntry(it.proposal.id, snap.input.path, it.proposal.startLine, time,
                it.proposal.before, it.inserted, task, batchId = id)
            Record(entry, it.offset, digest(snap.original), digest(it.updated))
        }
        val changes = edits.map { Change(it.snapshot.file, it.snapshot.original, it.updated) }
        guard()
        write(journal.key, retain(records, previous))
        try {
            transfer(root, changes, current, save, guard)
        } catch (failure: Exception) {
            // Keep recovery data if any file could be partially saved, including a failure after a disk write.
            if (edits.all { edit -> runCatching {
                val snap = edit.snapshot
                BuildRepair.restoreTarget(root, snap.input.path).readText() == snap.original
            }.getOrDefault(false) }) write(journal.key, previous)
            throw failure
        }
    }

    @Synchronized
    internal fun restoreBatch(root: Path, entries: List<FixEntry>, current: (Path) -> String,
                              save: (Path, String) -> Unit, guard: () -> Unit) {
        val id = requireNotNull(entries.firstOrNull()?.batchId)
        val journal = read(root)
        val records = journal.checked()
        val group = records.filter { it.entry.batchId == id }
        check(group.map { it.entry } == entries) { "History changed. Review the complete change again." }
        val changes = group.mapNotNull { record ->
            val entry = record.entry
            val file = BuildRepair.restoreTarget(root, entry.path)
            val text = file.readText()
            check(text == current(file)) { "Save or reload ${entry.path} first." }
            // A previous interrupted write may have left a file at its original contents.
            if (digest(text) == record.oldHash) return@mapNotNull null
            check(digest(text) == record.newHash && record.offset >= 0 && text.startsWith(entry.after, record.offset)) {
                "${entry.path} changed. Restore newer edits first or review the file manually."
            }
            val original = text.replaceRange(record.offset, record.offset + entry.after.length, entry.before)
            check(digest(original) == record.oldHash) { "Cannot verify the previous source." }
            Change(file, text, original)
        }
        guard()
        transfer(root, changes, current, save, guard)
        write(journal.key, records.filterNot { it.entry.batchId == id })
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
        write(journal.key, retain(listOf(record), previous))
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
        val group = if (entry.batchId == null) listOf(record) else records.filter { it.entry.batchId == entry.batchId }
        if (group.any { digest(BuildRepair.restoreTarget(root, it.entry.path).readText()) != it.newHash }) return false
        val errors = if (result == FixCheck.Failed) state.diagnostics.count { it.severity == UiSeverity.Error } else null
        write(journal.key, records.map {
            if (it in group) it.copy(entry = it.entry.copy(check = result, errors = errors)) else it
        })
        return true
    }

    @Synchronized
    internal fun restore(root: Path, entry: FixEntry, current: (Path) -> String, save: (Path, String) -> Unit) {
        val journal = read(root)
        val records = journal.checked()
        require(entry.batchId == null) { "Review and restore the entire change set." }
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
