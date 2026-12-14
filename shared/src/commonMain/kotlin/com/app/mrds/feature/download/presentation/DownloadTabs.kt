package com.app.mrds.feature.download.presentation

internal enum class DownloadTopTab(val label: String) {
    DOWNLOADED("已下载"),
    ACTIVE("下载中"),
}

internal enum class DownloadedMediaFilter(val label: String) {
    POST("整帖"),
    VIDEO("视频"),
    IMAGE("图片"),
}
