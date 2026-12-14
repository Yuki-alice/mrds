package com.app.mrds.feature.settings.di

import com.app.mrds.feature.settings.navigation.SettingsSection
import com.app.mrds.feature.settings.presentation.SettingsViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

internal val settingsModule = module {
    viewModel { (initialSection: SettingsSection) ->
        SettingsViewModel(
            preferencesRepository = get(),
            networkDiagnosticsRepository = get(),
            downloadRepository = get(),
            imageLoader = get(),
            initialSection = initialSection,
        )
    }
}
