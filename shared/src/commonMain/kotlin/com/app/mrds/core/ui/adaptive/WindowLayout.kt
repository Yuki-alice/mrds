package com.app.mrds.core.ui.adaptive

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.window.core.layout.WindowSizeClass
import com.app.mrds.core.model.FeedCardMode
import com.app.mrds.core.ui.icon.AppIcon
import com.app.mrds.core.ui.icon.AppIcons
import com.app.mrds.core.ui.theme.ThemeExtras
import kotlin.math.roundToInt

internal enum class WidthBucket {
    COMPACT,
    MEDIUM,
    EXPANDED,
    LARGE,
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
        get() = when {
            widthDp >= 1280 -> 4
            widthDp >= 840 -> 3
            widthDp >= 600 -> 2
            else -> 2
        }

}

private fun defaultWidthFor(bucket: WidthBucket): Int = when (bucket) {
    WidthBucket.COMPACT -> 400
    WidthBucket.MEDIUM -> 700
    WidthBucket.EXPANDED -> 1000
    WidthBucket.LARGE -> 1360
}

@Composable
internal fun rememberWindowLayout(): WindowLayout {
    val windowSizeClass = currentWindowAdaptiveInfoV2().windowSizeClass
    val density = LocalDensity.current
    val containerSize = LocalWindowInfo.current.containerSize
    val measuredDp = with(density) { containerSize.width.toDp().value }.roundToInt()
    val widthDp = if (measuredDp > 0) measuredDp else windowSizeClass.minWidthDp
    val bucket = when {
        windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_LARGE_LOWER_BOUND) -> WidthBucket.LARGE
        windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND) -> WidthBucket.EXPANDED
        windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND) -> WidthBucket.MEDIUM
        else -> WidthBucket.COMPACT
    }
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
    val showRail = showPrimaryNavigation && layout.showNavigationRail
    val showFloatingBar = showPrimaryNavigation && !layout.showNavigationRail && floatingNavBar
    val showBottomBar = showPrimaryNavigation && !layout.showNavigationRail && !floatingNavBar
    val overlayPadding = PaddingValues(bottom = if (showFloatingBar) 84.dp else 0.dp)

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
                    onSelectDestination = onSelectDestination,
                )
            }
            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    content(overlayPadding)
                    if (showFloatingBar) {
                        FloatingPillNavigationBar(
                            currentDestination = currentDestination,
                            downloadBadgeCount = downloadBadgeCount,
                            onSelectDestination = onSelectDestination,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(horizontal = 24.dp, vertical = 12.dp),
                        )
                    }
                }
                if (showBottomBar) {
                    PrimaryBottomBar(
                        currentDestination = currentDestination,
                        downloadBadgeCount = downloadBadgeCount,
                        onSelectDestination = onSelectDestination,
                    )
                }
            }
        }
    }
}

/** 82dp wide navigation rail: destination icon in a pill plus its 12sp label. */
@Composable
private fun NavigationRailColumn(
    currentDestination: TopDestination,
    downloadBadgeCount: Int,
    onSelectDestination: (TopDestination) -> Unit,
) {
    Column(
        modifier = Modifier
            .width(NavRailWidth)
            .fillMaxHeight()
            .background(ThemeExtras.workspace)
            .padding(top = 25.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(23.dp),
    ) {
        TopDestination.entries.forEach { destination ->
            RailDestination(
                destination = destination,
                selected = currentDestination == destination,
                badgeCount = if (destination == TopDestination.DOWNLOAD) downloadBadgeCount else 0,
                onClick = { onSelectDestination(destination) },
            )
        }
    }
}

@Composable
private fun RailDestination(
    destination: TopDestination,
    selected: Boolean,
    badgeCount: Int,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .width(NavRailWidth)
            .clickable(onClick = onClick, role = Role.Tab)
            .semantics { this.selected = selected }
            .padding(vertical = 1.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .width(56.dp)
                .height(34.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(if (selected) colors.primaryContainer else androidx.compose.ui.graphics.Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            DestinationIcon(
                destination = destination,
                selected = selected,
                badgeCount = badgeCount,
                tint = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                contentDescription = destination.label,
                iconSize = 24,
            )
        }
        Text(
            text = destination.label,
            color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            lineHeight = 14.sp,
        )
    }
}

/** Compact bottom navigation: 3 destinations, selected icon sits in a soft green pill. */
@Composable
private fun PrimaryBottomBar(
    currentDestination: TopDestination,
    downloadBadgeCount: Int,
    onSelectDestination: (TopDestination) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.surfaceBright,
        shadowElevation = 0.dp,
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            androidx.compose.material3.HorizontalDivider(color = colors.outlineVariant, thickness = 1.dp)
            Row(
                modifier = Modifier.fillMaxWidth().height(64.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TopDestination.entries.forEach { destination ->
                    val selected = currentDestination == destination
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(onClick = { onSelectDestination(destination) }, role = Role.Tab)
                            .semantics { this.selected = selected },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(60.dp)
                                .height(32.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (selected) colors.primaryContainer else androidx.compose.ui.graphics.Color.Transparent),
                            contentAlignment = Alignment.Center,
                        ) {
                            DestinationIcon(
                                destination = destination,
                                selected = selected,
                                badgeCount = if (destination == TopDestination.DOWNLOAD) downloadBadgeCount else 0,
                                tint = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                                contentDescription = destination.label,
                                iconSize = 24,
                            )
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = destination.label,
                            color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }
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
                    shape = RoundedCornerShape(24.dp),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DestinationIcon(
                            destination = destination,
                            selected = selected,
                            badgeCount = if (destination == TopDestination.DOWNLOAD) downloadBadgeCount else 0,
                            contentDescription = if (selected) null else destination.label,
                            tint = if (selected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                        if (selected) {
                            Text(
                                text = destination.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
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
