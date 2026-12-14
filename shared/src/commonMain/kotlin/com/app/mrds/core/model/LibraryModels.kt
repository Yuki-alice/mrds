package com.app.mrds.core.model

import kotlin.time.Instant

data class LibraryPost(
    val postId: String,
    val title: String,
    val author: String?,
    val coverUrl: String?,
    val categories: List<String>,
    val favoriteAt: Instant?,
    val watchLaterAt: Instant?,
    val lastOpenedAt: Instant?,
    val updatedAt: Instant,
) {
    val isFavorite: Boolean
        get() = favoriteAt != null

    val isWatchLater: Boolean
        get() = watchLaterAt != null

    val hasHistory: Boolean
        get() = lastOpenedAt != null
}

data class ReadingAnchor(
    val postId: String,
    val blockId: String,
    val offsetFraction: Float,
    val updatedAt: Instant,
)

data class PlaybackCheckpoint(
    val postId: String,
    val mediaId: String,
    val positionMs: Long,
    val playWhenReady: Boolean,
)
