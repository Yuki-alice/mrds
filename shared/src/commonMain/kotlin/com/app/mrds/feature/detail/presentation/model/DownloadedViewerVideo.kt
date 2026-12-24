package com.app.mrds.feature.detail.presentation.model

/** 离线查看器里的一段本地视频（原 block 顺序 + 本地文件路径）。 */
internal data class DownloadedViewerVideo(
    val mediaId: String,
    val absolutePath: String,
    val playbackUri: String? = null,
)
