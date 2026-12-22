package com.mkneuffer.neuffxrcode

import com.mkneuffer.neuffxrcode.data.demo.DemoScenario
import com.mkneuffer.neuffxrcode.data.demo.DemoServer
import com.mkneuffer.neuffxrcode.data.live.ConnectionManager
import com.mkneuffer.neuffxrcode.data.live.ConnectionState
import com.mkneuffer.neuffxrcode.data.live.CredentialStore
import com.mkneuffer.neuffxrcode.data.live.HttpPoster
import com.mkneuffer.neuffxrcode.data.live.HttpReply
import com.mkneuffer.neuffxrcode.data.live.LiveAuth
import com.mkneuffer.neuffxrcode.data.live.LiveCredentials
import com.mkneuffer.neuffxrcode.data.live.PairProblem
import com.mkneuffer.neuffxrcode.data.live.PairingFailed
import com.mkneuffer.neuffxrcode.data.protocol.PairingTarget
import com.mkneuffer.neuffxrcode.data.protocol.RpcTransport
import com.mkneuffer.neuffxrcode.data.repository.AgentServer
import com.mkneuffer.neuffxrcode.domain.model.ThreadDetail
import com.mkneuffer.neuffxrcode.domain.model.ThreadShell
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import java.io.IOException
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Pairing and reconnecting, with the bundled demo server standing in for the socket. */
@OptIn(ExperimentalCoroutinesApi::class)
class LivePairingTest {
    private val start = Instant.parse("2027-01-10T12:00:00Z")
    private val link = "https://desk.example.ts.net/pair#token=one-time"

    private class Request(val url: String, val headers: Map<String, String>, val form: String?)

    /** A scripted server: answers the token and ticket routes and records what it was sent. */
    private class Http : HttpPoster {
        val requests = mutableListOf<Request>()
        var token = HttpReply(200, """{"access_token":"access-1","issued_token_type":"urn:ietf:params:oauth:token-type:access_token","token_type":"Bearer","expires_in":3600,"scope":"orchestration:read"}""")
        var ticket = HttpReply(200, """{"ticket":"ticket 1","expiresAt":"2027-01-10T12:01:00Z"}""")
        var ticketRouteMissing = false
        var down = false

        override suspend fun post(url: String, headers: Map<String, String>, form: String?): HttpReply {
            requests += Request(url, headers, form)
            if (down) throw IOException("no route")
            return when {
                url.endsWith("/oauth/token") -> token
                url.endsWith("/websocket-ticket/rpc") -> if (ticketRouteMissing) HttpReply(404, "") else ticket
                else -> ticket
            }
        }
    }

    private class Store(var saved: LiveCredentials? = null) : CredentialStore {
        override fun load() = saved
        override fun save(credentials: LiveCredentials) { saved = credentials }
        override fun clear() { saved = null }
    }

    /** A socket that can be cut from the test. */
    private class Socket(private val inner: RpcTransport) : RpcTransport {
        val open = MutableStateFlow(true)
        override val incoming: Flow<String> get() = channelFlow {
            val reader = launch { inner.incoming.collect { send(it) } }
            open.takeWhile { it }.collect {}
            reader.cancel()
        }
        override suspend fun send(text: String) {
            if (!open.value) throw IOException("closed")
            inner.send(text)
        }
    }

    private object EmptyDemo : AgentServer {
        override fun threads(): Flow<List<ThreadShell>> = flowOf(emptyList())
        override fun thread(threadId: String): Flow<ThreadDetail> = emptyFlow()
        override suspend fun respondToApproval(threadId: String, requestId: String, approve: Boolean) = Unit
        override suspend fun answerQuestion(threadId: String, requestId: String, questionId: String, answer: String) = Unit
        override suspend fun answerQuestions(threadId: String, requestId: String, answers: Map<String, com.mkneuffer.neuffxrcode.data.repository.Answer>) = Unit
        override suspend fun markVisited(threadId: String) = Unit
        override suspend fun sendMessage(thread: ThreadShell, text: String) = Unit
    }

    private inner class Rig(scope: TestScope, val store: Store = Store()) {
        val http = Http()
        val sockets = mutableListOf<Socket>()
        val opened = mutableListOf<String>()
        var socketsDown = false
        val manager = ConnectionManager(
            scope = scope.backgroundScope,
            auth = LiveAuth(http, now = { start }),
            sockets = { url ->
                if (socketsDown) throw IOException("no route")
                opened += url
                Socket(DemoServer(scope.backgroundScope, { start }, stepMillis = 1_000)).also { sockets += it }
            },
            store = store,
            demo = EmptyDemo,
        )
        val threads = manager.server.threads().stateIn(scope.backgroundScope, SharingStarted.Eagerly, emptyList())
    }

