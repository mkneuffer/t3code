package com.mkneuffer.neuffxrcode.data.live

import com.mkneuffer.neuffxrcode.data.protocol.PairingTarget
import com.mkneuffer.neuffxrcode.data.protocol.RpcFrameCodec
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import java.io.IOException
import java.time.Instant

/** The HTTP calls pairing and the demo reply relay need. The app backs it with a real client; tests with a script. */
fun interface HttpPoster {
    /**
     * POSTs [body] (or an empty body) and returns the answer. The body's type is the
     * `content-type` in [headers]. Throws [IOException] when the server cannot be reached.
     */
    suspend fun post(url: String, headers: Map<String, String>, body: String?): HttpReply
}

data class HttpReply(val status: Int, val body: String)

/** What the app keeps after pairing: where the server is, and the access token it issued. */
data class LiveCredentials(val baseUrl: String, val accessToken: String, val expiresAt: Instant) {
    val host: String get() = baseUrl.substringAfter("://")
}

enum class PairProblem {
    /** The text is not a pairing link. */
    NotALink,
    /** Plain http is accepted only for an address on the local network. */
    NotSecure,
    /** The server said no: the link was used already, expired, or the session ended. */
    Refused,
    /** No answer from the server. */
    Unreachable,
    /** The server answered with something this app does not understand. */
    Unexpected,
}

class PairingFailed(val problem: PairProblem, detail: String? = null) : Exception(detail ?: problem.name)

/**
 * Pairing and sign-in against a stock server. The only secret that ever passes through is the
 * server's own pairing token and the access token it trades it for: no provider key or login.
 */
class LiveAuth(
    private val http: HttpPoster,
    private val now: () -> Instant = Instant::now,
    private val allowInsecure: Boolean = false,
) {
    /** Trades a pairing link for credentials. The link works once. */
    suspend fun pair(link: String, clientLabel: String): LiveCredentials {
        val target = PairingTarget.parse(link) ?: throw PairingFailed(PairProblem.NotALink)
        if (!target.isSecure && !target.isLocalNetwork && !allowInsecure) throw PairingFailed(PairProblem.NotSecure)
        val reply = send(target.tokenUrl, FORM_HEADERS, target.tokenExchangeForm(clientLabel))
        if (reply.status in 400..499) throw PairingFailed(PairProblem.Refused, "HTTP ${reply.status}")
        val body = json(reply)
        val token = body.text("access_token") ?: throw PairingFailed(PairProblem.Unexpected, "no access token")
        if (body.text("token_type")?.equals("Bearer", ignoreCase = true) == false) {
            throw PairingFailed(PairProblem.Unexpected, "unsupported token type")
        }
        val lifetime = (body["expires_in"] as? JsonPrimitive)?.doubleOrNull?.toLong() ?: DEFAULT_LIFETIME_SECONDS
        return LiveCredentials(target.baseUrl, token, now().plusSeconds(lifetime))
    }

    /** A fresh socket address. Each one carries a short-lived ticket, so ask again for every connect. */
    suspend fun socketUrl(credentials: LiveCredentials): String {
        val target = PairingTarget(credentials.baseUrl, token = "")
        val headers = BASE_HEADERS + ("authorization" to "Bearer ${credentials.accessToken}")
        var reply = send(target.webSocketTicketUrl, headers, null)
        // A server from before ticket audiences has only the bare route.
        if (reply.status == 404) reply = send(target.legacyWebSocketTicketUrl, headers, null)
        if (reply.status == 401 || reply.status == 403) throw PairingFailed(PairProblem.Refused, "HTTP ${reply.status}")
        val ticket = json(reply).text("ticket") ?: throw PairingFailed(PairProblem.Unexpected, "no ticket")
        return target.webSocketUrl(ticket)
    }

    private suspend fun send(url: String, headers: Map<String, String>, form: String?): HttpReply = try {
        http.post(url, headers, form)
    } catch (error: IOException) {
        throw PairingFailed(PairProblem.Unreachable, error.message)
    }

    private fun json(reply: HttpReply): JsonObject {
        if (reply.status !in 200..299) throw PairingFailed(PairProblem.Unexpected, "HTTP ${reply.status}")
        return runCatching { RpcFrameCodec.json.parseToJsonElement(reply.body) as JsonObject }
            .getOrElse { throw PairingFailed(PairProblem.Unexpected, "not JSON") }
    }

    private fun JsonObject.text(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }

    private companion object {
        const val DEFAULT_LIFETIME_SECONDS = 3_600L
        val BASE_HEADERS = mapOf(PairingTarget.PROTOCOL_HEADER to PairingTarget.PROTOCOL_VERSION, "accept" to "application/json")
        val FORM_HEADERS = BASE_HEADERS + ("content-type" to "application/x-www-form-urlencoded")
    }
}
