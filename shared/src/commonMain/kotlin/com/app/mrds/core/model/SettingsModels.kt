package com.app.mrds.core.model

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

/** Theme seed colours: 松绿 (default), 海蓝, 陶土, 茜粉, 琥珀, 藤紫. */
enum class ThemeAccent {
    GREEN,
    BLUE,
    CLAY,
    ROSE,
    AMBER,
    VIOLET,
}

/** HCT palette style applied to ThemeAccent seeds (standard contrast 0.0 only). */
enum class PaletteStyle {
    TONAL_SPOT,
    VIBRANT,
    RAINBOW,
    NEUTRAL,
    EXPRESSIVE,
}

enum class FeedCardMode {
    COMPACT,
    LARGE,
}

enum class AnchorRestoreMode {
    BANNER,
    AUTO_OFFLINE_AND_HISTORY,
}

enum class VideoResumeMode {
    ASK_WITH_RESTART_HINT,
    AUTO_WITH_RESTART_HINT,
    ALWAYS_RESTART,
}

enum class PreferredVideoQuality {
    H264,
    H265,
}

enum class NetworkTransport {
    OFFLINE,
    WIFI,
    CELLULAR,
    OTHER,
}

data class NetworkStatus(
    val connected: Boolean,
    val transport: NetworkTransport,
    val generation: Long,
)

data class NetworkMetrics(
    val requests: Long = 0,
    val hits: Long = 0,
    val staleHits: Long = 0,
    val joined: Long = 0,
    val discoveryMs: Long? = null,
    val retries: Long = 0,
    val lastFailure: String? = null,
    val lastPageMs: Long? = null,
)

data class RouteHealth(
    val hostLabel: String,
    val healthy: Boolean,
    val latencyMs: Long?,
    val error: String? = null,
    val active: Boolean = false,
)

data class AppPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accent: ThemeAccent = ThemeAccent.GREEN,
    val paletteStyle: PaletteStyle = PaletteStyle.TONAL_SPOT,
    val amoledBlack: Boolean = false,
    val dynamicColor: Boolean = true,
    val detailCoverDynamicColor: Boolean = true,
    val floatingNavBar: Boolean = false,
    val feedCardMode: FeedCardMode = FeedCardMode.COMPACT,
    val bodyTextSizeSp: Int = 16,
    val maxLineWidthDp: Int = 640,
    val anchorRestoreMode: AnchorRestoreMode = AnchorRestoreMode.BANNER,
    val tallImageDoubleTapScale: Float = 2.5f,
    val videoResumeMode: VideoResumeMode = VideoResumeMode.ASK_WITH_RESTART_HINT,
    val preferredVideoQuality: PreferredVideoQuality = PreferredVideoQuality.H264,
    val wifiOnlyDownloads: Boolean = false,
    val maxParallelDownloads: Int = 2,
    val minFreeStorageMb: Int = 512,
    val autoReconcileOnStart: Boolean = true,
    val recentSearches: List<String> = emptyList(),
)
