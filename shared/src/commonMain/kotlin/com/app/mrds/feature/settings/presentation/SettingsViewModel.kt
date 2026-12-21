package com.app.mrds.feature.settings.presentation

import androidx.lifecycle.viewModelScope
import com.app.mrds.core.domain.DownloadRepository
import com.app.mrds.core.domain.NetworkDiagnosticsRepository
import com.app.mrds.core.domain.PreferencesRepository
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.mvi.BaseViewModel
import com.app.mrds.feature.settings.navigation.SettingsSection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class SettingsViewModel(
    private val preferencesRepository: PreferencesRepository,
    private val networkDiagnosticsRepository: NetworkDiagnosticsRepository,
    private val downloadRepository: DownloadRepository,
    private val imageLoader: ArticleImageLoader,
    initialSection: SettingsSection = SettingsSection.APPEARANCE,
) : BaseViewModel<SettingsUiAction, SettingsUiState, SettingsUiEffect>(
    SettingsUiState(selectedSection = initialSection),
) {
    init {
        viewModelScope.launch {
            preferencesRepository.getPreferencesStream().collect { prefs ->
                updateState { copy(preferences = prefs) }
            }
        }
        viewModelScope.launch {
            networkDiagnosticsRepository.getNetworkStatusStream().collect { status ->
                updateState { copy(networkStatus = status) }
            }
        }
        viewModelScope.launch {
            downloadRepository.getArchivesStream().collect { archives ->
                updateState {
                    copy(
                        archiveCount = archives.size,
                        archiveBytes = archives.sumOf { it.totalBytes },
                    )
                }
            }
        }
        refreshStorageMetrics()
        viewModelScope.launch {
            networkDiagnosticsRepository.getMetricsStream().collect { metrics ->
                val routes = networkDiagnosticsRepository.getRouteHealth()
                updateState { copy(metrics = metrics, routes = routes) }
            }
        }
    }

    override fun onAction(action: SettingsUiAction) {
        when (action) {
            is SettingsUiAction.SelectSection -> {
                updateState {
                    copy(
                        selectedSection = action.section,
                        showingDetailOnCompact = action.openDetailOnCompact,
                    )
                }
                if (action.section == SettingsSection.STORAGE) refreshStorageMetrics()
            }
            SettingsUiAction.BackFromCompactDetail -> updateState {
                copy(showingDetailOnCompact = false)
            }
            SettingsUiAction.NavigateBack -> sendEffect(SettingsUiEffect.Back)
            is SettingsUiAction.UpdatePrefs -> launchGuarded(onError = ::emitError) {
                preferencesRepository.updatePreferences(action.transform)
            }
            SettingsUiAction.RefreshRoutes -> refreshRoutes()
            SettingsUiAction.ClearImageCache -> clearImageCache()
            SettingsUiAction.ReconcileArchives -> reconcileArchives()
        }
    }

    private fun refreshRoutes() {
        launchGuarded(
            onStart = { updateState { copy(isRefreshingRoutes = true) } },
            onError = {
                updateState { copy(isRefreshingRoutes = false) }
                emitError(it)
            },
            onComplete = { updateState { copy(isRefreshingRoutes = false) } },
        ) {
            val health = networkDiagnosticsRepository.refreshRoutes()
            updateState { copy(routes = health) }
            sendEffect(SettingsUiEffect.ShowMessage("已刷新站点线路状态"))
        }
    }

    private fun refreshStorageMetrics() {
        viewModelScope.launch {
            val cacheBytes = withContext(Dispatchers.IO) {
                runCatching { imageLoader.coil.diskCache?.size ?: 0L }.getOrDefault(0L)
            }
            updateState { copy(imageCacheBytes = cacheBytes) }
        }
    }

    private fun clearImageCache() {
        launchGuarded(onError = ::emitError) {
            withContext(Dispatchers.IO) {
                imageLoader.coil.diskCache?.clear()
                imageLoader.coil.memoryCache?.clear()
            }
            refreshStorageMetrics()
            sendEffect(SettingsUiEffect.ShowMessage("已清理图片临时缓存"))
        }
    }

    private fun reconcileArchives() {
        launchGuarded(
            onStart = { updateState { copy(isReconciling = true) } },
            onError = {
                updateState { copy(isReconciling = false) }
                emitError(it)
            },
            onComplete = { updateState { copy(isReconciling = false) } },
        ) {
            val report = downloadRepository.reconcileArchives()
            val issues = report.missingPostIds.size + report.needsRepairPostIds.size
            sendEffect(
                SettingsUiEffect.ShowMessage(
                    "归档校验完成：已检查 ${report.checkedCount} 项，正常 ${report.completeCount} 项，异常 $issues 项",
                ),
            )
        }
    }
}
