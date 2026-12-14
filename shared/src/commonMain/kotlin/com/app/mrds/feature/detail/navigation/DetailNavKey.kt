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

internal val DetailNavSerializers = SerializersModule {
    polymorphic(NavKey::class) {
        subclass(PostDetailRoute::class)
    }
}
