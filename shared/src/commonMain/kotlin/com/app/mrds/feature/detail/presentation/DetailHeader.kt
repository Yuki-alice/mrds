package com.app.mrds.feature.detail.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.mrds.core.model.PostDetail
import com.app.mrds.core.model.PostLink
import com.app.mrds.core.ui.theme.ReadingSerif
import io.ktor.http.decodeURLPart

private val tagSlugPathRegex = Regex("""(?:^|/)tag/([^/?#]+)""", RegexOption.IGNORE_CASE)

/** Extracts and URL-decodes the segment after `/tag/`; falls back to the visible tag text on malformed URLs. */
internal fun tagSlugFromLink(tag: PostLink): String {
    val fallback = tag.text.trim()
    val rawSegment = tagSlugPathRegex.find(tag.url.trim())
        ?.groupValues?.getOrNull(1)
        ?.takeIf { it.isNotBlank() }
        ?: return fallback
    return runCatching { rawSegment.decodeURLPart() }
        .getOrNull()
        ?.takeIf { it.isNotBlank() }
        ?: fallback
}

/**
 * 文章标题区（MRDS Complete §C）：
 * - h2 宽 34sp / 手机 26sp，serif，700，行高 1.4–1.5；
 * - meta 14/13，只有专注阅读才把频道名放在 meta 里（居中）；
 * - 不套 header 卡片或分隔线，作者与标签提供到话题页的入口。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DetailHeader(
    detail: PostDetail,
    onCategory: (slug: String, name: String) -> Unit,
    onTag: (slug: String, label: String) -> Unit,
    onAuthor: (authorId: String, name: String) -> Unit = { _, _ -> },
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
        val published = formatPublishedLabel(detail.publishedLabel)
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
                    val authorId = detail.authorId?.trim().orEmpty()
                    Text(
                        text = author,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = metaSize,
                        modifier = if (authorId.isNotEmpty()) {
                            Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .clickable(role = Role.Button) { onAuthor(authorId, author) }
                        } else {
                            Modifier
                        },
                    )
                    first = false
                }
                if (published != null) {
                    if (!first) MetaDot()
                    Text(text = published, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = metaSize)
                }
            }
        }
        if (detail.tags.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(
                    8.dp,
                    if (isFocus) Alignment.CenterHorizontally else Alignment.Start,
                ),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                detail.tags.forEach { tag ->
                    val label = tag.text.trim()
                    if (label.isNotEmpty()) {
                        AssistChip(
                            onClick = { onTag(tagSlugFromLink(tag), label) },
                            label = {
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

private val isoPublishedPattern = Regex("""^(\d{4}-\d{2}-\d{2})[T ](\d{2}:\d{2})(?::\d{2})?(?:Z|[+-]\d{2}:?\d{2})?$""")

/** Turns site ISO timestamps ("2026-12-10T19:50:00+07:00") into a compact reading date-time label. */
internal fun formatPublishedLabel(raw: String?): String? {
    val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val match = isoPublishedPattern.matchEntire(text) ?: return text
    return "${match.groupValues[1]} ${match.groupValues[2]}"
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
