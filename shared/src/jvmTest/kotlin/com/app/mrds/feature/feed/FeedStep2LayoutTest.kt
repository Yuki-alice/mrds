package com.app.mrds.feature.feed

import com.app.mrds.core.model.FeedCardMode
import com.app.mrds.core.ui.adaptive.WindowLayout
import com.app.mrds.core.ui.adaptive.WidthBucket
import com.app.mrds.core.ui.adaptive.widthBucketFor
import com.app.mrds.core.ui.component.PostFeedItemStyle
import com.app.mrds.feature.feed.presentation.FeedHeaderInlineMinContentWidthDp
import com.app.mrds.feature.feed.presentation.toFeedLayout
import com.app.mrds.feature.feed.presentation.toPostFeedItemStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FeedStep2LayoutTest {
    private fun layout(width: Int, mode: FeedCardMode = FeedCardMode.LARGE) =
        WindowLayout(widthBucket = widthBucketFor(width), widthDp = width).toFeedLayout(mode)

    @Test
    fun wideHeaderOnlyCollapsesToOneRowWhenContentIsWideEnough() {
        assertEquals(1024, FeedHeaderInlineMinContentWidthDp)
        assertFalse(layout(700).inlineHeader, "700 中屏应回落到两行页头")
        assertFalse(layout(938).inlineHeader, "938 扣轨 856 仍不足 1024，应两行")
        assertFalse(layout(1100).inlineHeader, "1100 扣轨 1018 仍不足 1024")
        assertTrue(layout(1147).inlineHeader, "1147 扣轨 1065 ≥ 1024，可单行合并")
        assertTrue(layout(1360).inlineHeader)
        // 手机永远两行页头；分栏左栏（inPane）也不走单行。
        assertFalse(layout(400, FeedCardMode.LARGE).inlineHeader)
    }

    @Test
    fun extraLargeContentIsCappedAndCenteredInsteadOfStretching() {
        val wideGrid = layout(1680, FeedCardMode.LARGE)
        assertEquals(WidthBucket.EXTRA_LARGE, widthBucketFor(1680))
        assertEquals(4, wideGrid.columns)
        assertEquals(204, wideGrid.horizontalPaddingDp)
        assertEquals(1190, 1680 - 82 - 2 * wideGrid.horizontalPaddingDp)

        val wideList = layout(1680, FeedCardMode.COMPACT)
        assertEquals(310, wideList.horizontalPaddingDp)
        assertEquals(978, 1680 - 82 - 2 * wideList.horizontalPaddingDp)
    }

    @Test
    fun feedRowsUseLeadingCoversAndLeaveRoomForTitles() {
        for (width in listOf(320, 360, 400, 600, 700, 938, 1360)) {
            val row = layout(width, FeedCardMode.COMPACT)
            val style = row.toPostFeedItemStyle()
            assertTrue(style.leadingCover)
            assertEquals(2, style.titleMaxLines)
            val content = width - (if (row.isPhone) 0 else 82) - row.horizontalPaddingDp * 2
            assertTrue(row.rowCoverWidthDp in 100..248)
            assertTrue(row.rowCoverWidthDp <= content * 0.41f)
        }
        assertEquals(2, layout(400).toPostFeedItemStyle().titleMaxLines)
        assertFalse(PostFeedItemStyle.PHONE_LIST.leadingCover)
    }

    @Test
    fun wideGridTitleUsesThreeLinesWhileRowsStayAtTwo() {
        assertEquals(3, PostFeedItemStyle.WIDE_GRID.titleMaxLines)
        assertEquals(2, PostFeedItemStyle.WIDE_LIST.titleMaxLines)
        assertEquals(2, PostFeedItemStyle.PHONE_LIST.titleMaxLines)
        assertTrue(PostFeedItemStyle.WIDE_LIST.horizontalPadding.value > 0f, "宽屏列表选中衬底需内缩包住文字")
    }
}
