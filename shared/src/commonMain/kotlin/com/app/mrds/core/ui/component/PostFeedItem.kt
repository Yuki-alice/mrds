package com.app.mrds.core.ui.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.model.PostSummary
import com.app.mrds.core.ui.theme.AppShapeTokens
import com.app.mrds.core.ui.theme.ThemeExtras
import com.app.mrds.core.ui.theme.feedGridTitle
import com.app.mrds.core.ui.theme.feedListTitle
import com.app.mrds.core.ui.theme.feedMeta
import com.app.mrds.core.ui.theme.feedWideListTitle
import mrds.shared.generated.resources.Res
import mrds.shared.generated.resources.feed_hot
import mrds.shared.generated.resources.feed_read
import mrds.shared.generated.resources.post_hot
import org.jetbrains.compose.resources.stringResource

/**
 * 首页网格/列表与搜索结果、话题列表共用的信息流条目解剖。
 *
 * 样式是纯数据：调用方（FeedLayout 或搜索/话题页）把自己的版式口径映射到下面的枚举，
 * core/ui/component 不依赖 feature 的 FeedLayout。所有颜色只走 MaterialTheme 角色与 ThemeExtras。
 */
internal enum class PostFeedItemStyle(
    val isGrid: Boolean,
    val leadingCover: Boolean = false,
    val horizontalPadding: Dp = 0.dp,
    val verticalPadding: Dp = 12.dp,
    val gap: Dp = 14.dp,
    val thumbnailWidth: Dp = 108.dp,
    val titleMaxLines: Int = 2,
    val shortDate: Boolean = false,
) {
    /** 宽屏大图网格：3 行标题。 */
    WIDE_GRID(isGrid = true, titleMaxLines = 3),

    /** 分栏双列大图（584dp 左栏）。 */
    DUO_GRID(isGrid = true, titleMaxLines = 2, shortDate = true),

    PHONE_GRID(isGrid = true, shortDate = true),

    PHONE_FEED_ROW(
        isGrid = false, leadingCover = true, gap = 8.dp, verticalPadding = 6.dp,
        shortDate = true,
    ),
    WIDE_FEED_ROW(
        isGrid = false, leadingCover = true, gap = 20.dp,
    ),

    /** 搜索和话题结果保留右侧缩略图。 */
    WIDE_LIST(isGrid = false, horizontalPadding = 8.dp, gap = 20.dp, thumbnailWidth = 160.dp, titleMaxLines = 2),

    /** 手机单列紧凑列表。 */
    PHONE_LIST(isGrid = false, horizontalPadding = 8.dp, gap = 14.dp, thumbnailWidth = 108.dp, titleMaxLines = 2),

    /** 分栏左栏的单列列表。 */
    PANE_LIST(
        isGrid = false,
        leadingCover = true,
        horizontalPadding = 8.dp,
        verticalPadding = 9.dp,
        gap = 12.dp,
        shortDate = true,
        titleMaxLines = 2,
    ),
}

private val PostCoverShape = RoundedCornerShape(8.dp)
private val PostMetaSpacing = 6.dp

/**
 * 首页列表左图右文，网格上图下文。搜索和话题结果沿用右侧缩略图。
 * 选中/hover 用 AppShapeTokens.selectedContainer 圆角衬底（内缩内容，外缘对齐文字列）。
 */
