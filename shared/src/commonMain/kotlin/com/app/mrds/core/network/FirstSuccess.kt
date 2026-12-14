package com.app.mrds.core.network

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.selects.select

/** Use an owner scope so a slow platform resolver cannot delay delivery of the winner. */
internal suspend fun <T : Any> CoroutineScope.firstSuccess(tasks: List<suspend () -> T?>): T? {
    val pending = tasks.map { task ->
        async {
            try {
                task()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
    }.toMutableList()
    try {
        while (pending.isNotEmpty()) {
            val (job, result) = select {
                pending.forEach { job -> job.onAwait { job to it } }
            }
            pending.remove(job)
            if (result != null) return result
        }
        return null
    } finally {
        pending.forEach { it.cancel() }
    }
}
