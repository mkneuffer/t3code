package com.mkneuffer.neuffxrcode.data.protocol

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/** Frames this client sends. The server speaks Effect RPC with JSON serialization. */
sealed interface ClientFrame {
    data class Request(val id: String, val tag: String, val payload: JsonElement) : ClientFrame
    data class Ack(val requestId: String) : ClientFrame
    data class Interrupt(val requestId: String) : ClientFrame
    data object Ping : ClientFrame
    data object Eof : ClientFrame
}

/** Frames the server sends. */
sealed interface ServerFrame {
    data class Chunk(val requestId: String, val values: List<JsonElement>) : ServerFrame
    data class Exit(val requestId: String, val exit: RpcExit) : ServerFrame
    data class Defect(val defect: JsonElement) : ServerFrame
    data class ProtocolError(val error: JsonElement) : ServerFrame
    data object Pong : ServerFrame
    /** A frame tag this client does not know. It is skipped, never fatal. */
    data class Unknown(val tag: String) : ServerFrame
}

sealed interface RpcExit {
    data class Success(val value: JsonElement) : RpcExit
    data class Failure(val causes: List<RpcCause>) : RpcExit
}

sealed interface RpcCause {
    data class Fail(val error: JsonElement) : RpcCause
    data class Die(val defect: JsonElement) : RpcCause
    data object Interrupt : RpcCause
}

class RpcFrameException(message: String) : Exception(message)

object RpcFrameCodec {
    val json = Json { ignoreUnknownKeys = true; explicitNulls = false }

    fun encode(frame: ClientFrame): String = encodeObject(frame).toString()

    fun encodeObject(frame: ClientFrame): JsonObject = buildJsonObject {
        when (frame) {
            is ClientFrame.Request -> {
                put("_tag", "Request")
                put("id", frame.id)
                put("tag", frame.tag)
                put("payload", frame.payload)
                put("headers", JsonArray(emptyList()))
            }
            is ClientFrame.Ack -> {
                put("_tag", "Ack")
                put("requestId", frame.requestId)
            }
            is ClientFrame.Interrupt -> {
                put("_tag", "Interrupt")
                put("requestId", frame.requestId)
            }
            ClientFrame.Ping -> put("_tag", "Ping")
            ClientFrame.Eof -> put("_tag", "Eof")
        }
    }

    fun decodeServer(text: String): ServerFrame {
        val obj = try {
            json.parseToJsonElement(text) as? JsonObject
        } catch (error: Exception) {
            throw RpcFrameException("Frame is not JSON: ${error.message}")
        } ?: throw RpcFrameException("Frame is not a JSON object")
        return when (val tag = obj.text("_tag")) {
            "Chunk" -> ServerFrame.Chunk(obj.requestId(), (obj["values"] as? JsonArray)?.toList().orEmpty())
            "Exit" -> ServerFrame.Exit(obj.requestId(), decodeExit(obj["exit"] as? JsonObject))
            "Defect" -> ServerFrame.Defect(obj["defect"] ?: JsonNull)
            "ClientProtocolError" -> ServerFrame.ProtocolError(obj["error"] ?: JsonNull)
            "Pong" -> ServerFrame.Pong
            else -> ServerFrame.Unknown(tag.orEmpty())
        }
    }

    private fun decodeExit(exit: JsonObject?): RpcExit {
        exit ?: throw RpcFrameException("Exit frame has no exit")
        if (exit.text("_tag") == "Success") return RpcExit.Success(exit["value"] ?: JsonNull)
        val causes = (exit["cause"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.map {
            when (it.text("_tag")) {
                "Fail" -> RpcCause.Fail(it["error"] ?: JsonNull)
                "Interrupt" -> RpcCause.Interrupt
                else -> RpcCause.Die(it["defect"] ?: JsonNull)
            }
        }
        return RpcExit.Failure(causes)
    }

    // Request ids are bigints sent as strings; tolerate a bare number too.
    private fun JsonObject.requestId(): String =
        (this["requestId"] as? JsonPrimitive)?.content ?: throw RpcFrameException("Frame has no requestId")
}

internal fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

internal fun JsonArray?.orEmpty(): List<JsonElement> = this ?: emptyList()
