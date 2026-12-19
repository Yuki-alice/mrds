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
import androidx.compose.material3.Icon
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
import com.app.mrds.core.ui.icon.AppIcons
import com.app.mrds.core.ui.theme.ThemeExtras
import com.app.mrds.core.ui.theme.tintColorSchemeForCover
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.openani.mediamp.compose.rememberMediampPlayer

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BottomExpressiveActionBar(
    state: DetailUiState,
    onAction: (DetailUiAction) -> Unit,
) {
    var downloadMenuExpanded by remember { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 2.dp,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        ) {
            val showLabels = maxWidth >= 420.dp
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilledTonalToggleButton(
                        checked = state.isFavorite,
                        onCheckedChange = { onAction(DetailUiAction.ToggleFavorite) },
                        modifier = Modifier.weight(1f),
                        shapes = ButtonGroupDefaults.connectedLeadingButtonShapes(),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                    ) {
                        Icon(
                            imageVector = if (state.isFavorite) AppIcons.Bookmark else AppIcons.BookmarkBorder,
                            contentDescription = "收藏",
                            modifier = Modifier.size(18.dp),
                        )
                        if (showLabels) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("收藏", maxLines = 1)
                        }
                    }
                    FilledTonalToggleButton(
                        checked = state.isWatchLater,
                        onCheckedChange = { onAction(DetailUiAction.ToggleWatchLater) },
                        modifier = Modifier.weight(1f),
                        shapes = ButtonGroupDefaults.connectedMiddleButtonShapes(),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                    ) {
                        Icon(
                            imageVector = AppIcons.Schedule,
                            contentDescription = "稍后看",
                            modifier = Modifier.size(18.dp),
                        )
                        if (showLabels) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("稍后看", maxLines = 1)
                        }
                    }
                    FilledTonalToggleButton(
                        checked = state.commentsOpen,
                        onCheckedChange = { onAction(DetailUiAction.ToggleComments) },
                        modifier = Modifier.weight(1f),
                        shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                    ) {
                        Icon(
                            imageVector = AppIcons.ChatBubble,
                            contentDescription = state.comments?.let { "评论(${it.count})" } ?: "评论",
                            modifier = Modifier.size(18.dp),
                        )
                        if (showLabels) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(state.comments?.let { "评论(${it.count})" } ?: "评论", maxLines = 1)
                        } else if (state.comments != null) {
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("${state.comments.count}", maxLines = 1)
                        }
                    }
                }

                Box {
                    SplitButtonLayout(
                        leadingButton = {
                            SplitButtonDefaults.TonalLeadingButton(
                                onClick = { onAction(DetailUiAction.DownloadFullPost) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                Icon(
                                    imageVector = AppIcons.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("下载", maxLines = 1)
                            }
                        },
                        trailingButton = {
                            SplitButtonDefaults.TonalTrailingButton(
                                checked = downloadMenuExpanded,
                                onCheckedChange = { downloadMenuExpanded = it },
                            ) {
                                Icon(
                                    imageVector = AppIcons.KeyboardArrowDown,
                                    contentDescription = "更多下载选项",
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        },
                    )
                    DropdownMenu(
                        expanded = downloadMenuExpanded,
                        onDismissRequest = { downloadMenuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("仅下载视频") },
                            onClick = {
                                downloadMenuExpanded = false
                                onAction(DetailUiAction.DownloadVideosOnly)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("仅下载图片") },
                            onClick = {
                                downloadMenuExpanded = false
                                onAction(DetailUiAction.DownloadImagesOnly)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun WideRightRailToolbar(
    state: DetailUiState,
    onAction: (DetailUiAction) -> Unit,
) {
    var downloadMenuExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxHeight().width(64.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.fillMaxHeight().padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            IconButton(onClick = { onAction(DetailUiAction.ToggleFavorite) }) {
                Icon(
                    imageVector = if (state.isFavorite) AppIcons.Bookmark else AppIcons.BookmarkBorder,
                    contentDescription = "收藏",
                    tint = if (state.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = { onAction(DetailUiAction.ToggleWatchLater) }) {
                Icon(
                    imageVector = AppIcons.Schedule,
                    contentDescription = "稍后看",
                    tint = if (state.isWatchLater) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = { onAction(DetailUiAction.ToggleComments) }) {
                Icon(
                    imageVector = AppIcons.ChatBubble,
                    contentDescription = "评论",
                    tint = if (state.commentsOpen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = { onAction(DetailUiAction.ToggleFullscreen) }) {
                Icon(
                    imageVector = if (state.isImmersiveFullscreen) AppIcons.CloseFullscreen else AppIcons.OpenInFull,
                    contentDescription = "全屏沉浸切换",
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            Box {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(onClick = { onAction(DetailUiAction.DownloadFullPost) }) {
                        Icon(AppIcons.Download, contentDescription = "下载整帖")
                    }
                    IconButton(onClick = { downloadMenuExpanded = true }) {
                        Icon(AppIcons.KeyboardArrowDown, contentDescription = "下载视频或图片")
                    }
                }
                DropdownMenu(
                    expanded = downloadMenuExpanded,
                    onDismissRequest = { downloadMenuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("下载整帖") },
                        onClick = {
                            downloadMenuExpanded = false
                            onAction(DetailUiAction.DownloadFullPost)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("仅下载视频") },
                        onClick = {
                            downloadMenuExpanded = false
                            onAction(DetailUiAction.DownloadVideosOnly)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("仅下载图片") },
                        onClick = {
                            downloadMenuExpanded = false
                            onAction(DetailUiAction.DownloadImagesOnly)
                        },
                    )
                }
            }
        }
    }
}
