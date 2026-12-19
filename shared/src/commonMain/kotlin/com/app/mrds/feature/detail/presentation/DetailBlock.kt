package com.app.mrds.feature.detail.presentation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.model.PostBlock

/** 一个正文块的渲染。视频块由调用方用 slot 传入，组件本身不依赖详情页状态。 */
@Composable
internal fun DetailBlockContent(
    block: PostBlock,
    bodyTextSizeSp: Int,
    imageLoader: ArticleImageLoader,
    onOpenImage: (url: String) -> Unit,
    videoContent: @Composable (PostBlock.Video) -> Unit,
) {
    when (block) {
        is PostBlock.Text -> Text(
            text = block.value,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = bodyTextSizeSp.sp,
                lineHeight = (bodyTextSizeSp * 1.6f).sp,
            ),
        )
        is PostBlock.Hyperlink -> Text(
            text = block.label.ifBlank { block.url },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        is PostBlock.Image -> {
            val req = remember(imageLoader, block.url) {
                imageLoader.request(block.url, previewSize = 1280)
            }
            AsyncImage(
                model = req,
                imageLoader = imageLoader.coil,
                contentDescription = block.alt.ifBlank { null },
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .heightIn(min = 120.dp)
                    .clickable { onOpenImage(block.url) },
            )
        }
        is PostBlock.Video -> videoContent(block)
        is PostBlock.Missing -> Unit
    }
}
