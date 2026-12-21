package com.app.mrds.feature.profile.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.model.LibraryPost
import com.app.mrds.core.ui.component.PostCoverThumbnail
import com.app.mrds.core.ui.icon.AppIcon
import com.app.mrds.core.ui.icon.AppIcons
import kotlin.time.Clock

/**
 * 「我的」各分区与二级列表共用的条目行：
 * 宽屏为设计稿的 long row（21sp 标题 + 189×114 封面），手机为紧凑 row（17sp 标题 + 103×77 封面）。
 */
@Composable
internal fun LibraryPostRow(
    post: LibraryPost,
    imageLoader: ArticleImageLoader,
    timeMillis: Long?,
    wide: Boolean,
    showBookmark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val nowMillis = remember(post) { Clock.System.now().toEpochMilliseconds() }

    Row(
        modifier
            .fillMaxWidth()
            .background(if (hovered) colors.surfaceContainerLow else Color.Transparent)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = if (wide) 10.dp else 0.dp, vertical = if (wide) 16.dp else 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (wide) 25.dp else 12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (wide) 0.dp else 4.dp)) {
            if (wide) {
                LibraryPostMeta(post, timeMillis, nowMillis, wide)
                Spacer(Modifier.height(8.dp))
            }
            Text(
                post.title,
                fontSize = if (wide) 21.sp else 17.sp,
                lineHeight = if (wide) 30.sp else 25.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!wide) {
                Spacer(Modifier.height(2.dp))
                LibraryPostMeta(post, timeMillis, nowMillis, wide)
            }
        }
        PostCoverThumbnail(
            coverUrl = post.coverUrl,
            imageLoader = imageLoader,
            modifier = Modifier
                .size(width = if (wide) 189.dp else 103.dp, height = if (wide) 114.dp else 77.dp)
                .clip(RoundedCornerShape(6.dp)),
            previewSize = if (wide) 480 else 320,
        )
        if (showBookmark) {
            AppIcon(
                AppIcons.Bookmark,
                filled = post.isFavorite,
                contentDescription = if (post.isFavorite) "已收藏" else "未收藏",
                modifier = Modifier.size(22.dp),
                tint = if (post.isFavorite) colors.primary else colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LibraryPostMeta(
    post: LibraryPost,
    timeMillis: Long?,
    nowMillis: Long,
    wide: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val category = post.categories.firstOrNull { it.isNotBlank() }
    val age = relativeTimeLabel(timeMillis, nowMillis)
    val text = buildAnnotatedString {
        var first = true
        fun sep() {
            if (!first) append("  ·  ")
            first = false
        }
        if (category != null) {
            sep()
            withStyle(SpanStyle(color = colors.primary, fontWeight = FontWeight.Medium)) { append(category) }
        }
        post.author?.takeIf { it.isNotBlank() }?.let { sep(); append(it) }
        age?.let { sep(); append(it) }
    }
    if (text.isNotEmpty()) {
        Text(text, fontSize = if (wide) 13.sp else 12.sp, color = colors.onSurfaceVariant)
    }
}

internal fun relativeTimeLabel(timeMillis: Long?, nowMillis: Long): String? {
    if (timeMillis == null) return null
    val diff = (nowMillis - timeMillis).coerceAtLeast(0L)
    val minutes = diff / 60_000L
    return when {
        minutes < 1L -> "刚刚"
        minutes < 60L -> "$minutes 分钟前"
        minutes < 60L * 24L -> "${minutes / 60L} 小时前"
        minutes < 60L * 24L * 30L -> "${minutes / (60L * 24L)} 天前"
        else -> "${minutes / (60L * 24L * 30L)} 个月前"
    }
}
