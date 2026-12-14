package com.app.mrds.core.network

/** One instance per network and purpose. The transport serializes updates. */
internal class RouteTracker(origins: List<String>) {
    data class Status(
        val origin: String,
        val latencyMs: Long? = null,
        val lastSuccessMs: Long? = null,
        val failures: Int = 0,
        val retryAtMs: Long = 0,
        val error: String? = null,
        val active: Boolean = false,
    )

    private val states = origins.distinct().associateWith { Status(it) }.toMutableMap()
    private var active: String? = null

    init {
        require(states.isNotEmpty())
    }

    fun snapshot(): List<Status> = states.values.map { it.copy(active = it.origin == active) }

    fun networkChanged() {
        active = null
        for (origin in states.keys) states[origin] = Status(origin)
    }

    fun record(origin: String, nowMs: Long, latencyMs: Long, success: Boolean, error: String? = null) {
        val old = states.getValue(origin)
        states[origin] = if (success) {
            val average = old.latencyMs?.let { (it * 3 + latencyMs) / 4 } ?: latencyMs
            Status(origin, average, nowMs)
        } else {
            if (active == origin) active = null
            val cooldown = 5_000L shl old.failures.coerceAtMost(4)
            old.copy(failures = old.failures + 1, retryAtMs = nowMs + cooldown, error = error)
        }
    }

    fun select(nowMs: Long, excluded: String? = null, verifiedOnly: Boolean = false): String? {
        val available = states.values.filter {
            it.origin != excluded && it.retryAtMs <= nowMs &&
                (!verifiedOnly || (it.lastSuccessMs != null && it.failures == 0))
        }
        val best = available.minByOrNull { it.latencyMs ?: Long.MAX_VALUE } ?: return null
        val current = available.firstOrNull { it.origin == active }
        // Keep a healthy connection unless an alternative is at least 20% faster.
        val keep = current?.latencyMs?.let { (best.latencyMs ?: Long.MAX_VALUE) > it * 4 / 5 } == true
        return (if (keep) current.origin else best.origin).also { active = it }
    }
}
