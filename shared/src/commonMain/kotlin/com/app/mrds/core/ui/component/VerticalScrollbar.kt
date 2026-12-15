package com.app.mrds.core.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt

private data class ScrollbarMetrics(
    val visible: Boolean,
    val fraction: Float,
    val visibleFraction: Float,
    val itemCount: Int,
)

@Composable
private fun rememberScrollbarMetrics(listState: LazyListState): ScrollbarMetrics =
    remember(listState) {
        derivedStateOf {
            val layout = listState.layoutInfo
            val total = layout.totalItemsCount
            val viewport = layout.viewportEndOffset - layout.viewportStartOffset
            val scrollable = listState.canScrollForward || listState.canScrollBackward
            val first = layout.visibleItemsInfo.firstOrNull()
            if (total <= 1 || viewport <= 0 || !scrollable || first == null) {
                ScrollbarMetrics(false, 0f, 1f, total)
            } else {
                val inItem = (listState.firstVisibleItemScrollOffset.toFloat() / first.size.coerceAtLeast(1))
                    .coerceIn(0f, 1f)
                ScrollbarMetrics(
                    visible = true,
                    fraction = ((first.index + inItem) / (total - 1)).coerceIn(0f, 1f),
                    visibleFraction = (layout.visibleItemsInfo.size.toFloat() / total).coerceIn(0.08f, 1f),
                    itemCount = total,
                )
            }
        }
    }.value

/**
 * 右侧竖直页面滑条：滑块高度按视口占比，拖动/点按轨道都映射为 LazyListState 的滚动位置。
 * 独立 leaf 组件，只有它自己读 layoutInfo，不会让整个详情页随滚动重组。
 */
@Composable
internal fun MrdsVerticalScrollbar(
    listState: LazyListState,
    modifier: Modifier = Modifier,
) {
    val metrics = rememberScrollbarMetrics(listState)
    if (!metrics.visible) return
    val scope = rememberCoroutineScope()
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    val thumbColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)

    fun fractionAt(y: Float, height: Int): Float = (y / height.coerceAtLeast(1)).coerceIn(0f, 1f)

    fun scrollToFraction(fraction: Float) {
        val index = (fraction * (metrics.itemCount - 1)).roundToInt().coerceIn(0, metrics.itemCount - 1)
        scope.launch { listState.scrollToItem(index) }
    }

    Box(
        modifier = modifier
            .width(32.dp)
            .fillMaxHeight()
            .pointerInput(listState, metrics.itemCount) {
                detectTapGestures { offset ->
                    scrollToFraction(fractionAt(offset.y, size.height))
                }
            }
            .pointerInput(listState, metrics.itemCount) {
                detectVerticalDragGestures(
                    onDragStart = { offset ->
                        dragFraction = fractionAt(offset.y, size.height)
                        scrollToFraction(dragFraction!!)
                    },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        val next = ((dragFraction ?: metrics.fraction) + dragAmount / size.height).coerceIn(0f, 1f)
                        dragFraction = next
                        scrollToFraction(next)
                    },
                    onDragEnd = { dragFraction = null },
                    onDragCancel = { dragFraction = null },
                )
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val trackWidth = 3.dp.toPx()
            val padding = (size.width - trackWidth) / 2f
            val corner = CornerRadius(trackWidth / 2f)
            drawRoundRect(
                color = trackColor,
                topLeft = Offset(padding, 0f),
                size = Size(trackWidth, size.height),
                cornerRadius = corner,
            )
            val thumbHeight = max(28.dp.toPx(), size.height * metrics.visibleFraction)
            val thumbTop = (size.height - thumbHeight) * (dragFraction ?: metrics.fraction)
            drawRoundRect(
                color = thumbColor,
                topLeft = Offset(padding, thumbTop),
                size = Size(trackWidth, thumbHeight),
                cornerRadius = corner,
            )
        }
    }
}
