package dev.ide.core

import kotlinx.coroutines.*
import kotlin.test.*

class PocketRunTest {
    @Test fun budgetDevicesLimitIndexing() {
        assertTrue(serialPocketIndex(false, true, true, 8))
        assertTrue(serialPocketIndex(false, true, false, 2))
        assertTrue(serialPocketIndex(true, false, false, 8))
    }

    @Test fun desktopAndLargerPhonesKeepConcurrency() {
        assertFalse(serialPocketIndex(false, false, true, 1))
        assertFalse(serialPocketIndex(false, true, false, 8))
    }

    @Test fun waitsForMatchingResult(): Unit = runBlocking {
        val result = PocketInstallResult(9)
        val waiting = async(start = CoroutineStart.UNDISPATCHED) { result.await(5000) }
        assertFalse(result.accepts(10))
        assertTrue(result.accepts(9))
        assertFalse(waiting.isCompleted)
        assertTrue(result.finish(true))
        assertFalse(result.finish(false))
        assertFalse(result.accepts(9))
        assertEquals(true, waiting.await())
    }

    @Test fun rejectionFailsRun(): Unit = runBlocking {
        val result = PocketInstallResult(3)
        result.finish(false)
        val errors = mutableListOf<String>()
        assertFalse(finishPocketRun({ errors.add(it) }) { check(result.await(5000) == true) { "denied" } })
        assertTrue(errors.single().contains("denied"))
    }

    @Test fun timeoutIsNotSuccess(): Unit = runBlocking {
        val result = PocketInstallResult(2)
        assertNull(result.await(5))
        result.cancel()
        assertFalse(result.finish(true))
    }

    @Test fun stoppingNeverReportsSuccess(): Unit = runBlocking {
        val result = PocketInstallResult(4)
        result.cancel()
        assertFailsWith<CancellationException> {
            finishPocketRun({ fail(it) }) { result.await(1000) }
        }
    }

    @Test fun successfulRunCompletes(): Unit = runBlocking {
        assertTrue(finishPocketRun({ fail(it) }) { yield() })
    }

    @Test fun stagingIsBoundedAndExact(): Unit = runBlocking {
        val bytes = ByteArray(2_000_000) { it.toByte() }
        val out = java.io.ByteArrayOutputStream()
        val events = mutableListOf<Int>()
        stagePocketApk(bytes.inputStream(), out, bytes.size.toLong()) { events.add(it) }
        assertContentEquals(bytes, out.toByteArray())
        assertEquals(0, events.first())
        assertEquals(100, events.last())
        assertTrue(events.size in 3..11 && events.zipWithNext().all { it.first < it.second })
    }

    @Test fun invalidSizesFailBeforeCommit(): Unit = runBlocking {
        for (size in listOf(0L, 2L, 4L)) {
            assertFailsWith<RuntimeException> {
                stagePocketApk(ByteArray(3).inputStream(), java.io.ByteArrayOutputStream(), size) {}
            }
        }
    }

    @Test fun stopInterruptsCopy(): Unit = runBlocking {
        val out = java.io.ByteArrayOutputStream()
        val job = launch {
            stagePocketApk(ByteArray(400000).inputStream(), out, 400000L) {
                if (it > 0) cancel()
            }
            fail("A cancelled transfer must not proceed to commit")
        }
        job.join()
        assertTrue(job.isCancelled)
        assertTrue(out.size() in 1 until 400000)
    }

    @Test fun resolvedDependenciesAllowBuild() {
        assertNull(pocketDependencyFailure(emptySequence()))
    }

    @Test fun dependencyFailureNamesTheModule() {
        val message = assertNotNull(pocketDependencyFailure(sequenceOf("app" to "a:b:1")))
        assertTrue(message.contains("1 declared dependency is unresolved"))
        assertTrue(message.contains("a:b:1  (app)"))
    }

    @Test fun dependencyPreviewIsBounded() {
        val message = assertNotNull(pocketDependencyFailure((1..1000).asSequence().map { "app" to "a:b:$it" }))
        assertTrue(message.contains("988 more"))
        assertFalse(message.contains("a:b:13"))
        assertTrue(message.contains("Retry"))
    }
}
