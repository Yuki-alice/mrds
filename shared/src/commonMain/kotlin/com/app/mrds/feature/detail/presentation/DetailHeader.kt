package com.app.mrds.feature.detail.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.mrds.core.model.PostDetail
import com.app.mrds.core.ui.theme.ReadingSerif

/**
 * 文章标题区（MRDS Complete §C）：
 * - h2 宽 34sp / 手机 26sp，serif，700，行高 1.4–1.5；
 * - meta 14/13，只有专注阅读才把频道名放在 meta 里（居中）；
 * - 不再有旧 header 卡片、标签 chips 和分隔线。
 */
@Composable
internal fun DetailHeader(
    detail: PostDetail,
    onCategory: (slug: String, name: String) -> Unit,
    onTag: (slug: String, label: String) -> Unit,
    modifier: Modifier = Modifier,
    isFocus: Boolean = false,
    isCompact: Boolean = false,
) {
    val titleSize = when {
        isFocus && !isCompact -> 39.sp
        !isFocus && !isCompact -> 34.sp
        else -> 26.sp
    }
    val titleLineHeight = if (isCompact) 1.5f else 1.4f
    val titleLetterSpacing = when {
        isFocus && !isCompact -> 0.6.sp
        isCompact -> (-0.5).sp
        else -> 0.15.sp
    }
    val metaSize = if (isCompact) 13.sp else 14.sp
    val metaTop = when {
        isFocus && !isCompact -> 15.dp
        isCompact -> 10.dp
        else -> 12.dp
    }
    val category = detail.categories.firstOrNull()

    Column(modifier) {
        Text(
            text = detail.title,
            style = MaterialTheme.typography.headlineSmall.copy(
                fontFamily = ReadingSerif,
                fontWeight = FontWeight.Bold,
                fontSize = titleSize,
                lineHeight = titleSize * titleLineHeight,
                letterSpacing = titleLetterSpacing,
                textAlign = if (isFocus) TextAlign.Center else TextAlign.Start,
            ),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth(),
        )
        val author = detail.author?.takeIf { it.isNotBlank() }
        val published = detail.publishedLabel?.takeIf { it.isNotBlank() }
        val hasMeta = author != null || published != null || (isFocus && category != null)
        if (hasMeta) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = metaTop),
                horizontalArrangement = if (isFocus) Arrangement.Center else Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                var first = true
                if (isFocus && category != null) {
                    Text(
                        text = category.name,
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = metaSize,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { onCategory(category.slug, category.name) },
                    )
                    first = false
                }
                if (author != null) {
                    if (!first) MetaDot()
                    Text(text = author, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = metaSize)
                    first = false
                }
                if (published != null) {
                    if (!first) MetaDot()
                    Text(text = published, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = metaSize)
                }
            }
        }
    }
}

@Composable
private fun MetaDot() {
    Box(
        modifier = Modifier
            .padding(horizontal = 9.dp)
            .size(3.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)),
    )
}