    @Test
    fun pairingTradesTheLinkForATokenAndKeepsOnlyThat() = runTest {
        val http = Http()
        val credentials = LiveAuth(http, now = { start }).pair(link, "NeuffXR Code")

        assertEquals(LiveCredentials("https://desk.example.ts.net", "access-1", start.plusSeconds(3600)), credentials)
        val sent = http.requests.single()
        assertEquals("https://desk.example.ts.net/oauth/token", sent.url)
        assertEquals("2", sent.headers["x-t3-orchestration-protocol"])
        assertTrue("subject_token=one-time" in sent.form!!)
        assertNull(sent.headers["authorization"])
    }

    @Test
    fun pairingSaysWhatWentWrong() = runTest {
        val http = Http()
        val auth = LiveAuth(http)
        suspend fun problem(link: String) = assertFailsWith<PairingFailed> { auth.pair(link, "x") }.problem

        assertEquals(PairProblem.NotALink, problem("hello"))
        // Plain http is only for numbers on the local network; a name or a public number is turned away.
        assertEquals(PairProblem.NotSecure, problem("http://203.0.113.5:3773/pair#token=t"))
        assertEquals(PairProblem.NotSecure, problem("http://studio.example.net/pair#token=t"))
        assertEquals(PairProblem.NotSecure, problem("http://172.32.0.1/pair#token=t"))
        assertEquals(PairProblem.NotSecure, problem("http://192.168.1.20.example.net/pair#token=t"))
        assertTrue(http.requests.isEmpty(), "nothing is sent for a link that is turned away")
        for (local in listOf("192.168.1.20:3773", "10.0.2.2:3773", "172.16.4.9", "169.254.3.3", "127.0.0.1:3773", "localhost:3773")) {
            auth.pair("http://$local/pair#token=t", "x")
        }
        assertEquals(6, http.requests.count { it.url.endsWith("/oauth/token") })
        http.requests.clear()

        http.token = HttpReply(400, """{"error":"invalid_grant"}""")
        assertEquals(PairProblem.Refused, problem(link))
        http.token = HttpReply(200, "<html>")
        assertEquals(PairProblem.Unexpected, problem(link))
        http.token = HttpReply(200, """{"access_token":"a","token_type":"DPoP"}""")
        assertEquals(PairProblem.Unexpected, problem(link))
        http.down = true
        assertEquals(PairProblem.Unreachable, problem(link))
    }

    @Test
    fun aPlainHttpLinkWorksOnlyWhereItIsAllowed() = runTest {
        val credentials = LiveAuth(Http(), now = { start }, allowInsecure = true)
            .pair("http://10.0.2.2:3773/pair#token=t", "x")
        assertEquals("http://10.0.2.2:3773", credentials.baseUrl)
        assertEquals("10.0.2.2:3773", credentials.host)
    }

    @Test
    fun theSocketAddressCarriesATicketAndTheProtocolVersion() = runTest {
        val http = Http()
        val auth = LiveAuth(http)
        val credentials = LiveCredentials("https://desk.example.ts.net", "access-1", start)

        assertEquals("wss://desk.example.ts.net/ws?wsTicket=ticket+1&orchestrationProtocol=2", auth.socketUrl(credentials))
        assertEquals("Bearer access-1", http.requests.single().headers["authorization"])
        assertNull(http.requests.single().form)

        http.ticketRouteMissing = true
        auth.socketUrl(credentials)
        assertEquals("https://desk.example.ts.net/api/auth/websocket-ticket", http.requests.last().url)

        http.ticketRouteMissing = false
        http.ticket = HttpReply(401, "")
        assertEquals(PairProblem.Refused, assertFailsWith<PairingFailed> { auth.socketUrl(credentials) }.problem)
    }

    @Test
    fun pairingSwitchesEveryScreenFromTheDemoToTheLiveServer() = runTest {
        val rig = Rig(this)
        runCurrent()
        assertEquals(ConnectionState.Demo, rig.manager.state.value)
        assertTrue(rig.threads.value.isEmpty())

        rig.manager.pair(link)
        runCurrent()

        assertEquals(ConnectionState.Live("desk.example.ts.net"), rig.manager.state.value)
        assertTrue(rig.threads.value.any { it.id == DemoScenario.APPROVAL })
        assertEquals("access-1", rig.store.saved?.accessToken)
        assertEquals(1, rig.opened.size)
    }

    @Test
    fun aRefusedLinkLeavesTheDemoRunning() = runTest {
        val rig = Rig(this)
        rig.http.token = HttpReply(400, "{}")
        assertFailsWith<PairingFailed> { rig.manager.pair(link) }
        assertEquals(ConnectionState.Demo, rig.manager.state.value)
        assertNull(rig.store.saved)
    }

