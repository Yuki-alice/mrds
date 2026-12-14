package com.app.mrds.feature.profile.di

import com.app.mrds.feature.profile.presentation.ProfileViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

internal val profileModule = module {
    viewModel {
        ProfileViewModel(libraryRepository = get())
    }
}
