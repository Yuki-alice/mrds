package com.app.mrds.feature.feed.presentation

import androidx.compose.runtime.Immutable
import com.app.mrds.core.model.FeedCardMode
import com.app.mrds.core.ui.adaptive.DetailSplitMode
import com.app.mrds.core.ui.adaptive.WindowLayout
import com.app.mrds.core.ui.adaptive.WidthBucket

/** 首页列表的版式 —— 由窗口真实宽度、分栏状态与卡片偏好统一推导，页面不再自行判断阈值。 */
internal enum class FeedArrangement {
    /** 手机 · 大图网格：首帖跨两列，其余双列。 */
    PHONE_GRID,

    /** 手机 · 单列紧凑列表。 */
    PHONE_LIST,

    /** 宽屏 · 封面网格（列数 = WindowLayout.feedGridColumns，1360dp 为 4 列）。 */
    WIDE_GRID,

    /** 宽屏 · 单列长行（紧凑 3:2 缩略图、标题下方统一 meta）。 */
    WIDE_LIST,

    /** 分栏 DUO · 584dp 左栏的双列封面网格。 */
    SPLIT_DUO,

    /** 分栏 COLUMN · 374dp 左栏的单列缩略图列表。 */
    SPLIT_COLUMN,
}

internal val FeedArrangement.isPhone: Boolean
    get() = this == FeedArrangement.PHONE_GRID || this == FeedArrangement.PHONE_LIST

internal val FeedArrangement.isGrid: Boolean
    get() = this == FeedArrangement.PHONE_GRID ||
        this == FeedArrangement.WIDE_GRID ||
        this == FeedArrangement.SPLIT_DUO

internal val FeedArrangement.inPane: Boolean
    get() = this == FeedArrangement.SPLIT_DUO || this == FeedArrangement.SPLIT_COLUMN

@Immutable
internal data class FeedLayout(
    val arrangement: FeedArrangement = FeedArrangement.WIDE_GRID,
    /** 网格列数（WIDE_GRID = WindowLayout.feedGridColumns；SPLIT_DUO / PHONE_GRID = 2；列表 = 1）。 */
    val columns: Int = 4,
    /** 列表 / 网格内容的左右留白（按样稿的 1190 / 978 / 584 / 374 容器换算）。 */
    val horizontalPaddingDp: Int = 44,
    /** 宽屏 mastline / tabs 的左右留白（始终与 1190 的宽屏容器对齐）。 */
    val headerHorizontalPaddingDp: Int = 44,
    /** 分栏时左侧列表的内嵌形态（矮 mastline、窄切换按钮）。 */
    val inPane: Boolean = false,
    /** 宽屏页头（含分栏左栏）而非手机页头。 */
    val wideToolbar: Boolean = true,
    /** 相连的视图切换组（宽屏 / 手机均显示；保留字段给既有调用方）。 */
    val showViewGroup: Boolean = true,
) {
    val isPhone: Boolean get() = arrangement.isPhone
    val isGrid: Boolean get() = arrangement.isGrid
    val isDuo: Boolean get() = arrangement == FeedArrangement.SPLIT_DUO
}

internal fun WindowLayout.toFeedLayout(
    cardMode: FeedCardMode,
    hasSideDetailOpen: Boolean = false,
): FeedLayout {
    if (hasSideDetailOpen) {
        if (splitFor(cardMode) == DetailSplitMode.DUO) {
            return FeedLayout(
                arrangement = FeedArrangement.SPLIT_DUO,
                columns = 2,
                horizontalPaddingDp = 22,
                headerHorizontalPaddingDp = 22,
                inPane = true,
            )
        }
        if (detailSplit != DetailSplitMode.NONE) {
            return FeedLayout(
                arrangement = FeedArrangement.SPLIT_COLUMN,
                columns = 1,
                horizontalPaddingDp = 0,
                headerHorizontalPaddingDp = 0,
                inPane = true,
            )
        }
    }
    if (widthBucket == WidthBucket.COMPACT) {
        return if (cardMode == FeedCardMode.LARGE) {
            FeedLayout(
                arrangement = FeedArrangement.PHONE_GRID,
                columns = phoneGridColumns,
                horizontalPaddingDp = 16,
                headerHorizontalPaddingDp = 20,
                wideToolbar = false,
                showViewGroup = false,
            )
        } else {
            FeedLayout(
                arrangement = FeedArrangement.PHONE_LIST,
                columns = 1,
                horizontalPaddingDp = 18,
                headerHorizontalPaddingDp = 20,
                wideToolbar = false,
                showViewGroup = false,
            )
        }
    }
    val headerPadding = ((contentWidthDp - 1190) / 2).coerceAtLeast(44)
    return if (cardMode == FeedCardMode.LARGE) {
        FeedLayout(
            arrangement = FeedArrangement.WIDE_GRID,
            columns = feedGridColumns,
            horizontalPaddingDp = headerPadding,
            headerHorizontalPaddingDp = headerPadding,
        )
    } else {
        FeedLayout(
            arrangement = FeedArrangement.WIDE_LIST,
            columns = 1,
            horizontalPaddingDp = ((contentWidthDp - 978) / 2).coerceAtLeast(44),
            headerHorizontalPaddingDp = headerPadding,
        )
    }
}
