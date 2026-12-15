package com.app.mrds.feature.detail.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

internal sealed interface DetailNavKey : NavKey

@Serializable
@SerialName("com.app.mrds.PostDetailRoute")
internal data class PostDetailRoute(
    val postId: String,
    val initialTitle: String = "",
    val initialCoverUrl: String? = null,
    val openComments: Boolean = false,
) : DetailNavKey {
    override fun toString(): String = "PostDetailRoute(postId=$postId)"
}

/** 从「下载 → 已下载」媒体列表直接打开本地图片/视频的查看器。 */
@Serializable
@SerialName("com.app.mrds.DownloadedMediaRoute")
internal data class DownloadedMediaRoute(
    val postId: String,
    val mediaId: String,
    val isVideo: Boolean,
) : DetailNavKey {
    override fun toString(): String = "DownloadedMediaRoute(postId=$postId, mediaId=$mediaId)"
}

internal val DetailNavSerializers = SerializersModule {
    polymorphic(NavKey::class) {
        subclass(PostDetailRoute::class)
        subclass(DownloadedMediaRoute::class)
    }
}
