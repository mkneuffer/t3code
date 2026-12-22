package com.mkneuffer.neuffxrcode.data.repository

import com.mkneuffer.neuffxrcode.data.protocol.RpcException
import com.mkneuffer.neuffxrcode.domain.model.ThreadDetail
import com.mkneuffer.neuffxrcode.domain.model.ThreadShell
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.retryWhen

/**
 * The server the UI talks to, whichever one that currently is. Screens keep one reference while
 * the app moves between the demo and a live server, or reconnects after a dropped connection.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SwitchingAgentServer(
    initial: AgentServer,
    /** Called when the current server's stream breaks. The listener decides what comes next. */
    private val onLost: (AgentServer, Throwable) -> Unit = { _, _ -> },
) : AgentServer {
    private val current = MutableStateFlow(initial)

    fun switchTo(server: AgentServer) {
        current.value = server
    }

    // A broken stream goes quiet instead of failing its screen; the next server picks it up.
    private fun <T> following(open: (AgentServer) -> Flow<T>): Flow<T> = current.flatMapLatest { server ->
        open(server).catch { error ->
            if (error is CancellationException) throw error
            onLost(server, error)
        }
    }

    override fun threads(): Flow<List<ThreadShell>> = following { it.threads() }

    // The server refusing one thread says nothing about the connection, so it must not cost the
    // whole app its socket. It is asked a few more times, then the thread is reported as unavailable.
    override fun thread(threadId: String): Flow<ThreadDetail> = following { server ->
        server.thread(threadId)
            .retryWhen { error, attempt ->
                (error is RpcException && attempt < THREAD_RETRIES).also { if (it) delay(FIRST_RETRY_MILLIS shl attempt.toInt()) }
            }
            .catch { error ->
                if (error !is RpcException) throw error
                emit(ThreadDetail(threadId, unavailable = true))
            }
    }

    override suspend fun respondToApproval(threadId: String, requestId: String, approve: Boolean) =
        current.value.respondToApproval(threadId, requestId, approve)

    override suspend fun answerQuestion(threadId: String, requestId: String, questionId: String, answer: String) =
        current.value.answerQuestion(threadId, requestId, questionId, answer)

    override suspend fun answerQuestions(threadId: String, requestId: String, answers: Map<String, Answer>) =
        current.value.answerQuestions(threadId, requestId, answers)

    override suspend fun markVisited(threadId: String) = current.value.markVisited(threadId)

    override suspend fun sendMessage(thread: ThreadShell, text: String) = current.value.sendMessage(thread, text)

    private companion object {
        const val THREAD_RETRIES = 3L
        const val FIRST_RETRY_MILLIS = 1_000L
    }
}
