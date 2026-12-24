package com.app.mrds.feature.detail.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.model.PostBlock
import com.app.mrds.core.ui.icon.AppIcon
import com.app.mrds.core.ui.icon.AppIcons
import com.app.mrds.core.ui.theme.AppShapeTokens
import com.app.mrds.core.ui.theme.ReadingSerif
import com.app.mrds.core.ui.theme.readerBody
import okio.Path.Companion.toPath

private fun PostBlock.Text.isHeadingBlock(): Boolean {
    val k = kind.trim().lowercase()
    return k.length == 2 && k[0] == 'h' && k[1] in "123456"
}

private fun PostBlock.isHeadingBlock(): Boolean = this is PostBlock.Text && isHeadingBlock()

private fun PostBlock.Text.isListItem(): Boolean = kind.trim().equals("li", ignoreCase = true)
private fun PostBlock.Text.isQuote(): Boolean = kind.trim().equals("blockquote", ignoreCase = true)

private val internalPostUrl = Regex("""^(?:https?://[^/?#]+)?/archives/(\d+)(?:[/?#].*)?$""", RegexOption.IGNORE_CASE)

/** Matches in-site article URLs so related-post links open inside the app instead of a browser. */
internal fun articlePostIdFromUrl(url: String): String? =
    internalPostUrl.matchEntire(url.trim())?.groupValues?.get(1)

internal fun coerceImageAspectRatio(width: Int, height: Int): Float? {
    if (width <= 0 || height <= 0) return null
    val ratio = width.toFloat() / height.toFloat()
    if (!ratio.isFinite()) return null
    return ratio.coerceIn(0.2f, 4f)
}

/** Keeps inline image containers at their known aspect ratio across lazy-scroll disposal and revisits. */
internal object ArticleImageAspectRatioCache {
    private val ratios = mutableStateMapOf<String, Float>()

    fun ratioFor(key: String): Float? = ratios[key]

    fun record(key: String, width: Int, height: Int): Float? {
        val ratio = coerceImageAspectRatio(width, height) ?: return null
        ratios[key] = ratio
        return ratio
    }

    fun remove(key: String) {
        ratios.remove(key)
    }
}

/**
 * 相邻 block 之间的竖直间距，按 style.css 的 margin 折算（margin 折叠取大者）：
 * - 段落与段落：宽 12 / 手机 15；连续列表项与相邻链接收紧，避免正文松散断裂；
 * - 标题上下 22 / 8–9；媒体上下 18–23；第一个 block 21 / 20 / 专注 27。
 */
internal fun detailBlockTopGap(
    previous: PostBlock?,
    block: PostBlock,
    isFirstBlock: Boolean,
    isCompact: Boolean,
    isFocus: Boolean,
): Dp {
    if (isFirstBlock) {
        return when {
            isFocus -> 27.dp
            isCompact -> 20.dp
            else -> 21.dp
        }
    }
    val paragraphGap = when {
        isCompact -> 15.dp
        isFocus -> 15.dp
        else -> 12.dp
    }
    val afterHeading = if (isCompact) 8.dp else 9.dp
    val afterFigure = if (isCompact) 17.dp else 18.dp
    val beforeHeading = 22.dp
    val beforeFigure = if (isCompact) 18.dp else 20.dp
    val beforeVideo = if (isCompact) 18.dp else 23.dp
    return when {
        previous != null && previous.isHeadingBlock() -> afterHeading
        block.isHeadingBlock() -> beforeHeading
        previous is PostBlock.Text && previous.isListItem() && block is PostBlock.Text && block.isListItem() -> 6.dp
        previous is PostBlock.Hyperlink || block is PostBlock.Hyperlink -> 8.dp
        previous is PostBlock.Image || previous is PostBlock.Video -> afterFigure
        block is PostBlock.Image -> beforeFigure
        block is PostBlock.Video -> beforeVideo
        else -> paragraphGap
    }
}

/**
 * 一个正文块的渲染。视频块由调用方用 slot 传入，组件本身不依赖任何 feature 状态。
 * 正文图只展示和点击打开阅读器，不在阅读流内缩放。
 */
