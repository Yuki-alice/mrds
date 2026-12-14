package com.app.mrds.feature.profile.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

internal sealed interface ProfileNavKey : NavKey

@Serializable
@SerialName("com.app.mrds.ProfileRoute")
internal data object ProfileRoute : ProfileNavKey

@Serializable
@SerialName("com.app.mrds.FavoritesRoute")
internal data object FavoritesRoute : ProfileNavKey

@Serializable
@SerialName("com.app.mrds.WatchLaterRoute")
internal data object WatchLaterRoute : ProfileNavKey

@Serializable
@SerialName("com.app.mrds.HistoryRoute")
internal data object HistoryRoute : ProfileNavKey

internal val ProfileNavSerializers = SerializersModule {
    polymorphic(NavKey::class) {
        subclass(ProfileRoute::class)
        subclass(FavoritesRoute::class)
        subclass(WatchLaterRoute::class)
        subclass(HistoryRoute::class)
    }
}
