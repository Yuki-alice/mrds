package com.app.mrds.feature.detail.presentation

internal data class VideoPlaybackSession(
    val mediaId: String,
    val uri: String,
    val startPositionMs: Long,
    val showRestartHint: Boolean,
)

internal data class VideoResumePrompt(
    val mediaId: String,
    val uri: String,
    val savedPositionMs: Long,
)
