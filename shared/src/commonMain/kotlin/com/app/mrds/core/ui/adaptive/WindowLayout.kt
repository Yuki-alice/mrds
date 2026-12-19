package com.app.mrds.core.ui.adaptive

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import com.app.mrds.core.ui.icon.AppIcons

internal enum class WidthBucket {
    COMPACT,
    MEDIUM,
    EXPANDED,
    LARGE,
}

@Immutable
internal data class WindowLayout(
    val widthBucket: WidthBucket,
) {
    val isCompactWidth: Boolean get() = widthBucket == WidthBucket.COMPACT
    val showNavigationRail: Boolean get() = widthBucket != WidthBucket.COMPACT
    val supportsTwoPaneDetail: Boolean
        get() = widthBucket == WidthBucket.EXPANDED || widthBucket == WidthBucket.LARGE
}

@Composable
internal fun rememberWindowLayout(): WindowLayout {
    val windowSizeClass = currentWindowAdaptiveInfo().windowSizeClass
    val bucket = when {
        windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_LARGE_LOWER_BOUND) ->
            WidthBucket.LARGE
        windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND) ->
            WidthBucket.EXPANDED
        windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND) ->
            WidthBucket.MEDIUM
        else -> WidthBucket.COMPACT
    }
    return WindowLayout(widthBucket = bucket)
}

internal enum class TopDestination(
    val label: String,
    val icon: ImageVector,
) {
    FEED("首页", AppIcons.Home),
    DOWNLOAD("下载", AppIcons.Download),
    PROFILE("我的", AppIcons.Person),
}

/**
 * Adaptive root chrome shell:
 * - Primary destinations show either a bottom bar / Expressive floating pill bar on Compact width,
 *   or a left NavigationRail on Medium+ widths.
 * - Secondary destinations ALWAYS hide primary bottom nav and left rail on both narrow and wide screens.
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
        color = MaterialTheme.colorScheme.background,
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            if (showRail) {
                NavigationRail(
                    modifier = Modifier.fillMaxHeight(),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Spacer(modifier = Modifier.weight(0.25f))
                    TopDestination.entries.forEach { destination ->
                        NavigationRailItem(
                            selected = currentDestination == destination,
                            onClick = { onSelectDestination(destination) },
                            icon = {
                                DestinationIcon(
                                    destination = destination,
                                    badgeCount = if (destination == TopDestination.DOWNLOAD) downloadBadgeCount else 0,
                                )
                            },
                            label = { Text(destination.label) },
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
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
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        TopDestination.entries.forEach { destination ->
                            NavigationBarItem(
                                selected = currentDestination == destination,
                                onClick = { onSelectDestination(destination) },
                                icon = {
                                    DestinationIcon(
                                        destination = destination,
                                        badgeCount = if (destination == TopDestination.DOWNLOAD) downloadBadgeCount else 0,
                                    )
                                },
                                label = { Text(destination.label) },
                            )
                        }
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
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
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
                        MaterialTheme.colorScheme.secondaryContainer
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
                            badgeCount = if (destination == TopDestination.DOWNLOAD) downloadBadgeCount else 0,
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
    badgeCount: Int,
    tint: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified,
) {
    val icon: @Composable () -> Unit = {
        Icon(
            imageVector = destination.icon,
            contentDescription = destination.label,
            tint = tint,
            modifier = Modifier.size(22.dp),
        )
    }
    if (badgeCount > 0) {
        BadgedBox(
            badge = {
                Badge {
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
