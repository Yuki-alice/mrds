package com.app.mrds.feature.feed.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal sealed interface FeedNavKey : NavKey

// Keep the serialized name used by back stacks saved before the package move.
@Serializable
@SerialName("com.app.mrds.FeedRoute")
internal data object FeedRoute : FeedNavKey
