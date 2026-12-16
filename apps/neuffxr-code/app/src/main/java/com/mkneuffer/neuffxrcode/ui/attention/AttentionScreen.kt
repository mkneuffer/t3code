package com.mkneuffer.neuffxrcode.ui.attention

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import com.mkneuffer.neuffxrcode.ui.connection.ConnectionPanel
import com.mkneuffer.neuffxrcode.ui.connection.WelcomePanel
import com.mkneuffer.neuffxrcode.ui.hud.HUD_STAGE
import com.mkneuffer.neuffxrcode.ui.theme.shell
import com.mkneuffer.neuffxrcode.ui.thread.closeThreadWindows
import com.mkneuffer.neuffxrcode.ui.thread.openThread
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
        onStartHud = {
            // The HUD takes over with nothing else in view: thread windows close, the Workspace steps away.
            navigator.closeThreadWindows()
            scope.launch { navigator.openStage(HUD_STAGE, StageStyle.Mixed) }
        },
        onOpenThread = { navigator.openThread(it) },
    )
}

@Composable
fun AttentionContent(
    state: AttentionUiState,
    onEvent: (Event) -> Unit,
    onStartHud: () -> Unit,
    onOpenThread: (String) -> Unit,
) {
    // First launch shows the welcome alone; picking a way in fades the Workspace in, once.
    AnimatedContent(
        targetState = state.welcomed,
        transitionSpec = { fadeIn(tween(220, delayMillis = 90)) togetherWith fadeOut(tween(90)) },
        label = "welcome",
        modifier = Modifier.fillMaxSize().shell(RoundedCornerShape(40.dp)),
    ) { welcomed ->
        if (!welcomed) {
            Box(Modifier.fillMaxSize().padding(32.dp)) { WelcomePanel() }
        } else {
            Column(
                modifier = Modifier.fillMaxSize().padding(32.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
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
                        WorkspaceTab.NeedsYou -> AttentionBody(state.attention, onEvent, onOpenThread) {
                            Column(Modifier.verticalScroll(rememberScrollState())) { CardList(state.attention, onEvent) }
                        }
                        WorkspaceTab.Threads -> AttentionBody(state.attention, onEvent, onOpenThread) {
                            Column(Modifier.verticalScroll(rememberScrollState())) { ThreadList(state.attention, onEvent, onOpenThread) }
                        }
                        WorkspaceTab.Server -> ConnectionPanel()
                        WorkspaceTab.About -> AboutPanel()
                    }
                }
            }
        }
    }
}
