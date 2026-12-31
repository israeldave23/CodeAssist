package dev.ide.core.agent

import dev.ide.agent.LlmProvider
import dev.ide.agent.ProviderConfig
import dev.ide.core.BackendContext
import dev.ide.core.IdeServices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import dev.ide.ui.backend.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.nio.file.Path
import kotlin.io.path.readText

internal class PocketActions(
    private val ctx: BackendContext,
    private val host: AgentBackend,
    private val builds: BuildService,
    private val vault: RouterVault?,
    private val gateway: () -> LlmProvider?,
) : PocketTools {
    private val manager get() = checkNotNull(ctx.manager) { "No settings store is open." }
    private fun store() = checkNotNull(vault) { "This host has no profile storage." }
    override val supportsProfiles get() = vault != null
    override fun profiles() = vault?.list().orEmpty().map { profile ->
        profile.copy(model = manager.preference(modelKey(profile.id))?.takeIf { RouterVault.validModel(it) } ?: profile.model)
    }
    override fun activeProfile(): String? = ctx.manager?.preference(ACTIVE)?.takeIf { it.isNotBlank() }
    internal fun selected() = vault?.route(activeProfile())

    override suspend fun probe(profile: RouterProfile, key: String?): List<String> {
        val route = store().credentials(profile, key)
        val provider = checkNotNull(gateway()) { "The gateway client is unavailable." }
        val found = withTimeoutOrNull(18_000) {
            withContext(Dispatchers.IO) {
                provider.listModels(ProviderConfig(route.key, route.profile.url))
            }
        }
        check(found != null && found !== provider.models) {
            "Could not read models. Check that 9Router is running and verify the URL and key."
        }
        return found.map { it.id }.filter { RouterVault.validModel(it) }.distinct().sorted()
            .also { check(it.isNotEmpty()) { "No models were returned. Enable a provider in 9Router." } }
    }

    override suspend fun testModel(profile: RouterProfile, key: String?) {
        host.testRoute(store().credentials(profile, key))
    }

    override suspend fun testTools(profile: RouterProfile, key: String?) {
        val route = store().credentials(profile, key)
        val model = route.profile.model.trim()
        require(RouterVault.validModel(model)) { "Select a model or type its exact ID." }
        val provider = checkNotNull(gateway()) { "The gateway client is unavailable." }
        RouterToolCheck.verify(provider.client(ProviderConfig(route.key, route.profile.url)), model)
    }

    override suspend fun saveAndSelect(profile: RouterProfile, key: String?) {
        val id = withContext(Dispatchers.IO) { store().save(profile, key) }
        manager.setPreference(modelKey(id), profile.model.trim())
        selectProfile(id)
    }

    override fun selectProfile(id: String) {
        check(store().route(id) != null) { "This profile was removed." }
        manager.setPreferences(mapOf(ACTIVE to id, "settings.ai.provider" to ROUTER_ID))
        host.routerChanged()
    }

    override suspend fun deleteProfile(id: String) {
        withContext(Dispatchers.IO) { store().delete(id) }
        manager.setPreference(modelKey(id), "")
        if (activeProfile() == id) {
            manager.setPreference(ACTIVE, "")
            host.routerChanged()
        }
    }

    private fun root(): String? = ctx.servicesOrNull?.workspaceRoot?.toAbsolutePath()?.normalize()?.toString()
    override fun memory(): ProjectMemory? {
        val root = root() ?: return null
        return PocketMemory.decode(root, ctx.manager?.preference(PocketMemory.key(root)))
    }
    override fun saveMemory(notes: ProjectMemory) {
        val root = checkNotNull(root()) { "Open a project first." }
        manager.setPreference(PocketMemory.key(root), PocketMemory.encode(notes, root))
    }

    @Volatile private var pending: BuildRepair.Snapshot? = null
    @Volatile private var suggestion: BuildRepair.Edit? = null
    private val history = ctx.manager?.applicationContainer?.getServiceOrNull(FIX_HISTORY) ?: FixHistory(null)
    private val changes = MutableStateFlow(0)
    override val historyChanges: StateFlow<Int> = changes
    @Volatile private var verification: Job? = null
    internal fun clearProject() {
        review.set(null)
        pending = null
        suggestion = null
        verification?.cancel()
        verification = null
    }

    private fun checkIdle() {
        check(!host.chatState.value.busy) { "Wait for the current AI turn to finish." }
        check(ctx.buildRunnerFor(ctx.services).buildState.value.status != RunStatus.Running) { "Wait for the current build." }
    }
    private data class Draft(val session: ReviewedEdits.Session, val edits: List<BuildRepair.Edit>? = null)
    private val review = java.util.concurrent.atomic.AtomicReference<Draft?>(null)
    private val requestLock = kotlinx.coroutines.sync.Mutex()

    override fun prepareCommitTitle(files: List<UiVcsChange>): CommitTitleRequest? {
        if (files.isEmpty() || files.size > 40 || files.any { !it.staged || it.conflicted }) return null
        val project = ctx.servicesOrNull ?: return null
        val prompt = files.joinToString("\n") { "${it.status}  ${it.path}" }
        if (prompt.length > 2400 || files.any { f ->
                f.path.startsWith('/') || f.path.split('/').any { it == ".." } ||
                    (f.path + f.status).any { it.isISOControl() || Character.getType(it) == Character.FORMAT.toInt() }
            }) return null
        val identity = host.fixIdentity()
        val cfg = host.config()
        if (!cfg.configured) return null
        val name = cfg.providers.firstOrNull { it.id == cfg.selectedProvider }?.displayName ?: cfg.selectedProvider
        val destination = listOf(name, cfg.model.ifBlank { "Default model" }).joinToString(" · ")
        return CommitTitleRequest(destination, prompt) {
            check(project === ctx.servicesOrNull) { "Reopen the project before drafting." }
            checkIdle()
            host.requestCommitTitle(identity, prompt)
        }
    }

    override suspend fun sourceCatalog(): SourceCatalog {
        val project = checkNotNull(ctx.servicesOrNull) { "Open a project in the editor first." }
        val result = withContext(Dispatchers.IO) { ReviewedEdits.catalog(project.workspaceRoot) }
        check(project === ctx.servicesOrNull) { "Project changed. Reopen Multi-file edit." }
        return result
    }

    override suspend fun prepareEdits(goal: String, paths: List<String>, includeGuide: Boolean) = ctx.background {
        val project = ctx.services
        checkIdle()
        val identity = host.fixIdentity()
        val cfg = host.config()
        check(cfg.configured) { "Choose a provider and model in AI settings first." }
        val name = cfg.providers.firstOrNull { it.id == cfg.selectedProvider }?.displayName ?: cfg.selectedProvider
        val destination = listOf(name, cfg.model.ifBlank { "Default model" }).joinToString(" · ")
        val session = ReviewedEdits.prepare(project, project.workspaceRoot, goal, paths, includeGuide,
            destination, identity, project::readCurrentText)
        check(project === ctx.servicesOrNull && host.fixIdentity() == identity) { "Project or model changed. Start again." }
        review.set(Draft(session))
        session.request
    }

    override fun discardEdits(id: String) {
        val draft = review.get() ?: return
        if (draft.session.request.id == id) review.compareAndSet(draft, null)
    }

    private fun draft(id: String) = checkNotNull(review.get()?.takeIf { it.session.request.id == id }) {
        "This review expired. Choose the files again."
    }

    override suspend fun proposeEdits(id: String): List<SourceChange> {
        check(requestLock.tryLock()) { "A multi-file request is already running." }
        try {
            val draft = draft(id)
            val session = draft.session
            check(draft.edits == null) { "Review the existing suggestion first." }
            ctx.background {
                checkIdle()
                session.verify(ctx.services, ctx.services::readCurrentText)
                check(review.get() === draft) { "This review expired." }
            }
            val answer = host.requestEdits(session.identity, session.prompt())
            return ctx.background {
                checkIdle()
                check(session.identity == host.fixIdentity()) { "AI provider changed. Start a new review." }
                session.verify(ctx.services, ctx.services::readCurrentText)
                val edits = ReviewedEdits.parse(session, answer)
                check(review.compareAndSet(draft, Draft(session, edits))) { "This review expired." }
                edits.map { SourceChange(it.snapshot.input.path, it.proposal) }
            }
        } finally {
            requestLock.unlock()
        }
    }

    override suspend fun applyEdits(id: String, approved: Set<String>, verificationTask: String?) = ctx.interactive {
        val project = ctx.services
        val draft = draft(id)
        fun guard() {
            checkWriting(project)
            check(host.fixIdentity() == draft.session.identity) { "AI provider changed. Request a new review." }
        }
        guard()
        val edits = checkNotNull(draft.edits) { "Request a preview first." }.filter { it.proposal.id in approved }
        require(edits.isNotEmpty() && edits.size == approved.size) { "Select at least one reviewed change." }
        require(verificationTask == null || verificationTask in verificationTargets(builds.runTasks(), "")) {
            "That build is unavailable. Choose Apply only."
        }
        draft.session.verify(project, project::readCurrentText)
        check(review.compareAndSet(draft, null)) { "This review expired." }
        try {
            history.applyBatch(id, edits, verificationTask, project::readCurrentText,
                { path, text -> save(project, path, text) }, ::guard)
        } finally {
            changes.update { it + 1 }
        }
        submitVerification(project, edits.first().proposal.id, verificationTask)
    }

    override suspend fun restoreEdits(entries: List<FixEntry>) = ctx.interactive {
        val project = ctx.services
        checkWriting(project)
        history.restoreBatch(project.workspaceRoot, entries, project::readCurrentText,
            { path, text -> save(project, path, text) }) { checkWriting(project) }
        verification?.cancel()
        changes.update { it + 1 }
    }

    override suspend fun prepareFix(diagnostic: BuildDiagnosticUi): FixInput = ctx.background {
        val project = ctx.services
        checkIdle()
        val cfg = host.config()
        check(cfg.configured) { "Choose a model under AI providers first." }
        val name = cfg.providers.firstOrNull { it.id == cfg.selectedProvider }?.displayName ?: cfg.selectedProvider
        val snapshot = BuildRepair.prepare(project, project.workspaceRoot, diagnostic,
            "$name · ${cfg.model}", host.fixIdentity(), project::readCurrentText)
        pending = snapshot
        suggestion = null
        snapshot.input
    }

    override suspend fun proposeFix(id: String): FixProposal {
        val snap = checkNotNull(pending?.takeIf { it.input.id == id }) { "Reopen the error for a fresh preview." }
        ctx.background {
            checkIdle()
            BuildRepair.verify(snap, ctx.services, snap.original, ctx.services::readCurrentText)
        }
        val response = host.requestFix(snap.providerIdentity, snap.prompt())
        val edit = BuildRepair.parse(snap, response)
        check(pending === snap && ctx.servicesOrNull === snap.project) { "The project changed. Reopen the error." }
        suggestion = edit
        return edit.proposal
    }

    override fun discardFix(id: String) {
        if (pending?.input?.id == id) pending = null
        if (suggestion?.proposal?.id == id) suggestion = null
    }

    override suspend fun fixHistory(): FixLog = ctx.background { history.list(ctx.services.workspaceRoot) }

    private fun checkWriting(project: IdeServices) {
        check(project === ctx.servicesOrNull) { "The project changed. Reopen the build console." }
        checkIdle()
        check(host.config().mode != UiAgentPermissionMode.PLAN_ONLY) { "Switch out of Plan only before editing." }
    }

    private fun save(project: IdeServices, file: Path, text: String) {
        project.save(file, text)
        check(file.readText() == text) { "Could not verify the saved change. Check your file." }
        ctx.bumpFileSystemEpoch()
    }

    override suspend fun applyFix(id: String, verificationTask: String?) = ctx.background {
        val project = ctx.services
        checkWriting(project)
        val edit = checkNotNull(suggestion?.takeIf { it.proposal.id == id && pending === it.snapshot }) {
            "This suggestion has expired. Request a new one."
        }
        val snap = edit.snapshot
        if (verificationTask != null) {
            require(verificationTask in verificationTargets(builds.runTasks(), "")) {
                "That build target is no longer available. Choose Apply only or reopen the error."
            }
        }
        check(host.fixIdentity() == snap.providerIdentity) { "Provider changed. Review a new suggestion." }
        BuildRepair.verify(snap, project, snap.original, project::readCurrentText)
        history.apply(edit, verificationTask) {
            checkWriting(project)
            BuildRepair.verify(snap, project, snap.original, project::readCurrentText)
            save(project, snap.file, edit.updated)
        }
        discardFix(id)
        changes.update { it + 1 }
        submitVerification(project, id, verificationTask)
    }

    private fun submitVerification(project: IdeServices, id: String, verificationTask: String?): Boolean {
        verification?.cancel()
        if (verificationTask == null || project !== ctx.servicesOrNull) return false
        // The edit is already saved. A build launch failure must not invite a second application.
        return try {
            observeBuild(project, id)
            builds.runTask(verificationTask)
            true
        } catch (e: Exception) {
            verification?.cancel()
            if (e is kotlinx.coroutines.CancellationException) throw e
            false
        }
    }

    // Subscribe before launching the build. Never count the original
    // failed build, a different module, or a stale snapshot as evidence of a successful correction.
    private fun observeBuild(project: IdeServices, id: String) {
        val flow = ctx.buildRunnerFor(project).buildState
        verification = CoroutineScope(Dispatchers.IO).launch(start = CoroutineStart.UNDISPATCHED) {
            withTimeoutOrNull(30_000) { flow.first { it.status == RunStatus.Running } } ?: return@launch
            val result = withTimeoutOrNull(600_000) { flow.first { it.status != RunStatus.Running } } ?: return@launch
            if (ctx.servicesOrNull !== project) return@launch
            // Failure to store an optional result must not crash the editor or lose the undo record.
            if (runCatching { history.finish(project.workspaceRoot, id, result) }.getOrDefault(false)) {
                changes.update { it + 1 }
            }
        }
    }

    override suspend fun restoreFix(entry: FixEntry) = ctx.background {
        val project = ctx.services
        checkWriting(project)
        history.restore(project.workspaceRoot, entry, project::readCurrentText) { file, text ->
            checkWriting(project)
            save(project, file, text)
        }
        verification?.cancel()
        changes.update { it + 1 }
    }

    override suspend fun clearHistory(revision: String) = ctx.background {
        checkIdle()
        history.clear(ctx.services.workspaceRoot, revision)
        verification?.cancel()
        changes.update { it + 1 }
    }

    companion object {
        const val ACTIVE = "dga.router.active"
        fun modelKey(id: String) = "dga.router.model.$id"
    }
}
