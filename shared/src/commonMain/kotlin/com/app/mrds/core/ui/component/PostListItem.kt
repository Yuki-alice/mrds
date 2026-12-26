package com.app.mrds.core.ui.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.model.PostSummary
import com.app.mrds.core.ui.icon.AppIcon
import com.app.mrds.core.ui.icon.AppIcons
import com.app.mrds.core.ui.theme.AppShapeTokens
import com.app.mrds.core.ui.theme.ThemeExtras
import com.app.mrds.core.ui.theme.feedFeaturedTitle
import com.app.mrds.core.ui.theme.feedGridTitle
import com.app.mrds.core.ui.theme.feedListTitle
import com.app.mrds.core.ui.theme.feedMeta
import com.app.mrds.core.ui.theme.feedWideListTitle

/** 信息流单列行版式；所有档位统一「标题 → 作者 · 时间 · 分类」的阅读顺序。 */
internal enum class PostRowStyle {
    WIDE,
    WIDE_PAGE,
    PHONE,
    PHONE_PAGE,
    PANE,
}

/** 封面网格瓦片版式；封面比例统一 1.5（3:2）。 */
internal enum class PostTileStyle {
    WIDE,
    DUO,
    PHONE_FEATURED,
    PHONE,
}

internal data class PostRowSpec(
    val horizontalPadding: Dp,
    val outerHorizontalPadding: Dp,
    val verticalPadding: Dp,
    val gap: Dp,
    val imageWidth: Dp,
    val imageHeight: Dp,
    val titleMaxLines: Int,
    val shortDate: Boolean,
)

internal fun PostRowStyle.spec(): PostRowSpec = when (this) {
    PostRowStyle.WIDE -> PostRowSpec(
        horizontalPadding = 8.dp,
        outerHorizontalPadding = 0.dp,
        verticalPadding = 12.dp,
        gap = 20.dp,
        imageWidth = 160.dp,
        imageHeight = 107.dp,
        titleMaxLines = 2,
        shortDate = false,
    )
    PostRowStyle.WIDE_PAGE -> PostRowStyle.WIDE.spec().copy(horizontalPadding = 0.dp)
    PostRowStyle.PHONE -> PostRowSpec(
        horizontalPadding = 0.dp,
        outerHorizontalPadding = 0.dp,
        verticalPadding = 12.dp,
        gap = 14.dp,
        imageWidth = 108.dp,
        imageHeight = 72.dp,
        titleMaxLines = 2,
        shortDate = false,
    )
    PostRowStyle.PHONE_PAGE -> PostRowStyle.PHONE.spec().copy(verticalPadding = 14.dp)
    PostRowStyle.PANE -> PostRowSpec(
        horizontalPadding = 12.dp,
        outerHorizontalPadding = 8.dp,
        verticalPadding = 10.dp,
        gap = 14.dp,
        imageWidth = 104.dp,
        imageHeight = 70.dp,
        titleMaxLines = 2,
        shortDate = false,
    )
}

internal data class PostTileSpec(
    val aspectRatio: Float,
    val titleMaxLines: Int,
    val hideCategory: Boolean,
    val shortDate: Boolean,
    val belowPadding: Dp,
    val contentPadding: Dp,
)

internal fun PostTileStyle.spec(): PostTileSpec = when (this) {
    PostTileStyle.WIDE -> PostTileSpec(1.5f, 3, false, false, 10.dp, 8.dp)
    PostTileStyle.DUO -> PostTileSpec(1.5f, 2, false, true, 9.dp, 8.dp)
    PostTileStyle.PHONE_FEATURED -> PostTileSpec(1.5f, 3, false, false, 10.dp, 6.dp)
    // 手机窄双列隐藏分类，给 3 行标题留出真实空间（对齐 39 字中位标题）。
    PostTileStyle.PHONE -> PostTileSpec(1.5f, 3, true, true, 8.dp, 6.dp)
}

private val cardIsoDate = Regex("""^(\d{4}-\d{2}-\d{2})(?:[T ].*)?$""")
private val cardCnDate = Regex("""(\d{4})\s*年\s*(\d{1,2})\s*月\s*(\d{1,2})\s*日.*""")

/** Compact card date label: ISO timestamps become yyyy-MM-dd; relative labels like "今天" stay as-is. */
internal fun formatCardTimeLabel(raw: String?): String? {
    val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    cardIsoDate.matchEntire(text)?.let { return it.groupValues[1] }
    cardCnDate.matchEntire(text)?.let {
        val (y, m, d) = it.destructured
        return "$y-${m.padStart(2, '0')}-${d.padStart(2, '0')}"
    }
    return text
}

/** Shorter MM-dd form for narrow phone/DUO tiles so author and category stay readable. */
internal fun formatCompactCardTimeLabel(raw: String?): String? {
    val full = formatCardTimeLabel(raw) ?: return null
    return if (Regex("""^\d{4}-(\d{2}-\d{2})$""").matches(full)) full.drop(5) else full
}

