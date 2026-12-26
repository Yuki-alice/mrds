package com.app.mrds.core.ui.adaptive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailItem
import androidx.compose.material3.rememberWideNavigationRailState
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import com.app.mrds.core.model.FeedCardMode
import com.app.mrds.core.ui.component.handPointer
import com.app.mrds.core.ui.icon.AppIcon
import com.app.mrds.core.ui.icon.AppIcons
import com.app.mrds.core.ui.theme.ThemeExtras
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import mrds.shared.generated.resources.Res
import mrds.shared.generated.resources.feed_top
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

internal enum class WidthBucket {
    COMPACT,
    MEDIUM,
    EXPANDED,
    LARGE,
    EXTRA_LARGE,
}

/** Shared navigation-rail width from the approved design (82dp at the 1360dp reference). */
internal val NavRailWidth = 82.dp

/** 宽屏列表+正文分栏的三种形态，由窗口真实宽度统一推导，页面不得自行重复阈值。 */
internal enum class DetailSplitMode(val paneWidthDp: Int) {
    /** 单内容窗格：整页详情。 */
    NONE(0),

    /** 紧凑单列列表 + 正文（约 374dp 侧栏）。 */
    COLUMN(374),

    /** 双列封面网格（584dp）+ 正文（1360dp 参考）。 */
    DUO(584),
}

@Immutable
internal data class WindowLayout(
    val widthBucket: WidthBucket,
    val widthDp: Int = defaultWidthFor(widthBucket),
    val fontScale: Float = 1f,
) {
    val isCompactWidth: Boolean get() = widthBucket == WidthBucket.COMPACT
    val showNavigationRail: Boolean get() = widthBucket != WidthBucket.COMPACT

    /** 扣除导航轨后的真实内容宽度。 */
    val contentWidthDp: Int
        get() = if (isCompactWidth) widthDp else (widthDp - NavRailWidth.value.toInt()).coerceAtLeast(0)

    /**
     * 840dp 以上也要看扣掉导航轨后的真实宽度：先保住正文可读（DUO → 单列 → 整页），
     * 不按设备名或重复常量各自判断。
     */
    val detailSplit: DetailSplitMode
        get() = when {
            isCompactWidth -> DetailSplitMode.NONE
            // 584 列表 + 480 正文（再留 1dp 分隔线）才够双列；不够就先降单列列表。
            contentWidthDp >= 1065 -> DetailSplitMode.DUO
            // 374 列表 + 480 正文：840 宽扣掉导航轨后不足，先整页详情。
            contentWidthDp >= 856 -> DetailSplitMode.COLUMN
            else -> DetailSplitMode.NONE
        }

    val supportsTwoPaneDetail: Boolean get() = detailSplit != DetailSplitMode.NONE

    /** 导航窗格和列表必须按同一偏好选版，避免单列内容落进双列宽度。 */
    fun splitFor(mode: FeedCardMode): DetailSplitMode = when {
        detailSplit == DetailSplitMode.DUO && mode == FeedCardMode.COMPACT -> DetailSplitMode.COLUMN
        else -> detailSplit
    }

    // 两列各保留约十个汉字的宽度，避免大字体或极窄窗口中标题被过早截断。
    val phoneGridColumns: Int get() = if (widthDp >= 360 && widthDp - 46 >= 300 * fontScale) 2 else 1

    /** 首页宽屏封面网格列数：1360 参考为 4 列。 */
    val feedGridColumns: Int
        get() = when (widthBucket) {
            WidthBucket.LARGE, WidthBucket.EXTRA_LARGE -> 4
            WidthBucket.EXPANDED -> 3
            WidthBucket.MEDIUM, WidthBucket.COMPACT -> 2
        }

}

/** Pure width-to-bucket mapping using official WindowSizeClass width constants, never device names. */
internal fun widthBucketFor(widthDp: Int): WidthBucket = when {
    widthDp >= WindowSizeClass.WIDTH_DP_EXTRA_LARGE_LOWER_BOUND -> WidthBucket.EXTRA_LARGE
    widthDp >= WindowSizeClass.WIDTH_DP_LARGE_LOWER_BOUND -> WidthBucket.LARGE
    widthDp >= WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND -> WidthBucket.EXPANDED
    widthDp >= WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND -> WidthBucket.MEDIUM
    else -> WidthBucket.COMPACT
}

