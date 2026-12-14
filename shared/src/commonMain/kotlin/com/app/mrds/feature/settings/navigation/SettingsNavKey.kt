package com.app.mrds.feature.settings.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

internal sealed interface SettingsNavKey : NavKey

@Serializable
internal enum class SettingsSection(val label: String) {
    APPEARANCE("外观与交互"),
    READING("阅读"),
    PLAYBACK("播放"),
    NETWORK("网络"),
    DOWNLOAD("下载"),
    STORAGE("数据与存储"),
    ABOUT("关于"),
}

@Serializable
@SerialName("com.app.mrds.SettingsRoute")
internal data class SettingsRoute(
    val initialSection: SettingsSection = SettingsSection.APPEARANCE,
) : SettingsNavKey

internal val SettingsNavSerializers = SerializersModule {
    polymorphic(NavKey::class) {
        subclass(SettingsRoute::class)
    }
}
