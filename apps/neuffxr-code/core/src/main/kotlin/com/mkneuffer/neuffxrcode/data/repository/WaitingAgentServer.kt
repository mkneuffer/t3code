package com.mkneuffer.neuffxrcode.data.repository

import com.mkneuffer.neuffxrcode.data.protocol.RpcConnectionLost
import com.mkneuffer.neuffxrcode.domain.model.ThreadDetail
import com.mkneuffer.neuffxrcode.domain.model.ThreadShell
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Stands in for a paired server until its first connection. It has no threads, so the demo's
 * fictional threads are never shown as if they were the user's own.
 */
object WaitingAgentServer : AgentServer {
    override fun threads(): Flow<List<ThreadShell>> = flow {
        // Takes the demo's threads down, so they cannot show between connecting and the first real list.
        emit(emptyList())
        awaitCancellation()
    }
    override fun thread(threadId: String): Flow<ThreadDetail> = flow { awaitCancellation() }
    override suspend fun respondToApproval(threadId: String, requestId: String, approve: Boolean) = throw RpcConnectionLost()
    override suspend fun answerQuestion(threadId: String, requestId: String, questionId: String, answer: String) = throw RpcConnectionLost()
    override suspend fun answerQuestions(threadId: String, requestId: String, answers: Map<String, Answer>) = throw RpcConnectionLost()
    override suspend fun markVisited(threadId: String) = throw RpcConnectionLost()
    override suspend fun sendMessage(thread: ThreadShell, text: String) = throw RpcConnectionLost()
}
