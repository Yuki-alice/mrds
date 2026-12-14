package com.app.mrds.feature.search.di

import com.app.mrds.core.model.TopicKind
import com.app.mrds.feature.search.presentation.SearchViewModel
import com.app.mrds.feature.search.presentation.TopicListViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

internal val searchModule = module {
    viewModel { (kind: TopicKind, slug: String) -> TopicListViewModel(get(), kind, slug) }
    viewModel { (initialQuery: String) ->
        SearchViewModel(
            contentRepository = get(),
            preferencesRepository = get(),
            initialQuery = initialQuery,
        )
    }
}
