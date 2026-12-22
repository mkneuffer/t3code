package com.mkneuffer.neuffxrcode.platform

import com.mkneuffer.neuffxrcode.data.live.HttpPoster
import com.mkneuffer.neuffxrcode.data.live.HttpReply
import com.mkneuffer.neuffxrcode.data.live.SocketOpener
import com.mkneuffer.neuffxrcode.data.protocol.RpcTransport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** The only network code in the app. It talks to the one server the user paired with. */
object LiveNetwork {
    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            // Notices a dead connection so the app can reconnect.
            .pingInterval(20, TimeUnit.SECONDS)
            .build()
    }
}

class OkHttpPoster(private val client: OkHttpClient = LiveNetwork.client) : HttpPoster {
    override suspend fun post(url: String, headers: Map<String, String>, body: String?): HttpReply =
        withContext(Dispatchers.IO) {
            val type = headers.entries.firstOrNull { it.key.equals("content-type", ignoreCase = true) }?.value
            val content = body?.toRequestBody(type?.toMediaType()) ?: ByteArray(0).toRequestBody(null)
            val request = Request.Builder().url(url).post(content).apply {
                headers.forEach { (name, value) -> if (!name.equals("content-type", ignoreCase = true)) header(name, value) }
            }.build()
            // Cancelled with the coroutine, so a caller's time limit holds and a server switch is not held up.
            val call = client.newCall(request)
            suspendCancellableCoroutine { waiting ->
                waiting.invokeOnCancellation { call.cancel() }
                call.enqueue(object : Callback {
                    override fun onFailure(call: Call, e: IOException) = waiting.resumeWithException(e)
                    override fun onResponse(call: Call, response: Response) {
                        val reply = runCatching { response.use { HttpReply(it.code, it.body?.string().orEmpty()) } }
                        reply.onSuccess(waiting::resume).onFailure(waiting::resumeWithException)
                    }
                })
            }
        }
}

class OkHttpSockets(private val client: OkHttpClient = LiveNetwork.client) : SocketOpener {
    override suspend fun open(url: String): RpcTransport = suspendCancellableCoroutine { continuation ->
        val frames = Channel<String>(Channel.UNLIMITED)
        val socket = client.newWebSocket(Request.Builder().url(url).build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (continuation.isActive) continuation.resume(Transport(webSocket, frames))
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                frames.trySend(text)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                frames.close()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                frames.close()
                if (continuation.isActive) continuation.resumeWithException(IOException(t.message, t))
            }
        })
        continuation.invokeOnCancellation { socket.cancel() }
    }

    private class Transport(private val socket: WebSocket, frames: Channel<String>) : RpcTransport {
        // The reader leaving is the only close signal the client gives, so the socket goes with it.
        override val incoming: Flow<String> = frames.receiveAsFlow().onCompletion { socket.cancel() }

        override suspend fun send(text: String) {
            if (!socket.send(text)) throw IOException("The socket is closed")
        }
    }
}
