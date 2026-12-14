package com.app.mrds.core.network

import com.app.mrds.core.model.NetworkMetrics
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Aggregate counters only. No URLs, search terms, headers, response bodies or exception messages. */
internal class NetworkMeter {
    private val counters = MutableStateFlow(NetworkMetrics())
    val metricsStream = counters.asStateFlow()

    fun request() = counters.update { it.copy(requests = it.requests + 1) }
    fun hit(stale: Boolean) = counters.update {
        it.copy(hits = it.hits + 1, staleHits = it.staleHits + if (stale) 1 else 0)
    }
    fun joined() = counters.update { it.copy(joined = it.joined + 1) }
    fun page(ms: Long) = counters.update { it.copy(lastPageMs = ms) }
    fun failure(reason: String) = counters.update { it.copy(lastFailure = reason) }
    fun retry() = counters.update { it.copy(retries = it.retries + 1) }
    fun discovery(ms: Long) = counters.update { it.copy(discoveryMs = ms) }
}
