package com.app.mrds.feature.detail.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LocalContentColor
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.mrds.core.ui.icon.AppIcon
import com.app.mrds.core.ui.icon.AppIcons
import com.app.mrds.core.ui.component.IconTooltip
import com.app.mrds.core.ui.component.handPointer

/**
 * 详情阅读顶栏：左侧返回 + 频道/滚动标题；右侧只放收藏、字号和更多菜单。
 * 评论、稍后看、专注主入口集中在底部悬浮工具栏，避免上下两层重复图标。
 * [showCommentAction] 仅为旧调用方保留签名兼容，顶栏不再重复绘制评论大图标。
 */
@Suppress("UNUSED_PARAMETER")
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
    } else if (!isFocus) {
        Modifier.background(colors.surface)
    } else {
        Modifier
    }

    Box(modifier.fillMaxWidth().statusBarsPadding().height(barHeight).then(backgroundModifier)) {
        Row(
            modifier = Modifier.fillMaxSize().padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ReadbarAction(
                icon = AppIcons.ArrowBack,
                contentDescription = if (isFocus) "退出专注阅读" else "返回",
                iconSize = if (isFocus) 23.dp else 22.dp,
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
                val favoriteLabel = if (state.isFavorite) "取消收藏" else "收藏"
                IconTooltip(label = favoriteLabel) {
                    IconToggleButton(
                        checked = state.isFavorite,
                        onCheckedChange = { onAction(DetailUiAction.ToggleFavorite) },
                        shape = CircleShape,
                        colors = IconButtonDefaults.iconToggleButtonColors(
                            containerColor = Color.Transparent,
                            contentColor = colors.onSurfaceVariant,
                            checkedContainerColor = colors.primaryContainer,
                            checkedContentColor = colors.onPrimaryContainer,
                        ),
                        modifier = Modifier.size(48.dp).handPointer(),
                    ) {
                        AppIcon(
                            symbol = AppIcons.Bookmark,
                            contentDescription = favoriteLabel,
                            filled = state.isFavorite,
                            tint = LocalContentColor.current,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                DetailTypeSizeMenu(state = state, onAction = onAction)
                DetailMoreMenu(state = state, isFocus = isFocus, onAction = onAction)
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
    iconSize: Dp,
    onClick: () -> Unit,
) {
    IconTooltip(label = contentDescription) {
        IconButton(onClick = onClick, modifier = Modifier.size(48.dp).handPointer()) {
            AppIcon(icon, contentDescription = contentDescription, modifier = Modifier.size(iconSize))
        }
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
        IconTooltip(label = "阅读样式") {
            IconButton(
                onClick = { expanded = true },
                modifier = Modifier.size(48.dp).handPointer(),
            ) {
                AppIcon(AppIcons.FormatSize, "阅读样式", modifier = Modifier.size(23.dp))
            }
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

/** 次级入口集中在此：专注切换、稍后看、三种下载与评论开关（收藏已有顶栏/底栏直达按钮）。 */
@Composable
private fun DetailMoreMenu(
    state: DetailUiState,
    isFocus: Boolean,
    onAction: (DetailUiAction) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconTooltip(label = "更多操作") {
            IconButton(
                onClick = { expanded = true },
                modifier = Modifier.size(48.dp).handPointer(),
            ) {
                AppIcon(AppIcons.MoreHoriz, "更多操作", modifier = Modifier.size(23.dp))
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(if (isFocus) "退出专注阅读" else "专注阅读") },
                onClick = { expanded = false; onAction(DetailUiAction.ToggleFullscreen) },
            )
            DropdownMenuItem(
                text = { Text(if (state.isWatchLater) "移出稍后看" else "稍后看") },
                onClick = { expanded = false; onAction(DetailUiAction.ToggleWatchLater) },
            )
            DropdownMenuItem(
                text = { Text("下载整帖") },
                leadingIcon = { AppIcon(AppIcons.Description, null) },
                onClick = { expanded = false; onAction(DetailUiAction.DownloadFullPost) },
            )
            DropdownMenuItem(
                text = { Text("仅下载视频") },
                leadingIcon = { AppIcon(AppIcons.VideoLibrary, null) },
                onClick = { expanded = false; onAction(DetailUiAction.DownloadVideosOnly) },
            )
            DropdownMenuItem(
                text = { Text("仅下载图片") },
                leadingIcon = { AppIcon(AppIcons.Image, null) },
                onClick = { expanded = false; onAction(DetailUiAction.DownloadImagesOnly) },
            )
            DropdownMenuItem(
                text = { Text(if (state.commentsOpen) "关闭评论" else "查看评论") },
                leadingIcon = { AppIcon(AppIcons.ChatBubble, null) },
                onClick = { expanded = false; onAction(DetailUiAction.ToggleComments) },
            )
        }
    }
}

/** 给 readbar 的横向内容区留出正确的 padding 的便捷入口（避免调用方拼错边距）。 */
internal fun readbarPadding(start: Dp, end: Dp): PaddingValues = PaddingValues(start = start, end = end)
