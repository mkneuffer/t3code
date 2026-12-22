package com.mkneuffer.neuffxrcode.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val RailWidth = 44.dp
private val ArrowSize = 40.dp
private val MinThumb = 48.dp

/**
 * A scrolling column with a rail beside it. Dragging the list still works; the rail adds two
 * arrows that move most of a page and a thumb to grab, which are easier to hit with a pinch than
 * a drag that starts on a button. The rail is there only while something is out of view, so short
 * content lines up with everything above it. Narrower content is never shorter, so it cannot flicker.
 *
 * [startAtEnd] opens at the newest line and stays there while new lines arrive, for a conversation.
 */
@Composable
fun ScrollArea(
    modifier: Modifier = Modifier,
    spacing: Dp = 0.dp,
    startAtEnd: Boolean = false,
    /** Held by the caller when the list must keep its place while it is out of the composition. */
    state: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    var viewport by remember { mutableIntStateOf(0) }
    // Unknown until the first measure, which reports the largest Int.
    val max = state.maxValue.takeIf { it != Int.MAX_VALUE } ?: 0

    if (startAtEnd) {
        var lastMax by remember { mutableIntStateOf(-1) }
        LaunchedEffect(max) {
            if (max > 0 && (lastMax < 0 || state.value >= lastMax - 4)) state.scrollTo(max)
            if (max > 0) lastMax = max
        }
    }

    Row(modifier.onSizeChanged { viewport = it.height }) {
        Column(
            modifier = Modifier.weight(1f).verticalScroll(state),
            verticalArrangement = Arrangement.spacedBy(spacing),
            content = content,
        )
        if (max > 0) Column(
            modifier = Modifier.width(RailWidth).fillMaxHeight().padding(start = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val page = viewport * 0.8f
            Arrow(up = true, enabled = max > 0 && state.value > 0) { scope.launch { state.animateScrollBy(-page) } }
            var track by remember { mutableIntStateOf(0) }
            Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 6.dp).onSizeChanged { track = it.height }) {
                if (max > 0 && track > 0) {
                    val density = LocalDensity.current
                    val minThumb = with(density) { MinThumb.roundToPx() }
                    val thumb = (track.toFloat() * viewport / (viewport + max)).roundToInt().coerceIn(minOf(minThumb, track), track)
                    val travel = (track - thumb).coerceAtLeast(1)
                    val drag = rememberDraggableState { delta -> state.dispatchRawDelta(delta * max / travel) }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .offset { IntOffset(0, (travel.toFloat() * state.value / max).roundToInt()) }
                            .width(ArrowSize)
                            .height(with(density) { thumb.toDp() })
                            .draggable(drag, Orientation.Vertical),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.width(6.dp).fillMaxHeight().background(BrandColors.HairlineStrong, CircleShape))
                    }
                }
            }
            Arrow(up = false, enabled = max > 0 && state.value < max) { scope.launch { state.animateScrollBy(page) } }
        }
    }
}

@Composable
private fun Arrow(up: Boolean, enabled: Boolean, onClick: () -> Unit) {
    HoverLift(
        onClick = onClick,
        modifier = Modifier.size(ArrowSize).alpha(if (enabled) 1f else 0.35f),
        surface = Modifier.background(BrandColors.PlateRaised, CircleShape),
        enabled = enabled,
    ) {
        Canvas(Modifier.size(14.dp)) {
            val tip = if (up) size.height * 0.3f else size.height * 0.7f
            val base = if (up) size.height * 0.7f else size.height * 0.3f
            val stroke = 2.dp.toPx()
            drawLine(BrandColors.White, Offset(0f, base), Offset(size.width / 2, tip), stroke, StrokeCap.Round)
            drawLine(BrandColors.White, Offset(size.width, base), Offset(size.width / 2, tip), stroke, StrokeCap.Round)
        }
    }
}
