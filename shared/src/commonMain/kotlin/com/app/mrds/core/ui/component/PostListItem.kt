package com.app.mrds.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.model.PostSummary
import com.app.mrds.core.ui.icon.MrdsIcons
import com.app.mrds.core.ui.theme.MrdsThemeExtras

@Composable
internal fun CompactPostRow(
    post: PostSummary,
    imageLoader: ArticleImageLoader,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showDivider: Boolean = true,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = post.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                PostMetadataLine(
                    post = post,
                )
            }
            PostCoverThumbnail(
                coverUrl = post.coverUrl,
                title = post.title,
                imageLoader = imageLoader,
                modifier = Modifier
                    .size(width = 104.dp, height = 76.dp)
                    .clip(RoundedCornerShape(12.dp)),
            )
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp),
                thickness = 0.5.dp,
                color = MrdsThemeExtras.semantic.hairlineDivider,
            )
        }
    }
}

@Composable
internal fun LargePostCard(
    post: PostSummary,
    imageLoader: ArticleImageLoader,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            PostCoverThumbnail(
                coverUrl = post.coverUrl,
                title = post.title,
                imageLoader = imageLoader,
                previewSize = 960,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = post.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                PostMetadataLine(post = post)
            }
        }
    }
}

@Composable
private fun PostMetadataLine(
    post: PostSummary,
    modifier: Modifier = Modifier,
) {
    val metaText = remember(post.categories, post.author, post.publishedLabel) {
        buildList {
            post.categories.firstOrNull()?.takeIf { it.isNotBlank() }?.let(::add)
            post.author?.takeIf { it.isNotBlank() }?.let(::add)
            post.publishedLabel?.takeIf { it.isNotBlank() }?.let(::add)
        }.joinToString(" · ")
    }
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (post.hot) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MrdsThemeExtras.semantic.hotBadgeContainer,
            ) {
                Text(
                    text = "HOT",
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MrdsThemeExtras.semantic.hotBadgeContent,
                )
            }
        }
        if (metaText.isNotEmpty()) {
            Text(
                text = metaText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun PostCoverThumbnail(
    coverUrl: String?,
    title: String,
    imageLoader: ArticleImageLoader,
    modifier: Modifier = Modifier,
    previewSize: Int = 384,
) {
    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerLow),
        contentAlignment = Alignment.Center,
    ) {
        if (coverUrl.isNullOrBlank()) {
            Icon(
                imageVector = MrdsIcons.Image,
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
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
