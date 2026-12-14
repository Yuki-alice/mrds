package com.app.mrds.feature.detail.di

import com.app.mrds.feature.detail.presentation.DetailViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

internal val detailModule = module {
    viewModel { (postId: String, initialTitle: String, initialCoverUrl: String?, openComments: Boolean) ->
        DetailViewModel(
            contentRepository = get(),
            libraryRepository = get(),
            downloadRepository = get(),
            preferencesRepository = get(),
            clock = get(),
            postId = postId,
            initialTitle = initialTitle,
            initialCoverUrl = initialCoverUrl,
            openCommentsInitially = openComments,
        )
    }
}
