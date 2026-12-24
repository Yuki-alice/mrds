package com.app.mrds.feature.detail.presentation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.app.mrds.core.model.DownloadKind
import com.app.mrds.core.model.DownloadState
import com.app.mrds.core.model.DownloadTask
import com.app.mrds.core.ui.component.IconTooltip
import com.app.mrds.core.ui.component.handPointer
import com.app.mrds.core.ui.icon.AppIcon
import com.app.mrds.core.ui.icon.AppIcons
import com.app.mrds.core.ui.theme.AppShapeTokens

/** Space after the final block lets it scroll completely clear of the floating controls. */
internal val ReaderToolbarClearance = 112.dp

internal enum class ReaderDownloadVisualState {
    IDLE,
    ACTIVE,
    COMPLETED,
}

/** Maps raw download tasks to the toolbar indicator; an active run takes precedence over an older completed task. */
internal fun readerDownloadVisualState(tasks: List<DownloadTask>): ReaderDownloadVisualState = when {
    tasks.any { it.state == DownloadState.RUNNING || it.state == DownloadState.QUEUED } ->
        ReaderDownloadVisualState.ACTIVE
    tasks.any {
        it.parentTaskId == null &&
            it.kind == DownloadKind.POST &&
            it.state == DownloadState.COMPLETED
    } -> ReaderDownloadVisualState.COMPLETED
    else -> ReaderDownloadVisualState.IDLE
}

