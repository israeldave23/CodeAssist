package dev.ide.vcs.impl

import dev.ide.vcs.VcsException
import org.eclipse.jgit.lib.Constants
import org.eclipse.jgit.lib.ObjectId
import org.eclipse.jgit.lib.Repository
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.LinkOption

private data class Entry(val path: String, val stage: Int, val mode: Int, val blob: ObjectId)
private data class Revision(
    val root: String, val branch: String?, val head: ObjectId?, val operation: String,
    val parents: List<ObjectId>, val entries: List<Entry>,
)

/** Compare the index itself. Re-staging a path can keep both its name and status unchanged. */
internal fun Repository.reviewRevision(): Any {
    val index = readDirCache()
    return Revision(workTree.absolutePath, fullBranch, resolve(Constants.HEAD), repositoryState.name,
        readMergeHeads().orEmpty(), List(index.entryCount) { i ->
            val file = index.getEntry(i)
            Entry(file.pathString, file.stage, file.fileMode.bits, file.objectId)
        })
}

/** Validate the entire selection first, including directory adds. A removal is a valid resolution. */
internal fun Repository.checkResolutions(paths: List<String>) {
    val index = readDirCache()
    if (!index.hasUnmergedPaths()) return
    val root = workTree.toPath()
    val selected = paths.map { root.resolve(it).normalize() }
    var previous: String? = null
    for (i in 0 until index.entryCount) {
        val entry = index.getEntry(i)
        if (entry.stage == 0 || previous == entry.pathString) continue
        previous = entry.pathString
        val file = root.resolve(entry.pathString).normalize()
        if (!file.startsWith(root) || selected.none { file.startsWith(it) }) continue
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) continue
        if (!file.toRealPath().startsWith(root.toRealPath())) throw VcsException("Check the conflicted file path.")
        if (Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS).buffered().use(::containsConflictMarker)) {
            throw VcsException("Remove the remaining conflict markers in ${entry.pathString} and save before staging.")
        }
    }
}

/** Standard Git markers at column zero, including a diff3 base or a leftover closing marker.
 * Use constant memory even for a generated single-line file. Ignore binary files with an early NUL. */
internal fun containsConflictMarker(input: InputStream): Boolean {
    var count = 0
    var prefix = -1
    var length = 0
    var found = false
    while (true) {
        val byte = input.read()
        if (byte < 0) return found || length >= 7
        if (byte == 0 && count < 8000) return false
        count++
        if (length >= 7 && (byte == 9 || byte == 10 || byte == 13 || byte == 32)) found = true
        if (found && count >= 8000) return true
        if (byte == 10) {
            length = 0
        } else if (length == 0) {
            prefix = byte
            length = if (byte == 60 || byte == 62 || byte == 61 || byte == 124) 1 else -1
        } else if (length > 0) {
            length = if (byte == prefix) length + 1 else -1
        }
    }
}
