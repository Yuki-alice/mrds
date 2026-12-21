package com.app.mrds.core.ui.preview

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.app.mrds.core.model.Category
import com.app.mrds.core.model.FeedCardMode
import com.app.mrds.core.model.PostDetail
import com.app.mrds.core.model.ThemeMode
import com.app.mrds.core.ui.component.EmptyState
import com.app.mrds.core.ui.component.ErrorState
import com.app.mrds.core.ui.theme.AppTheme
import com.app.mrds.feature.detail.presentation.DetailHeader
import com.app.mrds.feature.feed.presentation.FeedHeader
import com.app.mrds.feature.feed.presentation.FeedLayout
import com.app.mrds.feature.settings.presentation.ThemePicker

private val previewDetail = PostDetail(
    id = "preview",
    title = "一次看懂 Material 3 Expressive 的动效",
    author = "Mrds 编辑部",
    authorId = null,
    publishedAt = null,
    publishedLabel = "2026-12-20",
    categories = listOf(Category("android", "Android"), Category("design", "设计")),
    tags = emptyList(),
    blocks = emptyList(),
    filteredNodes = 0,
)

@Preview(name = "首页顶栏 · 宽屏", widthDp = 1100, heightDp = 240, showBackground = true)
@Composable
private fun FeedHeaderPreview() {
    AppTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            FeedHeader(
                expanded = true,
                layout = FeedLayout(horizontalPaddingDp = 20, wideToolbar = true, showViewGroup = true),
                categories = listOf(Category("android", "Android"), Category("design", "设计"), Category("reading", "阅读")),
                selectedSlug = "android",
                cardMode = FeedCardMode.COMPACT,
                onSearch = {},
                onRefresh = {},
                onToggleMode = {},
                onSelect = {},
                onShowChannels = {},
            )
        }
    }
}

@Preview(name = "详情页头部 · 浅色", widthDp = 390, heightDp = 300, showBackground = true)
@Composable
private fun DetailHeaderPreview() {
    AppTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
            Box(Modifier.padding(16.dp)) {
                DetailHeader(detail = previewDetail, onCategory = { _, _ -> }, onTag = { _, _ -> })
            }
        }
    }
}

@Preview(name = "主题选择 · 浅色", widthDp = 390, heightDp = 220, showBackground = true)
@Composable
private fun ThemePickerPreview() {
    AppTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
            Box(Modifier.padding(16.dp)) {
                ThemePicker(selected = ThemeMode.SYSTEM, dynamicColor = false, amoledBlack = false, onSelect = {})
            }
        }
    }
}

@Preview(name = "空态 · 浅色", widthDp = 390, heightDp = 420, showBackground = true)
@Composable
private fun EmptyStatePreview() {
    AppTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
            EmptyState(
                title = "当前分类暂无内容",
                subtitle = "试试下拉刷新或切换其他分类频道",
                actionLabel = "回到全部",
                onAction = {},
            )
        }
    }
}

@Preview(name = "错误态 · 深色", widthDp = 390, heightDp = 420, showBackground = true, uiMode = 32)
@Composable
private fun ErrorStatePreview() {
    AppTheme(themeMode = ThemeMode.DARK, dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
            ErrorState(message = "请求超时，请稍后重试", onRetry = {})
        }
    }
}
