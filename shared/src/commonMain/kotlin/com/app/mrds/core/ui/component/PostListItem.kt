package com.app.mrds.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.model.PostSummary
import com.app.mrds.core.ui.icon.AppIcon
import com.app.mrds.core.ui.icon.AppIcons

/** 单列列表行的尺寸档位（数值取自 style.css 的 .long / .phone .list .row / .aside .row）。 */
internal enum class PostRowStyle {
    /** 宽屏首页长行：21sp 标题、200×119 封面、19/10 内距。 */
    WIDE,

    /** 宽屏搜索 / 频道页的长行：与 WIDE 同字号，但靠页面的 44dp 内距，自身左右 0。 */
    WIDE_PAGE,

    /** 手机紧凑列表行：16.5sp 标题、108×78 缩略图、13/0 内距。 */
    PHONE,

    /** 手机搜索 / 频道页的列表行：15/0 内距。 */
    PHONE_PAGE,

    /** 分栏 COLUMN 左栏的紧凑行：16sp 标题、103×77 缩略图、20 左右内距、可选中。 */
    PANE,
}

/** 封面网格瓦片的尺寸档位（数值取自 style.css 的 .tile / .duo / .phone .tile）。 */
internal enum class PostTileStyle {
    /** 宽屏 4 列网格：1.75 封面、18sp 标题。 */
    WIDE,

    /** DUO 分栏双列网格：1.63 封面、16.5sp 标题、选中描边 + 标题强调。 */
    DUO,

    /** 手机网格首帖（跨两列）：1.78 封面、20sp 标题。 */
    PHONE_FEATURED,

    /** 手机网格其余瓦片：1.51 封面、15sp 标题、隐藏分类。 */
    PHONE,
}

private data class PostRowSpec(
    val horizontalPadding: Dp,
    val verticalPadding: Dp,
    val gap: Dp,
    val imageWidth: Dp,
    val imageHeight: Dp,
    val imageRadius: Dp,
    val titleSize: TextUnit,
    val titleLineHeight: TextUnit,
    val titleWeight: FontWeight,
    val titleMaxLines: Int,
    val metaSize: TextUnit,
    val metaGap: Dp,
    val metaTop: Dp,
)

private fun PostRowStyle.spec(): PostRowSpec = when (this) {
    PostRowStyle.WIDE -> PostRowSpec(
        horizontalPadding = 10.dp, verticalPadding = 19.dp, gap = 25.dp,
        imageWidth = 200.dp, imageHeight = 119.dp, imageRadius = 8.dp,
        titleSize = 21.sp, titleLineHeight = 31.5.sp, titleWeight = FontWeight.SemiBold, titleMaxLines = 2,
        metaSize = 13.sp, metaGap = 9.dp, metaTop = 8.dp,
    )
    PostRowStyle.WIDE_PAGE -> PostRowStyle.WIDE.spec().copy(horizontalPadding = 0.dp)
    PostRowStyle.PHONE -> PostRowSpec(
        horizontalPadding = 0.dp, verticalPadding = 13.dp, gap = 16.dp,
        imageWidth = 108.dp, imageHeight = 78.dp, imageRadius = 6.dp,
        titleSize = 16.5.sp, titleLineHeight = 24.75.sp, titleWeight = FontWeight.Medium, titleMaxLines = 2,
        metaSize = 12.sp, metaGap = 7.dp, metaTop = 9.dp,
    )
    PostRowStyle.PHONE_PAGE -> PostRowStyle.PHONE.spec().copy(verticalPadding = 15.dp)
    PostRowStyle.PANE -> PostRowSpec(
        horizontalPadding = 20.dp, verticalPadding = 16.dp, gap = 16.dp,
        imageWidth = 103.dp, imageHeight = 77.dp, imageRadius = 6.dp,
        titleSize = 16.sp, titleLineHeight = 24.sp, titleWeight = FontWeight.Medium, titleMaxLines = 2,
        metaSize = 12.sp, metaGap = 7.dp, metaTop = 9.dp,
    )
}

