package com.app.mrds.core.media

import org.openani.mediamp.MediampPlayer
import org.openani.mediamp.mpv.MPVHandle

/** Extract and System.load MediaMP's bundled libmpv/FFmpeg off the UI thread (idempotent in MediaMP). */
internal actual fun prewarmMediaPlayerRuntimeBlocking() {
    runCatching {
        val loaderClass = Class.forName("org.openani.mediamp.mpv.LibraryLoader")
        val instance = loaderClass.getField("INSTANCE").get(null)
        loaderClass.getMethod("loadLibraries", Any::class.java).invoke(instance, null)
    }
}

internal actual fun configureMediaPlayerNetworkTimeout(player: MediampPlayer) {
    val handle = runCatching { player.impl as? MPVHandle }.getOrNull() ?: return
    // Bound stalled HLS segment/connection reads (mpv default network-timeout is 60s).
    runCatching { handle.setPropertyString("network-timeout", "15") }
    // Media CDNs reject HTTP keep-alive reuse with 400 Bad Request; open each segment on a fresh connection.
    runCatching {
        handle.setPropertyString(
            "demuxer-lavf-o",
            withHttpPersistentDisabled(handle.getPropertyString("demuxer-lavf-o")),
        )
    }
}
