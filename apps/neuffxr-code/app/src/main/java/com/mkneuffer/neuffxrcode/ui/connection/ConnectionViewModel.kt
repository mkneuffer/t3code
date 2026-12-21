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
import com.mkneuffer.neuffxrcode.data.protocol.PairingTarget
import com.mkneuffer.neuffxrcode.domain.usecase.TourEvent
import com.mkneuffer.neuffxrcode.platform.ServerConnection
import com.mkneuffer.neuffxrcode.platform.SpatialApplication
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ConnectionUiState(
    val connection: ConnectionState = ConnectionState.Demo,
    /** Where the server is: an address, or a whole pairing link. */
    val address: String = "",
    /** The pairing code the server shows. Not needed when the address is a whole link. */
    val code: String = "",
    /** A whole pairing link as typed or pasted; it fills [address] and [code] when it reads as one. */
    val link: String = "",
    val pairing: Boolean = false,
    val problem: PairProblem? = null,
    /** Null when this build has no reply relay, so there is nothing to switch. */
    val liveReplies: Boolean? = null,
)

class ConnectionViewModel(private val connection: ServerConnection) : ViewModel() {
    private data class Form(
        val address: String = "",
        val code: String = "",
        val link: String = "",
        val pairing: Boolean = false,
        val problem: PairProblem? = null,
    ) {
        /** A link stays only while it still says what the fields say, so the two never disagree. */
        fun keepingLink(): Form {
            val target = PairingTarget.parse(link) ?: return this
            return if (target.typedAddress == address && target.token == code) this else copy(link = "")
        }
    }

    // The address of the last server comes back, so pairing again needs only a new code.
    private val form = MutableStateFlow(Form(address = connection.lastAddress))

    val state: StateFlow<ConnectionUiState> = combine(connection.state, form, connection.liveReplies) { server, form, live ->
        ConnectionUiState(server, form.address, form.code, form.link, form.pairing, form.problem, live.takeIf { connection.liveRepliesAvailable })
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ConnectionUiState(connection.state.value))

    init {
        viewModelScope.launch {
            connection.offeredLink.collect { offered ->
                if (offered != null) {
                    paste(offered)
                    connection.offeredLink.value = null
                }
            }
        }
    }

    fun onAddressChange(text: String) = form.update { it.copy(address = text, problem = null).keepingLink() }

    fun onCodeChange(text: String) = form.update { it.copy(code = text.uppercase(), problem = null).keepingLink() }

    /** The link field: kept as typed, and once it reads as a pairing link it fills address and code. */
    fun onLinkChange(text: String) {
        val target = PairingTarget.parse(text)
        form.update {
            if (target != null) it.copy(link = text, address = target.typedAddress, code = target.token, problem = null)
            else it.copy(link = text, problem = null)
        }
    }

    /** Pasted text: a pairing link fills both fields; anything else is taken as the address. */
    fun paste(text: String) {
        val target = PairingTarget.parse(text)
        form.update {
            if (target != null) it.copy(link = text.trim(), address = target.typedAddress, code = target.token, problem = null)
            else it.copy(address = text.trim(), problem = null)
        }
    }

    fun connect() {
        val current = form.value
        if (current.pairing) return
        // The link box is tried as it is when the two fields do not make a link; words that are not one get told so.
        val link = PairingTarget.linkFor(current.address, current.code) ?: PairingTarget.linkFor(current.link, "")
        if (link == null) {
            form.update { it.copy(problem = PairProblem.NotALink) }
            return
        }
        form.update { it.copy(pairing = true, problem = null) }
        viewModelScope.launch {
            try {
                connection.pair(link)
                // A code works once, so it is not kept on screen; the address is.
                form.value = Form(address = connection.lastAddress)
            } catch (error: PairingFailed) {
                form.update { it.copy(pairing = false, problem = error.problem) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                // An address the network code rejects, or a keystore that will not store the session.
                form.update { it.copy(pairing = false, problem = PairProblem.Unexpected) }
            }
        }
    }

    fun useDemo() = connection.useDemo()

    /** The welcome's second choice: stay on the demo the app starts with. */
    fun tryDemo() = connection.setWelcomed()

    fun setLiveReplies(on: Boolean) = connection.setLiveReplies(on)

    /** Puts the demo back to its opening and starts the guided tour again. */
    fun restartTour() = connection.tourEvent(TourEvent.Restart)

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { ConnectionViewModel((this[APPLICATION_KEY] as SpatialApplication).connection) }
        }
    }
}