    @Test
    fun aSavedServerIsPickedUpOnTheNextLaunch() = runTest {
        val rig = Rig(this, Store(LiveCredentials("https://desk.example.ts.net", "access-1", start.plusSeconds(60))))
        rig.manager.start()
        runCurrent()
        assertEquals(ConnectionState.Live("desk.example.ts.net"), rig.manager.state.value)
        assertTrue(rig.http.requests.none { it.url.endsWith("/oauth/token") }, "no second pairing")
    }

    @Test
    fun aDroppedConnectionComesBackByItself() = runTest {
        val rig = Rig(this)
        rig.manager.pair(link)
        runCurrent()

        rig.socketsDown = true
        rig.sockets.single().open.value = false
        runCurrent()
        assertEquals(ConnectionState.Reconnecting("desk.example.ts.net"), rig.manager.state.value)

        advanceTimeBy(5_000)
        assertEquals(ConnectionState.Reconnecting("desk.example.ts.net"), rig.manager.state.value)

        rig.socketsDown = false
        advanceTimeBy(10_000)
        runCurrent()
        assertEquals(ConnectionState.Live("desk.example.ts.net"), rig.manager.state.value)
        assertEquals(2, rig.sockets.size)
        assertTrue(rig.threads.value.any { it.id == DemoScenario.APPROVAL })
    }

    @Test
    fun anEndedSessionGoesBackToTheDemoAndForgetsTheServer() = runTest {
        val rig = Rig(this)
        rig.manager.pair(link)
        runCurrent()

        rig.http.ticket = HttpReply(401, "")
        rig.sockets.single().open.value = false
        advanceTimeBy(2_000)
        runCurrent()

        assertEquals(ConnectionState.Demo, rig.manager.state.value)
        assertNull(rig.store.saved)
        // The user is told why the app is in the demo, until they act on it.
        assertEquals("desk.example.ts.net", rig.manager.ended.value)
        rig.manager.useDemo()
        assertNull(rig.manager.ended.value)
    }

    @Test
    fun aSavedServerThatIsOffNeverShowsTheDemoAsItsOwn() = runTest {
        val rig = Rig(this, Store(LiveCredentials("https://desk.example.ts.net", "access-1", start.plusSeconds(60))))
        rig.socketsDown = true
        rig.manager.start()
        val lists = mutableListOf<List<ThreadShell>>()
        backgroundScope.launch { rig.manager.server.threads().collect { lists += it } }
        advanceTimeBy(60_000)
        assertEquals(ConnectionState.Connecting("desk.example.ts.net"), rig.manager.state.value)
        assertTrue(lists.flatten().isEmpty())

        rig.socketsDown = false
        advanceTimeBy(31_000)
        assertEquals(ConnectionState.Live("desk.example.ts.net"), rig.manager.state.value)
        assertTrue(lists.last().any { it.id == DemoScenario.APPROVAL })
    }

    @Test
    fun oneThreadTheServerRefusesDoesNotCostTheConnection() = runTest {
        val rig = Rig(this)
        rig.manager.pair(link)
        runCurrent()
        val details = mutableListOf<ThreadDetail>()
        backgroundScope.launch { rig.manager.server.thread("gone").collect { details += it } }
        advanceTimeBy(30_000)
        assertEquals(listOf(ThreadDetail("gone", unavailable = true)), details)
        assertEquals(ConnectionState.Live("desk.example.ts.net"), rig.manager.state.value)
        assertEquals(1, rig.sockets.size)
    }

    @Test
    fun aServerThatKeepsDroppingIsTriedLessAndLessOften() = runTest {
        val rig = Rig(this)
        rig.manager.pair(link)
        runCurrent()
        val drops = backgroundScope.launch {
            while (true) {
                rig.sockets.last().open.value = false
                kotlinx.coroutines.delay(100)
            }
        }
        advanceTimeBy(60_000)
        assertTrue(rig.sockets.size in 3..7, "${rig.sockets.size} connections in a minute")
        drops.cancel()
    }

    @Test
    fun anAddressIsShownTheWayItWouldBeTyped() {
        fun typed(link: String) = PairingTarget.parse(link)!!.typedAddress
        assertEquals("192.168.1.20:3773", typed("http://192.168.1.20:3773/pair#token=t"))
        assertEquals("desk.example.ts.net", typed("https://desk.example.ts.net/pair#token=t"))
        // Leaving the scheme off here would change what it connects to.
        assertEquals("https://192.168.1.20:3773", typed("https://192.168.1.20:3773/pair#token=t"))
    }

    @Test
    fun backToDemoForgetsTheServer() = runTest {
        val rig = Rig(this)
        rig.manager.pair(link)
        runCurrent()
        rig.manager.useDemo()
        runCurrent()
        assertEquals(ConnectionState.Demo, rig.manager.state.value)
        assertNull(rig.store.saved)
        assertTrue(rig.threads.value.isEmpty())
    }
}
