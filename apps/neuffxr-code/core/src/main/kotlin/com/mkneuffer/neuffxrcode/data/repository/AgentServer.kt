package com.mkneuffer.neuffxrcode.data.repository

import com.mkneuffer.neuffxrcode.data.protocol.RpcClient
import com.mkneuffer.neuffxrcode.data.protocol.ShellReducer
import com.mkneuffer.neuffxrcode.data.protocol.ThreadReducer
import com.mkneuffer.neuffxrcode.domain.model.ThreadDetail
import com.mkneuffer.neuffxrcode.domain.model.ThreadShell
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.time.Instant
import java.util.UUID

/** One question's answer: words, or the options ticked on a question that takes several. */
sealed interface Answer {
    data class Text(val text: String) : Answer
    data class Chosen(val values: List<String>) : Answer
}

/** Everything the UI asks of a server. Demo mode and live mode are the same code behind it. */
interface AgentServer {
    /** The thread list, re-emitted on each change. */
    fun threads(): Flow<List<ThreadShell>>

    /** One thread's detail. Collect it only while that thread is on screen. */
    fun thread(threadId: String): Flow<ThreadDetail>

    suspend fun respondToApproval(threadId: String, requestId: String, approve: Boolean)
    suspend fun answerQuestion(threadId: String, requestId: String, questionId: String, answer: String)

    /** Answers every question of one request together, as the server expects when it asked several. */
    suspend fun answerQuestions(threadId: String, requestId: String, answers: Map<String, Answer>)
    suspend fun markVisited(threadId: String)
    suspend fun sendMessage(thread: ThreadShell, text: String)
}

class RpcAgentServer(
    private val client: RpcClient,
    private val now: () -> Instant = Instant::now,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) : AgentServer {

    override fun threads(): Flow<List<ThreadShell>> = flow {
        val reducer = ShellReducer()
        client.stream(SUBSCRIBE_SHELL, buildJsonObject {}).collect {
            if (reducer.apply(it)) emit(reducer.threads())
        }
    }

    override fun thread(threadId: String): Flow<ThreadDetail> = flow {
        val reducer = ThreadReducer(threadId)
        client.stream(SUBSCRIBE_THREAD, buildJsonObject { put("threadId", threadId) }).collect {
            if (reducer.apply(it)) emit(reducer.detail())
        }
    }

    override suspend fun respondToApproval(threadId: String, requestId: String, approve: Boolean) =
        dispatch("runtime-request.respond", threadId) {
            put("requestId", requestId)
            put("decision", if (approve) "accept" else "decline")
        }

    override suspend fun answerQuestion(threadId: String, requestId: String, questionId: String, answer: String) =
        dispatch("runtime-request.respond", threadId) {
            put("requestId", requestId)
            putJsonObject("answers") { put(questionId, answer) }
        }

    override suspend fun answerQuestions(threadId: String, requestId: String, answers: Map<String, Answer>) =
        dispatch("runtime-request.respond", threadId) {
            put("requestId", requestId)
            putJsonObject("answers") {
                answers.forEach { (questionId, answer) ->
                    when (answer) {
                        is Answer.Text -> put(questionId, answer.text)
                        is Answer.Chosen -> put(questionId, buildJsonArray { answer.values.forEach { add(JsonPrimitive(it)) } })
                    }
                }
            }
        }

    override suspend fun markVisited(threadId: String) =
        dispatch("thread.visit", threadId) { put("visitedAt", now().toString()) }

    override suspend fun sendMessage(thread: ThreadShell, text: String) =
        dispatch("message.dispatch", thread.id) {
            put("createdBy", "user")
            put("creationSource", "mobile")
            put("messageId", newId())
            put("text", text)
            put("attachments", buildJsonArray {})
            thread.modelSelection?.let { put("modelSelection", it) }
            putJsonObject("dispatchMode") { put("type", "start_immediately") }
        }

    private suspend fun dispatch(type: String, threadId: String, fields: JsonObjectBuilder.() -> Unit) {
        val command: JsonElement = buildJsonObject {
            put("type", type)
            put("commandId", newId())
            put("threadId", threadId)
            fields()
        }
        client.call(DISPATCH_COMMAND, command)
    }

    companion object {
        const val SUBSCRIBE_SHELL = "orchestration.subscribeShell"
        const val SUBSCRIBE_THREAD = "orchestration.subscribeThread"
        const val DISPATCH_COMMAND = "orchestration.dispatchCommand"
    }
}
