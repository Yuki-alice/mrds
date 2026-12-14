package com.app.mrds.feature.profile.presentation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.model.LibraryPost
import com.app.mrds.core.mvi.CollectEffect
import com.app.mrds.core.ui.component.PostCoverThumbnail
import com.app.mrds.core.ui.icon.MrdsIcons
import com.app.mrds.core.ui.theme.MrdsThemeExtras
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

@Composable
internal fun ProfileRoute(
    onOpenFavorites: () -> Unit,
    onOpenWatchLater: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPost: (postId: String, title: String, coverUrl: String?) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ProfileViewModel = koinViewModel(),
    imageLoader: ArticleImageLoader = koinInject(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    CollectEffect(viewModel.effect) { effect ->
        when (effect) {
            ProfileUiEffect.NavigateToFavorites -> onOpenFavorites()
            ProfileUiEffect.NavigateToWatchLater -> onOpenWatchLater()
            ProfileUiEffect.NavigateToHistory -> onOpenHistory()
            ProfileUiEffect.NavigateToSettings -> onOpenSettings()
            is ProfileUiEffect.NavigateToDetail -> onOpenPost(effect.postId, effect.title, effect.coverUrl)
        }
    }

    ProfileScreen(
        state = state,
        imageLoader = imageLoader,
        onAction = viewModel::onAction,
        modifier = modifier,
    )
}

@Composable
internal fun ProfileScreen(
    state: ProfileUiState,
    imageLoader: ArticleImageLoader,
    onAction: (ProfileUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "我的",
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.recentHistory.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("最近看过", style = MaterialTheme.typography.titleSmall)
                    TextButton(onClick = { onAction(ProfileUiAction.OpenHistory) }) {
                        Text("全部")
                    }
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(state.recentHistory, key = { it.postId }) { post ->
                        RecentHistoryCard(
                            post = post,
                            imageLoader = imageLoader,
                            onClick = { onAction(ProfileUiAction.OpenPost(post)) },
                        )
                    }
                }
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    ProfileEntryRow(
                        icon = MrdsIcons.Bookmark,
                        title = "我的收藏",
                        count = state.favoriteCount,
                        onClick = { onAction(ProfileUiAction.OpenFavorites) },
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 0.5.dp,
                        color = MrdsThemeExtras.semantic.hairlineDivider,
                    )
                    ProfileEntryRow(
                        icon = MrdsIcons.Schedule,
                        title = "稍后看",
                        count = state.watchLaterCount,
                        onClick = { onAction(ProfileUiAction.OpenWatchLater) },
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 0.5.dp,
                        color = MrdsThemeExtras.semantic.hairlineDivider,
                    )
                    ProfileEntryRow(
                        icon = MrdsIcons.History,
                        title = "浏览历史",
                        count = state.historyCount,
                        onClick = { onAction(ProfileUiAction.OpenHistory) },
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
            ) {
                ProfileEntryRow(
                    icon = MrdsIcons.Settings,
                    title = "设置",
                    count = null,
                    onClick = { onAction(ProfileUiAction.OpenSettings) },
                )
            }
        }
    }
}

@Composable
private fun RecentHistoryCard(
    post: LibraryPost,
    imageLoader: ArticleImageLoader,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.width(156.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
    ) {
        Column {
            PostCoverThumbnail(
                coverUrl = post.coverUrl,
                title = post.title,
                imageLoader = imageLoader,
                previewSize = 480,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f)
                    .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)),
            )
            Text(
                text = post.title,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ProfileEntryRow(
    icon: ImageVector,
    title: String,
    count: Int?,
    onClick: () -> Unit,
) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        headlineContent = { Text(title) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (count != null && count > 0) {
                    Text(
                        text = count.toString(),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Icon(
                    imageVector = MrdsIcons.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    )
}
