package com.app.mrds.feature.feed.presentation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.app.mrds.core.model.Category
import com.app.mrds.core.model.FeedCardMode
import com.app.mrds.core.ui.icon.AppIcon
import com.app.mrds.core.ui.icon.AppIcons
import com.app.mrds.core.ui.theme.AppShapeTokens
import mrds.shared.generated.resources.Res
import mrds.shared.generated.resources.close_channels
import mrds.shared.generated.resources.feed_all
import mrds.shared.generated.resources.feed_all_channels
import mrds.shared.generated.resources.feed_cards
import mrds.shared.generated.resources.feed_list
import mrds.shared.generated.resources.feed_refresh
import mrds.shared.generated.resources.feed_search
import org.jetbrains.compose.resources.stringResource

/**
 * 首页页头，对齐 Complete 定稿：
 * - 宽屏 mastline 88 高：28sp「首页」+ 同行 tabs（15sp、37 间距、选中主题色 + 3dp 下划线）+ 搜索 + 相连视图切换（49×37）。
 * - 手机：行1 26sp「首页」+ 搜索 + 42×34 切换；行2 14sp 可横滑 tabs + ⌄ 打开全部频道。
 * - 分栏左栏：70 高矮 mastline（24sp），tabs 44 高，切换按钮窄一档。
 */
@Suppress("UNUSED_PARAMETER")
@Composable
internal fun FeedHeader(
    expanded: Boolean = true,
    layout: FeedLayout,
    categories: List<Category>,
    selectedSlug: String?,
    cardMode: FeedCardMode,
    onSearch: () -> Unit,
    onRefresh: () -> Unit,
    onToggleMode: () -> Unit,
    onSelect: (String?) -> Unit,
    onShowChannels: () -> Unit,
) {
    Box(Modifier.fillMaxWidth().statusBarsPadding()) {
        when {
            layout.inPane -> PaneHeader(layout, categories, selectedSlug, cardMode, onSearch, onToggleMode, onSelect, onShowChannels)
            layout.isPhone -> PhoneHeader(layout, categories, selectedSlug, cardMode, onSearch, onToggleMode, onSelect, onShowChannels)
            else -> WideHeader(layout, categories, selectedSlug, cardMode, onSearch, onRefresh, onToggleMode, onSelect, onShowChannels)
        }
    }
}

