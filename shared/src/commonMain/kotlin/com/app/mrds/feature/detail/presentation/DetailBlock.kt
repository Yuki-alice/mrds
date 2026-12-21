package com.app.mrds.feature.detail.presentation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.ui.theme.ReadingSerif
import com.app.mrds.core.ui.theme.readerBody
import com.app.mrds.core.model.PostBlock
import okio.Path.Companion.toPath

private fun PostBlock.Text.isHeadingBlock(): Boolean {
    val k = kind.trim().lowercase()
    return k.length == 2 && k[0] == 'h' && k[1] in "123456"
}

private fun PostBlock.isHeadingBlock(): Boolean = this is PostBlock.Text && isHeadingBlock()

/**
 * 相邻 block 之间的竖直间距，按 style.css 的 margin 折算（margin 折叠取大者）：
 * - 段落与段落：宽 12 / 手机 15（.wide .reader .copy p+p 覆盖 .copy p+p）；
 * - h4 margin 23/22 上下 9/8；figure margin 20/18 上下，movie 顶部 23/18；
 * - 第一个 block 跟着 .copy 的 margin-top（21 / 20 / 专注 27）。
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
    val beforeHeading = if (isCompact) 22.dp else 22.dp
    val beforeFigure = if (isCompact) 18.dp else 20.dp
    val beforeVideo = if (isCompact) 18.dp else 23.dp
    return when {
        previous != null && previous.isHeadingBlock() -> afterHeading
        previous is PostBlock.Image || previous is PostBlock.Video -> afterFigure
        block.isHeadingBlock() -> beforeHeading
        block is PostBlock.Image -> beforeFigure
        block is PostBlock.Video -> beforeVideo
        else -> paragraphGap
    }
}

/**
 * 一个正文块的渲染。视频块由调用方用 slot 传入，组件本身不依赖详情页状态。
 * 排版数值来自 MRDS Complete 的 .copy / .still / .movie。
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
) {
    val uriHandler = LocalUriHandler.current
    val bodyScale = bodyTextSizeSp.coerceIn(14, 24) / 16f
    when (block) {
        is PostBlock.Text -> {
            if (block.isHeadingBlock()) {
                val size = (if (isCompact) 21f else 23f) * bodyScale
                Text(
                    text = block.value,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = ReadingSerif,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = size.sp,
                        lineHeight = (size * 1.6f).sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = modifier.fillMaxWidth(),
                )
            } else {
                Text(
                    text = block.value,
                    style = MaterialTheme.typography.bodyLarge.readerBody(bodyTextSizeSp, isCompact, isFocus),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = modifier.fillMaxWidth(),
                )
            }
        }
        is PostBlock.Hyperlink -> Text(
            text = block.label.ifBlank { block.url },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
            textDecoration = TextDecoration.Underline,
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp))
                .clickable(
                    enabled = block.url.isNotBlank(),
                    onClickLabel = "打开链接",
                    role = Role.Button,
                ) {
                    try {
                        uriHandler.openUri(block.url)
                    } catch (_: IllegalArgumentException) {
                        // Ignore malformed links from parsed content.
                    }
                }
                .padding(vertical = 4.dp),
        )
        is PostBlock.Image -> {
            val req = remember(imageLoader, block.url, localImagePath) {
                localImagePath?.toPath() ?: imageLoader.request(block.url, previewSize = 1280)
            }
            val aspect = when {
                isCompact -> if (isHeroImage && !isFocus) 1.49f else 1.65f
                isFocus -> if (isHeroImage) 2.3f else 2.4f
                else -> if (isHeroImage) 1.75f else 2.4f
            }
            Column(modifier.fillMaxWidth()) {
                AsyncImage(
                    model = req,
                    imageLoader = imageLoader.coil,
                    contentDescription = block.alt.ifBlank { null },
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(aspect)
                        .clip(RoundedCornerShape(if (isCompact) 0.dp else 4.dp))
                        .heightIn(min = 120.dp)
                        .clickable { onOpenImage(block.url) },
                )
                if (block.alt.isNotBlank()) {
                    Text(
                        text = block.alt,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = if (isCompact) 12.sp else 13.sp,
                        lineHeight = ((if (isCompact) 12f else 13f) * 1.6f).sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = if (isCompact) 8.dp else 9.dp)
                            .padding(horizontal = if (isCompact) 14.dp else 0.dp),
                    )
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
