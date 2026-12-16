package com.mkneuffer.neuffxrcode.ui.attention

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mkneuffer.neuffxrcode.ui.attention.components.AttentionHeader
import com.mkneuffer.neuffxrcode.ui.attention.components.AboutPanel
import com.mkneuffer.neuffxrcode.ui.attention.components.AttentionBody
import com.mkneuffer.neuffxrcode.ui.attention.components.CardList
import com.mkneuffer.neuffxrcode.ui.attention.components.ThreadList
import com.mkneuffer.neuffxrcode.ui.attention.components.WorkspaceTab
import com.mkneuffer.neuffxrcode.ui.attention.components.WorkspaceTabs
import com.mkneuffer.neuffxrcode.ui.hud.HUD_STAGE
import com.mkneuffer.neuffxrcode.ui.theme.BrandColors
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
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
        var tab by rememberSaveable { mutableStateOf(WorkspaceTab.NeedsYou) }
        WorkspaceTabs(tab, state.attention.model.askingCount) { selected ->
            // Leaving a tab puts its open card away, so the tabs never show a stale card.
            if (selected != tab) onEvent(Event.Back)
            tab = selected
        }
        // The rest of the window; long lists scroll inside it.
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                // Only the list scrolls, so an opened card always starts at the top.
                WorkspaceTab.NeedsYou -> AttentionBody(state.attention, onEvent) {
                    Column(Modifier.verticalScroll(rememberScrollState())) { CardList(state.attention, onEvent) }
                }
                WorkspaceTab.Threads -> AttentionBody(state.attention, onEvent) {
                    Column(Modifier.verticalScroll(rememberScrollState())) { ThreadList(state.attention, onEvent) }
                }
                WorkspaceTab.About -> AboutPanel()
            }
        }
    }
}
