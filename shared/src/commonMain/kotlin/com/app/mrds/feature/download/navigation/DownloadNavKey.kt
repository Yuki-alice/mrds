package com.app.mrds.feature.download.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

internal sealed interface DownloadNavKey : NavKey

@Serializable
@SerialName("com.app.mrds.DownloadRoute")
internal data object DownloadRoute : DownloadNavKey

internal val DownloadNavSerializers = SerializersModule {
    polymorphic(NavKey::class) {
        subclass(DownloadRoute::class)
    }
}
