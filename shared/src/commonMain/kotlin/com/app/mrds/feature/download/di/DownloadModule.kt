package com.app.mrds.feature.download.di

import com.app.mrds.feature.download.presentation.DownloadViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

internal val downloadModule = module {
    viewModel {
        DownloadViewModel(
            downloadRepository = get(),
        )
    }
}
