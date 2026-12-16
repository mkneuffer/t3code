package com.mkneuffer.neuffxrcode.platform

import android.content.Context
import android.content.pm.ApplicationInfo
import com.mkneuffer.neuffxrcode.data.demo.DemoScenario
import com.mkneuffer.neuffxrcode.data.demo.DemoServer
import com.mkneuffer.neuffxrcode.data.live.ConnectionManager
import com.mkneuffer.neuffxrcode.data.live.ConnectionState
import com.mkneuffer.neuffxrcode.data.live.LiveAuth
import com.mkneuffer.neuffxrcode.data.protocol.RpcClient
import com.mkneuffer.neuffxrcode.data.repository.AgentServer
import com.mkneuffer.neuffxrcode.data.repository.RpcAgentServer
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

    private val manager = ConnectionManager(
        scope = scope,
        auth = LiveAuth(OkHttpPoster(), allowInsecure = debuggable),
        sockets = OkHttpSockets(),
        store = KeystoreCredentialStore(context),
        // The scripted server inside the app. It uses no network, account or key.
        demo = RpcAgentServer(RpcClient(DemoServer(scope), scope)),
    )

    val server: AgentServer = manager.server
    val state: StateFlow<ConnectionState> = manager.state

    /** A pairing link handed to the app from outside. It only fills the field; the user still connects. */
    val offeredLink = MutableStateFlow<String?>(null)

    init {
        manager.start()
    }

    suspend fun pair(link: String) = manager.pair(link)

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
}
