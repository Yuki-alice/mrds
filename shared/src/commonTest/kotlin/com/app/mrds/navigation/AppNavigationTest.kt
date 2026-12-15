package com.app.mrds.navigation

import androidx.navigation3.runtime.NavKey
import com.app.mrds.feature.detail.navigation.DownloadedMediaRoute
import com.app.mrds.feature.detail.navigation.PostDetailRoute
import com.app.mrds.feature.download.navigation.DownloadRoute
import com.app.mrds.feature.feed.navigation.FeedRoute
import com.app.mrds.feature.feed.navigation.TopicKind
import com.app.mrds.feature.feed.navigation.TopicListRoute
import com.app.mrds.feature.profile.navigation.FavoritesRoute
import com.app.mrds.feature.profile.navigation.HistoryRoute
import com.app.mrds.feature.profile.navigation.ProfileRoute
import com.app.mrds.feature.profile.navigation.WatchLaterRoute
import com.app.mrds.feature.search.navigation.SearchRoute
import com.app.mrds.feature.settings.navigation.SettingsRoute
import com.app.mrds.feature.settings.navigation.SettingsSection
import kotlinx.serialization.PolymorphicSerializer
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

class AppNavigationTest {
    private val json = Json { serializersModule = AppNavSerializers }
    private val keySerializer = PolymorphicSerializer(NavKey::class)

    @Test
    fun feedRoutePreservesSavedWireName() {
        val encoded = json.encodeToString(keySerializer, FeedRoute)
        assertEquals("""{"type":"com.app.mrds.FeedRoute"}""", encoded)
        assertEquals(FeedRoute, json.decodeFromString(keySerializer, encoded))
    }

    @Test
    fun allNavigationKeysRoundTripPolymorphically() {
        val keys: List<NavKey> = listOf(
            FeedRoute,
            TopicListRoute(TopicKind.CATEGORY, "hot", "热门"),
            SearchRoute(initialQuery = "测试"),
            PostDetailRoute(postId = "8316", initialTitle = "标题", initialCoverUrl = null, openComments = true),
            DownloadedMediaRoute(postId = "8316", mediaId = "v1", isVideo = true),
            DownloadRoute,
            ProfileRoute,
            FavoritesRoute,
            WatchLaterRoute,
            HistoryRoute,
            SettingsRoute(SettingsSection.NETWORK),
        )
        keys.forEach { key ->
            val encoded = json.encodeToString(keySerializer, key)
            val decoded = json.decodeFromString(keySerializer, encoded)
            assertEquals(key, decoded)
        }
    }
}