private data class PostTileSpec(
    val aspectRatio: Float,
    val imageRadius: Dp,
    val belowPadding: Dp,
    val titleSize: TextUnit,
    val titleLineHeight: TextUnit,
    val titleWeight: FontWeight,
    val titleLetterSpacing: TextUnit,
    val metaSize: TextUnit,
    val metaGap: Dp,
    val metaTop: Dp,
    val hideCategory: Boolean,
)

private fun PostTileStyle.spec(): PostTileSpec = when (this) {
    PostTileStyle.WIDE -> PostTileSpec(
        aspectRatio = 1.75f, imageRadius = 8.dp, belowPadding = 11.dp,
        titleSize = 18.sp, titleLineHeight = 25.7.sp, titleWeight = FontWeight.Medium, titleLetterSpacing = 0.sp,
        metaSize = 13.sp, metaGap = 9.dp, metaTop = 7.dp, hideCategory = false,
    )
    PostTileStyle.DUO -> PostTileSpec(
        aspectRatio = 1.63f, imageRadius = 8.dp, belowPadding = 9.dp,
        titleSize = 16.5.sp, titleLineHeight = 24.1.sp, titleWeight = FontWeight.Medium, titleLetterSpacing = 0.sp,
        metaSize = 12.sp, metaGap = 7.dp, metaTop = 7.dp, hideCategory = false,
    )
    PostTileStyle.PHONE_FEATURED -> PostTileSpec(
        aspectRatio = 1.78f, imageRadius = 8.dp, belowPadding = 10.dp,
        titleSize = 20.sp, titleLineHeight = 29.6.sp, titleWeight = FontWeight.Medium, titleLetterSpacing = (-0.15).sp,
        metaSize = 13.sp, metaGap = 7.dp, metaTop = 6.dp, hideCategory = false,
    )
    PostTileStyle.PHONE -> PostTileSpec(
        aspectRatio = 1.51f, imageRadius = 6.dp, belowPadding = 7.dp,
        titleSize = 15.sp, titleLineHeight = 22.2.sp, titleWeight = FontWeight.Medium, titleLetterSpacing = 0.sp,
        metaSize = 12.sp, metaGap = 7.dp, metaTop = 5.dp, hideCategory = true,
    )
}

/**
 * 单列列表项（去卡片化）：没有圆角底、没有成组卡片，靠留白 + 1px outlineVariant 细线分层。
 * 无摘要、无时长、无 HOT 徽章 —— PostSummary 没有这些字段。
 */
@Composable
internal fun PostListRow(
    post: PostSummary,
    imageLoader: ArticleImageLoader,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: PostRowStyle = PostRowStyle.WIDE,
    selected: Boolean = false,
    showDivider: Boolean = true,
) {
    val spec = style.spec()
    val colors = MaterialTheme.colorScheme
    val paneSelected = selected && style == PostRowStyle.PANE
    Column(modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth()) {
            if (paneSelected) {
                Box(
                    Modifier
                        .matchParentSize()
                        .background(colors.primaryContainer.copy(alpha = 0.5f)),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onClick)
                    .semantics { this.selected = selected }
                    .padding(horizontal = spec.horizontalPadding, vertical = spec.verticalPadding),
                horizontalArrangement = Arrangement.spacedBy(spec.gap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    if (style == PostRowStyle.WIDE || style == PostRowStyle.WIDE_PAGE) {
                        PostMeta(
                            post = post,
                            fontSize = spec.metaSize,
                            gap = spec.metaGap,
                            hideCategory = false,
                            modifier = Modifier.padding(bottom = spec.metaTop),
                        )
                        Text(
                            text = post.title,
                            fontSize = spec.titleSize,
                            lineHeight = spec.titleLineHeight,
                            fontWeight = spec.titleWeight,
                            color = if (paneSelected) colors.primary else colors.onSurface,
                            maxLines = spec.titleMaxLines,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        Text(
                            text = post.title,
                            fontSize = spec.titleSize,
                            lineHeight = spec.titleLineHeight,
                            fontWeight = spec.titleWeight,
                            color = if (paneSelected) colors.primary else colors.onSurface,
                            maxLines = spec.titleMaxLines,
                            overflow = TextOverflow.Ellipsis,
                        )
                        PostMeta(
                            post = post,
                            fontSize = spec.metaSize,
                            gap = spec.metaGap,
                            hideCategory = false,
                            modifier = Modifier.padding(top = spec.metaTop),
                        )
                    }
                }
                if (!post.coverUrl.isNullOrBlank()) {
                    PostCoverThumbnail(
                        coverUrl = post.coverUrl,
                        imageLoader = imageLoader,
                        modifier = Modifier
                            .size(width = spec.imageWidth, height = spec.imageHeight)
                            .clip(RoundedCornerShape(spec.imageRadius)),
                    )
                }
            }
            if (paneSelected) {
                Box(Modifier.matchParentSize()) {
                    Box(
                        Modifier
                            .align(Alignment.CenterStart)
                            .width(4.dp)
                            .fillMaxHeight(0.72f)
                            .background(
                                colors.primary,
                                RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp),
                            ),
                    )
                }
            }
        }
        if (showDivider && !paneSelected) {
            HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant)
        }
    }
}

