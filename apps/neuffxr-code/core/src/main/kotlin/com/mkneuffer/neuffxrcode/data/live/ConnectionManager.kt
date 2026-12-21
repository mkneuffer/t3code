package com.mkneuffer.neuffxrcode.data.live

import com.mkneuffer.neuffxrcode.data.protocol.RpcClient
import com.mkneuffer.neuffxrcode.data.protocol.RpcTransport
import com.mkneuffer.neuffxrcode.data.repository.AgentServer
import com.mkneuffer.neuffxrcode.data.repository.RpcAgentServer
import com.mkneuffer.neuffxrcode.data.repository.SharedAgentServer
import com.mkneuffer.neuffxrcode.data.repository.SwitchingAgentServer
import com.mkneuffer.neuffxrcode.data.repository.WaitingAgentServer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus

/** Opens the socket for a live server. The transport's incoming flow ends when the socket closes. */
fun interface SocketOpener {
    suspend fun open(url: String): RpcTransport
}

/** Where the credentials rest between launches. The app keeps them encrypted on the device. */
interface CredentialStore {
    fun load(): LiveCredentials?
    fun save(credentials: LiveCredentials)
    fun clear()
}

sealed interface ConnectionState {
    /** The scripted server inside the app. */
    data object Demo : ConnectionState
    /** Paired, but not reached yet since the app started or since pairing. */
    data class Connecting(val host: String) : ConnectionState
    data class Live(val host: String) : ConnectionState
    /** The connection dropped; the app is trying again by itself. */
    data class Reconnecting(val host: String) : ConnectionState
}

/**
 * Owns which server the app talks to: the demo by default, a paired server when there is one.
 * It is the single owner of reconnects, so nothing else retries.
 */
class ConnectionManager(
    private val scope: CoroutineScope,
    private val auth: LiveAuth,
    private val sockets: SocketOpener,
    private val store: CredentialStore,
    private val demo: AgentServer,
    private val clientLabel: String = "NeuffXR Code",
) {
    private val _state = MutableStateFlow<ConnectionState>(ConnectionState.Demo)
    val state: StateFlow<ConnectionState> = _state

    private val _ended = MutableStateFlow<String?>(null)

    /** The server whose session ended by itself, which is why the app is back in the demo. Null otherwise. */
    val ended: StateFlow<String?> = _ended

    private val switching = SwitchingAgentServer(demo) { server, _ -> lost(server) }

    /** The one server every screen uses. */
    val server: AgentServer = SharedAgentServer(switching, scope)

    // Streams report a lost socket from whichever thread they run on.
    private val lock = Any()
    private var live: Job? = null
    private var liveServer: AgentServer? = null
    private var liveScope: CoroutineScope? = null
    private var paired: LiveCredentials? = null

    /** Connections in a row that dropped before they had lasted; each doubles the wait before the next. */
    private var shortLived = 0

    /** Picks up a server paired on an earlier launch, if there is one. */
    fun start() {
        store.load()?.let { connect(it) }
    }

    /** Pairs with the server a link points to and switches to it. Throws [PairingFailed]. */
    suspend fun pair(link: String) {
        val credentials = auth.pair(link, clientLabel)
        store.save(credentials)
        connect(credentials)
    }

    /** Forgets the paired server and returns to the demo. */
    fun useDemo() = synchronized(lock) {
        toDemo()
        _ended.value = null
    }

    /** The user has read why the app went back to the demo. */
    fun acknowledgeEnded() {
        _ended.value = null
    }

    private fun toDemo() {
        store.clear()
        paired = null
        closeLive()
        switching.switchTo(demo)
        _state.value = ConnectionState.Demo
    }

    private fun connect(credentials: LiveCredentials, dropped: Boolean = false): Unit = synchronized(lock) {
        closeLive()
        paired = credentials
        _ended.value = null
        if (!dropped) {
            shortLived = 0
            switching.switchTo(WaitingAgentServer)
        }
        // A server never reached stays "connecting" however often it is tried.
        _state.value = if (dropped) ConnectionState.Reconnecting(credentials.host) else ConnectionState.Connecting(credentials.host)
        live = scope.launch {
            val attempt = coroutineContext[Job]
            var wait = (FIRST_RETRY_MILLIS shl shortLived.coerceAtMost(5)).coerceAtMost(MAX_RETRY_MILLIS)
            // A server that accepts and drops at once must not be hammered.
            if (dropped) delay(wait)
            while (true) {
                try {
                    val url = auth.socketUrl(credentials)
                    val socketScope = scope + SupervisorJob()
                    val server = RpcAgentServer(RpcClient(sockets.open(url), socketScope))
                    synchronized(lock) {
                        // Replaced or sent back to the demo while the socket was opening.
                        if (attempt?.isActive != true) {
                            socketScope.cancel()
                            return@launch
                        }
                        liveScope = socketScope
                        liveServer = server
                        switching.switchTo(server)
                        _state.value = ConnectionState.Live(credentials.host)
                        shortLived += 1
                    }
                    socketScope.launch {
                        delay(SETTLED_MILLIS)
                        synchronized(lock) { shortLived = 0 }
                    }
                    return@launch
                } catch (error: CancellationException) {
                    throw error
                } catch (error: PairingFailed) {
                    if (error.problem == PairProblem.Refused) {
                        // The session is over. Pairing again is the only way back.
                        synchronized(lock) {
                            // Unless the user has moved on to another server or the demo meanwhile.
                            if (attempt?.isActive != true) return@launch
                            toDemo()
                            _ended.value = credentials.host
                        }
                        return@launch
                    }
                } catch (error: Exception) {
                    // Not reachable right now; keep trying.
                }
                delay(wait)
                wait = (wait * 2).coerceAtMost(MAX_RETRY_MILLIS)
            }
        }
    }

    private fun lost(server: AgentServer) = synchronized(lock) {
        if (server !== liveServer) return
        val credentials = paired ?: return
        connect(credentials, dropped = true)
    }

    private fun closeLive() {
        live?.cancel()
        live = null
        liveScope?.cancel()
        liveScope = null
        liveServer = null
    }

    private companion object {
        const val FIRST_RETRY_MILLIS = 1_000L
        const val MAX_RETRY_MILLIS = 30_000L
        const val SETTLED_MILLIS = 30_000L
    }
}
