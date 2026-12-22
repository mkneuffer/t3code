package com.mkneuffer.neuffxrcode.ui.hud

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mkneuffer.neuffxrcode.domain.usecase.TourEvent
import com.mkneuffer.neuffxrcode.ui.attention.AttentionViewModel
import com.mkneuffer.neuffxrcode.ui.attention.Event
import com.mkneuffer.neuffxrcode.ui.attention.WORKSPACE_WINDOW
import com.pico.spatial.core.ecs.AnchorComponent
import com.pico.spatial.core.ecs.AttachmentPanelComponent
import com.pico.spatial.core.ecs.AnchorEntity
import com.pico.spatial.core.ecs.anchor.AnchorTarget
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import kotlinx.coroutines.launch

const val HUD_STAGE = "hud"

private const val HUD_PANEL = "hud-panel"


/** Where the panel's top-right corner sits, metres from the eyes: up and right, clear of the centre of view. */
private val HUD_OFFSET = Vector3(0.56f, 0.36f, -1.0f)

/**
 * The HUD: one small panel that stays with the head, over passthrough. Nothing else is drawn,
 * so an empty queue leaves the room clear.
 */
@Composable
fun HudScreen() {
    val viewModel: AttentionViewModel = viewModel(factory = AttentionViewModel.HudFactory)
    val state by viewModel.state.collectAsStateWithLifecycle()
    val navigator = LocalSpatialNavigator.current
    val scope = rememberCoroutineScope()
    val toWorkspace: () -> Unit = {
        viewModel.onEvent(Event.CancelVoice)
        scope.launch {
            navigator.restoreWindowContainer(WORKSPACE_WINDOW)
            navigator.closeStage()
        }
    }
    // Two modes, never side by side: the Workspace steps away once the Stage is up. Called from here
    // because openStage can return before the Stage counts as open, and minimizing needs an open Stage.
    LaunchedEffect(navigator) { navigator.minimizeWindowContainer(WORKSPACE_WINDOW) }
    // The guided demo follows the user in and out of the HUD.
    DisposableEffect(viewModel) {
        viewModel.onTour(TourEvent.HudOpened)
        onDispose { viewModel.onTour(TourEvent.HudClosed) }
    }

    SpatialView(
        modifier = Modifier.fillMaxSize(),
        attachments = {
            AttachmentPanel(HUD_PANEL, alignment = AttachmentPanelComponent.Alignment.TOP_RIGHT) {
                // A fixed frame, so the panel does not re-centre as it grows and shrinks: it hangs from its top-right corner.
                Box(Modifier.size(HUD_FRAME_WIDTH, HUD_FRAME_HEIGHT), contentAlignment = Alignment.TopEnd) {
                    PicoTheme {
                        HudPanel(
                            state = state,
                            onEvent = viewModel::onEvent,
                            onTour = viewModel::onTour,
                            onOpenApp = toWorkspace,
                            onOpenThread = {
                                // The Workspace opens it, so its window lands beside the Workspace as always.
                                viewModel.openInWorkspace(it)
                                toWorkspace()
                            },
                        )
                    }
                }
            }
        },
    ) { content, attachments ->
        val head = AnchorEntity(AnchorTarget.createCameraTarget())
        head.components.get<AnchorComponent>()?.apply {
            trackingMode = AnchorComponent.TrackingMode.CONTINUOUS
            positionOffset = HUD_OFFSET
        }
        attachments.entity(HUD_PANEL)?.let { head.addChild(it) }
        content.addEntity(head)
    }
}