private fun defaultWidthFor(bucket: WidthBucket): Int = when (bucket) {
    WidthBucket.COMPACT -> 400
    WidthBucket.MEDIUM -> 700
    WidthBucket.EXPANDED -> 1000
    WidthBucket.LARGE -> 1360
    WidthBucket.EXTRA_LARGE -> 1680
}

@Composable
internal fun rememberWindowLayout(): WindowLayout {
    val windowSizeClass = currentWindowAdaptiveInfoV2().windowSizeClass
    val density = LocalDensity.current
    val containerSize = LocalWindowInfo.current.containerSize
    val measuredDp = with(density) { containerSize.width.toDp().value }.roundToInt()
    val widthDp = if (measuredDp > 0) measuredDp else windowSizeClass.minWidthDp
    val bucket = widthBucketFor(widthDp)
    return WindowLayout(widthBucket = bucket, widthDp = widthDp, fontScale = density.fontScale)
}

internal enum class TopDestination(
    val label: String,
    val icon: AppIcons,
) {
    FEED("首页", AppIcons.Home),
    DOWNLOAD("下载", AppIcons.Download),
    PROFILE("我的", AppIcons.Person),
}

private val FloatingBarDefaultHeight = 84.dp

/** 首页列表自行处理悬浮导航的遮挡高度，系统导航栏 inset 仍由 Scaffold 处理。 */
internal val LocalFeedNavigationOverlap = compositionLocalOf { 0.dp }

/** 仅通知当前显示的首页，不在切换频道或恢复页面时重放。 */
internal val LocalFeedReselections = compositionLocalOf<Flow<Unit>> { emptyFlow() }

/**
 * Adaptive root chrome shell (MRDS Complete):
 * - Compact: bottom navigation on the first-level destinations only; details and secondary pages hide it.
 * - Medium+: a 82dp quiet rail that keeps the top-level destinations visible even on embedded
 *   secondary pages. Immersive reading and fullscreen media hide it (caller turns showPrimaryNavigation off).
 */
@Composable
internal fun AdaptiveNavShell(
    layout: WindowLayout,
    currentDestination: TopDestination,
    showPrimaryNavigation: Boolean,
    floatingNavBar: Boolean,
    downloadBadgeCount: Int,
    onSelectDestination: (TopDestination) -> Unit,
    content: @Composable BoxScope.(contentPadding: PaddingValues) -> Unit,
) {
    val feedReselections = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
    val selectDestination: (TopDestination) -> Unit = { destination ->
        if (destination == TopDestination.FEED && currentDestination == destination) {
            feedReselections.tryEmit(Unit)
        }
        onSelectDestination(destination)
    }
    val showRail = showPrimaryNavigation && layout.showNavigationRail
    val showFloatingBar = showPrimaryNavigation && !layout.showNavigationRail && floatingNavBar
    val showBottomBar = showPrimaryNavigation && !layout.showNavigationRail && !floatingNavBar
    val density = LocalDensity.current
    var barHeight by remember { mutableStateOf(FloatingBarDefaultHeight) }
    val feedOverlay = showFloatingBar && currentDestination == TopDestination.FEED
    val overlayPadding = PaddingValues(bottom = if (showFloatingBar && !feedOverlay) FloatingBarDefaultHeight else 0.dp)

    // Keep content in one fixed composition slot so resizing across breakpoints never remounts NavDisplay.
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = if (showRail) ThemeExtras.workspace else MaterialTheme.colorScheme.background,
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            if (showRail) {
                NavigationRailColumn(
                    currentDestination = currentDestination,
                    downloadBadgeCount = downloadBadgeCount,
                    onSelectDestination = selectDestination,
                )
            }
            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    CompositionLocalProvider(
                        LocalFeedNavigationOverlap provides if (feedOverlay) barHeight else 0.dp,
                        LocalFeedReselections provides feedReselections,
                    ) {
                        content(overlayPadding)
                    }
                    if (showFloatingBar) {
                        FloatingPillNavigationBar(
                            currentDestination = currentDestination,
                            downloadBadgeCount = downloadBadgeCount,
                            onSelectDestination = selectDestination,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .onSizeChanged { barHeight = with(density) { it.height.toDp() } }
                                .padding(horizontal = 24.dp, vertical = 12.dp),
                        )
                    }
                }
                if (showBottomBar) {
                    PrimaryBottomBar(
                        currentDestination = currentDestination,
                        downloadBadgeCount = downloadBadgeCount,
                        onSelectDestination = selectDestination,
                    )
                }
            }
        }
    }
}

