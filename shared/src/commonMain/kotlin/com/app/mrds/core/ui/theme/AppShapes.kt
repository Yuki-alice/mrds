package com.app.mrds.core.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/** Material 3 shape scale shared by dialogs, sheets, cards, and controls. */
internal val AppShapes: Shapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** Named non-component shape slots so feature code does not invent magic radii. */
internal object AppShapeTokens {
    val cover: Shape = AppShapes.small
    val card: Shape = AppShapes.medium
    val selectedContainer: Shape = AppShapes.medium
    val pill: Shape = RoundedCornerShape(50)
    val toolbarPill: Shape = AppShapes.extraLarge
    val sheetTop: Shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
}
