package com.mkneuffer.neuffxrcode.ui.attention

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.mkneuffer.neuffxrcode.ui.attention.components.SessionEnded
import com.mkneuffer.neuffxrcode.ui.attention.components.ThreadList
import com.mkneuffer.neuffxrcode.ui.attention.components.loadingText
import com.mkneuffer.neuffxrcode.ui.attention.components.WorkspaceTab
import com.mkneuffer.neuffxrcode.ui.attention.components.WorkspaceTabs
import com.mkneuffer.neuffxrcode.ui.connection.ConnectionPanel
import com.mkneuffer.neuffxrcode.ui.connection.WelcomePanel
import com.mkneuffer.neuffxrcode.ui.hud.HUD_STAGE
import com.mkneuffer.neuffxrcode.ui.theme.Motion
import com.mkneuffer.neuffxrcode.domain.usecase.TourEvent
import com.mkneuffer.neuffxrcode.ui.theme.ScrollArea
import com.mkneuffer.neuffxrcode.domain.usecase.TourStep
import com.mkneuffer.neuffxrcode.ui.tour.TourStrip
import com.mkneuffer.neuffxrcode.ui.theme.riseIn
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
    val openThread = { threadId: String ->
        // Told from here too: a window that is already open only comes forward.
        viewModel.onTour(TourEvent.ThreadOpened(threadId))
        navigator.openThread(threadId)
    }
    val threadToOpen by viewModel.threadToOpen.collectAsStateWithLifecycle()
    LaunchedEffect(threadToOpen) {
        threadToOpen?.let {
            openThread(it)
            viewModel.threadOpened()
        }
    }
    AttentionContent(
        state = state,
        onEvent = viewModel::onEvent,
        onTour = viewModel::onTour,
        onStartHud = {
            // An open card, and the microphone with it, does not carry on behind the HUD.
            viewModel.onEvent(Event.Back)
            // The HUD takes over with nothing else in view: thread windows close, the Workspace steps away.
            // A reply being spoken here stops, or the microphone stays open behind the HUD.
            viewModel.onEvent(Event.CancelVoice)
            navigator.closeThreadWindows()
            scope.launch { navigator.openStage(HUD_STAGE, StageStyle.Mixed) }
        },
        onOpenThread = openThread,
    )
}

@Composable
fun AttentionContent(
    state: AttentionUiState,
    onEvent: (Event) -> Unit,
    onTour: (TourEvent) -> Unit,
    onStartHud: () -> Unit,
    onOpenThread: (String) -> Unit,
) {
    // First launch shows the welcome alone; picking a way in fades the Workspace in, once.
    // The panel sits outside the swap: drawn on AnimatedContent itself, PICO dropped it once the welcome left.
    Box(Modifier.fillMaxSize().shell(RoundedCornerShape(40.dp))) {
    AnimatedContent(
        targetState = state.welcomed,
        transitionSpec = { Motion.swap() },
        label = "welcome",
        modifier = Modifier.fillMaxSize(),
    ) { welcomed ->
        if (!welcomed) {
            Box(Modifier.fillMaxSize().padding(32.dp)) { WelcomePanel() }
        } else {
            Column(
                modifier = Modifier.fillMaxSize().padding(32.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                var tab by rememberSaveable { mutableStateOf(WorkspaceTab.NeedsYou) }
                // Opening a card takes the list out of the window; Back finds it where it was left.
                val needsScroll = rememberScrollState()
                val threadsScroll = rememberScrollState()
                // The tour's setup and recap have the window to themselves, with their own ways on.
                val tour = state.tour
                val alone = tour?.step == TourStep.Intro || tour?.step == TourStep.Finished
                Box(Modifier.riseIn(0)) { AttentionHeader(state, onStartHud.takeIf { !alone }) }
                state.ended?.let { SessionEnded(it, onOk = { onEvent(Event.DismissEnded) }) }
                if (tour != null && alone) {
                    ScrollArea(Modifier.riseIn(1).weight(1f).fillMaxWidth()) {
                        TourStrip(
                            tour,
                            onEvent = {
                                // Both ways on start from the list, with no card left open from before.
                                onEvent(Event.Back)
                                tab = WorkspaceTab.NeedsYou
                                onTour(it)
                            },
                            onConnect = {
                                onEvent(Event.Back)
                                tab = WorkspaceTab.Server
                                onTour(TourEvent.End)
                            },
                        )
                    }
                    return@Column
                }
                // The guided demo says what to try next, above everything it points at.
                tour?.takeIf { it.step?.onHud == false }?.let { TourStrip(it, onTour, Modifier.riseIn(1)) }
                Box(Modifier.riseIn(1)) {
                    WorkspaceTabs(tab, state.attention.model.askingCount) { selected ->
                        // Leaving a tab puts its open card away, so the tabs never show a stale card.
                        if (selected != tab) onEvent(Event.Back)
                        tab = selected
                    }
                }
                // The rest of the window; long lists scroll inside it.
                // Tabs slide the way you moved: right for a later tab, left for an earlier one.
                AnimatedContent(
                    targetState = tab,
                    transitionSpec = { Motion.between(initialState.ordinal, targetState.ordinal) },
                    label = "workspace-tab",
                    modifier = Modifier.riseIn(2).weight(1f).fillMaxWidth(),
                ) { shown ->
                        when (shown) {
                            // Only the list scrolls, so an opened card always starts at the top.
                            WorkspaceTab.NeedsYou -> AttentionBody(state.attention, onEvent, onOpenThread, state.reconnecting) {
                                ScrollArea(state = needsScroll) { CardList(state.attention, onEvent, loadingText(state.connection)) }
                            }
                            WorkspaceTab.Threads -> AttentionBody(state.attention, onEvent, onOpenThread, state.reconnecting) {
                                ScrollArea(state = threadsScroll) { ThreadList(state.attention, onEvent, onOpenThread, loadingText(state.connection)) }
                            }
                            WorkspaceTab.Server -> ConnectionPanel()
                            WorkspaceTab.About -> AboutPanel()
                        }
                }
            }
        }
    }
    }
}
