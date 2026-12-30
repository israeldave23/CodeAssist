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
}
