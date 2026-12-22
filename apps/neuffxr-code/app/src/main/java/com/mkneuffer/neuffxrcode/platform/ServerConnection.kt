package com.mkneuffer.neuffxrcode.platform

import android.content.Context
import android.content.pm.ApplicationInfo
import com.mkneuffer.neuffxrcode.R
import com.mkneuffer.neuffxrcode.data.demo.DemoScenario
import com.mkneuffer.neuffxrcode.data.demo.RelayReplier
import com.mkneuffer.neuffxrcode.data.demo.DemoServer
import com.mkneuffer.neuffxrcode.data.live.ConnectionManager
import com.mkneuffer.neuffxrcode.data.live.ConnectionState
import com.mkneuffer.neuffxrcode.data.live.LiveAuth
import com.mkneuffer.neuffxrcode.data.protocol.PairingTarget
import com.mkneuffer.neuffxrcode.data.protocol.RpcClient
import com.mkneuffer.neuffxrcode.data.repository.AgentServer
import com.mkneuffer.neuffxrcode.data.repository.RpcAgentServer
import com.mkneuffer.neuffxrcode.domain.usecase.DemoTour
import com.mkneuffer.neuffxrcode.domain.usecase.TourEvent
import com.mkneuffer.neuffxrcode.domain.usecase.TourState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The server the app is talking to: the bundled demo, or the one the user paired with. */
class ServerConnection(context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // A debug build may pair over plain http, for a test server on the build machine.
    private val debuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    private val settings = context.getSharedPreferences("demo", Context.MODE_PRIVATE)
    private val _liveReplies = MutableStateFlow(settings.getBoolean(LIVE_REPLIES, true))

    // Demo agents answer through the reply relay when the build names one; the relay holds the model key.
    private val replier = RelayReplier(OkHttpPoster(), context.getString(R.string.relay_url)) { _liveReplies.value }

    /** Whether this build can ask the relay at all. */
    val liveRepliesAvailable: Boolean get() = replier.isConfigured

    /** The user's choice: demo agents answer live, or only with their scripted lines. */
    val liveReplies: StateFlow<Boolean> = _liveReplies

    fun setLiveReplies(on: Boolean) {
        settings.edit().putBoolean(LIVE_REPLIES, on).apply()
        _liveReplies.value = on
    }

    // Staged: the demo opens small and the guided tour brings the rest in as it goes.
    private val demoServer = DemoServer(scope, replier = replier, staged = true)
    private val demoAgent = RpcAgentServer(RpcClient(demoServer, scope))

    private val tour = DemoTour(
        scope = scope,
        threads = demoAgent.threads(),
        // The tour runs by itself until it has been finished or ended once; after that it is asked for.
        started = !settings.getBoolean(TOUR_DONE, false),
        cue = demoServer::cue,
        restart = demoServer::restart,
        onEnded = { settings.edit().putBoolean(TOUR_DONE, true).apply() },
    )

    /** The guided demo. Its step is null once it has ended. Only meaningful in demo mode. */
    val tourState: StateFlow<TourState> = tour.state

    fun tourEvent(event: TourEvent) = tour.on(event)

    private val manager = ConnectionManager(
        scope = scope,
        auth = LiveAuth(OkHttpPoster(), allowInsecure = debuggable),
        sockets = OkHttpSockets(),
        store = KeystoreCredentialStore(context),
        // The scripted server inside the app. It needs no network, account or key.
        demo = demoAgent,
    )

    val server: AgentServer = manager.server
    val state: StateFlow<ConnectionState> = manager.state

    /** The server whose session ended by itself, until the user has been told. */
    val ended: StateFlow<String?> = manager.ended

    fun acknowledgeEnded() = manager.acknowledgeEnded()

    /** A pairing link handed to the app from outside. It only fills the field; the user still connects. */
    val offeredLink = MutableStateFlow<String?>(null)

    /** A thread the HUD asked to see in full. The Workspace opens it once it is back, then clears this. */
    val threadToOpen = MutableStateFlow<String?>(null)

    private val _welcomed: MutableStateFlow<Boolean>

    /** False until the user has picked a way in on the first-launch welcome. */
    val welcomed: StateFlow<Boolean> get() = _welcomed

    init {
        manager.start()
        // A headset that is already paired made its choice before the welcome existed.
        _welcomed = MutableStateFlow(settings.getBoolean(WELCOMED, false) || state.value != ConnectionState.Demo)
    }

    fun setWelcomed() {
        settings.edit().putBoolean(WELCOMED, true).apply()
        _welcomed.value = true
    }

    /** The address of the server last paired with. Not a secret: the code is never kept. */
    val lastAddress: String get() = settings.getString(LAST_ADDRESS, "").orEmpty()

    suspend fun pair(link: String) {
        manager.pair(link)
        PairingTarget.parse(link)?.let { settings.edit().putString(LAST_ADDRESS, it.typedAddress).apply() }
        setWelcomed()
    }

    fun useDemo() = manager.useDemo()

    /**
     * Where the app can load a thread's model file from, or null when it cannot. The demo's one
     * model ships in the APK; a live server's files are not fetched yet.
     */
    fun modelUri(fileName: String): String? =
        if (state.value == ConnectionState.Demo && fileName == DemoScenario.MODEL_FILE) {
            "asset://demo/${fileName.substringAfterLast('/')}"
        } else {
            null
        }

    private companion object {
        const val LIVE_REPLIES = "liveReplies"
        const val WELCOMED = "welcomed"
        const val TOUR_DONE = "tourDone"
        const val LAST_ADDRESS = "lastAddress"
    }
}
