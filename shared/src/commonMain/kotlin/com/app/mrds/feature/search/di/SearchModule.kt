package com.app.mrds.feature.search.di

import com.app.mrds.feature.search.presentation.SearchViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

internal val searchModule = module {
    viewModel { (initialQuery: String) ->
        SearchViewModel(
            contentRepository = get(),
            preferencesRepository = get(),
            initialQuery = initialQuery,
        )
    }
}
