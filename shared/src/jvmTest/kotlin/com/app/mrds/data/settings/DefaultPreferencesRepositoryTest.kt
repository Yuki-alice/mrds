package com.app.mrds.data.settings

import androidx.room3.Room
import com.app.mrds.core.database.AppDatabase
import com.app.mrds.core.database.createAppDatabase
import com.app.mrds.core.model.FeedCardMode
import com.app.mrds.core.model.AppPreferences
import com.app.mrds.core.model.PaletteStyle
import com.app.mrds.core.model.ThemeAccent
import com.app.mrds.core.model.ThemeMode
import kotlinx.serialization.json.Json
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DefaultPreferencesRepositoryTest {
    @Test
    fun accentAndPaletteStyleRoundTripAndTolerateLegacyOrUnknownNames() {
        for (accent in ThemeAccent.entries) {
            for (style in PaletteStyle.entries) {
                val restored = AppPreferences(accent = accent, paletteStyle = style).toDto().toDomain()
                assertEquals(accent, restored.accent)
                assertEquals(style, restored.paletteStyle)
            }
        }
        assertEquals(PaletteStyle.TONAL_SPOT, AppPreferencesDto().toDomain().paletteStyle)
        assertEquals(PaletteStyle.TONAL_SPOT, AppPreferencesDto(paletteStyle = "HIGH_CONTRAST").toDomain().paletteStyle)
        assertEquals(PaletteStyle.TONAL_SPOT, AppPreferencesDto(paletteStyle = "CONTENT").toDomain().paletteStyle)
        val legacyJson = "{\"themeMode\":\"LIGHT\",\"accent\":\"BLUE\",\"warmPaperSurface\":true}"
        val legacy = Json { ignoreUnknownKeys = true }
            .decodeFromString(AppPreferencesDto.serializer(), legacyJson)
            .toDomain()
        assertEquals(ThemeAccent.BLUE, legacy.accent)
        assertEquals(PaletteStyle.TONAL_SPOT, legacy.paletteStyle)
    }

    @Test
    fun updatesAndPersistsPreferencesAndRecentSearches() = runBlocking {
        val dir = createTempDirectory("mrds-prefs-test").toFile()
        val db = createAppDatabase(
            Room.databaseBuilder<AppDatabase>(dir.resolve("prefs.db").absolutePath),
        )
        try {
            val repo = DefaultPreferencesRepository(db.appSettings())
            val initial = repo.getPreferencesStream().first()
            assertEquals(ThemeMode.SYSTEM, initial.themeMode)
            assertEquals(FeedCardMode.COMPACT, initial.feedCardMode)

            repo.updatePreferences {
                it.copy(
                    themeMode = ThemeMode.DARK,
                    amoledBlack = true,
                    floatingNavBar = true,
                    wifiOnlyDownloads = true,
                    maxParallelDownloads = 3,
                )
            }
            val updated = repo.getPreferences()
            assertEquals(ThemeMode.DARK, updated.themeMode)
            assertTrue(updated.amoledBlack)
            assertTrue(updated.floatingNavBar)
            assertTrue(updated.wifiOnlyDownloads)
            assertEquals(3, updated.maxParallelDownloads)

            repo.addRecentSearch("Alpha")
            repo.addRecentSearch("Beta")
            repo.addRecentSearch("Alpha")
            assertEquals(listOf("Alpha", "Beta"), repo.getPreferences().recentSearches)

            repo.removeRecentSearch("Beta")
            assertEquals(listOf("Alpha"), repo.getPreferences().recentSearches)

            repo.clearRecentSearches()
            assertEquals(emptyList(), repo.getPreferences().recentSearches)
        } finally {
            db.close()
            dir.deleteRecursively()
        }
    }
}
