package com.app.mrds.core.ui.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.app.mrds.core.ui.icon.AppIcon
import com.app.mrds.core.ui.icon.AppIcons

@Composable
internal fun LibraryHeader(title: String, actions: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            title,
            Modifier.weight(1f),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
        )
        actions()
    }
}

@Composable
internal fun TonalIcon(
    icon: AppIcons,
    color: Color = MaterialTheme.colorScheme.primaryContainer,
) {
    Surface(shape = CircleShape, color = color) {
        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
            AppIcon(icon, null, Modifier.size(22.dp))
        }
    }
}

@Composable
internal fun LibraryTile(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    content: @Composable () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val hovered by source.collectIsHoveredAsState()
    val radius by animateDpAsState(
        if (pressed) 10.dp else 22.dp,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
    )
    val fill by animateColorAsState(
        if (hovered) MaterialTheme.colorScheme.surfaceContainerHighest else containerColor,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
    )
    Surface(
        modifier = modifier,
        onClick = onClick,
        interactionSource = source,
        shape = RoundedCornerShape(radius),
        color = fill,
        content = content,
    )
}
