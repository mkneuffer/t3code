package com.mkneuffer.neuffxrcode.data.repository

import com.mkneuffer.neuffxrcode.domain.model.ThreadShell
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.shareIn

/**
 * One thread-list subscription for the whole app. Every window and the HUD read the same list,
 * so the server is asked for it once however many of them are open.
 */
class SharedAgentServer(inner: AgentServer, scope: CoroutineScope) : AgentServer by inner {
    private val threads: Flow<List<ThreadShell>> =
        inner.threads().shareIn(scope, SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000), replay = 1)

    override fun threads(): Flow<List<ThreadShell>> = threads
}
