package com.app.mrds.feature.feed.di

import com.app.mrds.feature.feed.presentation.FeedViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

internal val feedModule = module {
    viewModel {
        FeedViewModel(
            contentRepository = get(),
            preferencesRepository = get(),
            networkDiagnosticsRepository = get(),
            downloadRepository = get(),
            libraryRepository = get(),
        )
    }
}
