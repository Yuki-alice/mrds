package com.app.mrds.core.ui.adaptive

import androidx.compose.runtime.Composable
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState

/** A secondary pane has no NavKey. Consume back before NavDisplay pops its parent. */
@Composable
internal fun PaneBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // ImageComposeScene and standalone previews have no host dispatcher.
    if (LocalNavigationEventDispatcherOwner.current == null) return
    NavigationBackHandler(
        state = rememberNavigationEventState(currentInfo = NavigationEventInfo.None),
        isBackEnabled = enabled,
        onBackCompleted = onBack,
    )
}