internal fun primaryCategoryLabel(post: PostSummary): String? =
    post.categories.firstOrNull { it.isNotBlank() && it != "每日大赛" }
        ?: post.categories.firstOrNull { it.isNotBlank() }

/** 统一顺序的 meta 片段：作者 → 时间 → 分类，空字段自然省略。 */
internal fun postMetaSegments(
    post: PostSummary,
    hideCategory: Boolean = false,
    shortDate: Boolean = false,
): List<String> {
    val author = post.author?.trim()?.takeIf { it.isNotEmpty() }
    val time = if (shortDate) {
        formatCompactCardTimeLabel(post.publishedLabel)
    } else {
        formatCardTimeLabel(post.publishedLabel)
    }
    val category = if (hideCategory) null else primaryCategoryLabel(post)
    return listOfNotNull(author, time, category)
}

/** 单个 AnnotatedString 构造器：无 Row 双间距与 weight 平分挤压；分类用 primary 着色。 */
internal fun postMetaAnnotatedString(
    post: PostSummary,
    hideCategory: Boolean,
    shortDate: Boolean,
    primaryColor: Color,
    baseColor: Color,
): AnnotatedString? {
    val segments = postMetaSegments(post, hideCategory, shortDate)
    if (segments.isEmpty()) return null
    val hasCategory = !hideCategory && primaryCategoryLabel(post) != null
    return buildAnnotatedString {
        segments.forEachIndexed { index, segment ->
            if (index > 0) append(" · ")
            if (hasCategory && index == segments.lastIndex) {
                withStyle(SpanStyle(color = primaryColor, fontWeight = FontWeight.Medium)) { append(segment) }
            } else {
                withStyle(SpanStyle(color = baseColor)) { append(segment) }
            }
        }
    }
}

