package com.app.mrds.feature.profile.presentation

import com.app.mrds.core.model.LibraryPost
import com.app.mrds.core.mvi.UiAction
import com.app.mrds.core.mvi.UiEffect
import com.app.mrds.core.mvi.UiState

/** 「我的」宽屏目录里的三个内容分区，也是手机逐级进入的三个二级页。 */
internal enum class ProfileShelf(val label: String) {
    FAVORITES("我的收藏"),
    WATCH_LATER("稍后看"),
    HISTORY("浏览历史"),
}

internal data class ProfileUiState(
    val favorites: List<LibraryPost> = emptyList(),
    val watchLater: List<LibraryPost> = emptyList(),
    val history: List<LibraryPost> = emptyList(),
    /** 宽屏「我的」右侧就地显示的内容；设计默认显示浏览历史。 */
    val selectedShelf: ProfileShelf = ProfileShelf.HISTORY,
) : UiState

internal sealed interface ProfileUiAction : UiAction {
    data class SelectShelf(val shelf: ProfileShelf) : ProfileUiAction
    data object OpenFavorites : ProfileUiAction
    data object OpenWatchLater : ProfileUiAction
    data object OpenHistory : ProfileUiAction
    data object OpenSettings : ProfileUiAction
    data object OpenDownloads : ProfileUiAction
    data class OpenPost(val post: LibraryPost) : ProfileUiAction
}

internal sealed interface ProfileUiEffect : UiEffect {
    data object NavigateToFavorites : ProfileUiEffect
    data object NavigateToWatchLater : ProfileUiEffect
    data object NavigateToHistory : ProfileUiEffect
    data object NavigateToSettings : ProfileUiEffect
    data object NavigateToDownloads : ProfileUiEffect
    data class NavigateToDetail(
        val postId: String,
        val title: String,
        val coverUrl: String?,
    ) : ProfileUiEffect
}
