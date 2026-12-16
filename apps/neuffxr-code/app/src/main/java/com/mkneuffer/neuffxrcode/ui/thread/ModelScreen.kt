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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mkneuffer.neuffxrcode.R
import com.mkneuffer.neuffxrcode.domain.usecase.ModelPose
import com.mkneuffer.neuffxrcode.domain.usecase.ModelPoses
import com.mkneuffer.neuffxrcode.ui.theme.BrandColors
import com.mkneuffer.neuffxrcode.ui.theme.PillShape
import com.mkneuffer.neuffxrcode.ui.theme.shell
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ResourceLoadingException
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialTransformGesture
import com.pico.spatial.ui.platform.LengthUnit
import com.pico.spatial.ui.platform.LocalPhysicalLengthConverter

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
        // A window that is given another file shows only that one: the previous model leaves first.
        model?.let(holder::removeChild)
        model = null
        pose = ModelPose()
        load = if (uri == null) Load.Failed else Load.Loading
        if (uri == null) return@LaunchedEffect
        try {
            val loaded = Entity.loadSuspend(uri)
            val size = loaded.getVisualBounds(null).size
            fit = ModelPoses.fitScale(maxOf(size.x, size.y, size.z))
            loaded.components.set(
                CollisionComponent(
                    collisionShape = listOf(ShapeResource.createBox(size)),
                    physicsMaterial = PhysicsMaterialResource(),
                )
            )
            loaded.components.set(InteractableComponent())
            holder.addChild(loaded)
            model = loaded
            load = Load.Ready
        } catch (error: ResourceLoadingException) {
            load = Load.Failed
        }
    }

    // Pushes the pose into the PICO scene graph, which Compose does not own.
    LaunchedEffect(model, pose, fit) {
        val scale = fit * pose.scale
        model?.components?.get(TransformComponent::class.java)
            ?.setPosition(Vector3(pose.x, pose.y, pose.z))
            ?.setScaleVector(Vector3(scale, scale, scale))
            ?.setEulerAngles(EulerAngles(pitch = 0f, yaw = pose.yawDegrees, roll = 0f))
    }

    val context = LocalContext.current
    val density = LocalDensity.current
    val lengths = LocalPhysicalLengthConverter.current
    fun metres(px: Float) = with(density) { lengths.dpToLength(px.toDp(), LengthUnit.Meters) }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        SpatialView(
            modifier = Modifier.fillMaxSize().pointerInput(Unit) {
                detectSpatialTransformGesture(context, targetedToEntity = TargetEntity.hit(holder)) { v ->
                    pose = ModelPoses.move(
                        pose,
                        dx = metres(v.dragAmount.x),
                        dy = metres(-v.dragAmount.y),
                        dz = metres(v.dragAmount.z),
                        scaleBy = v.scaleValue,
                        yawByDegrees = v.rotation.degree * v.rotation.axis.y,
                    )
                }
            },
            initial = { content, _ -> content.addEntity(holder) },
        )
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
