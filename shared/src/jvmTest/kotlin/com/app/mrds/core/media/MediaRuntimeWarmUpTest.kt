package com.app.mrds.core.media

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MediaRuntimeWarmUpTest {
    @Test
    fun concurrentCallersRunWarmUpOnceOffMainThread() = runBlocking {
        val calls = AtomicInteger(0)
        val workerThreads = mutableSetOf<String>()
        val callerThread = Thread.currentThread().name
        val warmUp = MediaRuntimeWarmUp {
            calls.incrementAndGet()
            workerThreads += Thread.currentThread().name
            Thread.sleep(150)
        }
        coroutineScope {
            List(8) { async { warmUp.warmUp() } }.awaitAll()
        }
        warmUp.warmUp()
        assertEquals(1, calls.get())
        assertTrue(warmUp.isReady)
        assertEquals(1, workerThreads.size)
        assertTrue(callerThread !in workerThreads, "Warm-up ran on caller thread $callerThread")
    }
}
