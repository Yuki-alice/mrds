package com.app.mrds.navigation

import androidx.navigation3.runtime.NavKey
import com.app.mrds.feature.feed.navigation.FeedRoute
import kotlinx.serialization.ExperimentalSerializationApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class AppNavigationTest {
    @OptIn(ExperimentalSerializationApi::class)
    @Test
    fun feedRouteKeepsItsSavedBackStackName() {
        val serializers = navigationConfiguration.serializersModule
        val savedName = "com.app.mrds.FeedRoute"
        val writer = assertNotNull(serializers.getPolymorphic(NavKey::class, FeedRoute))
        val reader = assertNotNull(serializers.getPolymorphic(NavKey::class, savedName))

        assertEquals(savedName, writer.descriptor.serialName)
        assertEquals(FeedRoute.serializer().descriptor, reader.descriptor)
    }
}
