package com.app.mrds.navigation

import androidx.navigation3.runtime.NavKey
import com.app.mrds.core.ui.adaptive.DetailSplitMode
import com.app.mrds.core.ui.adaptive.TopDestination
import com.app.mrds.feature.detail.navigation.PostDetailRoute
import com.app.mrds.feature.feed.navigation.FeedRoute as FeedDestRoute

/**
 * 首页左列表 + 右侧详情的分栏只用于纯详情链：栈首为 Feed、栈尾为详情，
 * 且中间所有页面都是详情（从搜索/话题等中间页进入详情时保留整页详情，避免左栏串成首页）。
 */
internal fun shouldShowFeedDetailSplit(
    tab: TopDestination,
    backStack: List<NavKey>,
    splitMode: DetailSplitMode,
    immersiveFullscreen: Boolean,
    commentsOpen: Boolean,
): Boolean =
    tab == TopDestination.FEED &&
        backStack.size >= 2 &&
        backStack.firstOrNull() is FeedDestRoute &&
        backStack.lastOrNull() is PostDetailRoute &&
        backStack.drop(1).dropLast(1).all { it is PostDetailRoute } &&
        splitMode != DetailSplitMode.NONE &&
        !immersiveFullscreen &&
        !commentsOpen

/** 从列表（左栏信息流、搜索、下载等）选帖：分栏预览时原位替换右侧详情，否则压栈。 */
internal fun openSelectedDetail(
    backStack: MutableList<NavKey>,
    route: PostDetailRoute,
    splitPreview: Boolean,
) {
    if (splitPreview && backStack.lastOrNull() is PostDetailRoute) {
        backStack[backStack.lastIndex] = route
    } else {
        backStack.add(route)
    }
}

/** 详情页内文章链接跳转：压栈保留返回历史；链接指向当前帖子时忽略，避免自环。 */
internal fun pushLinkedDetail(backStack: MutableList<NavKey>, route: PostDetailRoute): Boolean {
    if ((backStack.lastOrNull() as? PostDetailRoute)?.postId == route.postId) return false
    backStack.add(route)
    return true
}

/** Lifecycle-bound callbacks registered by DetailRoute; lambdas read ViewModel state synchronously without mirroring it. */
internal data class DetailCommentsBackCallbacks(
    val closeComments: () -> Unit,
    val isCommentsOpen: () -> Boolean,
)

/** Back / Alt+Left step priority: transient comments close before leaving focus or popping the back stack. */
internal enum class DetailBackStep {
    CLOSE_COMMENTS,
    EXIT_IMMERSIVE,
    POP_BACK_STACK,
    IGNORE,
}

internal fun resolveDetailBackStep(
    commentsOpen: Boolean,
    immersiveFullscreen: Boolean,
    backStackSize: Int,
): DetailBackStep = when {
    commentsOpen -> DetailBackStep.CLOSE_COMMENTS
    immersiveFullscreen -> DetailBackStep.EXIT_IMMERSIVE
    backStackSize > 1 -> DetailBackStep.POP_BACK_STACK
    else -> DetailBackStep.IGNORE
}
