package com.mkneuffer.neuffxrcode.data.demo

import com.mkneuffer.neuffxrcode.data.live.HttpPoster
import com.mkneuffer.neuffxrcode.data.protocol.RpcFrameCodec
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** What just happened in a demo thread that the agent should answer. */
enum class ReplyEvent(val wire: String) { Message("message"), Answer("answer"), Approved("approved"), Declined("declined") }

data class ReplyTurn(val fromUser: Boolean, val text: String)

data class ReplyRequest(
    val agent: String,
    val thread: String,
    val event: ReplyEvent,
    /** The user's words or chosen answer; empty for an approval or a refusal. */
    val said: String,
    val history: List<ReplyTurn>,
)

/**
 * Writes a demo agent's next message. Returning null, or throwing, means "no live reply":
 * the demo then says its scripted line, so it works the same with no network at all.
 */
fun interface DemoReplier {
    suspend fun reply(request: ReplyRequest): String?
}

/**
 * Asks the app's reply relay. The relay holds the model key and the prompt; the app sends only
 * the fictional thread and what the user said to it, and never holds a key.
 */
class RelayReplier(
    private val http: HttpPoster,
    private val relayUrl: String,
    private val enabled: () -> Boolean = { true },
) : DemoReplier {
    val isConfigured: Boolean get() = relayUrl.startsWith("https://")

    override suspend fun reply(request: ReplyRequest): String? {
        if (!isConfigured || !enabled()) return null
        val body = buildJsonObject {
            put("agent", request.agent)
            put("thread", request.thread)
            put("event", request.event.wire)
            put("said", request.said.take(MAX_SAID))
            putJsonArray("history") {
                request.history.takeLast(MAX_TURNS).forEach { turn ->
                    add(buildJsonObject {
                        put("role", if (turn.fromUser) "user" else "agent")
                        put("text", turn.text.take(MAX_TURN))
                    })
                }
            }
        }
        val reply = http.post("${relayUrl.trimEnd('/')}/reply", HEADERS, body.toString())
        if (reply.status != 200) return null
        val text = (RpcFrameCodec.json.parseToJsonElement(reply.body) as? JsonObject)?.get("text") as? JsonPrimitive
        return text?.takeIf { it.isString }?.content?.trim()?.takeIf { it.isNotEmpty() }
    }

    private companion object {
        const val MAX_TURNS = 8
        const val MAX_TURN = 2_000
        const val MAX_SAID = 1_000
        val HEADERS = mapOf("content-type" to "application/json", "accept" to "application/json")
    }
}
