package com.mkneuffer.neuffxrcode.ui.thread

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mkneuffer.neuffxrcode.R
import com.mkneuffer.neuffxrcode.domain.usecase.ModelPose
import com.mkneuffer.neuffxrcode.domain.usecase.ModelPoses
import com.mkneuffer.neuffxrcode.ui.theme.BrandColors
import com.mkneuffer.neuffxrcode.ui.theme.PillShape
import com.mkneuffer.neuffxrcode.ui.theme.shell
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.resource.ResourceLoadingException
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text

private enum class Load { Loading, Ready, Failed }

/**
 * A model from a thread, in a volume in the room. One hand carries it; two hands scale and turn
 * it. The rules for how far and how big are in [ModelPoses]; this only applies them.
 */
@Composable
fun ModelScreen(uri: String?) {
    var load by remember { mutableStateOf(if (uri == null) Load.Failed else Load.Loading) }
    // The holder is in the scene from the start; the model joins it when it has loaded.
    val holder = remember { Entity() }
    var model by remember { mutableStateOf<Entity?>(null) }
    var fit by remember { mutableStateOf(1f) }
    var pose by remember { mutableStateOf(ModelPose()) }

    LaunchedEffect(uri) {
        if (uri == null) return@LaunchedEffect
        try {
            val loaded = Entity.loadSuspend(uri)
            val size = loaded.getVisualBounds(null).size
            fit = ModelPoses.fitScale(maxOf(size.x, size.y, size.z))
            // BUILD HOST: give `loaded` a CollisionComponent (box of its bounds) and an
            // InteractableComponent so the gesture below can hit it, as in probe-room.
            holder.addChild(loaded)
            model = loaded
            load = Load.Ready
        } catch (error: ResourceLoadingException) {
            load = Load.Failed
        }
    }

    // BUILD HOST: apply `pose` and `fit` to `model` through its TransformComponent
    // (position = pose.x/y/z, uniform scale = fit * pose.scale, rotation about Y = pose.yawDegrees).
    LaunchedEffect(model, pose, fit) { }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        // BUILD HOST: SpatialView hosting `holder`, with
        // Modifier.pointerInput(Unit) { detectSpatialTransformGesture(...) { v -> pose = ModelPoses.move(pose, dx, dy, dz, scaleBy, yawByDegrees) } }
        // converting dragAmount from pixels to metres as PICO's sample does.
        if (load != Load.Ready) {
            Text(
                stringResource(if (load == Load.Loading) R.string.model_loading else R.string.model_failed),
                style = PicoTheme.typography.bodyMedium,
                color = BrandColors.White,
                modifier = Modifier.padding(24.dp).shell(PillShape).padding(horizontal = 20.dp, vertical = 12.dp),
            )
        }
    }
}
