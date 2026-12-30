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

/** Stage a built APK in bounded chunks. The caller owns the streams and session. */
suspend fun stagePocketApk(
    input: java.io.InputStream,
    output: java.io.OutputStream,
    size: Long,
    progress: (Int) -> Unit,
) {
    require(size > 0) { "Empty APK. Rebuild the project." }
    val buffer = ByteArray(64 * 1024)
    var written = 0L
    var last = 0
    progress(0)
    while (true) {
        kotlinx.coroutines.yield()
        val count = input.read(buffer)
        if (count < 0) break
        check(count > 0 && count <= size - written) { "APK changed during installation. Rebuild it." }
        output.write(buffer, 0, count)
        written += count
        val percent = (100.0 * written / size).toInt()
        if (percent >= last + 10 || percent == 100) {
            progress(percent)
            last = percent
        }
    }
    check(written == size) { "Incomplete APK. Rebuild the project." }
}

/** Avoid sending a huge classpath failure through the Android console bridge. */
internal fun pocketDependencyFailure(missing: Sequence<Pair<String, String>>): String? {
    var count = 0
    val preview = StringBuilder()
    for ((module, coordinate) in missing) {
        count++
        if (count <= 12) preview.appendLine("  • ${coordinate.take(200)}  (${module.take(80)})")
    }
    if (count == 0) return null
    if (count > 12) preview.appendLine("  … and ${count - 12} more. Open Dependencies for details.")
    val noun = if (count == 1) "dependency is" else "dependencies are"
    return "Can't build: $count declared $noun unresolved.\n" + preview +
        "Check your connection and tap Retry on the dependency banner. " +
        "If it still fails, check the module's repository and dependency version in Gradle."
}
