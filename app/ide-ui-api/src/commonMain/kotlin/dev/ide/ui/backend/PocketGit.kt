package dev.ide.ui.backend

/** Local review capability. No Git objects, credentials or provider configuration on the RPC bridge. */
interface PocketGit {
    suspend fun review(action: GitAction): GitReview?
}

enum class GitAction { Commit, Pull, Push }

class GitReview(
    val action: GitAction,
    val status: UiVcsStatus,
    val author: UiVcsIdentity,
    val target: String,
    val diff: suspend (String) -> UiVcsDiff?,
    val confirm: suspend (String, Boolean, UiVcsIdentity) -> UiVcsResult,
)

/** [prompt] is exactly the user message submitted by the explicit send action. */
class CommitTitleRequest(val destination: String, val prompt: String, val send: suspend () -> String)
