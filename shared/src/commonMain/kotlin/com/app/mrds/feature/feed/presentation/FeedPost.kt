package com.app.mrds.feature.feed.presentation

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.model.PostSummary
import com.app.mrds.core.ui.component.PostCoverThumbnail
import com.app.mrds.core.ui.component.formatCardTimeLabel
import com.app.mrds.core.ui.component.formatCompactCardTimeLabel
import com.app.mrds.core.ui.theme.AppShapeTokens
import com.app.mrds.core.ui.theme.ThemeExtras
import com.app.mrds.core.ui.theme.feedFeaturedTitle
import com.app.mrds.core.ui.theme.feedListTitle
import mrds.shared.generated.resources.Res
import mrds.shared.generated.resources.feed_hot
import mrds.shared.generated.resources.feed_read
import mrds.shared.generated.resources.post_hot
import org.jetbrains.compose.resources.stringResource

// 仅减弱首页底色的色偏，保留动态主题的明暗关系和纯黑背景。
internal val ColorScheme.feedBackground: Color
    get() {
        val neutral = (background.red + background.green + background.blue) / 3f
        fun soften(channel: Float) = neutral + (channel - neutral) * 0.25f
        return background.copy(red = soften(background.red), green = soften(background.green), blue = soften(background.blue))
    }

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
        label = "feedPostBackground",
    )
    val readLabel = stringResource(Res.string.feed_read)
    val titleColor = when {
        selected -> colors.onSecondaryContainer
        read -> colors.onSurfaceVariant.copy(alpha = 0.9f)
        else -> colors.onSurface
    }
    val metaColor = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant.copy(alpha = 0.82f)
    val thumbnailWidth = when {
        layout.arrangement == FeedArrangement.WIDE_LIST -> 160.dp
        layout.smallThumbnail -> 90.dp
        else -> 108.dp
    }
    val coverShape = RoundedCornerShape(8.dp)
    Surface(
        selected = selected,
        onClick = onClick,
        interactionSource = interactions,
        shape = if (layout.inPane) AppShapeTokens.selectedContainer else coverShape,
        color = container,
        modifier = modifier.fillMaxWidth()
            .then(if (read) Modifier.semantics { stateDescription = readLabel } else Modifier),
    ) {
        if (layout.isGrid) {
            Column(Modifier.padding(if (layout.inPane) 6.dp else 0.dp)) {
                PostCoverThumbnail(post.coverUrl, imageLoader, Modifier.fillMaxWidth().aspectRatio(1.5f).clip(coverShape), previewSize = 960)
                Spacer(Modifier.height(10.dp))
                FeedPostText(post, layout, featured, showCategory, titleColor, metaColor)
            }
        } else {
            Row(
                modifier = Modifier.padding(horizontal = if (layout.inPane) 12.dp else 0.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(if (layout.isPhone || layout.inPane) 14.dp else 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    FeedPostText(post, layout, featured, showCategory, titleColor, metaColor)
                }
                if (!post.coverUrl.isNullOrBlank()) {
                    // 窄窗只收窄封面，字号放大时仍为两行标题和一行辅助信息留足高度。
                    val textHeight = with(LocalDensity.current) {
                        MaterialTheme.typography.feedListTitle.lineHeight.toDp() * 2 + MetaSpacing + MetaLineHeight.toDp()
                    }
                    PostCoverThumbnail(
                        post.coverUrl,
                        imageLoader,
                        Modifier.width(thumbnailWidth)
                            .height(maxOf(thumbnailWidth / 1.5f, textHeight))
                            .clip(coverShape),
                    )
                }
            }
        }
    }
}

private val MetaSpacing = 6.dp
private val MetaLineHeight = 18.sp

@Composable
private fun FeedPostText(
    post: PostSummary,
    layout: FeedLayout,
    featured: Boolean,
    showCategory: Boolean,
    titleColor: Color,
    metaColor: Color,
) {
    val typography = MaterialTheme.typography
    val compactTile = layout.arrangement == FeedArrangement.PHONE_GRID && !featured
    val titleStyle = when {
        featured -> typography.feedFeaturedTitle
        compactTile -> typography.feedListTitle.copy(fontSize = 15.sp, lineHeight = 22.sp)
        layout.arrangement == FeedArrangement.WIDE_LIST -> typography.feedListTitle.copy(fontSize = 18.sp, lineHeight = 26.sp)
        else -> typography.feedListTitle
    }
    Text(
        text = post.title,
        style = titleStyle,
        color = titleColor,
        maxLines = if (layout.arrangement == FeedArrangement.PHONE_GRID) 3 else 2,
        overflow = TextOverflow.Ellipsis,
    )

    val author = post.author?.trim()?.takeIf { it.isNotEmpty() }
    val time = if (compactTile || layout.isDuo) {
        formatCompactCardTimeLabel(post.publishedLabel)
    } else {
        formatCardTimeLabel(post.publishedLabel)
    }
    val category = if (showCategory) post.categories.firstOrNull { it.isNotBlank() && it != "每日大赛" } else null
    if (!post.hot && author == null && time == null && category == null) return

    Spacer(Modifier.height(MetaSpacing))
    val metaStyle = typography.bodySmall.copy(fontSize = 13.sp, lineHeight = MetaLineHeight)
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (post.hot) HotBadge()
        // 时间优先完整显示，作者名只占剩余宽度。
        if (author != null) {
            Text(
                author, style = metaStyle, color = metaColor, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
            )
        }
        if (time != null) Text(time, style = metaStyle, color = metaColor, maxLines = 1)
        if (category != null) {
            Text(
                category, style = metaStyle, color = metaColor, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 100.dp),
            )
        }
    }
}

@Composable
private fun HotBadge() {
    val hot = ThemeExtras.semantic.hot
    val hotLabel = stringResource(Res.string.post_hot)
    Text(
        text = stringResource(Res.string.feed_hot),
        style = MaterialTheme.typography.labelSmall,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.4.sp,
        color = lerp(hot.color, hot.onContainer, 0.25f),
        maxLines = 1,
        modifier = Modifier
            .semantics { contentDescription = hotLabel }
            .background(hot.container.copy(alpha = 0.6f), MaterialTheme.shapes.extraSmall)
            .padding(horizontal = 4.dp, vertical = 1.dp),
    )
}
