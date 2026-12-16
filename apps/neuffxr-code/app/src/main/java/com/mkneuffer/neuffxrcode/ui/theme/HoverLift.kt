package com.mkneuffer.neuffxrcode.ui.theme

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.foundation.hover.SpatialHoverEffectGroup
import com.pico.spatial.ui.foundation.hover.disableSpatialHoverEffect
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect
import com.pico.spatial.ui.foundation.hover.spatialHoverEffectGroup
import com.pico.spatial.ui.foundation.hover.spring
import com.pico.spatial.ui.graphics.SpatialHoverStyle

/**
 * Something you can pinch that comes toward you when you look at it: it grows a touch and lifts,
 * and still takes the system highlight. The system runs both effects, as one group, so they stay
 * smooth whatever the app is doing.
 *
 * [surface] is the shape and fill; [padding] is the space inside it.
 */
@Composable
fun HoverLift(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    surface: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(0.dp),
    enabled: Boolean = true,
    grow: Float = 1.04f,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit,
) {
    val group = remember { SpatialHoverEffectGroup.obtain() }
    Box(
        modifier = modifier
            .spatialHoverEffectGroup(group)
            .disableSpatialHoverEffect(disabled = !enabled)
            .clickable(enabled = enabled, onClick = onClick),
        propagateMinConstraints = true,
    ) {
        Box(
            modifier = Modifier.spatialHoverEffect { context ->
                animation(spring(dampingRatio = 1f, stiffness = 1500f, delayMillis = 0)) {
                    // The same builders in the same order whether active or not, as the system requires.
                    scale(if (context.isActive) grow else 1f)
                    offset(x = 0.dp, y = if (context.isActive) (-2).dp else 0.dp)
                }
            },
            propagateMinConstraints = true,
        ) {
            Box(
                modifier = surface.spatialHoverEffect(style = SpatialHoverStyle.Highlight).padding(padding),
                contentAlignment = contentAlignment,
                content = content,
            )
        }
    }
}
