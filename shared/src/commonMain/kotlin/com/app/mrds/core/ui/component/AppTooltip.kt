package com.app.mrds.core.ui.component

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon

/**
 * Plain MD3 tooltip wrapper that keeps the wrapped control's own focus, click and
 * accessibility semantics. Empty labels render the control without a tooltip popup.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun IconTooltip(
    label: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (label.isBlank()) {
        content()
    } else {
        TooltipBox(
            positionProvider = TooltipDefaults.rememberTooltipPositionProvider(
                positioning = TooltipAnchorPosition.Above,
            ),
            tooltip = { PlainTooltip { Text(label) } },
            state = rememberTooltipState(),
            modifier = modifier,
        ) {
            content()
        }
    }
}

/** Hand pointer cursor for enabled icon-only controls; disabled controls keep the default cursor. */
internal fun Modifier.handPointer(enabled: Boolean = true): Modifier =
    if (enabled) this.pointerHoverIcon(icon = PointerIcon.Hand, overrideDescendants = false) else this
