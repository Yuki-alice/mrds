package com.app.mrds.feature.search.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

internal sealed interface SearchNavKey : NavKey

@Serializable
@SerialName("com.app.mrds.SearchRoute")
internal data class SearchRoute(
    val initialQuery: String = "",
) : SearchNavKey

internal val SearchNavSerializers = SerializersModule {
    polymorphic(NavKey::class) {
        subclass(SearchRoute::class)
    }
}
