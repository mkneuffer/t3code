package com.mkneuffer.neuffxrcode.domain.usecase

import com.mkneuffer.neuffxrcode.data.protocol.RpcFrameCodec
import com.mkneuffer.neuffxrcode.domain.model.Question
import com.mkneuffer.neuffxrcode.domain.model.ThreadDetail
import com.mkneuffer.neuffxrcode.domain.model.ThreadShell
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.decodeFromJsonElement

/** What an expanded card shows and which actions it offers. */
sealed interface CardDetail {
    val body: String

    /** Open the thread's own window; always offered, and the only way out when the card cannot act. */
    data class Approval(override val body: String, val requestId: String, val canRespond: Boolean) : CardDetail

    data class Ask(
        override val body: String,
        val requestId: String,
        val questionId: String?,
        /** Empty when the question cannot be answered on the card. */
        val choices: List<Choice>,
        val canSpeak: Boolean,
        /** Answered by a plain message to the thread, not a reply to the request. */
        val byMessage: Boolean = false,
    ) : CardDetail

    data class Result(override val body: String, val failed: Boolean) : CardDetail

    /** A busy thread looked at from the status list. Nothing to answer. */
    data class Progress(override val body: String) : CardDetail

    /** The thread's detail has not arrived yet. */
    data object Loading : CardDetail {
        override val body: String = ""
    }
}

data class Choice(val label: String, val answer: String)

/**
 * The agent takes the answer as an ordinary message: the request says so, or it can no longer be
 * answered directly and a new message carries the work on.
 */
internal fun answersByMessage(request: com.mkneuffer.neuffxrcode.domain.model.RuntimeRequest, item: com.mkneuffer.neuffxrcode.domain.model.TurnItem?): Boolean =
    request.responseCapability?.type == "message" || request.responseCapability?.type == "not_resumable" ||
        item?.string("responseMode") == "message"

object CardDetails {
    /** More choices than this do not fit a card at a readable size; the thread window takes over. */
    const val MAX_CHOICES = 6

    fun build(card: AttentionCard, thread: ThreadShell, detail: ThreadDetail?): CardDetail {
        if (card.tone == CardTone.Working) {
            // The newest words from the agent, growing while it streams.
            val text = detail?.messages?.lastOrNull { it.role == "assistant" && it.text.isNotBlank() }?.text
                ?: thread.latestVisibleMessage?.takeIf { it.role == "assistant" }?.text
                ?: ""
            return CardDetail.Progress(text.trim())
        }
        if (card.tone == CardTone.Done || card.tone == CardTone.Failed) {
            val text = detail?.messages?.lastOrNull { it.role == "assistant" && it.text.isNotBlank() }?.text
                ?: thread.latestVisibleMessage?.takeIf { it.role == "assistant" }?.text
                ?: ""
            return CardDetail.Result(text.trim(), failed = card.tone == CardTone.Failed)
        }
        detail ?: return CardDetail.Loading
        val pending = detail.runtimeRequests.filter { it.status == "pending" }
        if (card.tone == CardTone.Approval) {
            val request = pending.firstOrNull { it.kind != "user_input" && it.kind != "auth_refresh" && it.kind != "dynamic_tool_call" }
                ?: return CardDetail.Loading
            val item = detail.turnItems.lastOrNull { it.type == "approval_request" && it.string("requestId") == request.id }
            val body = listOf(item?.string("prompt"), item?.string("reason"), item?.string("requestKind"), request.kind)
                .firstOrNull { !it.isNullOrBlank() }.orEmpty()
            return CardDetail.Approval(body, request.id, canRespond = request.responseCapability?.type == "live")
        }
        val request = pending.firstOrNull { it.kind == "user_input" } ?: return CardDetail.Loading
        val item = detail.turnItems.lastOrNull { it.type == "user_input_request" && it.string("requestId") == request.id }
        val questions = (item?.json?.get("questions") as? JsonArray).orEmpty().mapNotNull {
            runCatching { RpcFrameCodec.json.decodeFromJsonElement<Question>(it) }.getOrNull()
        }
        val question = questions.singleOrNull()
        val byMessage = answersByMessage(request, item)
        val resumable = request.responseCapability?.type != "not_resumable"
        val answerable = resumable && question != null && question.multiSelect != true
        val choices = if (answerable && question!!.options.size in 1..MAX_CHOICES) {
            question.options.map { Choice(it.label, it.answer) }
        } else emptyList()
        return CardDetail.Ask(
            body = question?.question?.ifBlank { question.header } ?: "${questions.size} questions",
            requestId = request.id,
            questionId = question?.id,
            choices = choices,
            // A request that takes a message also takes spoken words, whatever its questions look like.
            canSpeak = byMessage || (answerable && question!!.allowCustomAnswer != false),
            byMessage = byMessage,
        )
    }
}