@Composable
internal fun DetailBlockContent(
    block: PostBlock,
    bodyTextSizeSp: Int,
    isCompact: Boolean,
    isFocus: Boolean,
    isHeroImage: Boolean,
    imageLoader: ArticleImageLoader,
    localImagePath: String?,
    onOpenImage: (url: String) -> Unit,
    videoContent: @Composable (PostBlock.Video) -> Unit,
    modifier: Modifier = Modifier,
    onOpenInternalPost: ((postId: String) -> Unit)? = null,
) {
    val uriHandler = LocalUriHandler.current
    val bodyScale = bodyTextSizeSp.coerceIn(14, 24) / 16f
    when (block) {
        is PostBlock.Text -> when {
            block.isHeadingBlock() -> {
                val base = when (block.kind.trim().lowercase()) {
                    "h1", "h2" -> if (isCompact) 21f else 23f
                    "h3" -> if (isCompact) 19f else 21f
                    else -> if (isCompact) 17f else 19f
                }
                val size = base * bodyScale
                Text(
                    text = block.value,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = ReadingSerif,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = size.sp,
                        lineHeight = (size * 1.55f).sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = modifier.fillMaxWidth(),
                )
            }
            block.isQuote() -> Row(
                modifier = modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .padding(vertical = 2.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = block.value,
                    style = MaterialTheme.typography.bodyLarge.readerBody(bodyTextSizeSp, isCompact, isFocus),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
            }
            block.isListItem() -> {
                val raw = block.value.trimStart()
                val body = if (raw.startsWith("•") || raw.startsWith("·")) raw.drop(1).trimStart() else block.value
                Row(modifier = modifier.fillMaxWidth().padding(start = 2.dp)) {
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.bodyLarge.readerBody(bodyTextSizeSp, isCompact, isFocus),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodyLarge.readerBody(bodyTextSizeSp, isCompact, isFocus),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            else -> Text(
                text = block.value,
                style = MaterialTheme.typography.bodyLarge.readerBody(bodyTextSizeSp, isCompact, isFocus),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = modifier.fillMaxWidth(),
            )
        }
        is PostBlock.Hyperlink -> Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .clickable(
                    enabled = block.url.isNotBlank(),
                    onClickLabel = "打开链接",
                    role = Role.Button,
                ) {
                    val postId = articlePostIdFromUrl(block.url)
                    if (postId != null && onOpenInternalPost != null) {
                        onOpenInternalPost(postId)
                    } else {
                        try {
                            uriHandler.openUri(block.url)
                        } catch (_: IllegalArgumentException) {
                            // Ignore malformed links from parsed content.
                        }
                    }
                }
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Text(
                text = block.label.ifBlank { block.url },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            AppIcon(
                symbol = AppIcons.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
        }
        is PostBlock.Image -> {
            val imageKey = localImagePath ?: block.url
            val cachedRatio = ArticleImageAspectRatioCache.ratioFor(imageKey)
            var loadFailed by remember(block.url, localImagePath) { mutableStateOf(false) }
            var retryToken by remember(block.url, localImagePath) { mutableIntStateOf(0) }
            val req = remember(imageLoader, block.url, localImagePath, retryToken) {
                localImagePath?.toPath() ?: imageLoader.request(block.url, previewSize = 1280).newBuilder()
                    // Coil skips re-execution when ImageRequest fields compare equal; vary memory key per retry.
                    .apply { if (retryToken > 0) memoryCacheKey("mrds-inline-retry-$retryToken-${block.url.hashCode()}") }
                    .build()
            }
            // Site alts are SEO labels; keep them only for a11y. Failed inline loads retry on tap.
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .aspectRatio(cachedRatio ?: 1.5f)
                    .clip(if (isCompact) RoundedCornerShape(0.dp) else AppShapeTokens.cover)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .clickable(
                        onClickLabel = if (loadFailed) "重试加载图片" else "查看大图",
                        role = Role.Button,
                        onClick = { if (loadFailed) retryToken++ else onOpenImage(block.url) },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = req,
                    imageLoader = imageLoader.coil,
                    contentDescription = block.alt.ifBlank { null },
                    contentScale = ContentScale.Fit,
                    onState = { state ->
                        loadFailed = state is AsyncImagePainter.State.Error
                        if (state is AsyncImagePainter.State.Success) {
                            ArticleImageAspectRatioCache.record(
                                imageKey,
                                state.result.image.width,
                                state.result.image.height,
                            )
                        }
                    },
                    modifier = Modifier.matchParentSize(),
                )
                if (loadFailed) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(12.dp),
                    ) {
                        AppIcon(
                            symbol = AppIcons.Refresh,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "图片加载失败，点此重试",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        is PostBlock.Video -> videoContent(block)
        is PostBlock.Missing -> MissingBlockPlaceholder(modifier)
    }
}

@Composable
private fun MissingBlockPlaceholder(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .padding(vertical = 4.dp),
    ) {
        Text(
            text = "这部分内容未能解析，可能已损坏或被站点移除",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
