package com.app.mrds.feature.download.presentation

import com.app.mrds.core.model.OfflineArchive

/** 下载中心的两个主视图：已下载的离线内容 / 进行中的下载任务。 */
internal enum class DownloadTopTab(val label: String) {
    DOWNLOADED("已下载"),
    ACTIVE("下载中"),
}

/** 已下载内容的类型筛选（对应定稿的 全部 / 整帖 / 视频 / 图片 四颗 chip）。 */
internal enum class DownloadedMediaFilter(val label: String) {
    ALL("全部"),
    POST("整帖"),
    VIDEO("视频"),
    IMAGE("图片");

    internal fun matches(post: OfflineArchive): Boolean = when (this) {
        ALL -> true
        POST -> post.isFullPost
        VIDEO -> !post.isFullPost && post.videoCount > 0
        IMAGE -> !post.isFullPost && post.imageCount > 0
    }
}

/** 一条已下载内容在列表里显示的类型标签。 */
internal enum class DownloadedItemType(val label: String) {
    POST("整帖"),
    VIDEO("视频"),
    IMAGE("图片"),
}

internal fun OfflineArchive.downloadedItemType(): DownloadedItemType = when {
    isFullPost -> DownloadedItemType.POST
    videoCount > 0 -> DownloadedItemType.VIDEO
    else -> DownloadedItemType.IMAGE
}

/** 已下载列表的排序方式。 */
internal enum class DownloadSort(val label: String) {
    RECENT("最近下载"),
    SIZE("文件大小"),
    TITLE("标题顺序"),
}
