package com.mkneuffer.neuffxrcode.data.protocol

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

/** Where a pairing link points: the server's base URL and its one-time pairing token. */
data class PairingTarget(val baseUrl: String, val token: String) {
    val isSecure: Boolean get() = baseUrl.startsWith("https://")
    val host: String get() = baseUrl.substringAfter("://")

    /** The address as a person would type it: without the scheme wherever [linkFor] would add the same one. */
    val typedAddress: String get() = if (linkFor(host, token)?.let(::parse)?.baseUrl == baseUrl) host else baseUrl

    /**
     * True when the address is a number on the network the headset itself is on (home or office
     * ranges, link-local, or the headset itself). Only these may be reached over plain http.
     * Names are never looked up, so a name cannot pass as local.
     */
    val isLocalNetwork: Boolean
        get() {
            if (host.startsWith("[")) return isLocalIpv6(host.substringAfter('[').substringBefore(']'))
            val name = host.substringBefore(':')
            if (name.equals("localhost", ignoreCase = true)) return true
            val parts = name.split('.').map { it.toIntOrNull()?.takeIf { n -> n in 0..255 } ?: return false }
            if (parts.size != 4) return false
            val (a, b) = parts
            // 100.64.0.0/10 is Tailscale's range: its own tunnel already encrypts the traffic.
            return a == 10 || a == 127 || (a == 192 && b == 168) || (a == 172 && b in 16..31) || (a == 169 && b == 254) ||
                (a == 100 && b in 64..127)
        }

    /** Loopback, link-local (fe80::/10) and unique local (fc00::/7) addresses. */
    private fun isLocalIpv6(address: String): Boolean {
        val first = address.lowercase().substringBefore('%')
        if (first == "::1") return true
        val group = first.substringBefore(':').toIntOrNull(16) ?: return false
        return group and 0xffc0 == 0xfe80 || group and 0xfe00 == 0xfc00
    }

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

        /**
         * The pairing link for an address and a code typed separately, the way the server's own
         * settings show them. A whole link given as the address is used as it is. A bare address
         * gets https, except a numeric or local one, which servers on a home network answer over
         * http. Returns null when either part is missing or the address makes no sense.
         */
        fun linkFor(address: String, code: String): String? {
            val place = address.trim()
            if (parse(place) != null) return place
            // Codes are shown in capitals and often read out in groups.
            val secret = code.filterNot { it.isWhitespace() || it == '-' }.uppercase()
            if (place.isEmpty() || secret.isEmpty()) return null
            val withScheme = if ("://" in place) place else (if (isLocal(place)) "http://" else "https://") + place
            val base = runCatching { URI(withScheme) }.getOrNull()?.let(::origin) ?: return null
            return "$base/pair#token=${encode(secret)}"
        }

        private val NUMERIC_HOST = Regex("""\d{1,3}(\.\d{1,3}){3}""")

        private fun isLocal(address: String): Boolean {
            val host = address.substringBefore('/').let { if (it.startsWith("[")) it.substringBefore(']') + "]" else it.substringBefore(':') }
            return host.startsWith("[") || host.equals("localhost", ignoreCase = true) || NUMERIC_HOST.matches(host)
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
