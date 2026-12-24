package com.app.mrds.core.domain

/**
 * Platform override for turning an archived local video file path into a URI playable by the platform player.
 * Returns null to fall back to the default `file://` URI (e.g. AVPlayer cannot open local file:// m3u8 directly).
 */
fun interface LocalPlaybackUriResolver {
    fun overrideLocalVideoUri(absolutePath: String, isHls: Boolean): String?
}
