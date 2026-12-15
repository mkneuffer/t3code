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
import com.mkneuffer.neuffxrcode.ui.attention.components.CardDetailPanel
import com.mkneuffer.neuffxrcode.ui.attention.components.CardList
import com.mkneuffer.neuffxrcode.ui.hud.HUD_STAGE
import com.mkneuffer.neuffxrcode.ui.theme.BrandColors
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import com.pico.spatial.ui.platform.containers.StageStyle
import kotlinx.coroutines.launch

@Composable
fun AttentionScreen() {
    val viewModel: AttentionViewModel = viewModel(factory = AttentionViewModel.Factory)
    val state by viewModel.state.collectAsStateWithLifecycle()
    val navigator = LocalSpatialNavigator.current
    val scope = rememberCoroutineScope()
    AttentionContent(
        state = state,
        onEvent = viewModel::onEvent,
        onStartHud = { scope.launch { navigator.openStage(HUD_STAGE, StageStyle.Mixed) } },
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
        val expanded = state.attention.expanded
        if (expanded != null) {
            CardDetailPanel(expanded, onEvent)
        } else {
            CardList(state.attention, onEvent)
        }
    }
}
