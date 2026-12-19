package com.app.mrds.feature.feed.presentation

import androidx.compose.runtime.Immutable
import com.app.mrds.core.model.FeedCardMode
import com.app.mrds.core.ui.adaptive.WidthBucket
import com.app.mrds.core.ui.adaptive.WindowLayout

@Immutable
internal data class FeedLayout(
    val columns: Int,
    val horizontalPaddingDp: Int,
)

internal fun WindowLayout.toFeedLayout(
    cardMode: FeedCardMode,
    hasSideDetailOpen: Boolean = false,
): FeedLayout {
    if (hasSideDetailOpen) {
        return FeedLayout(columns = 1, horizontalPaddingDp = 8)
    }
    return when (widthBucket) {
        WidthBucket.COMPACT -> FeedLayout(columns = 1, horizontalPaddingDp = 0)
        WidthBucket.MEDIUM -> when (cardMode) {
            FeedCardMode.COMPACT -> FeedLayout(columns = 1, horizontalPaddingDp = 16)
            FeedCardMode.LARGE -> FeedLayout(columns = 2, horizontalPaddingDp = 16)
        }
        WidthBucket.EXPANDED -> FeedLayout(columns = 2, horizontalPaddingDp = 20)
        WidthBucket.LARGE -> FeedLayout(columns = 3, horizontalPaddingDp = 24)
    }
}
