package com.app.mrds.feature.settings.presentation

import com.app.mrds.core.model.AppPreferences
import com.app.mrds.core.model.NetworkMetrics
import com.app.mrds.core.model.NetworkStatus
import com.app.mrds.core.model.NetworkTransport
import com.app.mrds.core.model.RouteHealth
import com.app.mrds.core.mvi.UiAction
import com.app.mrds.core.mvi.UiEffect
import com.app.mrds.core.mvi.UiState
import com.app.mrds.feature.settings.navigation.SettingsSection

internal data class SettingsUiState(
    val preferences: AppPreferences = AppPreferences(),
    val selectedSection: SettingsSection = SettingsSection.APPEARANCE,
    val showingDetailOnCompact: Boolean = false,
    val networkStatus: NetworkStatus = NetworkStatus(
        connected = true,
        transport = NetworkTransport.OTHER,
        generation = 0L,
    ),
    val metrics: NetworkMetrics = NetworkMetrics(),
    val routes: List<RouteHealth> = emptyList(),
    val isRefreshingRoutes: Boolean = false,
    val archiveBytes: Long = 0L,
    val archiveCount: Int = 0,
    val imageCacheBytes: Long = 0L,
    val isReconciling: Boolean = false,
) : UiState

internal sealed interface SettingsUiAction : UiAction {
    data class SelectSection(val section: SettingsSection, val openDetailOnCompact: Boolean = true) : SettingsUiAction
    data object BackFromCompactDetail : SettingsUiAction
    data object NavigateBack : SettingsUiAction
    data class UpdatePrefs(val transform: (AppPreferences) -> AppPreferences) : SettingsUiAction
    data object RefreshRoutes : SettingsUiAction
    data object ClearImageCache : SettingsUiAction
    data object ReconcileArchives : SettingsUiAction
}

internal sealed interface SettingsUiEffect : UiEffect {
    data object Back : SettingsUiEffect
    data class ShowMessage(val message: String) : SettingsUiEffect
}
