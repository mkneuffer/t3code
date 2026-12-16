package com.mkneuffer.neuffxrcode.platform

import com.mkneuffer.neuffxrcode.data.demo.DemoServer
import com.mkneuffer.neuffxrcode.data.protocol.RpcClient
import com.mkneuffer.neuffxrcode.data.repository.AgentServer
import com.mkneuffer.neuffxrcode.data.repository.RpcAgentServer
import com.mkneuffer.neuffxrcode.data.repository.SharedAgentServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** The server the app is talking to, and whether it is the bundled demo. */
class ServerConnection(val server: AgentServer, val isDemo: Boolean) {
    companion object {
        /** The scripted server inside the app. It uses no network, account or key. */
        fun demo(): ServerConnection {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            val client = RpcClient(DemoServer(scope), scope)
            return ServerConnection(SharedAgentServer(RpcAgentServer(client), scope), isDemo = true)
        }
    }
}
