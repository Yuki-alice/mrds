package com.app.mrds.feature.feed.presentation

import androidx.compose.runtime.Immutable
import com.app.mrds.core.model.FeedCardMode
import com.app.mrds.core.ui.adaptive.DetailSplitMode
import com.app.mrds.core.ui.adaptive.WindowLayout
import com.app.mrds.core.ui.adaptive.WidthBucket

/** 首页列表的版式 —— 由窗口真实宽度、分栏状态与卡片偏好统一推导，页面不再自行判断阈值。 */
internal enum class FeedArrangement {
    /** 手机 · 大图网格：等宽双列，窄屏或大字号回退单列。 */
    PHONE_GRID,

    /** 手机 · 单列紧凑列表。 */
    PHONE_LIST,

    /** 宽屏 · 封面网格（列数 = WindowLayout.feedGridColumns，1360dp 为 4 列）。 */
    WIDE_GRID,

    /** 宽屏 · 单列长行（左侧宽幅封面、标题下方统一 meta）。 */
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
    /** 网格列数（WIDE_GRID = WindowLayout.feedGridColumns；SPLIT_DUO = 2；PHONE_GRID = 1 或 2；列表 = 1）。 */
    val columns: Int = 4,
    /** 列表 / 网格内容的左右留白（按样稿的 1190 / 978 / 584 / 374 容器换算）。 */
    val horizontalPaddingDp: Int = 44,
    /** 宽屏 mastline / tabs 的左右留白（始终与 1190 的宽屏容器对齐）。 */
    val headerHorizontalPaddingDp: Int = 44,
    /** 宽屏页头是否合并为单行：内容宽 ≥ 1024 才合，中屏（700/938）自动两行让频道完整换行。 */
    val inlineHeader: Boolean = false,
    /** 分栏时左侧列表的内嵌形态（两行页头）。 */
    val inPane: Boolean = false,
    /** 宽屏页头（含分栏左栏）而非手机页头。 */
    val wideToolbar: Boolean = true,
    /** 仅当切换能改变当前布局时显示入口。 */
    val showViewGroup: Boolean = true,
    val rowCoverWidthDp: Int = 0,
    val hasCategorySpace: Boolean = false,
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
                horizontalPaddingDp = 16,
                headerHorizontalPaddingDp = 22,
                inPane = true,
            )
        }
        if (detailSplit != DetailSplitMode.NONE) {
            return FeedLayout(
                arrangement = FeedArrangement.SPLIT_COLUMN,
                columns = 1,
                horizontalPaddingDp = 8,
                headerHorizontalPaddingDp = 20,
                inPane = true,
                showViewGroup = detailSplit == DetailSplitMode.DUO,
                rowCoverWidthDp = rowCoverWidth(DetailSplitMode.COLUMN.paneWidthDp - 32, fontScale),
            )
        }
    }
    if (widthBucket == WidthBucket.COMPACT) {
        return if (cardMode == FeedCardMode.LARGE) {
            FeedLayout(
                arrangement = FeedArrangement.PHONE_GRID,
                columns = phoneGridColumns,
                horizontalPaddingDp = 16,
                headerHorizontalPaddingDp = 18,
                wideToolbar = false,
            )
        } else {
            FeedLayout(
                arrangement = FeedArrangement.PHONE_LIST,
                columns = 1,
                horizontalPaddingDp = 12,
                rowCoverWidthDp = rowCoverWidth(contentWidthDp - 24, fontScale),
                headerHorizontalPaddingDp = 18,
                wideToolbar = false,
            )
        }
    }
    val headerPadding = ((contentWidthDp - 1190) / 2).coerceAtLeast(44)
    val inlineHeader = contentWidthDp >= FeedHeaderInlineMinContentWidthDp
    return if (cardMode == FeedCardMode.LARGE) {
        FeedLayout(
            arrangement = FeedArrangement.WIDE_GRID,
            columns = feedGridColumns,
            horizontalPaddingDp = headerPadding,
            headerHorizontalPaddingDp = headerPadding,
            inlineHeader = inlineHeader,
        )
    } else {
        val listPadding = ((contentWidthDp - 978) / 2).coerceAtLeast(44)
        val available = contentWidthDp - 2 * listPadding
        val coverWidth = rowCoverWidth(available, fontScale)
        FeedLayout(
            arrangement = FeedArrangement.WIDE_LIST,
            columns = 1,
            horizontalPaddingDp = listPadding,
            rowCoverWidthDp = coverWidth,
            hasCategorySpace = available - coverWidth - 20 >= 320 * fontScale,
            headerHorizontalPaddingDp = headerPadding,
            inlineHeader = inlineHeader,
        )
    }
}

/** 宽屏页头单行合并的内容宽门槛（扣掉导航轨后的可用宽）。 */
internal const val FeedHeaderInlineMinContentWidthDp = 1024

// 小屏或大字号时略缩小左侧图片，给两行标题留出宽度。
private fun rowCoverWidth(available: Int, fontScale: Float): Int {
    val compact = available * 0.60f - 12 < 11 * 15 * fontScale
    return (available * (if (compact) 0.36f else 0.40f)).toInt().coerceIn(1, 248)
}
