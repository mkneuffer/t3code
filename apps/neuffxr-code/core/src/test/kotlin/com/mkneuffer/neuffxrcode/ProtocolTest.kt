package com.mkneuffer.neuffxrcode

import com.mkneuffer.neuffxrcode.data.protocol.ClientFrame
import com.mkneuffer.neuffxrcode.data.protocol.PairingTarget
import com.mkneuffer.neuffxrcode.data.protocol.RpcCause
import com.mkneuffer.neuffxrcode.data.protocol.RpcExit
import com.mkneuffer.neuffxrcode.data.protocol.RpcFrameCodec
import com.mkneuffer.neuffxrcode.data.protocol.RpcFrameException
import com.mkneuffer.neuffxrcode.data.protocol.ServerFrame
import com.mkneuffer.neuffxrcode.data.protocol.ShellReducer
import com.mkneuffer.neuffxrcode.data.protocol.RpcClient
import com.mkneuffer.neuffxrcode.data.protocol.RpcNoAnswer
import com.mkneuffer.neuffxrcode.data.protocol.RpcTransport
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull

class ProtocolTest {
    @Test
    fun aFrameThatCannotBeReadIsSkippedAndTheConnectionLivesOn() = runTest {
        val client = RpcClient(object : RpcTransport {
            override val incoming = flow {
                emit("not json")
                emit("[1, 2]")
                emit("""{"_tag":"Exit"}""")
                awaitCancellation()
            }
            override suspend fun send(text: String) = Unit
        }, backgroundScope)
        // Still open: the call waits for its answer and gives up on time, rather than the connection having died.
        assertFailsWith<RpcNoAnswer> { client.call("orchestration.dispatchCommand", JsonPrimitive("x")) }
    }

    @Test
    fun requestFrameMatchesTheWireShape() {
        val frame = ClientFrame.Request("7", "orchestration.subscribeThread", buildJsonObject { put("threadId", "t1") })
        assertEquals(
            """{"_tag":"Request","id":"7","tag":"orchestration.subscribeThread","payload":{"threadId":"t1"},"headers":[]}""",
            RpcFrameCodec.encode(frame),
        )
        assertEquals("""{"_tag":"Ack","requestId":"7"}""", RpcFrameCodec.encode(ClientFrame.Ack("7")))
        assertEquals("""{"_tag":"Interrupt","requestId":"7"}""", RpcFrameCodec.encode(ClientFrame.Interrupt("7")))
    }

    @Test
    fun decodesChunksAndExits() {
        val chunk = RpcFrameCodec.decodeServer("""{"_tag":"Chunk","requestId":"3","values":[{"kind":"synchronized"},1]}""")
        assertIs<ServerFrame.Chunk>(chunk)
        assertEquals("3", chunk.requestId)
        assertEquals(2, chunk.values.size)

        val ok = RpcFrameCodec.decodeServer("""{"_tag":"Exit","requestId":"4","exit":{"_tag":"Success","value":{"sequence":9}}}""")
        assertEquals(RpcExit.Success(Json.parseToJsonElement("""{"sequence":9}""")), (ok as ServerFrame.Exit).exit)

        val failed = RpcFrameCodec.decodeServer(
            """{"_tag":"Exit","requestId":"5","exit":{"_tag":"Failure","cause":[{"_tag":"Fail","error":"no"},{"_tag":"Interrupt"},{"_tag":"Die","defect":"boom"}]}}""",
        )
        val causes = ((failed as ServerFrame.Exit).exit as RpcExit.Failure).causes
        assertEquals(listOf(RpcCause.Fail(JsonPrimitive("no")), RpcCause.Interrupt, RpcCause.Die(JsonPrimitive("boom"))), causes)
    }

    @Test
    fun unknownFramesAreSkippedAndBrokenOnesRejected() {
        assertEquals(ServerFrame.Unknown("FutureFrame"), RpcFrameCodec.decodeServer("""{"_tag":"FutureFrame"}"""))
        assertEquals(ServerFrame.Pong, RpcFrameCodec.decodeServer("""{"_tag":"Pong"}"""))
        assertFailsWith<RpcFrameException> { RpcFrameCodec.decodeServer("not json") }
        assertFailsWith<RpcFrameException> { RpcFrameCodec.decodeServer("""{"_tag":"Chunk","values":[]}""") }
    }

    @Test
    fun readsEveryPairingLinkForm() {
        assertEquals(PairingTarget("https://desk.example.ts.net", "abc"), PairingTarget.parse("https://desk.example.ts.net/pair#token=abc"))
        assertEquals(PairingTarget("http://192.168.1.20:3773", "a b"), PairingTarget.parse(" http://192.168.1.20:3773/pair?token=a%20b "))
        assertEquals(
            PairingTarget("https://desk.example.ts.net:8443", "abc"),
            PairingTarget.parse("https://app.example.com/pair?host=desk.example.ts.net%3A8443#token=abc"),
        )
        assertNull(PairingTarget.parse("https://desk.example.ts.net/pair"))
        assertNull(PairingTarget.parse("ftp://desk.example.ts.net/pair#token=abc"))
        assertNull(PairingTarget.parse("hello"))
    }

