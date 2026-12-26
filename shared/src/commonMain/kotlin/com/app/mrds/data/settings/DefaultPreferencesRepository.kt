package com.app.mrds.data.settings

import com.app.mrds.core.database.AppSettingEntity
import com.app.mrds.core.database.AppSettingsDao
import com.app.mrds.core.domain.PreferencesRepository
import com.app.mrds.core.model.AnchorRestoreMode
import com.app.mrds.core.model.AppPreferences
import com.app.mrds.core.model.FeedCardMode
import com.app.mrds.core.model.PaletteStyle
import com.app.mrds.core.model.PreferredVideoQuality
import com.app.mrds.core.model.ThemeAccent
import com.app.mrds.core.model.ThemeMode
import com.app.mrds.core.model.VideoResumeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class AppPreferencesDto(
    val themeMode: String = ThemeMode.SYSTEM.name,
    val accent: String = ThemeAccent.GREEN.name,
    val paletteStyle: String = PaletteStyle.TONAL_SPOT.name,
    val amoledBlack: Boolean = false,
    val dynamicColor: Boolean = true,
    val detailCoverDynamicColor: Boolean = true,
    val floatingNavBar: Boolean = false,
    val feedCardMode: String = FeedCardMode.COMPACT.name,
    val bodyTextSizeSp: Int = 16,
    val maxLineWidthDp: Int = 640,
    val anchorRestoreMode: String = AnchorRestoreMode.BANNER.name,
    val tallImageDoubleTapScale: Float = 2.5f,
    val videoResumeMode: String = VideoResumeMode.ASK_WITH_RESTART_HINT.name,
    val preferredVideoQuality: String = PreferredVideoQuality.H264.name,
    val wifiOnlyDownloads: Boolean = false,
    val maxParallelDownloads: Int = 2,
    val minFreeStorageMb: Int = 512,
    val autoReconcileOnStart: Boolean = true,
    val recentSearches: List<String> = emptyList(),
)

internal fun AppPreferencesDto.toDomain(): AppPreferences = AppPreferences(
    themeMode = enumOrDefault(themeMode, ThemeMode.SYSTEM),
    accent = enumOrDefault(accent, ThemeAccent.GREEN),
    paletteStyle = enumOrDefault(paletteStyle, PaletteStyle.TONAL_SPOT),
    amoledBlack = amoledBlack,
    dynamicColor = dynamicColor,
    detailCoverDynamicColor = detailCoverDynamicColor,
    floatingNavBar = floatingNavBar,
    feedCardMode = enumOrDefault(feedCardMode, FeedCardMode.COMPACT),
    bodyTextSizeSp = bodyTextSizeSp.coerceIn(14, 24),
    maxLineWidthDp = maxLineWidthDp.coerceIn(560, 720),
    anchorRestoreMode = enumOrDefault(anchorRestoreMode, AnchorRestoreMode.BANNER),
    tallImageDoubleTapScale = tallImageDoubleTapScale.coerceIn(1.5f, 4.0f),
    videoResumeMode = enumOrDefault(videoResumeMode, VideoResumeMode.ASK_WITH_RESTART_HINT),
    preferredVideoQuality = enumOrDefault(preferredVideoQuality, PreferredVideoQuality.H264),
    wifiOnlyDownloads = wifiOnlyDownloads,
    maxParallelDownloads = maxParallelDownloads.coerceIn(1, 3),
    minFreeStorageMb = minFreeStorageMb.coerceIn(128, 4096),
    autoReconcileOnStart = autoReconcileOnStart,
    recentSearches = recentSearches.distinct().take(12),
)

internal fun AppPreferences.toDto(): AppPreferencesDto = AppPreferencesDto(
    themeMode = themeMode.name,
    accent = accent.name,
    paletteStyle = paletteStyle.name,
    amoledBlack = amoledBlack,
    dynamicColor = dynamicColor,
    detailCoverDynamicColor = detailCoverDynamicColor,
    floatingNavBar = floatingNavBar,
    feedCardMode = feedCardMode.name,
    bodyTextSizeSp = bodyTextSizeSp.coerceIn(14, 24),
    maxLineWidthDp = maxLineWidthDp.coerceIn(560, 720),
    anchorRestoreMode = anchorRestoreMode.name,
    tallImageDoubleTapScale = tallImageDoubleTapScale.coerceIn(1.5f, 4.0f),
    videoResumeMode = videoResumeMode.name,
    preferredVideoQuality = preferredVideoQuality.name,
    wifiOnlyDownloads = wifiOnlyDownloads,
    maxParallelDownloads = maxParallelDownloads.coerceIn(1, 3),
    minFreeStorageMb = minFreeStorageMb.coerceIn(128, 4096),
    autoReconcileOnStart = autoReconcileOnStart,
    recentSearches = recentSearches.distinct().take(12),
)

private inline fun <reified E : Enum<E>> enumOrDefault(raw: String, fallback: E): E =
    enumValues<E>().firstOrNull { it.name == raw } ?: fallback

internal class DefaultPreferencesRepository(
    private val dao: AppSettingsDao,
) : PreferencesRepository {
    private val mutex = Mutex()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override fun getPreferencesStream(): Flow<AppPreferences> =
        dao.observeAll().map { rows ->
            val raw = rows.firstOrNull { it.key == PREFS_KEY }?.value ?: return@map AppPreferences()
            runCatching { json.decodeFromString(AppPreferencesDto.serializer(), raw).toDomain() }
                .getOrDefault(AppPreferences())
        }

    override suspend fun getPreferences(): AppPreferences {
        val raw = dao.find(PREFS_KEY)?.value ?: return AppPreferences()
        return runCatching { json.decodeFromString(AppPreferencesDto.serializer(), raw).toDomain() }
            .getOrDefault(AppPreferences())
    }

    override suspend fun updatePreferences(transform: (AppPreferences) -> AppPreferences): Unit = mutex.withLock {
        val next = transform(getPreferences())
        dao.upsert(
            AppSettingEntity(
                key = PREFS_KEY,
                value = json.encodeToString(AppPreferencesDto.serializer(), next.toDto()),
            ),
        )
    }

    override suspend fun addRecentSearch(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        updatePreferences { prefs ->
            prefs.copy(recentSearches = (listOf(clean) + prefs.recentSearches.filterNot { it == clean }).take(12))
        }
    }

    override suspend fun removeRecentSearch(query: String) {
        updatePreferences { prefs ->
            prefs.copy(recentSearches = prefs.recentSearches.filterNot { it == query })
        }
    }

    override suspend fun clearRecentSearches() {
        updatePreferences { prefs -> prefs.copy(recentSearches = emptyList()) }
    }

    private companion object {
        const val PREFS_KEY = "app_preferences_v1"
    }
}
