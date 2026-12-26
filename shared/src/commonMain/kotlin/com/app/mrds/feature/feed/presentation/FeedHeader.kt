package com.app.mrds.feature.feed.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.app.mrds.core.model.Category
import com.app.mrds.core.model.FeedCardMode
import com.app.mrds.core.ui.icon.AppIcon
import com.app.mrds.core.ui.icon.AppIcons
import mrds.shared.generated.resources.Res
import mrds.shared.generated.resources.close_channels
import mrds.shared.generated.resources.feed_all
import mrds.shared.generated.resources.feed_all_channels
import mrds.shared.generated.resources.feed_cards
import mrds.shared.generated.resources.feed_list
import mrds.shared.generated.resources.feed_refresh
import mrds.shared.generated.resources.feed_search
import mrds.shared.generated.resources.feed_latest
import org.jetbrains.compose.resources.stringResource

/** 宽屏内容够宽才合并为一行；中屏与分栏将频道独立成行。 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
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
    scrollBehavior: TopAppBarScrollBehavior? = null,
) {
    val inset = layout.headerHorizontalPaddingDp.dp
    val title: @Composable () -> Unit = {
        Text(
            text = stringResource(Res.string.feed_latest),
            style = MaterialTheme.typography.headlineSmallEmphasized,
            fontSize = if (layout.inlineHeader) 26.sp else 23.sp,
            lineHeight = if (layout.inlineHeader) 36.sp else 32.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    val actions: @Composable () -> Unit = {
        if (layout.wideToolbar) {
            IconButton(onClick = onRefresh, modifier = Modifier.size(48.dp)) {
                AppIcon(AppIcons.Refresh, stringResource(Res.string.feed_refresh))
            }
        }
        IconButton(onClick = onSearch, modifier = Modifier.size(48.dp)) {
            AppIcon(AppIcons.Search, stringResource(Res.string.feed_search))
        }
        if (layout.showViewGroup) {
            val showCards = cardMode == FeedCardMode.COMPACT
            IconButton(onClick = onToggleMode, modifier = Modifier.size(48.dp)) {
                AppIcon(
                    symbol = if (showCards) AppIcons.GridView else AppIcons.ViewList,
                    contentDescription = stringResource(if (showCards) Res.string.feed_cards else Res.string.feed_list),
                )
            }
        }
    }
    Column(Modifier.fillMaxWidth().statusBarsPadding().clipToBounds()) {
        if (layout.inlineHeader) {
            Row(
                modifier = Modifier.fillMaxWidth().height(80.dp).padding(start = inset, end = inset - 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                title()
                Spacer(Modifier.width(32.dp))
                ChannelChips(
                    categories, selectedSlug, onSelect,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
                AllChannelsAction(onShowChannels)
                actions()
            }
        } else {
            // 状态栏由外层处理，折叠时只移动标题和操作，频道始终可见。
            TopAppBar(
                title = title,
                actions = { actions() },
                windowInsets = WindowInsets(0),
                contentPadding = PaddingValues(start = inset - 12.dp, end = 8.dp),
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                ),
                scrollBehavior = scrollBehavior,
            )
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = inset, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ChannelChips(
                    categories, selectedSlug, onSelect,
                    modifier = Modifier.weight(1f),
                )
                AllChannelsAction(onShowChannels)
            }
        }
    }
}

@Composable
private fun AllChannelsAction(onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(48.dp)) {
        AppIcon(
            AppIcons.KeyboardArrowDown,
            contentDescription = stringResource(Res.string.feed_all_channels),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ChannelChips(
    categories: List<Category>,
    selectedSlug: String?,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scroll = rememberLazyListState()
    LaunchedEffect(selectedSlug, categories) {
        val index = categories.indexOfFirst { it.slug == selectedSlug } + 1
        val info = scroll.layoutInfo
        val fullyVisible = info.visibleItemsInfo.any {
            it.index == index && it.offset >= info.viewportStartOffset &&
                it.offset + it.size <= info.viewportEndOffset
        }
        if (!fullyVisible && index >= 0) scroll.animateScrollToItem(index)
    }
    val background = MaterialTheme.colorScheme.surfaceContainerLowest
    LazyRow(
        modifier = modifier.selectableGroup().drawWithContent {
            drawContent()
            val visible = scroll.layoutInfo.visibleItemsInfo
            val first = visible.firstOrNull() ?: return@drawWithContent
            val last = visible.last()
            val rtl = layoutDirection == LayoutDirection.Rtl
            fun fade(left: Boolean, visibleWidth: Float) {
                val edge = if (left) 0f else size.width
                val width = minOf(24.dp.toPx(), visibleWidth)
                if (width <= 0f) return
                val inward = if (left) width else -width
                drawRect(Brush.horizontalGradient(listOf(background, background.copy(alpha = 0f)), edge, edge + inward))
            }
            if (first.offset < 0) fade(left = !rtl, visibleWidth = (first.offset + first.size).toFloat())
            if (last.offset + last.size > size.width) fade(left = rtl, visibleWidth = size.width - last.offset)
        },
        state = scroll,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item(key = "all", contentType = "channel") {
            ChannelChip(stringResource(Res.string.feed_all), selectedSlug == null) { onSelect(null) }
        }
        items(categories, key = { "channel:" + it.slug }, contentType = { "channel" }) { category ->
            ChannelChip(category.name, category.slug == selectedSlug) { onSelect(category.slug) }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun ChannelChip(
    name: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    FilterChip(
        selected,
        onClick,
        {
            Text(
                text = name,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        FilterChipDefaults.shapes(shape = RoundedCornerShape(12.dp), selectedShape = RoundedCornerShape(50)),
        modifier = Modifier.heightIn(min = 34.dp),
        border = null,
        horizontalArrangement = FilterChipDefaults.horizontalArrangement(FilterChipDefaults.CompactHorizontalSpacing),
        contentPadding = PaddingValues(horizontal = 6.dp),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = colors.surfaceContainer,
            labelColor = colors.onSurfaceVariant,
            selectedContainerColor = colors.secondaryContainer,
            selectedLabelColor = colors.onSecondaryContainer,
        ),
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
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 8.dp),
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
