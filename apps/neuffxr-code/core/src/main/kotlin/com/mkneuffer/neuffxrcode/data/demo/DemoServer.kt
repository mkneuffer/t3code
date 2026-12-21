package com.mkneuffer.neuffxrcode.data.demo

import com.mkneuffer.neuffxrcode.data.protocol.RpcFrameCodec
import com.mkneuffer.neuffxrcode.data.protocol.RpcTransport
import com.mkneuffer.neuffxrcode.data.protocol.text
import com.mkneuffer.neuffxrcode.data.repository.RpcAgentServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.time.Instant

/** A part of the demo that a staged start holds back. */
enum class DemoCue {
    Question, Failed,

    /** The busy agent starts writing now, so it is still at work while the tour points at it. */
    Work,

    /** The 3D design finishes again now, so its card is the newest result when the tour points at it. */
    ModelDone,

    /** The approval and the question are answered for the user; nothing happens when they already were. */
    Approve, Answer,
}

/**
 * A scripted server that lives inside the app. It answers the same frames a real server does,
 * so demo mode runs the real client code with no network, account or key.
 */
class DemoServer(
    private val scope: CoroutineScope,
    private val clock: () -> Instant = Instant::now,
    /** Pause between streamed pieces of text and before an agent reacts. */
    private val stepMillis: Long = 900,
    /** Writes live replies when there is one; the scripted lines are used when it has nothing. */
    private val replier: DemoReplier? = null,
    /**
     * Staged, the demo opens small (one approval, one agent working, one result) and the rest
     * arrives on [cue], so a guided tour can show each thing happening. Unstaged, all of it is there.
     */
    private val staged: Boolean = false,
) : RpcTransport {
    private val outbox = Channel<String>(Channel.UNLIMITED)
    private val inbox = Channel<suspend () -> Unit>(Channel.UNLIMITED)

    private val threads = LinkedHashMap<String, JsonObject>()
    private val requests = LinkedHashMap<String, LinkedHashMap<String, JsonObject>>()
    private val messages = LinkedHashMap<String, LinkedHashMap<String, JsonObject>>()
    private val turnItems = LinkedHashMap<String, LinkedHashMap<String, JsonObject>>()
    private val shellSubscribers = LinkedHashSet<String>()
    private val threadSubscribers = LinkedHashMap<String, String>()
    private var sequence = 0
    private var counter = 0
    private var started = false
    private var streaming = false

    /** Bumped by [restart]; timers from before it do nothing. */
    @Volatile private var generation = 0

    override val incoming: Flow<String> = outbox.receiveAsFlow()

    init {
        seed(if (staged) OPENING else EVERYTHING, fresh = false)
        // One worker owns all state, so frames and timers never interleave.
        scope.launch { for (action in inbox) action() }
    }

    /** Brings in a part of the demo that a staged start left out, after [afterSteps]. Safe to repeat. */
    fun cue(cue: DemoCue, afterSteps: Int = 0) = later(afterSteps) {
        val id = when (cue) {
            DemoCue.Question -> DemoScenario.QUESTION
            DemoCue.Failed -> DemoScenario.FAILED
            DemoCue.Work -> {
                streamRunningThread()
                return@later
            }
            DemoCue.ModelDone -> {
                if (DemoScenario.DONE in threads) updateShell(DemoScenario.DONE) { put("latestRunCompletedAt", now()) }
                return@later
            }
            DemoCue.Approve -> {
                respond(DemoScenario.APPROVAL, buildJsonObject {
                    put("requestId", DemoScenario.APPROVAL_REQUEST)
                    put("decision", "accept")
                }, live = false)
                return@later
            }
            DemoCue.Answer -> {
                respond(DemoScenario.QUESTION, buildJsonObject {
                    put("requestId", DemoScenario.QUESTION_REQUEST)
                    putJsonObject("answers") { put(DemoScenario.QUESTION_ID, DemoScenario.DATE_FORMATS.first().first) }
                }, live = false)
                return@later
            }
        }
        if (id !in threads) {
            seed(setOf(id), fresh = true)
            updateShell(id) {}
        }
    }

    /** Back to the opening state, for running the tour again. Every open list and thread is told. */
    fun restart() {
        inbox.trySend {
            generation += 1
            threads.clear(); requests.clear(); messages.clear(); turnItems.clear()
            seed(if (staged) OPENING else EVERYTHING, fresh = false)
            sequence += 1
            shellSubscribers.forEach { chunk(it, shellSnapshot()) }
            threadSubscribers.forEach { (id, threadId) -> threadSnapshot(threadId)?.let { chunk(id, it) } }
            streaming = false
            if (started && !staged) streamRunningThread()
        }
    }

    override suspend fun send(text: String) {
        inbox.send { handle(RpcFrameCodec.json.parseToJsonElement(text) as? JsonObject ?: return@send) }
    }

    private suspend fun handle(frame: JsonObject) {
        when (frame.text("_tag")) {
            "Request" -> request(frame.text("id") ?: return, frame.text("tag").orEmpty(), frame["payload"] as? JsonObject ?: JsonObject(emptyMap()))
            "Interrupt" -> frame.text("requestId")?.let {
                shellSubscribers.remove(it)
                threadSubscribers.remove(it)
            }
            "Ping" -> outbox.send("""{"_tag":"Pong"}""")
        }
    }

    private suspend fun request(id: String, tag: String, payload: JsonObject) {
        when (tag) {
            RpcAgentServer.SUBSCRIBE_SHELL -> {
                shellSubscribers += id
                chunk(id, shellSnapshot(), buildJsonObject { put("kind", "synchronized") })
                if (!started) {
                    started = true
                    if (!staged) streamRunningThread()
                }
            }
            RpcAgentServer.SUBSCRIBE_THREAD -> {
                val threadId = payload.text("threadId")
                val snapshot = threadId?.let(::threadSnapshot)
                if (threadId == null || snapshot == null) return fail(id, "OrchestrationV2GetThreadProjectionError", "Thread not found")
                threadSubscribers[id] = threadId
                chunk(id, snapshot, buildJsonObject { put("kind", "synchronized") })
            }
            RpcAgentServer.DISPATCH_COMMAND -> {
                val threadId = payload.text("threadId")
                if (threadId == null || threadId !in threads) return fail(id, "OrchestrationV2DispatchCommandError", "Thread not found")
                when (payload.text("type")) {
                    "runtime-request.respond" -> if (!respond(threadId, payload)) {
                        return fail(id, "OrchestrationV2DispatchCommandError", "Request is not pending")
                    }
                    "thread.visit" -> updateShell(threadId) { put("lastVisitedAt", payload.text("visitedAt") ?: now()) }
                    "message.dispatch" -> {
                        val said = payload.text("text").orEmpty()
                        // Asked before the new message is stored, so the history does not repeat it.
                        val ask = replyRequest(threadId, ReplyEvent.Message, said)
                        putMessage(threadId, payload.text("messageId") ?: nextId("message"), "user", said, false)
                        agentReplies(threadId, DemoScenario.REPLY_TEXT, ask)
                    }
                    else -> return fail(id, "OrchestrationV2DispatchCommandError", "Not available in demo mode")
                }
                exit(id, buildJsonObject { put("sequence", sequence) })
            }
            else -> fail(id, "DemoUnsupported", "Not available in demo mode")
        }
    }

    private fun shellSnapshot() = buildJsonObject {
        put("kind", "snapshot")
        putJsonObject("snapshot") {
            put("schemaVersion", 2)
            put("snapshotSequence", sequence)
            putJsonArray("threads") { threads.values.forEach { add(it) } }
            putJsonArray("archivedThreads") {}
            putJsonArray("projects") {
                DemoScenario.PROJECTS.forEach { (id, title) ->
                    add(buildJsonObject {
                        put("id", id)
                        put("title", title)
                    })
                }
            }
        }
    }

    private fun threadSnapshot(threadId: String): JsonObject? {
        val thread = threads[threadId] ?: return null
        return buildJsonObject {
            put("kind", "snapshot")
            put("snapshotSequence", sequence)
            putJsonObject("projection") {
                put("thread", thread)
                putJsonArray("runs") {}
                putJsonArray("runtimeRequests") { requests[threadId]?.values?.forEach { add(it) } }
                putJsonArray("messages") { messages[threadId]?.values?.forEach { add(it) } }
                putJsonArray("turnItems") { turnItems[threadId]?.values?.forEach { add(it) } }
            }
        }
    }

    /** [live] false keeps the reply scripted: an answer the user did not give is not worth a call to the relay. */
    private suspend fun respond(threadId: String, command: JsonObject, live: Boolean = true): Boolean {
        val requestId = command.text("requestId") ?: return false
        val request = requests[threadId]?.get(requestId) ?: return false
        if (request.text("status") != "pending") return false
        putRequest(threadId, JsonObject(request + ("status" to JsonPrimitive("resolved"))))
        val answers = command["answers"] as? JsonObject
        val answer = (answers?.values?.firstOrNull() as? JsonPrimitive)?.content.orEmpty()
        val shown = DemoScenario.DATE_FORMATS.firstOrNull { it.first == answer }?.second ?: answer
        fun ask(event: ReplyEvent, said: String) = if (live) replyRequest(threadId, event, said) else null
        val accepted = command.text("decision") in setOf("accept", "acceptForSession", "acceptAlways")
        when {
            answers != null -> agentReplies(threadId, DemoScenario.answeredReply(shown), ask(ReplyEvent.Answer, shown))
            accepted -> agentReplies(threadId, DemoScenario.APPROVED_REPLY, ask(ReplyEvent.Approved, ""))
            else -> agentReplies(threadId, DemoScenario.DECLINED_REPLY, ask(ReplyEvent.Declined, ""))
        }
        return true
    }

    private fun replyRequest(threadId: String, event: ReplyEvent, said: String): ReplyRequest {
        val thread = threads.getValue(threadId)
        // The approval or question the user is reacting to is part of what the agent said.
        val asked = turnItems[threadId]?.values?.lastOrNull()?.let { item ->
            val question = ((item["questions"] as? JsonArray)?.firstOrNull() as? JsonObject)?.text("question")
            listOfNotNull(item.text("prompt"), item.text("reason"), question).joinToString(" ").takeIf { it.isNotBlank() }
        }
        val spoken = messages[threadId]?.values.orEmpty().map { ReplyTurn(it.text("role") == "user", it.text("text").orEmpty()) }
        return ReplyRequest(
            agent = thread.text("providerInstanceId") ?: "Agent",
            thread = thread.text("title").orEmpty(),
            event = event,
            said = said,
            history = spoken + listOfNotNull(asked?.let { ReplyTurn(false, it) }),
        )
    }

    /** The agent picks the thread back up, says its reply, and finishes. */
    private suspend fun agentReplies(threadId: String, scripted: String, ask: ReplyRequest?) {
        updateShell(threadId) {
            put("pendingRuntimeRequest", JsonNull)
            put("status", "running")
            put("latestRunId", nextId("run"))
            put("latestRunCompletedAt", JsonNull)
        }
        val mine = generation
        scope.launch {
            val live = async {
                if (ask == null) null
                else replier?.let { withTimeoutOrNull(LIVE_REPLY_TIMEOUT_MILLIS) { runCatching { it.reply(ask) }.getOrNull() } }
            }
            // The agent is seen working for a moment either way.
            delay(stepMillis * 2)
            val text = live.await() ?: scripted
            inbox.send { if (mine == generation) finish(threadId, nextId("message"), text) }
        }
    }

    /** Once per start; asking again changes nothing. */
    private fun streamRunningThread() {
        if (streaming) return
        streaming = true
        val messageId = nextId("message")
        val mine = generation
        scope.launch {
            var text = ""
            for ((index, piece) in DemoScenario.STREAM.withIndex()) {
                // Slow enough that the thread is still busy while the rest of the demo is shown.
                delay(if (index == 0) stepMillis else stepMillis * DemoScenario.STREAM_PACE)
                text += piece
                val soFar = text
                inbox.send { if (mine == generation) putMessage(DemoScenario.RUNNING, messageId, "assistant", soFar, true) }
            }
            delay(stepMillis)
            inbox.send { if (mine == generation) finish(DemoScenario.RUNNING, messageId, text) }
        }
    }

    private suspend fun finish(threadId: String, messageId: String, text: String) {
        putMessage(threadId, messageId, "assistant", text, false)
        updateShell(threadId) {
            put("status", "completed")
            put("latestRunCompletedAt", now())
            putJsonObject("latestVisibleMessage") {
                put("id", messageId)
                put("role", "assistant")
                put("text", text)
                put("updatedAt", now())
            }
        }
    }

    private fun later(steps: Int, action: suspend () -> Unit) {
        val mine = generation
        scope.launch {
            delay(stepMillis * steps)
            inbox.send { if (mine == generation) action() }
        }
    }

    // --- state changes, each sent to whoever subscribed ---

    private suspend fun updateShell(threadId: String, change: JsonObjectBuilder.() -> Unit) {
        val next = JsonObject(threads.getValue(threadId) + buildJsonObject {
            change()
            put("updatedAt", now())
        })
        threads[threadId] = next
        sequence += 1
        val item = buildJsonObject {
            put("kind", "thread.updated")
            put("sequence", sequence)
            put("thread", next)
        }
        shellSubscribers.forEach { chunk(it, item) }
    }

    private suspend fun putRequest(threadId: String, request: JsonObject) {
        requests.getOrPut(threadId, ::LinkedHashMap)[request.text("id")!!] = request
        event(threadId, "runtime-request.updated", request)
    }

    private suspend fun putMessage(threadId: String, id: String, role: String, text: String, streaming: Boolean) {
        val message = message(threadId, id, role, text, streaming)
        messages.getOrPut(threadId, ::LinkedHashMap)[id] = message
        event(threadId, "message.updated", message)
    }

    private suspend fun event(threadId: String, type: String, payload: JsonObject) {
        sequence += 1
        val item = buildJsonObject {
            put("kind", "event")
            put("sequence", sequence)
            putJsonObject("event") {
                put("id", nextId("event"))
                put("threadId", threadId)
                put("occurredAt", now())
                put("type", type)
                put("payload", payload)
            }
        }
        threadSubscribers.filterValues { it == threadId }.keys.forEach { chunk(it, item) }
    }

    // --- frames ---

    private suspend fun chunk(requestId: String, vararg values: JsonElement) {
        outbox.send(buildJsonObject {
            put("_tag", "Chunk")
            put("requestId", requestId)
            putJsonArray("values") { values.forEach { add(it) } }
        }.toString())
    }

    private suspend fun exit(requestId: String, value: JsonElement) {
        outbox.send(buildJsonObject {
            put("_tag", "Exit")
            put("requestId", requestId)
            putJsonObject("exit") {
                put("_tag", "Success")
                put("value", value)
            }
        }.toString())
    }

    private suspend fun fail(requestId: String, errorTag: String, message: String) {
        outbox.send(buildJsonObject {
            put("_tag", "Exit")
            put("requestId", requestId)
            putJsonObject("exit") {
                put("_tag", "Failure")
                putJsonArray("cause") {
                    add(buildJsonObject {
                        put("_tag", "Fail")
                        putJsonObject("error") {
                            put("_tag", errorTag)
                            put("message", message)
                        }
                    })
                }
            }
        }.toString())
    }

    // --- the scripted starting state ---

    /** Adds the threads in [ids]. [fresh] ones have only just happened; the rest are a few minutes old. */
    private fun seed(ids: Set<String>, fresh: Boolean) {
        val start = clock()
        fun ago(minutes: Long) = start.minusSeconds((if (fresh) 0 else minutes) * 60).toString()

        fun thread(id: String, title: String, agent: String, status: String, minutesAgo: Long, more: JsonObjectBuilder.() -> Unit = {}) {
            threads[id] = buildJsonObject {
                put("id", id)
                put("projectId", DemoScenario.projectOf(id))
                put("title", title)
                put("providerInstanceId", agent)
                putJsonObject("modelSelection") {
                    put("instanceId", agent)
                    put("model", "demo")
                }
                putJsonObject("lineage") {
                    put("parentThreadId", JsonNull)
                    put("relationshipToParent", JsonNull)
                    put("rootThreadId", id)
                }
                put("status", status)
                put("latestRunId", "$id-run")
                put("latestRunRequestedAt", ago(minutesAgo + 4))
                put("latestRunStartedAt", ago(minutesAgo + 4))
                put("latestRunCompletedAt", JsonNull)
                put("pendingRuntimeRequest", JsonNull)
                put("latestVisibleMessage", JsonNull)
                put("createdAt", ago(minutesAgo + 30))
                put("updatedAt", ago(minutesAgo))
                put("archivedAt", JsonNull)
                // Opened once before the latest run, so a finished run counts as new.
                // Always in the past, also for a thread that only just arrived, or its result would count as seen.
                put("lastVisitedAt", start.minusSeconds((minutesAgo + 20) * 60).toString())
                put("deletedAt", JsonNull)
                more()
            }
        }

        fun JsonObjectBuilder.pending(id: String, kind: String, minutesAgo: Long) = putJsonObject("pendingRuntimeRequest") {
            put("id", id)
            put("kind", kind)
            put("createdAt", ago(minutesAgo))
        }

        fun JsonObjectBuilder.lastMessage(id: String, text: String, minutesAgo: Long) = putJsonObject("latestVisibleMessage") {
            put("id", id)
            put("role", "assistant")
            put("text", text)
            put("updatedAt", ago(minutesAgo))
        }

        fun request(threadId: String, id: String, kind: String, minutesAgo: Long) {
            requests.getOrPut(threadId, ::LinkedHashMap)[id] = buildJsonObject {
                put("id", id)
                put("nodeId", "$id-node")
                put("kind", kind)
                put("status", "pending")
                putJsonObject("responseCapability") { put("type", "live") }
                put("createdAt", ago(minutesAgo))
            }
        }

        fun item(threadId: String, type: String, fields: JsonObjectBuilder.() -> Unit) {
            val id = nextId("item")
            turnItems.getOrPut(threadId, ::LinkedHashMap)[id] = buildJsonObject {
                put("id", id)
                put("threadId", threadId)
                put("type", type)
                fields()
            }
        }

        fun said(threadId: String, text: String, role: String = "assistant") {
            val id = if (role == "user") "$threadId-request" else "$threadId-message"
            messages.getOrPut(threadId, ::LinkedHashMap)[id] = message(threadId, id, role, text, false)
        }

        // Every thread opens with what the user asked for, so its window reads as a conversation.
        ids.forEach { id -> said(id, DemoScenario.REQUESTS.getValue(id), role = "user") }

        if (DemoScenario.APPROVAL in ids) {
            thread(DemoScenario.APPROVAL, DemoScenario.APPROVAL_TITLE, DemoScenario.AGENT_A, "waiting", 2) {
                pending(DemoScenario.APPROVAL_REQUEST, "command", 2)
            }
            said(DemoScenario.APPROVAL, DemoScenario.APPROVAL_TEXT)
            request(DemoScenario.APPROVAL, DemoScenario.APPROVAL_REQUEST, "command", 2)
            item(DemoScenario.APPROVAL, "approval_request") {
                put("requestId", DemoScenario.APPROVAL_REQUEST)
                put("requestKind", "command")
                put("prompt", DemoScenario.APPROVAL_PROMPT)
                put("reason", DemoScenario.APPROVAL_REASON)
            }
        }

        if (DemoScenario.QUESTION in ids) {
            thread(DemoScenario.QUESTION, DemoScenario.QUESTION_TITLE, DemoScenario.AGENT_B, "waiting", 5) {
                pending(DemoScenario.QUESTION_REQUEST, "user_input", 5)
            }
            said(DemoScenario.QUESTION, DemoScenario.QUESTION_LEAD)
            request(DemoScenario.QUESTION, DemoScenario.QUESTION_REQUEST, "user_input", 5)
            item(DemoScenario.QUESTION, "user_input_request") {
                put("requestId", DemoScenario.QUESTION_REQUEST)
                putJsonArray("questions") {
                    add(buildJsonObject {
                        put("id", DemoScenario.QUESTION_ID)
                        put("header", "Date format")
                        put("question", DemoScenario.QUESTION_TEXT)
                        putJsonArray("options") {
                            DemoScenario.DATE_FORMATS.forEach { (label, example) ->
                                add(buildJsonObject {
                                    put("label", label)
                                    put("description", example)
                                })
                            }
                        }
                    })
                }
            }
        }

        if (DemoScenario.FAILED in ids) {
            thread(DemoScenario.FAILED, DemoScenario.FAILED_TITLE, DemoScenario.AGENT_A, "failed", 8) {
                put("latestRunCompletedAt", ago(8))
                lastMessage("${DemoScenario.FAILED}-message", DemoScenario.FAILED_TEXT, 8)
            }
            said(DemoScenario.FAILED, DemoScenario.FAILED_TEXT)
        }

        if (DemoScenario.DONE in ids) {
            thread(DemoScenario.DONE, DemoScenario.DONE_TITLE, DemoScenario.AGENT_B, "completed", 12) {
                put("latestRunCompletedAt", ago(12))
                lastMessage("${DemoScenario.DONE}-message", DemoScenario.DONE_TEXT, 12)
            }
            item(DemoScenario.DONE, "command_execution") {
                put("input", DemoScenario.DONE_COMMAND)
                put("output", DemoScenario.DONE_COMMAND_OUTPUT)
                put("exitCode", 0)
            }
            DemoScenario.DONE_CHANGES.forEach { change ->
                item(DemoScenario.DONE, "file_change") {
                    put("fileName", change.name)
                    put("additions", change.additions)
                    put("deletions", change.deletions)
                    put("diffStr", change.diff)
                }
            }
            said(DemoScenario.DONE, DemoScenario.DONE_TEXT)
        }

        if (DemoScenario.RUNNING in ids) {
            thread(DemoScenario.RUNNING, DemoScenario.RUNNING_TITLE, DemoScenario.AGENT_A, "running", 0)
        }
    }

    private fun message(threadId: String, id: String, role: String, text: String, streaming: Boolean) = buildJsonObject {
        put("id", id)
        put("threadId", threadId)
        put("role", role)
        put("text", text)
        put("streaming", streaming)
        put("updatedAt", now())
    }

    private fun now(): String = clock().toString()

    private companion object {
        /** Past this, the scripted line is said instead, so a slow network never stalls the demo. */
        const val LIVE_REPLY_TIMEOUT_MILLIS = 15_000L

        val OPENING = setOf(DemoScenario.APPROVAL, DemoScenario.DONE, DemoScenario.RUNNING)
        val EVERYTHING = OPENING + DemoScenario.QUESTION + DemoScenario.FAILED
    }

    private fun nextId(kind: String): String = "demo-$kind-${++counter}"
}
