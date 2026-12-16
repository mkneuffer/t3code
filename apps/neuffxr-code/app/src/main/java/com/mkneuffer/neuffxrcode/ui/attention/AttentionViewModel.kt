package com.mkneuffer.neuffxrcode.ui.attention

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mkneuffer.neuffxrcode.domain.usecase.AttentionController
import com.mkneuffer.neuffxrcode.domain.usecase.Dictation
import com.mkneuffer.neuffxrcode.platform.ServerConnection
import com.mkneuffer.neuffxrcode.platform.SpatialApplication
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class AttentionViewModel(
    connection: ServerConnection,
    dictation: Dictation? = null,
    autoExpand: Boolean = false,
) : ViewModel() {
    private val controller = AttentionController(connection.server, viewModelScope, autoExpand = autoExpand, dictation = dictation)

    val state: StateFlow<AttentionUiState> = combine(controller.state, connection.state, connection.welcomed, ::AttentionUiState)
        .stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            AttentionUiState(connection = connection.state.value, welcomed = connection.welcomed.value),
        )

    fun onEvent(event: Event) = when (event) {
        is Event.Expand -> controller.expand(event.threadId)
        Event.Back -> controller.back()
        Event.Approve -> controller.approve()
        Event.Deny -> controller.deny()
        is Event.Choose -> controller.choose(event.index)
        Event.Dismiss -> controller.dismiss()
        Event.Speak -> controller.speak()
        Event.StopSpeaking -> controller.stopSpeaking()
        Event.CancelVoice -> controller.cancelVoice()
        Event.SendVoice -> controller.sendVoice()
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as SpatialApplication
                AttentionViewModel(app.connection, app.dictation)
            }
        }

        /** For the HUD: a thread that starts asking for the user opens by itself. */
        val HudFactory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as SpatialApplication
                AttentionViewModel(app.connection, app.dictation, autoExpand = true)
            }
        }
    }
}
