package com.mkneuffer.neuffxrcode.domain.usecase

import com.mkneuffer.neuffxrcode.data.protocol.RpcFrameCodec
import com.mkneuffer.neuffxrcode.data.repository.Answer
import com.mkneuffer.neuffxrcode.domain.model.Question
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.decodeFromJsonElement
import com.mkneuffer.neuffxrcode.domain.model.Message
import com.mkneuffer.neuffxrcode.domain.model.ThreadDetail
import com.mkneuffer.neuffxrcode.domain.model.ThreadShell
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/** What a thread's own window shows: the conversation, and what the agent changed and ran. */
data class ThreadView(
    val threadId: String,
    val title: String,
    val agent: String?,
    /** Null for a thread that is idle and seen. */
    val tone: CardTone?,
    /** False until the thread's detail has arrived. */
    val loaded: Boolean,
    val messages: List<Message>,
    val changes: List<FileChange>,
    val commands: List<CommandRun>,
    /** An approval the thread is stopped on, if any. */
    val approval: PendingApproval? = null,
    /** Questions the thread is stopped on, if any. */
    val ask: PendingAsk? = null,
) {
    /** Changed files that are 3D models the app can show in the room. */
    val models: List<FileChange> get() = changes.filter { it.isModel }
}

data class PendingApproval(val requestId: String, val body: String, val canRespond: Boolean)

/** Every question of one request. They are answered together. */
data class PendingAsk(
    val requestId: String,
    val questions: List<Question>,
    /** False when the questions cannot be shown as a form; a typed message answers them instead. */
    val canAnswer: Boolean,
    /** The form's answers go to the agent as a plain message. */
    val byMessage: Boolean = false,
)

/** Answers written out as one message, for a request that takes its answer that way. */
fun Map<String, Answer>.asMessage(questions: List<Question>): String {
    fun Answer.text() = when (this) {
        is Answer.Text -> text
        is Answer.Chosen -> values.joinToString(", ")
    }
    if (size == 1) return values.single().text()
    return questions.mapNotNull { q -> this[q.id]?.let { "${q.header.ifBlank { q.question }}: ${it.text()}" } }.joinToString("\n")
}

/** What the user has ticked and typed so far, by question id. */
data class AnswerDraft(val chosen: Map<String, List<String>> = emptyMap(), val typed: Map<String, String> = emptyMap()) {
    fun toggle(question: Question, value: String): AnswerDraft {
        val now = chosen[question.id].orEmpty()
        val next = when {
            question.multiSelect != true -> listOf(value)
            value in now -> now - value
            else -> now + value
        }
        // Picking an option replaces typed words, as it does in the server's own clients.
        return copy(chosen = chosen + (question.id to next), typed = typed - question.id)
    }

    fun type(question: Question, text: String): AnswerDraft =
        copy(typed = typed + (question.id to text), chosen = if (text.isBlank()) chosen else chosen - question.id)

    /** The answers to send, or null while any question still has none. */
    fun answers(questions: List<Question>): Map<String, Answer>? {
        val out = LinkedHashMap<String, Answer>()
        for (question in questions) {
            val words = typed[question.id]?.trim().orEmpty()
            val picked = chosen[question.id].orEmpty()
            out[question.id] = when {
                words.isNotEmpty() && question.allowCustomAnswer != false -> Answer.Text(words)
                picked.isEmpty() -> return null
                question.multiSelect == true -> Answer.Chosen(picked)
                else -> Answer.Text(picked.first())
            }
        }
        return out.takeIf { it.isNotEmpty() }
    }
}

data class FileChange(val id: String, val fileName: String, val additions: Int, val deletions: Int, val diff: String) {
    val isModel: Boolean get() = fileName.endsWith(".glb", ignoreCase = true) || fileName.endsWith(".gltf", ignoreCase = true)
}

data class CommandRun(val id: String, val input: String, val output: String, val exitCode: Int?)

object ThreadViews {
    fun build(thread: ThreadShell, detail: ThreadDetail?): ThreadView {
        val items = detail?.turnItems.orEmpty()
        return ThreadView(
            threadId = thread.id,
            title = thread.title,
            agent = thread.providerInstanceId,
            tone = AttentionRules.status(thread),
            loaded = detail != null,
            messages = detail?.messages.orEmpty().filter { it.text.isNotBlank() },
            changes = items.filter { it.type == "file_change" }.map {
                FileChange(it.id, it.string("fileName").orEmpty(), it.int("additions"), it.int("deletions"), it.string("diffStr").orEmpty())
            },
            commands = items.filter { it.type == "command_execution" }.map {
                CommandRun(it.id, it.string("input").orEmpty(), it.string("output").orEmpty(), (it.json["exitCode"] as? JsonPrimitive)?.intOrNull)
            },
            approval = detail?.let(::approval),
            ask = detail?.let(::ask),
        )
    }

    private fun approval(detail: ThreadDetail): PendingApproval? {
        val request = detail.runtimeRequests.firstOrNull {
            it.status == "pending" && it.kind != "user_input" && it.kind != "auth_refresh" && it.kind != "dynamic_tool_call"
        } ?: return null
        val item = detail.turnItems.lastOrNull { it.type == "approval_request" && it.string("requestId") == request.id }
        val body = listOf(item?.string("prompt"), item?.string("reason"), item?.string("requestKind"), request.kind)
            .firstOrNull { !it.isNullOrBlank() }.orEmpty()
        return PendingApproval(request.id, body, canRespond = request.responseCapability?.type == "live")
    }

    private fun ask(detail: ThreadDetail): PendingAsk? {
        val request = detail.runtimeRequests.firstOrNull { it.status == "pending" && it.kind == "user_input" } ?: return null
        val item = detail.turnItems.lastOrNull { it.type == "user_input_request" && it.string("requestId") == request.id }
        val questions = (item?.json?.get("questions") as? JsonArray).orEmpty().mapNotNull {
            runCatching { RpcFrameCodec.json.decodeFromJsonElement<Question>(it) }.getOrNull()
        }
        val byMessage = answersByMessage(request, item)
        val notResumable = request.responseCapability?.type == "not_resumable"
        return PendingAsk(request.id, questions, canAnswer = questions.isNotEmpty() && !notResumable, byMessage = byMessage)
    }

    private fun com.mkneuffer.neuffxrcode.domain.model.TurnItem.int(key: String): Int =
        (json[key] as? JsonPrimitive)?.intOrNull ?: 0
}
