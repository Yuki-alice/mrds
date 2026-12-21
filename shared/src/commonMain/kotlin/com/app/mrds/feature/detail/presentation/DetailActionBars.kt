package com.app.mrds.feature.detail.presentation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.app.mrds.core.ui.icon.AppIcon
import com.app.mrds.core.ui.icon.AppIcons

// Space after the final block lets it scroll completely clear of the floating controls.
internal val ReaderToolbarClearance = 88.dp

/**
 * 悬浮阅读工具栏（flow.js tools() / style.css .tools）：
 * 相对正文窗格底部居中，底部 24（手机 31），高 62（手机 60），圆角 35，浮层色 + 阴影。
 * [返回] | [收藏][稍后看][评论][专注阅读(宽屏 read)] [下载组 下载 + chevron 下拉]。
 */
@Composable
internal fun FloatingReaderToolbar(
    state: DetailUiState,
    isCompact: Boolean,
    onAction: (DetailUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    var downloadMenu by remember(state.postId) { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val isDark = colors.background.luminance() < 0.5f
    val floatColor = if (isDark) colors.surfaceContainerHighest else colors.surfaceContainer
    val borderColor = if (isDark) Color.White.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.27f)

    BoxWithConstraints(
        modifier = modifier.fillMaxWidth().padding(bottom = if (isCompact) 31.dp else 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        val mergeDownload = maxWidth < 336.dp
        Surface(
            shape = RoundedCornerShape(35.dp),
            color = floatColor,
            border = BorderStroke(1.dp, borderColor),
            shadowElevation = 8.dp,
            tonalElevation = 0.dp,
            modifier = Modifier.height(if (isCompact) 60.dp else 62.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp).fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                ToolbarIconAction(
                    icon = AppIcons.ArrowBack,
                    contentDescription = "返回",
                    iconSize = 23,
                    onClick = { onAction(DetailUiAction.NavigateBack) },
                )
                ToolbarDivider()
                ToolbarIconAction(
                    icon = AppIcons.Bookmark,
                    filled = state.isFavorite,
                    contentDescription = if (state.isFavorite) "取消收藏" else "收藏",
                    iconSize = 21,
                    tint = if (state.isFavorite) colors.primary else colors.onSurface,
                    onClick = { onAction(DetailUiAction.ToggleFavorite) },
                )
                ToolbarIconAction(
                    icon = AppIcons.Schedule,
                    filled = state.isWatchLater,
                    contentDescription = "稍后看",
                    iconSize = 22,
                    tint = if (state.isWatchLater) colors.primary else colors.onSurface,
                    onClick = { onAction(DetailUiAction.ToggleWatchLater) },
                )
                ToolbarIconAction(
                    icon = AppIcons.ChatBubble,
                    filled = state.commentsOpen,
                    contentDescription = "评论",
                    iconSize = 22,
                    tint = if (state.commentsOpen) colors.onPrimaryContainer else colors.onSurface,
                    background = if (state.commentsOpen) colors.primaryContainer else Color.Transparent,
                    onClick = { onAction(DetailUiAction.ToggleComments) },
                )
                if (!isCompact && !state.commentsOpen) {
                    ToolbarIconAction(
                        icon = AppIcons.OpenInFull,
                        contentDescription = "专注阅读",
                        iconSize = 21,
                        onClick = { onAction(DetailUiAction.ToggleFullscreen) },
                    )
                }
                Spacer(Modifier.width(1.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!mergeDownload) Surface(
                        onClick = { onAction(DetailUiAction.DownloadFullPost) },
                        shape = RoundedCornerShape(topStart = 22.dp, bottomStart = 22.dp, topEnd = 5.dp, bottomEnd = 5.dp),
                        color = colors.primary,
                        contentColor = colors.onPrimary,
                        modifier = Modifier.width(49.dp).height(41.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            AppIcon(AppIcons.Download, contentDescription = "下载整帖", modifier = Modifier.size(23.dp))
                        }
                    }
                    if (!mergeDownload) Spacer(Modifier.width(2.dp))
                    Box {
                        Surface(
                            onClick = { downloadMenu = true },
                            shape = if (mergeDownload) RoundedCornerShape(22.dp) else
                                RoundedCornerShape(topStart = 5.dp, bottomStart = 5.dp, topEnd = 22.dp, bottomEnd = 22.dp),
                            color = colors.primary,
                            contentColor = colors.onPrimary,
                            modifier = Modifier.width(if (mergeDownload) 42.dp else 33.dp).height(41.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                AppIcon(
                                    if (mergeDownload) AppIcons.Download else AppIcons.KeyboardArrowDown,
                                    contentDescription = "选择下载内容",
                                    modifier = Modifier.size(if (mergeDownload) 22.dp else 19.dp),
                                )
                            }
                        }
                        DropdownMenu(expanded = downloadMenu, onDismissRequest = { downloadMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("下载整帖") },
                                leadingIcon = { AppIcon(AppIcons.Description, null) },
                                onClick = { downloadMenu = false; onAction(DetailUiAction.DownloadFullPost) },
                            )
                            DropdownMenuItem(
                                text = { Text("仅下载视频") },
                                leadingIcon = { AppIcon(AppIcons.VideoLibrary, null) },
                                onClick = { downloadMenu = false; onAction(DetailUiAction.DownloadVideosOnly) },
                            )
                            DropdownMenuItem(
                                text = { Text("仅下载图片") },
                                leadingIcon = { AppIcon(AppIcons.Image, null) },
                                onClick = { downloadMenu = false; onAction(DetailUiAction.DownloadImagesOnly) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolbarIconAction(
    icon: AppIcons,
    contentDescription: String,
    iconSize: Int,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    background: Color = Color.Transparent,
    filled: Boolean = false,
) {
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(RoundedCornerShape(21.dp))
            .background(background)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AppIcon(icon, contentDescription = contentDescription, filled = filled, tint = tint, modifier = Modifier.size(iconSize.dp))
    }
}

@Composable
private fun ToolbarDivider() {
    Box(
        modifier = Modifier
            .padding(horizontal = 2.dp)
            .width(1.dp)
            .height(22.dp)
            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)),
    )
}
