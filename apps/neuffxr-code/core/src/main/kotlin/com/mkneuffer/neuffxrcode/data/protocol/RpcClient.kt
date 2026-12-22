package com.mkneuffer.neuffxrcode.data.protocol

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonElement
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/** A text socket. The live app backs it with a WebSocket, demo mode with an in-memory server. */
interface RpcTransport {
    val incoming: Flow<String>
    suspend fun send(text: String)
}

class RpcException(val causes: List<RpcCause>) : Exception(describe(causes)) {
    private companion object {
        fun describe(causes: List<RpcCause>): String = causes.firstOrNull()?.let {
            when (it) {
                is RpcCause.Fail -> "Request failed: ${it.error}"
                is RpcCause.Die -> "Server error: ${it.defect}"
                RpcCause.Interrupt -> "Request was interrupted"
            }
        } ?: "Request failed"
    }
}

/** The request went out and nothing came back. The server may still have acted on it. */
class RpcNoAnswer : Exception("The server did not answer in time")

class RpcConnectionLost : Exception("The connection to the server closed")

/** Runs requests and streams over one transport. Start it once; it ends with [scope]. */
class RpcClient(private val transport: RpcTransport, scope: CoroutineScope) {
    private val nextId = AtomicLong(1)
    private val pending = ConcurrentHashMap<String, Channel<ServerFrame>>()
    @Volatile private var closed = false

    init {
        scope.launch {
            try {
                transport.incoming.collect { text ->
                    // One frame this app cannot read (a newer server, a proxy's page) must not end the app.
                    val frame = runCatching { RpcFrameCodec.decodeServer(text) }.getOrNull() ?: return@collect
                    when (frame) {
                        is ServerFrame.Chunk -> pending[frame.requestId]?.send(frame)
                        is ServerFrame.Exit -> pending[frame.requestId]?.send(frame)
                        else -> Unit
                    }
                }
            } finally {
                closed = true
                pending.values.forEach { it.close(RpcConnectionLost()) }
                pending.clear()
            }
        }
    }

    /** A streaming request. Each chunk is acknowledged, and leaving the flow interrupts it. */
    fun stream(tag: String, payload: JsonElement): Flow<JsonElement> = flow {
        val id = nextId.getAndIncrement().toString()
        val frames = Channel<ServerFrame>(Channel.UNLIMITED)
        pending[id] = frames
        var finished = false
        try {
            if (closed) throw RpcConnectionLost()
            transport.send(RpcFrameCodec.encode(ClientFrame.Request(id, tag, payload)))
            for (frame in frames) {
                when (frame) {
                    is ServerFrame.Chunk -> {
                        frame.values.forEach { emit(it) }
                        transport.send(RpcFrameCodec.encode(ClientFrame.Ack(id)))
                    }
                    is ServerFrame.Exit -> {
                        finished = true
                        when (val exit = frame.exit) {
                            is RpcExit.Success -> return@flow
                            is RpcExit.Failure -> throw RpcException(exit.causes)
                        }
                    }
                    else -> Unit
                }
            }
        } finally {
            if (pending.remove(id) != null && !finished) {
                withContext(NonCancellable) {
                    runCatching { transport.send(RpcFrameCodec.encode(ClientFrame.Interrupt(id))) }
                }
            }
        }
    }

    /** A single request and its answer. A socket can be dead for a while before it closes, so the wait has an end. */
    suspend fun call(tag: String, payload: JsonElement): JsonElement =
        withTimeoutOrNull(CALL_TIMEOUT_MILLIS) { answerTo(tag, payload) } ?: throw RpcNoAnswer()

    private suspend fun answerTo(tag: String, payload: JsonElement): JsonElement {
        val id = nextId.getAndIncrement().toString()
        val frames = Channel<ServerFrame>(Channel.UNLIMITED)
        pending[id] = frames
        try {
            if (closed) throw RpcConnectionLost()
            transport.send(RpcFrameCodec.encode(ClientFrame.Request(id, tag, payload)))
            for (frame in frames) {
                if (frame is ServerFrame.Exit) {
                    return when (val exit = frame.exit) {
                        is RpcExit.Success -> exit.value
                        is RpcExit.Failure -> throw RpcException(exit.causes)
                    }
                }
            }
            throw RpcConnectionLost()
        } finally {
            pending.remove(id)
        }
    }

    private companion object {
        const val CALL_TIMEOUT_MILLIS = 15_000L
    }
}
