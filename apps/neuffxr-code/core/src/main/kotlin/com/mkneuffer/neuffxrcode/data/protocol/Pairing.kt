package com.mkneuffer.neuffxrcode.data.protocol

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

/** Where a pairing link points: the server's base URL and its one-time pairing token. */
data class PairingTarget(val baseUrl: String, val token: String) {
    val isSecure: Boolean get() = baseUrl.startsWith("https://")
    val host: String get() = baseUrl.substringAfter("://")

    val descriptorUrl: String get() = "$baseUrl/.well-known/t3/environment"
    val tokenUrl: String get() = "$baseUrl/oauth/token"
    val webSocketTicketUrl: String get() = "$baseUrl/api/auth/websocket-ticket/rpc"

    /** Older servers answer 404 on [webSocketTicketUrl] and serve the ticket here. */
    val legacyWebSocketTicketUrl: String get() = "$baseUrl/api/auth/websocket-ticket"

    fun webSocketUrl(ticket: String): String {
        val socketBase = if (baseUrl.startsWith("https://")) "wss://" + baseUrl.removePrefix("https://")
        else "ws://" + baseUrl.removePrefix("http://")
        // Without the protocol version the server treats the client as an older one and turns it away.
        return "$socketBase/ws?wsTicket=${encode(ticket)}&orchestrationProtocol=$PROTOCOL_VERSION"
    }

    /** Form body that trades the pairing token for an access token. Nothing else is ever sent. */
    fun tokenExchangeForm(clientLabel: String): String = listOf(
        "grant_type" to "urn:ietf:params:oauth:grant-type:token-exchange",
        "subject_token" to token,
        "subject_token_type" to "urn:t3:params:oauth:token-type:environment-bootstrap",
        "requested_token_type" to "urn:ietf:params:oauth:token-type:access_token",
        "scope" to SCOPES.joinToString(" "),
        "client_label" to clientLabel,
        "client_device_type" to "unknown",
        "client_os" to "PICO OS",
    ).joinToString("&") { (key, value) -> "${encode(key)}=${encode(value)}" }

    companion object {
        const val PROTOCOL_VERSION = "2"
        const val PROTOCOL_HEADER = "x-t3-orchestration-protocol"

        val SCOPES = listOf("orchestration:read", "orchestration:operate", "filesystem:read")

        /**
         * Reads a pairing link in any of the forms the server hands out:
         * `https://host/pair#token=…`, `https://host/pair?token=…`, and the hosted form
         * `https://app/pair?host=<server>#token=…`. Returns null when it is not one.
         */
        fun parse(link: String): PairingTarget? {
            val uri = runCatching { URI(link.trim()) }.getOrNull() ?: return null
            val scheme = uri.scheme?.lowercase() ?: return null
            if (scheme != "https" && scheme != "http") return null
            if (uri.host.isNullOrEmpty()) return null
            val query = params(uri.rawQuery)
            val fragment = params(uri.rawFragment)
            val token = (fragment["token"] ?: query["token"])?.takeIf { it.isNotBlank() } ?: return null
            val hosted = query["host"]?.takeIf { it.isNotBlank() }
            val base = if (hosted != null) {
                val withScheme = if ("://" in hosted) hosted else "https://$hosted"
                val hostedUri = runCatching { URI(withScheme) }.getOrNull() ?: return null
                origin(hostedUri) ?: return null
            } else {
                origin(uri) ?: return null
            }
            return PairingTarget(base, token)
        }

        private fun origin(uri: URI): String? {
            val scheme = uri.scheme?.lowercase() ?: return null
            if (scheme != "https" && scheme != "http") return null
            val host = uri.host ?: return null
            val port = if (uri.port == -1) "" else ":${uri.port}"
            return "$scheme://$host$port"
        }

        private fun params(raw: String?): Map<String, String> =
            raw.orEmpty().split('&').filter { it.isNotEmpty() }.associate {
                val key = it.substringBefore('=')
                val value = it.substringAfter('=', "")
                decode(key) to decode(value)
            }

        private fun decode(value: String): String = URLDecoder.decode(value, "UTF-8")
        private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
    }
}
