package com.app.mrds.feature.feed.presentation

import androidx.compose.runtime.Immutable
import com.app.mrds.core.model.FeedCardMode
import com.app.mrds.core.ui.adaptive.MrdsWidthBucket
import com.app.mrds.core.ui.adaptive.MrdsWindowLayout

@Immutable
internal data class FeedLayout(
    val columns: Int,
    val horizontalPaddingDp: Int,
)

internal fun MrdsWindowLayout.toFeedLayout(
    cardMode: FeedCardMode,
    hasSideDetailOpen: Boolean = false,
): FeedLayout {
    if (hasSideDetailOpen) {
        return FeedLayout(columns = 1, horizontalPaddingDp = 8)
    }
    return when (widthBucket) {
        MrdsWidthBucket.COMPACT -> FeedLayout(columns = 1, horizontalPaddingDp = 0)
        MrdsWidthBucket.MEDIUM -> when (cardMode) {
            FeedCardMode.COMPACT -> FeedLayout(columns = 1, horizontalPaddingDp = 16)
            FeedCardMode.LARGE -> FeedLayout(columns = 2, horizontalPaddingDp = 16)
        }
        MrdsWidthBucket.EXPANDED -> FeedLayout(columns = 2, horizontalPaddingDp = 20)
        MrdsWidthBucket.LARGE -> FeedLayout(columns = 3, horizontalPaddingDp = 24)
    }
}
