package com.app.mrds.feature.feed.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

internal sealed interface FeedNavKey : NavKey

@Serializable
@SerialName("com.app.mrds.FeedRoute")
internal data object FeedRoute : FeedNavKey

@Serializable
internal enum class TopicKind {
    CATEGORY,
    TAG,
    AUTHOR,
    ARCHIVE,
}

@Serializable
@SerialName("com.app.mrds.TopicListRoute")
internal data class TopicListRoute(
    val kind: TopicKind,
    val slug: String,
    val title: String,
) : FeedNavKey

internal val FeedNavSerializers = SerializersModule {
    polymorphic(NavKey::class) {
        subclass(FeedRoute::class)
        subclass(TopicListRoute::class)
    }
}
