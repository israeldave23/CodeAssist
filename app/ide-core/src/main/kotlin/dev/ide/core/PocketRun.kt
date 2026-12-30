package dev.ide.core

import kotlinx.coroutines.CancellationException

internal fun serialPocketIndex(is32Bit: Boolean, android: Boolean, lowMemory: Boolean, cores: Int) =
    is32Bit || (android && (lowMemory || cores <= 2))

/** Retain the successful compiler verdict, but fail the Run when installation was refused. */
internal suspend fun finishPocketRun(onError: (String) -> Unit, action: suspend () -> Unit): Boolean =
    try {
        action()
        true
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (error: Exception) {
        onError("Post-build action failed: " + (error.message ?: error.javaClass.simpleName))
        false
    }

/** One system install per Run. A confirmation prompt is not an install verdict. */
class PocketInstallResult(private val session: Int) {
    private val verdict = kotlinx.coroutines.CompletableDeferred<Boolean>()
    fun accepts(id: Int): Boolean = session == id && !verdict.isCompleted
    fun finish(success: Boolean): Boolean = verdict.complete(success)
    fun cancel() = verdict.cancel()
    suspend fun await(timeoutMs: Long): Boolean? =
        kotlinx.coroutines.withTimeoutOrNull(timeoutMs) { verdict.await() }
}
