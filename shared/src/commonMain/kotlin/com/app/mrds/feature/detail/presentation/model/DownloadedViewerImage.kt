package com.app.mrds.feature.detail.presentation.model

/** 离线查看器里的一张本地图片（相对归档的绝对路径 + 原 mediaId）。 */
internal data class DownloadedViewerImage(
    val mediaId: String,
    val absolutePath: String,
)