/**
 * Stable bottom reader actions: favorite, watch later, comments, focus (medium+), and download.
 * Back stays in the read bar so there is only one back affordance on screen.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun FloatingReaderToolbar(
    state: DetailUiState,
    isCompact: Boolean,
    onAction: (DetailUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    var downloadMenu by remember(state.postId) { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme

    BoxWithConstraints(
        modifier = modifier.fillMaxWidth().padding(bottom = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        val compactDownloadMenu = maxWidth < 336.dp
        Surface(
            shape = AppShapeTokens.toolbarPill,
            color = colors.surfaceContainerHigh,
            border = BorderStroke(1.dp, colors.outlineVariant),
            shadowElevation = 3.dp,
            tonalElevation = 2.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                ReaderToolbarToggleButton(
                    icon = AppIcons.Bookmark,
                    filled = state.isFavorite,
                    checked = state.isFavorite,
                    contentDescription = if (state.isFavorite) "取消收藏" else "收藏",
                    onCheckedChange = { onAction(DetailUiAction.ToggleFavorite) },
                )
                ReaderToolbarToggleButton(
                    icon = AppIcons.Schedule,
                    filled = state.isWatchLater,
                    checked = state.isWatchLater,
                    contentDescription = if (state.isWatchLater) "移出稍后看" else "稍后看",
                    onCheckedChange = { onAction(DetailUiAction.ToggleWatchLater) },
                )
                ReaderToolbarToggleButton(
                    icon = AppIcons.ChatBubble,
                    filled = state.commentsOpen,
                    checked = state.commentsOpen,
                    contentDescription = if (state.commentsOpen) "关闭评论" else "评论",
                    onCheckedChange = { onAction(DetailUiAction.ToggleComments) },
                )
                if (!isCompact && !state.commentsOpen) {
                    ReaderToolbarIconButton(
                        icon = AppIcons.OpenInFull,
                        contentDescription = "专注阅读",
                        onClick = { onAction(DetailUiAction.ToggleFullscreen) },
                    )
                }

                val visualState = readerDownloadVisualState(state.postTasks)
                val leadingDescription = when (visualState) {
                    ReaderDownloadVisualState.IDLE -> "下载整帖"
                    ReaderDownloadVisualState.ACTIVE -> "下载中，查看或继续下载"
                    ReaderDownloadVisualState.COMPLETED -> "整帖已下载，再次下载"
                }

                if (compactDownloadMenu) {
                    Box {
                        ReaderToolbarIconButton(
                            icon = if (visualState == ReaderDownloadVisualState.COMPLETED) AppIcons.Check else AppIcons.Download,
                            contentDescription = "选择下载内容：$leadingDescription",
                            onClick = { downloadMenu = true },
                        )
                        DownloadOptionsMenu(
                            expanded = downloadMenu,
                            onDismiss = { downloadMenu = false },
                            onAction = onAction,
                        )
                    }
                } else {
                    Box {
                        SplitButtonLayout(
                            leadingButton = {
                                SplitButtonDefaults.LeadingButton(
                                    onClick = { onAction(DetailUiAction.DownloadFullPost) },
                                    modifier = Modifier.handPointer(),
                                ) {
                                    if (visualState == ReaderDownloadVisualState.ACTIVE) {
                                        Box(
                                            modifier = Modifier.size(24.dp).semantics {
                                                contentDescription = leadingDescription
                                            },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(20.dp),
                                                strokeWidth = 2.dp,
                                                color = LocalContentColor.current,
                                            )
                                        }
                                    } else {
                                        AppIcon(
                                            symbol = if (visualState == ReaderDownloadVisualState.COMPLETED) {
                                                AppIcons.Check
                                            } else {
                                                AppIcons.Download
                                            },
                                            contentDescription = leadingDescription,
                                        )
                                    }
                                }
                            },
                            trailingButton = {
                                SplitButtonDefaults.TrailingButton(
                                    onClick = { downloadMenu = !downloadMenu },
                                    modifier = Modifier.handPointer(),
                                ) {
                                    AppIcon(
                                        symbol = AppIcons.KeyboardArrowDown,
                                        contentDescription = "选择下载内容",
                                    )
                                }
                            },
                        )
                        DownloadOptionsMenu(
                            expanded = downloadMenu,
                            onDismiss = { downloadMenu = false },
                            onAction = onAction,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadOptionsMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onAction: (DetailUiAction) -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text("下载整帖") },
            leadingIcon = { AppIcon(AppIcons.Description, null) },
            onClick = { onDismiss(); onAction(DetailUiAction.DownloadFullPost) },
        )
        DropdownMenuItem(
            text = { Text("仅下载视频") },
            leadingIcon = { AppIcon(AppIcons.VideoLibrary, null) },
            onClick = { onDismiss(); onAction(DetailUiAction.DownloadVideosOnly) },
        )
        DropdownMenuItem(
            text = { Text("仅下载图片") },
            leadingIcon = { AppIcon(AppIcons.Image, null) },
            onClick = { onDismiss(); onAction(DetailUiAction.DownloadImagesOnly) },
        )
    }
}

@Composable
private fun ReaderToolbarIconButton(
    icon: AppIcons,
    contentDescription: String,
    onClick: () -> Unit,
    iconSize: Dp = 22.dp,
) {
    IconTooltip(label = contentDescription) {
        IconButton(
            onClick = onClick,
            modifier = Modifier.size(48.dp).handPointer(),
        ) {
            AppIcon(
                symbol = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

@Composable
private fun ReaderToolbarToggleButton(
    icon: AppIcons,
    checked: Boolean,
    contentDescription: String,
    onCheckedChange: (Boolean) -> Unit,
    filled: Boolean = false,
    iconSize: Dp = 22.dp,
) {
    val colors = MaterialTheme.colorScheme
    IconTooltip(label = contentDescription) {
        IconToggleButton(
            checked = checked,
            onCheckedChange = onCheckedChange,
            shape = CircleShape,
            colors = IconButtonDefaults.iconToggleButtonColors(
                containerColor = Color.Transparent,
                contentColor = colors.onSurfaceVariant,
                checkedContainerColor = colors.primaryContainer,
                checkedContentColor = colors.onPrimaryContainer,
            ),
            modifier = Modifier
                .size(48.dp)
                .handPointer(),
        ) {
            AppIcon(
                symbol = icon,
                contentDescription = contentDescription,
                filled = filled,
                tint = LocalContentColor.current,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}
