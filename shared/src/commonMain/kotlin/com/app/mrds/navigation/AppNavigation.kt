package com.app.mrds.navigation

import androidx.compose.runtime.Composable
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import androidx.savedstate.serialization.SavedStateConfiguration
import com.app.mrds.feature.feed.navigation.FeedNavKey
import com.app.mrds.feature.feed.navigation.FeedRoute
import com.app.mrds.feature.feed.presentation.FeedScreen
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic

@OptIn(ExperimentalSerializationApi::class)
internal val navigationConfiguration = SavedStateConfiguration {
    serializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclassesOfSealed<FeedNavKey>()
        }
    }
}

@Composable
internal fun AppNavigation() {
    val backStack = rememberNavBackStack(navigationConfiguration, FeedRoute)
    NavDisplay(
        backStack = backStack,
        entryProvider = entryProvider {
            entry<FeedRoute> { FeedScreen() }
        },
    )
}
