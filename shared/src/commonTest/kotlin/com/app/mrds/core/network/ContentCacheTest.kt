package com.app.mrds.core.network

import com.app.mrds.data.content.ContentCache
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ContentCacheTest {
    @Test
    fun cancellingOneWaiterDoesNotCancelSharedFlightOrBlockOtherKeys() = runTest {
        val meter = NetworkMeter()
        val cache = ContentCache<String>(backgroundScope, meter, 2, 100, 100) { 0 }
        val gate = CompletableDeferred<String>()
        val first = async { cache.get("a") { gate.await() } }
        runCurrent()
        val second = async { cache.get("a") { error("Duplicate fetch") } }
        runCurrent()
        first.cancel()
        assertEquals("b", cache.get("b") { "b" })
        gate.complete("a")
        assertEquals("a", second.await())
        assertEquals(1L, meter.metricsStream.value.joined)
    }

    @Test
    fun freshStaleHardExpiryForceRefreshAndFailedRefresh() = runTest {
        var now = 0L
        val meter = NetworkMeter()
        val supervisor = SupervisorJob()
        val cache = ContentCache<Int>(backgroundScope + supervisor, meter, 2, 10, 20) { now }
        assertEquals(1, cache.get("x") { 1 })
        now = 9
        assertEquals(1, cache.get("x") { error("fresh") })
        now = 10
        val gate = CompletableDeferred<Int>()
        assertEquals(1, cache.get("x") { gate.await() })
        assertEquals(1, cache.get("x") { error("Duplicate background refresh") })
        runCurrent()
        gate.complete(2)
        runCurrent()
        assertEquals(2, cache.get("x") { error("SWR missed") })
        assertEquals(3, cache.get("x", force = true) { 3 })
        assertFailsWith<IllegalStateException> { cache.get("x", true) { error("Transient failure") } }
        assertEquals(3, cache.get("x") { error("lost good data") })
        now = 40
        assertEquals(4, cache.get("x") { 4 })
        supervisor.cancel()
        assertEquals(2L, meter.metricsStream.value.staleHits)
    }

    @Test
    fun leastRecentlyUsedValueIsEvicted() = runTest {
        val cache = ContentCache<Int>(backgroundScope, NetworkMeter(), 2, 10, 0) { 0 }
        cache.get("a") { 1 }
        cache.get("b") { 2 }
        cache.get("a") { error("lost a") }
        cache.get("c") { 3 }
        assertEquals(4, cache.get("b") { 4 })
    }

    @Test
    fun onlyPublicHttpsRootsAndRoutableAnswersAreAccepted() {
        listOf(
            "http://127.0.0.1:8080", "https://127.0.0.1", "https://[::1]", "https://intranet.local",
            "https://a.example:8443", "https://bad..example", "https://a.example/?signature=s",
            "https://user@a.example", "https://a.example/path", "https://a.example/#frag",
        ).forEach { assertNull(httpsRoot(it)) }
        assertEquals("https://a.example", httpsRoot("https://A.example:443/"))
        assertFalse(publicAddress(byteArrayOf(100, 64, 1, 2)))
        assertFalse(publicAddress(byteArrayOf(10, 0, 0, 1)))
        assertFalse(publicAddress(ByteArray(16).apply { this[0] = 0xfc.toByte() }))
        assertFalse(publicAddress(ByteArray(16).apply { this[10] = -1; this[11] = -1; this[12] = 127 }))
        assertTrue(publicAddress(byteArrayOf(8, 8, 8, 8)))
    }
}
