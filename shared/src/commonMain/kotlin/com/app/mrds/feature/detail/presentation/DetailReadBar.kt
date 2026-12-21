package com.app.mrds.feature.detail.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.mrds.core.ui.icon.AppIcon
import com.app.mrds.core.ui.icon.AppIcons

/**
 * 详情 readbar（MRDS Complete §C）：
 * 宽屏 70dp / 手机 49dp（专注阅读 61/58）。
 * 左：返回箭头 + 频道名（primary 15sp）；向下滚动进入 deep 后显示文章标题（.reader.deep）。
 * 右：评论、字号 TT、专注阅读（仅手机 readbar 有）、更多。
 * 专注阅读只剩返回（退出专注）、TT、更多。
 */
@Composable
internal fun DetailReadBar(
    state: DetailUiState,
    isCompact: Boolean,
    isFocus: Boolean,
    deep: Boolean,
    showCommentAction: Boolean,
    onAction: (DetailUiAction) -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val barHeight: Dp = when {
        isFocus && isCompact -> 58.dp
        isFocus -> 61.dp
        isCompact -> 49.dp
        else -> 70.dp
    }
    val backgroundModifier = if (isFocus && isCompact) {
        Modifier.background(
            Brush.verticalGradient(
                listOf(
                    colors.background.copy(alpha = 0.99f),
                    colors.background.copy(alpha = 0.94f),
                    colors.background.copy(alpha = 0f),
                ),
            ),
        )
    } else {
        Modifier
    }

    Box(modifier.fillMaxWidth().height(barHeight).then(backgroundModifier)) {
        Row(
            modifier = Modifier.fillMaxSize().padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ReadbarAction(
                icon = AppIcons.ArrowBack,
                contentDescription = if (isFocus) "退出专注阅读" else "返回",
                iconSize = if (isFocus) 23 else 22,
                onClick = {
                    if (isFocus) onAction(DetailUiAction.ToggleFullscreen) else onAction(DetailUiAction.NavigateBack)
                },
            )
            if (!isFocus) {
                val channel = state.detail?.categories?.firstOrNull()
                if (deep) {
                    Text(
                        text = state.detail?.title ?: state.initialTitle,
                        color = colors.onSurface,
                        fontSize = if (isCompact) 13.sp else 16.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 10.dp),
                    )
                } else if (channel != null) {
                    Box(Modifier.weight(1f)) {
                        Text(
                            text = channel.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = colors.primary,
                            fontSize = if (isCompact) 14.sp else 15.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .clickable { onAction(DetailUiAction.OpenCategory(channel.slug, channel.name)) }
                                .padding(horizontal = 2.dp),
                        )
                    }
                }
            }
            if (isFocus || (!deep && state.detail?.categories.isNullOrEmpty())) Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!isFocus && showCommentAction) {
                    ReadbarAction(
                        icon = AppIcons.ChatBubble,
                        contentDescription = "评论",
                        iconSize = 22,
                        onClick = { onAction(DetailUiAction.ToggleComments) },
                    )
                }
                DetailTypeSizeMenu(state = state, onAction = onAction)
                if (isCompact && !isFocus) {
                    ReadbarAction(
                        icon = AppIcons.OpenInFull,
                        contentDescription = "专注阅读",
                        iconSize = 21,
                        onClick = { onAction(DetailUiAction.ToggleFullscreen) },
                    )
                }
                DetailMoreMenu(state = state, onAction = onAction)
            }
        }
        if (!isFocus && deep) {
            HorizontalDivider(
                modifier = Modifier.align(Alignment.BottomCenter),
                thickness = 1.dp,
                color = colors.outlineVariant,
            )
        }
    }
}

@Composable
private fun ReadbarAction(
    icon: AppIcons,
    contentDescription: String,
    iconSize: Int,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AppIcon(icon, contentDescription = contentDescription, modifier = Modifier.size(iconSize.dp))
    }
}

/** 「字号 TT」：阅读样式。直接改正文字号偏好（bodyTextSizeSp，会写回 PreferencesRepository）。 */
@Composable
private fun DetailTypeSizeMenu(
    state: DetailUiState,
    onAction: (DetailUiAction) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Box(
            modifier = Modifier.size(42.dp).clip(CircleShape).clickable(role = Role.Button) { expanded = true },
            contentAlignment = Alignment.Center,
        ) {
            AppIcon(AppIcons.FormatSize, "阅读样式", Modifier.size(23.dp))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            listOf(14 to "小号", 16 to "默认", 18 to "大号", 20 to "特大号").forEach { (size, label) ->
                DropdownMenuItem(
                    text = { Text(if (state.bodyTextSizeSp == size) "$label · 已选" else label) },
                    onClick = {
                        expanded = false
                        onAction(DetailUiAction.SetBodyTextSize(size))
                    },
                )
            }
        }
    }
}

/** 「更多」：照 flow.js 的 more 弹层，仅复用已有能力（收藏、稍后看、下载、评论）。 */
@Composable
private fun DetailMoreMenu(
    state: DetailUiState,
    onAction: (DetailUiAction) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Box(
            modifier = Modifier.size(42.dp).clip(CircleShape).clickable(role = Role.Button) { expanded = true },
            contentAlignment = Alignment.Center,
        ) {
            AppIcon(AppIcons.MoreHoriz, "更多操作", Modifier.size(23.dp))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(if (state.isFavorite) "取消收藏" else "收藏文章") },
                onClick = { expanded = false; onAction(DetailUiAction.ToggleFavorite) },
            )
            DropdownMenuItem(
                text = { Text(if (state.isWatchLater) "移出稍后看" else "稍后看") },
                onClick = { expanded = false; onAction(DetailUiAction.ToggleWatchLater) },
            )
            DropdownMenuItem(
                text = { Text("下载整帖") },
                onClick = { expanded = false; onAction(DetailUiAction.DownloadFullPost) },
            )
            DropdownMenuItem(
                text = { Text("仅下载视频") },
                onClick = { expanded = false; onAction(DetailUiAction.DownloadVideosOnly) },
            )
            DropdownMenuItem(
                text = { Text("仅下载图片") },
                onClick = { expanded = false; onAction(DetailUiAction.DownloadImagesOnly) },
            )
            DropdownMenuItem(
                text = { Text("查看评论") },
                onClick = { expanded = false; onAction(DetailUiAction.ToggleComments) },
            )
        }
    }
}

/** 给 readbar 的横向内容区留出正确的 padding 的便捷入口（避免调用方拼错边距）。 */
internal fun readbarPadding(start: Dp, end: Dp): PaddingValues = PaddingValues(start = start, end = end)
