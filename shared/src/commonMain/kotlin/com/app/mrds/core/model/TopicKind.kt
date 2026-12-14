package com.app.mrds.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
@SerialName("com.app.mrds.feature.feed.navigation.TopicKind")
internal enum class TopicKind {
    CATEGORY,
    TAG,
    AUTHOR,
    ARCHIVE,
}
