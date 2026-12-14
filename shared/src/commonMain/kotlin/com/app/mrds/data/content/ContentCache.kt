package com.app.mrds.data.content

import com.app.mrds.core.network.NetworkMeter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.TimeSource

/** Parsed values only. A caller owns its wait, the repository owns the shared fetch. */
internal class ContentCache<T : Any>(
    private val scope: CoroutineScope,
    private val meter: NetworkMeter,
    private val capacity: Int,
    private val freshMs: Long,
    private val staleMs: Long,
    private val now: () -> Long = elapsedClock(),
) {
    private class Entry<T>(val value: T, val written: Long)
    private val values = linkedMapOf<String, Entry<T>>()
    private val flights = mutableMapOf<String, Deferred<T>>()
    private val mutex = Mutex()

    suspend fun get(key: String, force: Boolean = false, load: suspend () -> T): T {
        var stale: T? = null
        val flight = mutex.withLock {
            val entry = values.remove(key)
            if (entry != null) {
                val age = now() - entry.written
                if (age < freshMs + staleMs) {
                    values[key] = entry
                    if (!force) {
                        meter.hit(age >= freshMs)
                        if (age < freshMs) return entry.value
                        stale = entry.value
                    }
                }
            }
            flights[key]?.also { meter.joined() } ?: scope.async(start = CoroutineStart.LAZY) {
                try {
                    val value = load()
                    mutex.withLock {
                        values.remove(key)
                        values[key] = Entry(value, now())
                        if (values.size > capacity) values.remove(values.keys.first())
                    }
                    value
                } finally {
                    withContext(NonCancellable) { mutex.withLock { flights.remove(key) } }
                }
            }.also { flights[key] = it }
        }
        flight.start()
        return stale ?: flight.await()
    }
}

private fun elapsedClock(): () -> Long {
    val start = TimeSource.Monotonic.markNow()
    return { start.elapsedNow().inWholeMilliseconds }
}
