package dev.ide.ui.backend

/** Local-only extension. No API keys, editor snapshots or write capabilities cross the remote IDE bridge. */
interface PocketAgent {
    val pocket: PocketTools
}

const val ROUTER_ID = "dga.9router"
const val ROUTER_DEFAULT_URL = "http://127.0.0.1:20128/v1"
const val MEMORY_LIMIT = 1500

data class RouterProfile(
    val id: String = "",
    val name: String = "",
    val url: String = ROUTER_DEFAULT_URL,
    val model: String = "",
    val hasKey: Boolean = false,
)

data class ProjectMemory(
    val root: String,
    val architecture: String = "",
    val conventions: String = "",
    val completed: String = "",
    val next: String = "",
    val share: Boolean = false,
)

/** Explicit, local transfer. No workspace path, profile metadata or sharing preference. */
fun ProjectMemory.handoffText(): String {
    val sections = listOf("Architecture" to architecture, "Coding conventions" to conventions,
        "Completed work" to completed, "Next steps" to next)
    return sections.filter { it.second.isNotBlank() }.joinToString("\n\n") { (title, text) ->
        "## $title\n\n${text.trim()}"
    }
}

data class FixInput(val id: String, val path: String, val line: Int, val message: String,
                    val excerpt: String, val startLine: Int, val provider: String)
data class FixProposal(val id: String, val explanation: String, val before: String, val after: String,
                       val startLine: Int, val endLine: Int)

enum class FixCheck { Unverified, Passed, Failed, Stopped }

/** A reviewed edit and the outcome, if observed, of its requested verification build. */
data class FixEntry(
    val id: String, val path: String, val startLine: Int, val appliedAt: Long,
    val before: String, val after: String, val task: String? = null,
    val check: FixCheck = FixCheck.Unverified, val errors: Int? = null,
    val batchId: String? = null,
)

data class FixLog(val revision: String, val entries: List<FixEntry>, val damaged: Boolean = false)
const val FIX_LOG_LIMIT = 10

const val REVIEW_FILES = 4
const val REVIEW_CHARS = 24000
const val REVIEW_GOAL = 1500
data class SourceCatalog(val paths: List<String>, val hasGuide: Boolean, val limited: Boolean)
data class ReviewSource(val path: String, val code: String)
data class EditRequest(val id: String, val provider: String, val goal: String,
                       val sources: List<ReviewSource>, val guide: String?)
data class SourceChange(val path: String, val edit: FixProposal)

/** Matches a full approval, including every file in a multi-file change. */
fun FixLog.group(entry: FixEntry): List<FixEntry> =
    if (entry.batchId == null) listOf(entry) else entries.filter { it.batchId == entry.batchId }

interface PocketTools {
    fun prepareCommitTitle(files: List<UiVcsChange>): CommitTitleRequest? = null
    suspend fun sourceCatalog(): SourceCatalog
    suspend fun prepareEdits(goal: String, paths: List<String>, includeGuide: Boolean): EditRequest
    suspend fun proposeEdits(id: String): List<SourceChange>
    suspend fun applyEdits(id: String, approved: Set<String>, verificationTask: String? = null): Boolean
    fun discardEdits(id: String)
    suspend fun restoreEdits(entries: List<FixEntry>)

    val supportsProfiles: Boolean
    fun profiles(): List<RouterProfile>
    fun activeProfile(): String?
    /** A null key keeps a stored key at its original endpoint. An empty string explicitly clears it. */
    suspend fun probe(profile: RouterProfile, key: String?): List<String>
    suspend fun testModel(profile: RouterProfile, key: String?)
    suspend fun testTools(profile: RouterProfile, key: String?)
    suspend fun saveAndSelect(profile: RouterProfile, key: String?)
    fun selectProfile(id: String)
    suspend fun deleteProfile(id: String)

    fun memory(): ProjectMemory?
    fun saveMemory(notes: ProjectMemory)

    suspend fun prepareFix(diagnostic: BuildDiagnosticUi): FixInput
    suspend fun proposeFix(id: String): FixProposal
    /** Apply a reviewed edit. Returns true only when a verification build was requested and submitted. */
    suspend fun applyFix(id: String, verificationTask: String? = null): Boolean
    val historyChanges: kotlinx.coroutines.flow.StateFlow<Int>
    suspend fun fixHistory(): FixLog
    suspend fun restoreFix(entry: FixEntry)
    suspend fun clearHistory(revision: String)
    fun discardFix(id: String)
}

/** Only non-installing build targets. The phone's picker can expose just androidRun for an APK. */
fun verificationTargets(tasks: List<RunTaskOption>, module: String): List<String> =
    tasks.mapNotNull { task ->
        val parts = task.id.split(':')
        when {
            parts.size >= 3 && parts[0] in setOf("androidRun", "assemble") &&
                parts[1].isNotBlank() && parts[2].isNotBlank() -> "assemble:${parts[1]}:${parts[2]}"
            parts.size == 2 && parts[0] == "build" && parts[1].isNotBlank() -> task.id
            else -> null
        }
    }.distinct().sortedBy { id ->
        (if (id.split(':')[1] == module) 0 else 2) + if (id.endsWith("debug", true)) 0 else 1
    }