/** Expressive navigation rail (WideNavigationRail collapsed) inside the project 82dp rail slot. */
@Composable
private fun NavigationRailColumn(
    currentDestination: TopDestination,
    downloadBadgeCount: Int,
    onSelectDestination: (TopDestination) -> Unit,
) {
    WideNavigationRail(
        state = rememberWideNavigationRailState(),
        modifier = Modifier.width(NavRailWidth).fillMaxHeight(),
        windowInsets = WindowInsets.statusBars,
        contentPadding = PaddingValues(top = 20.dp, bottom = 8.dp),
    ) {
        TopDestination.entries.forEach { destination ->
            val selected = currentDestination == destination
            WideNavigationRailItem(
                selected = selected,
                onClick = { onSelectDestination(destination) },
                railExpanded = false,
                modifier = Modifier.handPointer(),
                icon = {
                    DestinationIcon(
                        destination = destination,
                        selected = selected,
                        badgeCount = if (destination == TopDestination.DOWNLOAD) downloadBadgeCount else 0,
                        contentDescription = null,
                        iconSize = 24,
                    )
                },
                label = {
                    Text(
                        text = destination.label,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        softWrap = false,
                        textAlign = TextAlign.Center,
                    )
                },
            )
        }
    }
}

@Composable
private fun Modifier.homeReselectLabel(destination: TopDestination, selected: Boolean): Modifier {
    if (!selected || destination != TopDestination.FEED) return this
    val label = stringResource(Res.string.feed_top)
    return semantics { onClick(label = label, action = null) }
}

/** Compact bottom navigation using the M3 Expressive ShortNavigationBar and its window insets. */
@Composable
private fun PrimaryBottomBar(
    currentDestination: TopDestination,
    downloadBadgeCount: Int,
    onSelectDestination: (TopDestination) -> Unit,
) {
    ShortNavigationBar(
        // wrapContentWidth(unbounded = false) turns fillMaxWidth's Fixed constraints into Bounded (min=0),
        // so CMP 1.13's EqualWeightContentMeasurePolicy divides the bar width among items correctly.
        modifier = Modifier.fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally, unbounded = false),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        TopDestination.entries.forEach { destination ->
            val selected = currentDestination == destination
            ShortNavigationBarItem(
                selected = selected,
                onClick = { onSelectDestination(destination) },
                modifier = Modifier.handPointer().homeReselectLabel(destination, selected),
                icon = {
                    DestinationIcon(
                        destination = destination,
                        selected = selected,
                        badgeCount = if (destination == TopDestination.DOWNLOAD) downloadBadgeCount else 0,
                        contentDescription = null,
                        iconSize = 24,
                    )
                },
                label = {
                    Text(
                        text = destination.label,
                        maxLines = 1,
                        softWrap = false,
                        textAlign = TextAlign.Center,
                    )
                },
            )
        }
    }
}

@Composable
private fun FloatingPillNavigationBar(
    currentDestination: TopDestination,
    downloadBadgeCount: Int,
    onSelectDestination: (TopDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(32.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 4.dp,
        shadowElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TopDestination.entries.forEach { destination ->
                val selected = currentDestination == destination
                Surface(
                    onClick = { onSelectDestination(destination) },
                    modifier = Modifier.homeReselectLabel(destination, selected),
                    shape = RoundedCornerShape(24.dp),
                    color = if (selected) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                ) {
                    Row(
                        modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DestinationIcon(
                            destination = destination,
                            selected = selected,
                            badgeCount = if (destination == TopDestination.DOWNLOAD) downloadBadgeCount else 0,
                            contentDescription = if (selected) null else destination.label,
                            tint = if (selected) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                        if (selected) {
                            Text(
                                text = destination.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DestinationIcon(
    destination: TopDestination,
    selected: Boolean,
    badgeCount: Int,
    tint: androidx.compose.ui.graphics.Color = androidx.compose.material3.LocalContentColor.current,
    contentDescription: String? = destination.label,
    iconSize: Int = 22,
) {
    val icon: @Composable () -> Unit = {
        AppIcon(
            symbol = destination.icon,
            filled = selected,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize.dp),
        )
    }
    if (badgeCount > 0) {
        BadgedBox(
            badge = {
                Badge(modifier = Modifier.offset(x = 6.dp, y = (-4).dp)) {
                    Text(if (badgeCount > 99) "99+" else badgeCount.toString())
                }
            },
        ) {
            icon()
        }
    } else {
        icon()
    }
}