/** 去卡片化的内容条目；选中统一走 AppShapeTokens.selectedContainer 圆角 tonal 衬底。 */
@Composable
internal fun PostListRow(
    post: PostSummary,
    imageLoader: ArticleImageLoader,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: PostRowStyle = PostRowStyle.WIDE,
    selected: Boolean = false,
    showDivider: Boolean = true,
    isRead: Boolean = false,
) {
    val spec = style.spec()
    val colors = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val hovered by interactionSource.collectIsHoveredAsState()

    val targetContainer = when {
        selected -> colors.secondaryContainer
        hovered || pressed -> colors.surfaceContainerLow
        else -> Color.Transparent
    }
    val containerColor by animateColorAsState(
        targetValue = targetContainer,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "postRowContainer",
    )
    val coverRadius by animateDpAsState(
        targetValue = if (pressed) 6.dp else 8.dp,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "postRowCoverRadius",
    )

    Column(modifier.fillMaxWidth()) {
        Surface(
            selected = selected,
            onClick = onClick,
            shape = AppShapeTokens.selectedContainer,
            color = containerColor,
            contentColor = colors.onSurface,
            interactionSource = interactionSource,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spec.outerHorizontalPadding)
                .then(if (isRead) Modifier.semantics { stateDescription = "已读" } else Modifier),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spec.horizontalPadding, vertical = spec.verticalPadding),
                horizontalArrangement = Arrangement.spacedBy(spec.gap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    val baseTitleStyle = MaterialTheme.typography.let { typography ->
                        if (style == PostRowStyle.WIDE || style == PostRowStyle.WIDE_PAGE) {
                            typography.feedWideListTitle
                        } else {
                            typography.feedListTitle
                        }
                    }
                    Text(
                        text = post.title,
                        style = if (selected) baseTitleStyle.copy(fontWeight = FontWeight.SemiBold) else baseTitleStyle,
                        color = when {
                            selected -> colors.onSecondaryContainer
                            isRead -> colors.onSurfaceVariant
                            else -> colors.onSurface
                        },
                        maxLines = spec.titleMaxLines,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val metaText = postMetaAnnotatedString(
                        post = post,
                        hideCategory = false,
                        shortDate = spec.shortDate,
                        primaryColor = if (selected) colors.onSecondaryContainer else colors.primary,
                        baseColor = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
                    )
                    if (metaText != null || post.hot) {
                        Spacer(Modifier.height(7.dp))
                        PostMetaLine(
                            metaText = metaText,
                            hot = post.hot,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                if (!post.coverUrl.isNullOrBlank()) {
                    PostCoverThumbnail(
                        coverUrl = post.coverUrl,
                        imageLoader = imageLoader,
                        modifier = Modifier
                            .size(width = spec.imageWidth, height = spec.imageHeight)
                            .clip(RoundedCornerShape(coverRadius)),
                    )
                }
            }
        }
        if (showDivider && !selected) {
            HorizontalDivider(
                modifier = Modifier.padding(start = spec.outerHorizontalPadding + spec.horizontalPadding),
                thickness = 1.dp,
                color = colors.outlineVariant,
            )
        }
    }
}

@Composable
internal fun PostGridTile(
    post: PostSummary,
    imageLoader: ArticleImageLoader,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: PostTileStyle = PostTileStyle.WIDE,
    selected: Boolean = false,
    isRead: Boolean = false,
) {
    val spec = style.spec()
    val colors = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val hovered by interactionSource.collectIsHoveredAsState()

    val targetContainer = when {
        selected -> colors.secondaryContainer
        hovered || pressed -> colors.surfaceContainerLow
        else -> Color.Transparent
    }
    val containerColor by animateColorAsState(
        targetValue = targetContainer,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "postTileContainer",
    )
    val coverRadius by animateDpAsState(
        targetValue = if (pressed) 6.dp else 8.dp,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "postTileCoverRadius",
    )

    Surface(
        selected = selected,
        onClick = onClick,
        shape = AppShapeTokens.selectedContainer,
        color = containerColor,
        contentColor = colors.onSurface,
        interactionSource = interactionSource,
        modifier = modifier
            .fillMaxWidth()
            .then(if (isRead) Modifier.semantics { stateDescription = "已读" } else Modifier),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spec.contentPadding),
        ) {
            PostCoverThumbnail(
                coverUrl = post.coverUrl,
                imageLoader = imageLoader,
                previewSize = 960,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(spec.aspectRatio)
                    .clip(RoundedCornerShape(coverRadius)),
            )
            Spacer(Modifier.height(spec.belowPadding))
            val baseTitleStyle = when (style) {
                PostTileStyle.PHONE_FEATURED -> MaterialTheme.typography.feedFeaturedTitle
                else -> MaterialTheme.typography.feedGridTitle
            }
            Text(
                text = post.title,
                style = if (selected) baseTitleStyle.copy(fontWeight = FontWeight.SemiBold) else baseTitleStyle,
                color = when {
                    selected -> colors.onSecondaryContainer
                    isRead -> colors.onSurfaceVariant
                    else -> colors.onSurface
                },
                maxLines = spec.titleMaxLines,
                overflow = TextOverflow.Ellipsis,
            )
            val metaText = postMetaAnnotatedString(
                post = post,
                hideCategory = spec.hideCategory,
                shortDate = spec.shortDate,
                primaryColor = if (selected) colors.onSecondaryContainer else colors.primary,
                baseColor = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
            )
            if (metaText != null || post.hot) {
                Spacer(Modifier.height(6.dp))
                PostMetaLine(
                    metaText = metaText,
                    hot = post.hot,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun PostMetaLine(
    metaText: AnnotatedString?,
    hot: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        if (hot) {
            Surface(
                shape = MaterialTheme.shapes.extraSmall,
                color = ThemeExtras.semantic.hot.container,
                contentColor = ThemeExtras.semantic.hot.onContainer,
            ) {
                Text(
                    text = "HOT",
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                )
            }
            if (metaText != null) Spacer(Modifier.width(6.dp))
        }
        if (metaText != null) {
            Text(
                text = metaText,
                style = MaterialTheme.typography.feedMeta,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
    }
}

// ── 兼容旧调用方（保持默认参数签名不变） ──────────────────────────────

@Composable
internal fun CompactPostRow(
    post: PostSummary,
    imageLoader: ArticleImageLoader,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showDivider: Boolean = true,
    selected: Boolean = false,
    grouped: Boolean = false,
) {
    PostListRow(
        post = post,
        imageLoader = imageLoader,
        onClick = onClick,
        modifier = modifier,
        style = PostRowStyle.WIDE_PAGE,
        selected = selected,
        showDivider = showDivider,
    )
}

@Composable
internal fun LargePostCard(
    post: PostSummary,
    imageLoader: ArticleImageLoader,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
) {
    PostGridTile(
        post = post,
        imageLoader = imageLoader,
        onClick = onClick,
        modifier = modifier,
        style = PostTileStyle.WIDE,
        selected = selected,
    )
}

@Composable
internal fun PostCoverThumbnail(
    coverUrl: String?,
    imageLoader: ArticleImageLoader,
    modifier: Modifier = Modifier,
    previewSize: Int = 384,
    onAspectRatio: ((Float) -> Unit)? = null,
) {
    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerLow),
        contentAlignment = Alignment.Center,
    ) {
        if (coverUrl.isNullOrBlank()) {
            AppIcon(
                symbol = AppIcons.Image,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(28.dp),
            )
        } else {
            val request = remember(imageLoader, coverUrl, previewSize) {
                imageLoader.request(coverUrl, previewSize = previewSize)
            }
            AsyncImage(
                model = request,
                imageLoader = imageLoader.coil,
                contentDescription = null,
                contentScale = if (onAspectRatio == null) ContentScale.Crop else ContentScale.Fit,
                onSuccess = { state ->
                    val image = state.result.image
                    if (image.width > 0 && image.height > 0) {
                        onAspectRatio?.invoke(image.width.toFloat() / image.height)
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