@Composable
internal fun PostFeedItem(
    post: PostSummary,
    imageLoader: ArticleImageLoader,
    onClick: () -> Unit,
    style: PostFeedItemStyle,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    read: Boolean = false,
    showCategory: Boolean = true,
    showDivider: Boolean = false,
    rowCoverWidth: Dp = style.thumbnailWidth,
) {
    val colors = MaterialTheme.colorScheme
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val pressed by interactions.collectIsPressedAsState()
    val container by animateColorAsState(
        targetValue = when {
            selected -> colors.secondaryContainer
            hovered || pressed -> colors.surfaceContainerLow
            else -> Color.Transparent
        },
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "postFeedItemContainer",
    )
    val readLabel = stringResource(Res.string.feed_read)
    val titleColor = when {
        selected -> colors.onSecondaryContainer
        read -> colors.onSurfaceVariant
        else -> colors.onSurface
    }
    val metaColor = when {
        selected -> colors.onSecondaryContainer
        style.isGrid || style.leadingCover -> colors.onSurface.copy(alpha = 0.70f)
        else -> colors.onSurfaceVariant
    }
    val titleStyle = PostFeedItemStyleTypography(style)

    Column(modifier.fillMaxWidth()) {
        Surface(
            selected = selected,
            onClick = onClick,
            interactionSource = interactions,
            shape = if (style.isGrid) RoundedCornerShape(12.dp) else AppShapeTokens.selectedContainer,
            color = container,
            modifier = Modifier
                .fillMaxWidth()
                .then(if (read) Modifier.semantics { stateDescription = readLabel } else Modifier),
        ) {
            if (style.isGrid) {
                Column {
                    FeedCover(post.coverUrl, imageLoader, grid = true, modifier = Modifier.fillMaxWidth())
                    Column(Modifier.padding(start = 2.dp, end = 2.dp, top = 8.dp, bottom = 2.dp)) {
                        PostFeedItemText(
                            post = post,
                            style = style,
                            titleStyle = titleStyle,
                            showCategory = showCategory,
                            titleColor = titleColor,
                            metaColor = metaColor,
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = style.horizontalPadding, vertical = style.verticalPadding),
                    horizontalArrangement = Arrangement.spacedBy(style.gap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (style.leadingCover) {
                        FeedCover(
                            post.coverUrl,
                            imageLoader,
                            grid = false,
                            modifier = Modifier
                                .widthIn(max = rowCoverWidth)
                                .heightIn(max = rowCoverWidth * 0.72f),
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        PostFeedItemText(
                            post = post,
                            style = style,
                            titleStyle = titleStyle,
                            showCategory = showCategory,
                            titleColor = titleColor,
                            metaColor = metaColor,
                        )
                    }
                    if (!style.leadingCover && !post.coverUrl.isNullOrBlank()) {
                        // 固定 3:2 比例，不再被 textHeight 撑成近方形。
                        PostCoverThumbnail(
                            coverUrl = post.coverUrl,
                            imageLoader = imageLoader,
                            modifier = Modifier
                                .width(style.thumbnailWidth)
                                .aspectRatio(1.5f)
                                .clip(PostCoverShape),
                        )
                    }
                }
            }
        }
        if (showDivider && !selected) {
            HorizontalDivider(
                modifier = Modifier.padding(start = style.horizontalPadding),
                thickness = 1.dp,
                color = colors.outlineVariant,
            )
        }
    }
}

@Composable
private fun FeedCover(coverUrl: String?, imageLoader: ArticleImageLoader, grid: Boolean, modifier: Modifier) {
    // 16:9 只用于未知尺寸的占位。复用条目时保留已测得的比例，避免滚回时反复变高。
    var ratio by rememberSaveable(coverUrl) { mutableFloatStateOf(16f / 9f) }
    PostCoverThumbnail(
        coverUrl = coverUrl,
        imageLoader = imageLoader,
        previewSize = if (grid) 960 else 384,
        // 列表有高度上限。网格仅给极长的竖图设置高度保护，仍完整显示原图。
        onAspectRatio = { ratio = if (grid) it.coerceAtLeast(0.2f) else it },
        modifier = modifier.aspectRatio(ratio).clip(RoundedCornerShape(if (grid) 12.dp else 8.dp)),
    )
}

@Composable
private fun PostFeedItemStyleTypography(style: PostFeedItemStyle) = when (style) {
    PostFeedItemStyle.WIDE_GRID, PostFeedItemStyle.DUO_GRID -> MaterialTheme.typography.feedGridTitle.copy(lineHeight = 22.sp)
    PostFeedItemStyle.PHONE_GRID, PostFeedItemStyle.PHONE_FEED_ROW, PostFeedItemStyle.PANE_LIST ->
        MaterialTheme.typography.feedListTitle.copy(fontSize = 15.sp, lineHeight = 21.sp)
    PostFeedItemStyle.WIDE_FEED_ROW -> MaterialTheme.typography.feedWideListTitle.copy(fontSize = 18.sp, lineHeight = 25.sp)
    PostFeedItemStyle.WIDE_LIST -> MaterialTheme.typography.feedWideListTitle
    PostFeedItemStyle.PHONE_LIST -> MaterialTheme.typography.feedListTitle
}

@Composable
private fun PostFeedItemText(
    post: PostSummary,
    style: PostFeedItemStyle,
    titleStyle: androidx.compose.ui.text.TextStyle,
    showCategory: Boolean,
    titleColor: Color,
    metaColor: Color,
) {
    Text(
        text = post.title,
        style = titleStyle,
        color = titleColor,
        maxLines = style.titleMaxLines,
        overflow = TextOverflow.Ellipsis,
    )
    if (style.isGrid || style.leadingCover) {
        FeedPostMeta(post, style, showCategory, metaColor)
        return
    }
    val metaText = postMetaAnnotatedString(
        post = post,
        hideCategory = !showCategory,
        shortDate = style.shortDate,
        primaryColor = metaColor,
        baseColor = metaColor,
    )
    if (metaText != null || post.hot) {
        Spacer(Modifier.height(PostMetaSpacing))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (post.hot) {
                PostHotBadge()
                if (metaText != null) Spacer(Modifier.width(6.dp))
            }
            if (metaText != null) {
                Text(
                    text = metaText,
                    style = MaterialTheme.typography.feedMeta,
                    color = metaColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
        }
    }
}

@Composable
private fun FeedPostMeta(post: PostSummary, style: PostFeedItemStyle, showCategory: Boolean, color: Color) {
    val time = if (style.shortDate) formatCompactCardTimeLabel(post.publishedLabel) else formatCardTimeLabel(post.publishedLabel)
    val tight = style.shortDate && style.leadingCover && post.hot && time != null && LocalDensity.current.fontScale >= 1.3f
    val byline = if (tight) "" else listOfNotNull(
        post.author?.trim()?.takeIf { it.isNotEmpty() },
        if (showCategory && style.leadingCover) primaryCategoryLabel(post) else null,
    ).joinToString(" · ")
    if (!post.hot && byline.isEmpty() && time == null) return
    val size = if (style.shortDate) 12.sp else 14.sp
    val textStyle = MaterialTheme.typography.feedMeta.copy(fontSize = size, lineHeight = size * 1.4f)
    Spacer(Modifier.height(4.dp))
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 16.dp)) {
        if (post.hot) {
            PostHotBadge()
            Spacer(Modifier.width(6.dp))
        }
        if (byline.isNotEmpty()) {
            Text(
                text = byline,
                style = textStyle,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
        if (time != null) {
            Text(
                text = if (byline.isEmpty()) time else " · $time",
                style = textStyle,
                color = color,
                maxLines = 1,
            )
        }
    }
}

/** HOT 徽标：hot.container / hot.onContainer 实心成对色，不做 lerp 或 alpha 叠加。 */
@Composable
private fun PostHotBadge() {
    val hot = ThemeExtras.semantic.hot
    val hotLabel = stringResource(Res.string.post_hot)
    Text(
        text = stringResource(Res.string.feed_hot),
        style = MaterialTheme.typography.labelSmall,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.4.sp,
        color = hot.onContainer,
        maxLines = 1,
        modifier = Modifier
            .semantics { contentDescription = hotLabel }
            .background(hot.container, MaterialTheme.shapes.extraSmall)
            .padding(horizontal = 4.dp, vertical = 1.dp),
    )
}
