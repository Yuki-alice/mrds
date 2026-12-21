package com.app.mrds.feature.detail.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalToggleButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.model.CommentList
import com.app.mrds.core.model.PostBlock
import com.app.mrds.core.model.PostComment
import com.app.mrds.core.ui.adaptive.WindowLayout
import com.app.mrds.core.ui.component.ArticleZoomImage
import com.app.mrds.core.ui.component.media.GalleryImage
import com.app.mrds.core.ui.component.media.MediaGalleryViewer
import com.app.mrds.core.ui.component.EmptyState
import com.app.mrds.core.ui.component.ErrorState
import com.app.mrds.core.ui.component.VerticalScrollbar
import com.app.mrds.core.ui.component.PostListSkeleton
import com.app.mrds.core.ui.component.media.VideoPlayerFullscreenDialog
import com.app.mrds.core.ui.component.media.formatDurationMs
import com.app.mrds.core.ui.icon.AppIcon
import com.app.mrds.core.ui.icon.AppIcons
import com.app.mrds.core.ui.theme.ThemeExtras
import com.app.mrds.core.ui.theme.tintColorSchemeForCover
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.openani.mediamp.compose.rememberMediampPlayer

@Composable
internal fun CommentsPane(
    listState: LazyListState,
    comments: CommentList?,
    isLoading: Boolean,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = comments?.let { "评论 (${it.count})" } ?: "评论",
                style = MaterialTheme.typography.titleMedium,
            )
            IconButton(onClick = onClose) {
                AppIcon(AppIcons.Close, contentDescription = "关闭评论")
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = ThemeExtras.semantic.hairlineDivider)
        when {
            isLoading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            comments == null || comments.items.isEmpty() -> EmptyState(
                title = "暂无评论",
                icon = AppIcons.ChatBubble,
            )
            else -> LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(comments.items, key = { it.id }) { comment ->
                    CommentCard(comment)
                }
            }
        }
    }
}

@Composable
private fun CommentCard(comment: PostComment, depth: Int = 0) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = (depth * 14).dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val header = listOfNotNull(
            comment.author?.takeIf { it.isNotBlank() } ?: "匿名",
            comment.createdLabel?.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
        Text(
            text = header,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = comment.text,
            style = MaterialTheme.typography.bodyMedium,
        )
        if (depth < 2) {
            comment.children.take(3).forEach { child ->
                CommentCard(child, depth + 1)
            }
        }
    }
}