@Composable
private fun WideHeader(
    layout: FeedLayout,
    categories: List<Category>,
    selectedSlug: String?,
    cardMode: FeedCardMode,
    onSearch: () -> Unit,
    onRefresh: () -> Unit,
    onToggleMode: () -> Unit,
    onSelect: (String?) -> Unit,
    onShowChannels: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = layout.headerHorizontalPaddingDp.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().height(88.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "首页",
                style = MaterialTheme.typography.headlineMedium,
                fontSize = 28.sp,
                lineHeight = 36.sp,
                fontWeight = FontWeight(680),
                letterSpacing = (-0.5).sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Spacer(Modifier.width(60.dp))
            ChannelTabsRow(
                categories = categories,
                selectedSlug = selectedSlug,
                fontSize = 15.sp,
                spacing = 37.dp,
                onSelect = onSelect,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            IconButton(onClick = onShowChannels, modifier = Modifier.size(44.dp)) {
                AppIcon(
                    AppIcons.KeyboardArrowDown,
                    contentDescription = stringResource(Res.string.feed_all_channels),
                    modifier = Modifier.size(22.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onRefresh, modifier = Modifier.size(44.dp)) {
                    AppIcon(
                        AppIcons.Refresh,
                        contentDescription = stringResource(Res.string.feed_refresh),
                        modifier = Modifier.size(23.dp),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
                SearchAction(onSearch)
                ViewModeSwitch(cardMode, onToggleMode, buttonWidth = 49.dp, buttonHeight = 37.dp)
            }
        }
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun PhoneHeader(
    layout: FeedLayout,
    categories: List<Category>,
    selectedSlug: String?,
    cardMode: FeedCardMode,
    onSearch: () -> Unit,
    onToggleMode: () -> Unit,
    onSelect: (String?) -> Unit,
    onShowChannels: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().height(63.dp).padding(start = 20.dp, end = 17.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "首页",
                fontSize = 26.sp,
                lineHeight = 32.sp,
                fontWeight = FontWeight(680),
                letterSpacing = (-0.5).sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Spacer(Modifier.weight(1f))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SearchAction(onSearch)
                ViewModeSwitch(cardMode, onToggleMode, buttonWidth = 42.dp, buttonHeight = 34.dp)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().height(48.dp).padding(start = 20.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChannelTabsRow(
                categories = categories,
                selectedSlug = selectedSlug,
                fontSize = 14.sp,
                spacing = 30.dp,
                onSelect = onSelect,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            IconButton(onClick = onShowChannels, modifier = Modifier.size(44.dp)) {
                AppIcon(
                    AppIcons.KeyboardArrowDown,
                    contentDescription = stringResource(Res.string.feed_all_channels),
                    modifier = Modifier.size(22.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun PaneHeader(
    layout: FeedLayout,
    categories: List<Category>,
    selectedSlug: String?,
    cardMode: FeedCardMode,
    onSearch: () -> Unit,
    onToggleMode: () -> Unit,
    onSelect: (String?) -> Unit,
    onShowChannels: () -> Unit,
) {
    val duo = layout.isDuo
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(70.dp)
                .padding(start = if (duo) 22.dp else 20.dp, end = if (duo) 20.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "首页",
                fontSize = 24.sp,
                lineHeight = 30.sp,
                fontWeight = FontWeight(680),
                letterSpacing = (-0.4).sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Spacer(Modifier.weight(1f))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SearchAction(onSearch)
                ViewModeSwitch(cardMode, onToggleMode, buttonWidth = if (duo) 49.dp else 40.dp, buttonHeight = 37.dp)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().height(48.dp).padding(start = 20.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChannelTabsRow(
                categories = categories,
                selectedSlug = selectedSlug,
                fontSize = 14.sp,
                spacing = if (duo) 42.dp else 22.dp,
                onSelect = onSelect,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            IconButton(onClick = onShowChannels, modifier = Modifier.size(44.dp)) {
                AppIcon(
                    AppIcons.KeyboardArrowDown,
                    contentDescription = stringResource(Res.string.feed_all_channels),
                    modifier = Modifier.size(22.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun ChannelTabsRow(
    categories: List<Category>,
    selectedSlug: String?,
    fontSize: TextUnit,
    spacing: Dp,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scroll = rememberLazyListState()
    LaunchedEffect(selectedSlug, categories) {
        val index = categories.indexOfFirst { it.slug == selectedSlug } + 1
        val info = scroll.layoutInfo
        val fullyVisible = info.visibleItemsInfo.any {
            it.index == index && it.offset >= info.viewportStartOffset && it.offset + it.size <= info.viewportEndOffset
        }
        if (!fullyVisible && index >= 0) scroll.animateScrollToItem(index)
    }
    LazyRow(
        modifier = modifier.selectableGroup(),
        state = scroll,
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item(key = "all", contentType = "channel") {
            ChannelTab(stringResource(Res.string.feed_all), selectedSlug == null, fontSize) { onSelect(null) }
        }
        items(categories, key = { "channel:" + it.slug }, contentType = { "channel" }) { category ->
            ChannelTab(category.name, category.slug == selectedSlug, fontSize) { onSelect(category.slug) }
        }
    }
}

@Composable
private fun ChannelTab(
    name: String,
    selected: Boolean,
    fontSize: TextUnit,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val textColor by animateColorAsState(
        targetValue = if (selected) colors.primary else colors.onSurfaceVariant,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "channelTabText",
    )
    val indicatorColor by animateColorAsState(
        targetValue = if (selected) colors.primary else colors.primary.copy(alpha = 0f),
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "channelTabIndicatorColor",
    )
    val indicatorWidth by animateDpAsState(
        targetValue = if (selected) 22.dp else 0.dp,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "channelTabIndicatorWidth",
    )
    Box(
        modifier = Modifier
            .fillMaxHeight()
            .selectable(selected = selected, onClick = onClick, role = Role.Tab),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = name,
            fontSize = fontSize,
            lineHeight = fontSize * 1.4f,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.Center).padding(bottom = 6.dp),
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 5.dp)
                .width(indicatorWidth)
                .height(3.dp)
                .background(indicatorColor, AppShapeTokens.pill),
        )
    }
}

@Composable
private fun SearchAction(onSearch: () -> Unit) {
    IconButton(onClick = onSearch, modifier = Modifier.size(42.dp)) {
        AppIcon(
            AppIcons.Search,
            contentDescription = stringResource(Res.string.feed_search),
            modifier = Modifier.size(25.dp),
            tint = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun ViewModeSwitch(
    cardMode: FeedCardMode,
    onToggleMode: () -> Unit,
    buttonWidth: Dp,
    buttonHeight: Dp,
) {
    SingleChoiceSegmentedButtonRow(modifier = Modifier.selectableGroup()) {
        FeedCardMode.entries.forEachIndexed { index, option ->
            val active = cardMode == option
            SegmentedButton(
                selected = active,
                onClick = { if (!active) onToggleMode() },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = FeedCardMode.entries.size),
                modifier = Modifier
                    .width(buttonWidth)
                    .heightIn(min = buttonHeight.coerceAtLeast(40.dp)),
                contentPadding = PaddingValues(horizontal = 4.dp),
                icon = {},
                label = { ModeIcon(option, active) },
            )
        }
    }
}

@Composable
private fun ModeIcon(mode: FeedCardMode, active: Boolean) {
    val compact = mode == FeedCardMode.COMPACT
    AppIcon(
        symbol = if (compact) AppIcons.ViewList else AppIcons.GridView,
        filled = active,
        contentDescription = stringResource(if (compact) Res.string.feed_list else Res.string.feed_cards),
        modifier = Modifier.size(22.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChannelSheet(
    wide: Boolean,
    categories: List<Category>,
    selectedSlug: String?,
    onDismiss: () -> Unit,
    onSelect: (String?) -> Unit,
) {
    val content: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Text(
                stringResource(Res.string.feed_all_channels),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight(600),
                modifier = Modifier.padding(start = 12.dp, top = 6.dp, bottom = 12.dp),
            )
            LazyVerticalGrid(
                columns = GridCells.Adaptive(104.dp),
                modifier = Modifier.selectableGroup(),
                contentPadding = PaddingValues(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item(key = "all", contentType = "channel") {
                    ChannelTile(stringResource(Res.string.feed_all), selectedSlug == null) { onSelect(null) }
                }
                items(categories, key = { "channel:" + it.slug }, contentType = { "channel" }) { category ->
                    ChannelTile(category.name, category.slug == selectedSlug) { onSelect(category.slug) }
                }
            }
        }
    }
    if (wide) {
        Dialog(onDismissRequest = onDismiss) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(25.dp),
                modifier = Modifier.widthIn(max = 560.dp),
            ) {
                Box(Modifier.padding(vertical = 18.dp)) {
                    content()
                    IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.TopEnd).padding(end = 10.dp)) {
                        AppIcon(AppIcons.Close, stringResource(Res.string.close_channels))
                    }
                }
            }
        }
    } else {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            content()
        }
    }
}

@Composable
private fun ChannelTile(name: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        selected = selected,
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) colors.primaryContainer else colors.surfaceContainerHigh,
        contentColor = if (selected) colors.onPrimaryContainer else colors.onSurface,
        modifier = Modifier.semantics { role = Role.Tab },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selected) {
                AppIcon(AppIcons.CheckCircle, null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = name,
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight(600) else FontWeight(500),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
