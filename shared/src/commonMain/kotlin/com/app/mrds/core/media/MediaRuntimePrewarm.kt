package com.app.mrds.core.media

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.concurrent.Volatile
import org.openani.mediamp.MediampPlayer

/** Blocking platform work that prepares native video libraries; runs off the UI thread. */
internal expect fun prewarmMediaPlayerRuntimeBlocking()

/** Per-platform player network timeout before opening a stream. */
internal expect fun configureMediaPlayerNetworkTimeout(player: MediampPlayer)

/** Single-flight warm-up gate: followers suspend on the mutex without blocking the UI thread. */
internal class MediaRuntimeWarmUp(
    private val blockingWarmUp: () -> Unit,
) {
    private val mutex = Mutex()

    @Volatile
    var isReady: Boolean = false
        private set

    suspend fun warmUp() {
        if (isReady) return
        mutex.withLock {
            if (isReady) return
            withContext(Dispatchers.IO) { blockingWarmUp() }
            isReady = true
        }
    }
}

internal val MediaRuntimePrewarmer = MediaRuntimeWarmUp(::prewarmMediaPlayerRuntimeBlocking)
