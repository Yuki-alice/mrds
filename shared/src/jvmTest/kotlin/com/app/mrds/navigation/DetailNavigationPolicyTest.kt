package com.app.mrds.navigation

import androidx.navigation3.runtime.NavKey
import com.app.mrds.core.ui.adaptive.DetailSplitMode
import com.app.mrds.core.ui.adaptive.TopDestination
import com.app.mrds.feature.detail.navigation.PostDetailRoute
import com.app.mrds.feature.feed.navigation.FeedRoute
import com.app.mrds.feature.feed.navigation.TopicKind
import com.app.mrds.feature.feed.navigation.TopicListRoute
import com.app.mrds.feature.search.navigation.SearchRoute
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DetailNavigationPolicyTest {
    private val a = PostDetailRoute("a")
    private val b = PostDetailRoute("b")
    private val c = PostDetailRoute("c")

    @Test
    fun feedListSelectionReplacesPreviewOnlyInSplit() {
        val stack = mutableListOf<NavKey>(FeedRoute, a)
        openSelectedDetail(stack, b, splitPreview = true)
        assertEquals(listOf<NavKey>(FeedRoute, b), stack)

        val nonSplit = mutableListOf<NavKey>(FeedRoute)
        openSelectedDetail(nonSplit, a, splitPreview = false)
        assertEquals(listOf<NavKey>(FeedRoute, a), nonSplit)
    }

    @Test
    fun linkedDetailsPushAndWalkBackThroughHistoryInsideSplit() {
        val stack = mutableListOf<NavKey>(FeedRoute, a)
        assertTrue(shouldShowFeedDetailSplit(TopDestination.FEED, stack, DetailSplitMode.DUO, false, false))

        assertTrue(pushLinkedDetail(stack, b))
        assertEquals(listOf<NavKey>(FeedRoute, a, b), stack)
        assertTrue(shouldShowFeedDetailSplit(TopDestination.FEED, stack, DetailSplitMode.DUO, false, false))

        assertTrue(pushLinkedDetail(stack, c))
        assertEquals(listOf<NavKey>(FeedRoute, a, b, c), stack)
        assertTrue(shouldShowFeedDetailSplit(TopDestination.FEED, stack, DetailSplitMode.COLUMN, false, false))

        // Back C -> B -> A -> Feed
        stack.removeAt(stack.lastIndex)
        assertEquals(listOf<NavKey>(FeedRoute, a, b), stack)
        stack.removeAt(stack.lastIndex)
        assertEquals(listOf<NavKey>(FeedRoute, a), stack)
        assertTrue(shouldShowFeedDetailSplit(TopDestination.FEED, stack, DetailSplitMode.DUO, false, false))
        stack.removeAt(stack.lastIndex)
        assertEquals(listOf<NavKey>(FeedRoute), stack)
        assertFalse(shouldShowFeedDetailSplit(TopDestination.FEED, stack, DetailSplitMode.DUO, false, false))
    }

    @Test
    fun selfLinkAndNonFeedStacksAndChromeStatesBehavePredictably() {
        val stack = mutableListOf<NavKey>(FeedRoute, a)
        assertFalse(pushLinkedDetail(stack, a))
        assertEquals(2, stack.size)

        // Real AppNavigation stack: Search/Topic are pushed onto feedBackStack below the detail.
        val searchStack = mutableListOf<NavKey>(FeedRoute, SearchRoute(), a)
        assertFalse(shouldShowFeedDetailSplit(TopDestination.FEED, searchStack, DetailSplitMode.DUO, false, false))
        pushLinkedDetail(searchStack, b)
        assertEquals(listOf<NavKey>(FeedRoute, SearchRoute(), a, b), searchStack)
        assertFalse(shouldShowFeedDetailSplit(TopDestination.FEED, searchStack, DetailSplitMode.DUO, false, false))

        val topicStack = mutableListOf<NavKey>(
            FeedRoute,
            TopicListRoute(TopicKind.CATEGORY, "travel", "旅行"),
            a,
        )
        assertFalse(shouldShowFeedDetailSplit(TopDestination.FEED, topicStack, DetailSplitMode.COLUMN, false, false))
        assertFalse(shouldShowFeedDetailSplit(TopDestination.FEED, topicStack, DetailSplitMode.DUO, false, false))

        // Pure detail chains still enter split; Search pushed on top also disables it immediately.
        val pureChain = mutableListOf<NavKey>(FeedRoute, a)
        assertTrue(shouldShowFeedDetailSplit(TopDestination.FEED, pureChain, DetailSplitMode.DUO, false, false))
        pureChain.add(b)
        assertTrue(shouldShowFeedDetailSplit(TopDestination.FEED, pureChain, DetailSplitMode.DUO, false, false))
        pureChain.add(SearchRoute())
        assertFalse(shouldShowFeedDetailSplit(TopDestination.FEED, pureChain, DetailSplitMode.DUO, false, false))
        pureChain.add(b)
        assertFalse(shouldShowFeedDetailSplit(TopDestination.FEED, pureChain, DetailSplitMode.DUO, false, false))

        val deep = mutableListOf<NavKey>(FeedRoute, a, b)
        assertFalse(shouldShowFeedDetailSplit(TopDestination.FEED, deep, DetailSplitMode.NONE, false, false))
        assertFalse(shouldShowFeedDetailSplit(TopDestination.FEED, deep, DetailSplitMode.DUO, true, false))
        // 评论不再收起左列表（改用无遮罩叠层 / 底部弹层），分栏保持稳定。
        assertTrue(shouldShowFeedDetailSplit(TopDestination.FEED, deep, DetailSplitMode.DUO, false, true))
        assertFalse(shouldShowFeedDetailSplit(TopDestination.PROFILE, deep, DetailSplitMode.DUO, false, false))
    }

    @Test
    fun commentsPresentationUsesPaneWidthAndOfficialMediumBreakpoint() {
        val mediumMin = androidx.compose.ui.unit.Dp(
            androidx.window.core.layout.WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND.toFloat(),
        )
        assertEquals(CommentsPresentation.BOTTOM_SHEET, commentsPresentationForPane(mediumMin - androidx.compose.ui.unit.Dp(1f)))
        assertEquals(CommentsPresentation.SIDE_SHEET, commentsPresentationForPane(mediumMin))
        assertEquals(androidx.compose.ui.unit.Dp(300f), commentsSideSheetWidth(androidx.compose.ui.unit.Dp(400f)))
        assertEquals(androidx.compose.ui.unit.Dp(380f), commentsSideSheetWidth(androidx.compose.ui.unit.Dp(1200f)))
    }

    @Test
    fun backAndAltLeftPriorityClosesCommentsBeforeImmersiveOrBackStack() {
        assertEquals(DetailBackStep.CLOSE_COMMENTS, resolveDetailBackStep(true, true, 3))
        assertEquals(DetailBackStep.EXIT_IMMERSIVE, resolveDetailBackStep(false, true, 3))
        assertEquals(DetailBackStep.POP_BACK_STACK, resolveDetailBackStep(false, false, 2))
        assertEquals(DetailBackStep.IGNORE, resolveDetailBackStep(false, false, 1))
    }
}