    @Test
    fun buildsALinkFromAnAddressAndACode() {
        assertEquals("http://192.168.1.20:3773/pair#token=ABCD2345EFGH", PairingTarget.linkFor(" 192.168.1.20:3773 ", "abcd 2345-efgh"))
        assertEquals("https://studio.example.net/pair#token=ABCD2345EFGH", PairingTarget.linkFor("studio.example.net", "ABCD2345EFGH"))
        assertEquals("https://studio.example.net:8443/pair#token=X2", PairingTarget.linkFor("https://studio.example.net:8443/some/page", "x2"))
        assertEquals("http://localhost:3773/pair#token=X2", PairingTarget.linkFor("localhost:3773", "x2"))
        // Every address linkFor sends over plain http is one pairing accepts as local.
        for (address in listOf("100.101.102.103:3773", "[fe80::1]:3773", "[fd12:3456::7]:3773", "[::1]:3773")) {
            assertEquals(true, PairingTarget.parse(PairingTarget.linkFor(address, "x2")!!)?.isLocalNetwork, address)
        }
        assertEquals(false, PairingTarget.parse("http://[2001:db8::1]:3773/pair#token=x2")?.isLocalNetwork)
        // A whole link in the address field is used as it is, whatever the code field holds.
        assertEquals("https://studio.example.net/pair#token=abc", PairingTarget.linkFor("https://studio.example.net/pair#token=abc", ""))
        assertEquals(null, PairingTarget.linkFor("studio.example.net", " "))
        assertEquals(null, PairingTarget.linkFor("", "ABCD2345EFGH"))
        assertEquals("ABCD2345EFGH", PairingTarget.parse(PairingTarget.linkFor("192.168.1.20:3773", "abcd2345efgh")!!)?.token)
    }

    @Test
    fun buildsTheTokenExchangeAndSocketUrl() {
        val target = PairingTarget("https://desk.example.ts.net", "pair me")
        val form = target.tokenExchangeForm("NeuffXR Code").split("&").associate { it.substringBefore("=") to it.substringAfter("=") }
        assertEquals("urn%3Aietf%3Aparams%3Aoauth%3Agrant-type%3Atoken-exchange", form["grant_type"])
        assertEquals("pair+me", form["subject_token"])
        assertEquals("orchestration%3Aread+orchestration%3Aoperate+filesystem%3Aread", form["scope"])
        assertEquals("unknown", form["client_device_type"])
        assertEquals("wss://desk.example.ts.net/ws?wsTicket=t%2F1&orchestrationProtocol=2", target.webSocketUrl("t/1"))
        assertEquals("ws://10.0.0.2:3773/ws?wsTicket=x&orchestrationProtocol=2", PairingTarget("http://10.0.0.2:3773", "p").webSocketUrl("x"))
    }

    @Test
    fun shellReducerMergesPatchesAndIgnoresUnknownFields() {
        val reducer = ShellReducer()
        reducer.apply(Json.parseToJsonElement("""{"kind":"snapshot","snapshot":{"threads":[{"id":"t1","title":"One","status":"running","fromTheFuture":{"x":1}}]}}"""))
        assertEquals("running", reducer.threads().single().status)
        // The server follows the first snapshot with a project-metadata one that has no threads.
        reducer.apply(Json.parseToJsonElement("""{"kind":"snapshot","snapshot":{"threads":[]},"resolvedRepositoryIdentityRoots":[]}"""))
        assertEquals(1, reducer.threads().size)
        reducer.apply(Json.parseToJsonElement("""{"kind":"thread.patched","sequence":2,"threadId":"t1","patch":{"status":"completed"}}"""))
        assertEquals("completed", reducer.threads().single().status)
        assertEquals("One", reducer.threads().single().title)
        reducer.apply(Json.parseToJsonElement("""{"kind":"thread.removed","sequence":3,"threadId":"t1"}"""))
        assertEquals(emptyList(), reducer.threads())
    }

    @Test
    fun aMisshapenFieldCostsOnlyThatField() {
        val reducer = ShellReducer()
        reducer.apply(Json.parseToJsonElement(
            """{"kind":"snapshot","snapshot":{"threads":[{"id":"t1","title":"Old","settledOverride":"settled","updatedAt":"2026-01-02T00:00:00Z","latestVisibleMessage":{"oops":true}}]}}""",
        ))
        val thread = reducer.threads().single()
        assertEquals("settled", thread.settledOverride)
        assertEquals("2026-01-02T00:00:00Z", thread.lastActiveAt)
        assertEquals(null, thread.latestVisibleMessage)
    }
}
