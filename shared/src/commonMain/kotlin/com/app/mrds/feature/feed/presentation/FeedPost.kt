package com.app.mrds.feature.feed.presentation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.model.PostSummary
import com.app.mrds.core.ui.component.PostFeedItem
import com.app.mrds.core.ui.component.PostFeedItemStyle

/**
 * 首页条目：只把 FeedLayout 的版式口径映射成共享 [PostFeedItemStyle]，
 * 条目的解剖、颜色、交互与 meta 全部在 core/ui/component 的 PostFeedItem 中。
 */
@Composable
internal fun FeedPost(
    post: PostSummary,
    layout: FeedLayout,
    featured: Boolean,
    selected: Boolean,
    read: Boolean,
    showCategory: Boolean,
    imageLoader: ArticleImageLoader,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PostFeedItem(
        post = post,
        imageLoader = imageLoader,
        onClick = onClick,
        style = layout.toPostFeedItemStyle(featured),
        selected = selected,
        read = read,
        showCategory = showCategory,
        smallThumbnail = layout.smallThumbnail,
        modifier = modifier,
    )
}

internal fun FeedLayout.toPostFeedItemStyle(featured: Boolean): PostFeedItemStyle = when (arrangement) {
    FeedArrangement.PHONE_GRID -> if (featured) PostFeedItemStyle.PHONE_FEATURED_GRID else PostFeedItemStyle.PHONE_GRID
    FeedArrangement.PHONE_LIST -> PostFeedItemStyle.PHONE_LIST
    FeedArrangement.WIDE_GRID -> PostFeedItemStyle.WIDE_GRID
    FeedArrangement.WIDE_LIST -> PostFeedItemStyle.WIDE_LIST
    FeedArrangement.SPLIT_DUO -> PostFeedItemStyle.DUO_GRID
    FeedArrangement.SPLIT_COLUMN -> PostFeedItemStyle.PANE_LIST
}
