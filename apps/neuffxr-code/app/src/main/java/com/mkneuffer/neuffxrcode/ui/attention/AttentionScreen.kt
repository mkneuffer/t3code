package com.mkneuffer.neuffxrcode.ui.attention

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mkneuffer.neuffxrcode.ui.attention.components.AttentionHeader
import com.mkneuffer.neuffxrcode.ui.attention.components.AttentionBody
import com.mkneuffer.neuffxrcode.ui.hud.HUD_STAGE
import com.mkneuffer.neuffxrcode.ui.theme.BrandColors
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import com.pico.spatial.ui.platform.containers.OpenStageResult
import com.pico.spatial.ui.platform.containers.StageStyle
import kotlinx.coroutines.launch

/** The Workspace window, as the manifest names it (pico.spatial.windowcontainer.id). */
const val WORKSPACE_WINDOW = "attention"

@Composable
fun AttentionScreen() {
    val viewModel: AttentionViewModel = viewModel(factory = AttentionViewModel.Factory)
    val state by viewModel.state.collectAsStateWithLifecycle()
    val navigator = LocalSpatialNavigator.current
    val scope = rememberCoroutineScope()
    AttentionContent(
        state = state,
        onEvent = viewModel::onEvent,
        onStartHud = {
            scope.launch {
                // Two modes, never side by side: the Workspace steps away while the HUD is up.
                if (navigator.openStage(HUD_STAGE, StageStyle.Mixed) is OpenStageResult.Allowed) {
                    navigator.minimizeWindowContainer(WORKSPACE_WINDOW)
                }
            }
        },
    )
}

@Composable
fun AttentionContent(state: AttentionUiState, onEvent: (Event) -> Unit, onStartHud: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(40.dp))
            .background(BrandColors.Window)
            .padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        AttentionHeader(state, onStartHud)
        AttentionBody(state.attention, onEvent)
    }
}