/** 封面网格瓦片（去卡片化）：封面 + 标题 + 元信息，没有底色圆角卡。 */
@Composable
internal fun PostGridTile(
    post: PostSummary,
    imageLoader: ArticleImageLoader,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: PostTileStyle = PostTileStyle.WIDE,
    selected: Boolean = false,
) {
    val spec = style.spec()
    val colors = MaterialTheme.colorScheme
    val highlighted = selected && style == PostTileStyle.DUO
    val coverModifier = Modifier
        .fillMaxWidth()
        .aspectRatio(spec.aspectRatio)
        .then(
            if (highlighted) {
                Modifier.drawWithContent {
                    drawContent()
                    val gap = 2.dp.toPx()
                    drawRoundRect(
                        color = colors.primary,
                        topLeft = Offset(-gap, -gap),
                        size = Size(size.width + gap * 2, size.height + gap * 2),
                        cornerRadius = CornerRadius(spec.imageRadius.toPx() + gap),
                        style = Stroke(width = 3.dp.toPx()),
                    )
                }
            } else {
                Modifier
            },
        )
        .clip(RoundedCornerShape(spec.imageRadius))

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .semantics { this.selected = selected },
    ) {
        PostCoverThumbnail(
            coverUrl = post.coverUrl,
            imageLoader = imageLoader,
            previewSize = 960,
            modifier = coverModifier,
        )
        Spacer(Modifier.height(spec.belowPadding))
        Text(
            text = post.title,
            fontSize = spec.titleSize,
            lineHeight = spec.titleLineHeight,
            fontWeight = if (highlighted) FontWeight.Bold else spec.titleWeight,
            letterSpacing = spec.titleLetterSpacing,
            color = if (highlighted) colors.primary else colors.onSurface,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        PostMeta(
            post = post,
            fontSize = spec.metaSize,
            gap = spec.metaGap,
            hideCategory = spec.hideCategory,
            modifier = Modifier.padding(top = spec.metaTop),
        )
    }
}

@Composable
private fun PostMeta(
    post: PostSummary,
    fontSize: TextUnit,
    gap: Dp,
    hideCategory: Boolean,
    modifier: Modifier = Modifier,
) {
    val category = if (hideCategory) null else post.categories.firstOrNull { it.isNotBlank() }
    val author = post.author?.takeIf { it.isNotBlank() }
    val time = post.publishedLabel?.takeIf { it.isNotBlank() }
    if (category == null && author == null && time == null) return
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(gap),
    ) {
        if (category != null) {
            Text(
                text = category,
                fontSize = fontSize,
                lineHeight = fontSize * 1.3f,
                fontWeight = FontWeight.Medium,
                color = colors.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            MetaDot()
        }
        if (author != null) {
            Text(
                text = author,
                fontSize = fontSize,
                lineHeight = fontSize * 1.3f,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (time != null) MetaDot()
        }
        if (time != null) {
            Text(
                text = time,
                fontSize = fontSize,
                lineHeight = fontSize * 1.3f,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MetaDot() {
    Box(
        Modifier
            .size(3.dp)
            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f), CircleShape),
    )
}

// ── 兼容旧调用方（profile 等模块仍用旧名） ──────────────────────────────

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
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
