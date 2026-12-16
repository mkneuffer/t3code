package com.mkneuffer.neuffxrcode.ui.connection

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mkneuffer.neuffxrcode.data.live.ConnectionState
import com.mkneuffer.neuffxrcode.data.live.PairProblem
import com.mkneuffer.neuffxrcode.data.live.PairingFailed
import com.mkneuffer.neuffxrcode.platform.ServerConnection
import com.mkneuffer.neuffxrcode.platform.SpatialApplication
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ConnectionUiState(
    val connection: ConnectionState = ConnectionState.Demo,
    val link: String = "",
    val pairing: Boolean = false,
    val problem: PairProblem? = null,
    /** Null when this build has no reply relay, so there is nothing to switch. */
    val liveReplies: Boolean? = null,
)

class ConnectionViewModel(private val connection: ServerConnection) : ViewModel() {
    private data class Form(val link: String = "", val pairing: Boolean = false, val problem: PairProblem? = null)

    private val form = MutableStateFlow(Form())

    val state: StateFlow<ConnectionUiState> = combine(connection.state, form, connection.liveReplies) { server, form, live ->
        ConnectionUiState(server, form.link, form.pairing, form.problem, live.takeIf { connection.liveRepliesAvailable })
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ConnectionUiState(connection.state.value))

    init {
        viewModelScope.launch {
            connection.offeredLink.collect { offered ->
                if (offered != null) {
                    form.update { it.copy(link = offered, problem = null) }
                    connection.offeredLink.value = null
                }
            }
        }
    }

    fun onLinkChange(text: String) = form.update { it.copy(link = text, problem = null) }

    fun connect() {
        val link = form.value.link.trim()
        if (link.isEmpty() || form.value.pairing) return
        form.update { it.copy(pairing = true, problem = null) }
        viewModelScope.launch {
            try {
                connection.pair(link)
                // A pairing link works once, so it is not kept on screen.
                form.value = Form()
            } catch (error: PairingFailed) {
                form.update { it.copy(pairing = false, problem = error.problem) }
            }
        }
    }

    fun useDemo() = connection.useDemo()

    /** The welcome's second choice: stay on the demo the app starts with. */
    fun tryDemo() = connection.setWelcomed()

    fun setLiveReplies(on: Boolean) = connection.setLiveReplies(on)

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { ConnectionViewModel((this[APPLICATION_KEY] as SpatialApplication).connection) }
        }
    }
}
