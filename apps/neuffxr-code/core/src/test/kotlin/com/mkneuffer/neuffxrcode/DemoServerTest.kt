package com.mkneuffer.neuffxrcode

import com.mkneuffer.neuffxrcode.data.demo.DemoReplier
import com.mkneuffer.neuffxrcode.data.demo.DemoScenario
import com.mkneuffer.neuffxrcode.data.demo.RelayReplier
import com.mkneuffer.neuffxrcode.data.demo.ReplyEvent
import com.mkneuffer.neuffxrcode.data.demo.ReplyRequest
import com.mkneuffer.neuffxrcode.data.live.HttpPoster
import com.mkneuffer.neuffxrcode.data.live.HttpReply
import com.mkneuffer.neuffxrcode.data.demo.DemoServer
import com.mkneuffer.neuffxrcode.data.protocol.RpcClient
import com.mkneuffer.neuffxrcode.data.protocol.RpcException
import com.mkneuffer.neuffxrcode.data.protocol.RpcTransport
import com.mkneuffer.neuffxrcode.data.repository.RpcAgentServer
import com.mkneuffer.neuffxrcode.domain.model.ResponseCapability
import com.mkneuffer.neuffxrcode.domain.model.RuntimeRequest
import com.mkneuffer.neuffxrcode.domain.model.ThreadDetail
import com.mkneuffer.neuffxrcode.domain.model.TurnItem
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import com.mkneuffer.neuffxrcode.domain.model.ThreadShell
import com.mkneuffer.neuffxrcode.domain.usecase.AttentionModel
import com.mkneuffer.neuffxrcode.domain.usecase.AttentionRules
import com.mkneuffer.neuffxrcode.domain.usecase.ModelPose
import com.mkneuffer.neuffxrcode.domain.usecase.ModelPoses
import com.mkneuffer.neuffxrcode.domain.usecase.ThreadViews
import com.mkneuffer.neuffxrcode.domain.usecase.asMessage
import com.mkneuffer.neuffxrcode.domain.usecase.AttentionCard
import com.mkneuffer.neuffxrcode.data.repository.Answer
import com.mkneuffer.neuffxrcode.domain.usecase.CardDetail
import com.mkneuffer.neuffxrcode.domain.usecase.CardDetails
import com.mkneuffer.neuffxrcode.domain.usecase.CardTone
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Runs the real client against the bundled demo server, the same pairing the app ships. */
@OptIn(ExperimentalCoroutinesApi::class)
class DemoServerTest {
    private val start = Instant.parse("2027-01-10T12:00:00Z")

    private class Sent(private val inner: RpcTransport) : RpcTransport {
        val frames = mutableListOf<String>()
        override val incoming: Flow<String> get() = inner.incoming
        override suspend fun send(text: String) {
            frames += text
            inner.send(text)
        }
    }

    private class Demo(scope: TestScope, start: Instant, replier: DemoReplier? = null) {
        val clock = { start.plusMillis(scope.testScheduler.currentTime) }
        val transport = Sent(DemoServer(scope.backgroundScope, clock, stepMillis = 1_000, replier = replier))
        val server = RpcAgentServer(RpcClient(transport, scope.backgroundScope), clock)
        val threads: StateFlow<List<ThreadShell>> = server.threads().stateIn(scope.backgroundScope, SharingStarted.Eagerly, emptyList())
        fun attention(): AttentionModel = AttentionRules.build(threads.value, clock())
        fun shell(id: String) = threads.value.first { it.id == id }
    }

    private fun AttentionModel.tones() = cards.map { it.threadId to it.tone }

    @Test
    fun opensWithOneCardOfEachKindAndOneAgentWorking() = runTest {
        val demo = Demo(this, start)
        runCurrent()
        assertEquals(
            listOf(
                DemoScenario.APPROVAL to CardTone.Approval,
                DemoScenario.QUESTION to CardTone.Question,
                DemoScenario.FAILED to CardTone.Failed,
                DemoScenario.DONE to CardTone.Done,
            ),
            demo.attention().tones(),
        )
        assertEquals(1, demo.attention().workingCount)
        assertEquals(setOf("Agent A", "Agent B"), demo.threads.value.mapNotNull { it.providerInstanceId }.toSet())
    }

    @Test
    fun approvingRemovesTheCardAndTheAgentReportsBack() = runTest {
        val demo = Demo(this, start)
        runCurrent()
        val card = demo.attention().cards.first()
        val detail = CardDetails.build(card, demo.shell(card.threadId), demo.server.thread(card.threadId).first())
        assertEquals(CardDetail.Approval(DemoScenario.APPROVAL_PROMPT + "\n\n" + DemoScenario.APPROVAL_REASON, DemoScenario.APPROVAL_REQUEST, canRespond = true), detail)

        demo.server.respondToApproval(card.threadId, DemoScenario.APPROVAL_REQUEST, approve = true)
        runCurrent()
        assertTrue(demo.attention().cards.none { it.threadId == DemoScenario.APPROVAL })
        assertEquals(2, demo.attention().workingCount)

        advanceTimeBy(2_500)
        assertEquals(CardTone.Done, demo.attention().cards.first { it.threadId == DemoScenario.APPROVAL }.tone)
        assertEquals(DemoScenario.APPROVED_REPLY, demo.shell(DemoScenario.APPROVAL).latestVisibleMessage?.text)

        assertFailsWith<RpcException> { demo.server.respondToApproval(card.threadId, DemoScenario.APPROVAL_REQUEST, approve = true) }
    }

    @Test
    fun denyingLeavesTheWorkUndone() = runTest {
        val demo = Demo(this, start)
        runCurrent()
        demo.server.respondToApproval(DemoScenario.APPROVAL, DemoScenario.APPROVAL_REQUEST, approve = false)
        advanceTimeBy(2_500)
        assertEquals(DemoScenario.DECLINED_REPLY, demo.shell(DemoScenario.APPROVAL).latestVisibleMessage?.text)
        assertTrue(demo.transport.frames.any { """"decision":"decline"""" in it })
    }

    @Test
    fun aQuestionOffersItsThreeChoicesAndTakesTheAnswer() = runTest {
        val demo = Demo(this, start)
        runCurrent()
        val card = demo.attention().cards[1]
        val detail = CardDetails.build(card, demo.shell(card.threadId), demo.server.thread(card.threadId).first())
        assertIs<CardDetail.Ask>(detail)
        assertEquals(DemoScenario.QUESTION_TEXT, detail.body)
        assertEquals(DemoScenario.DATE_FORMATS.map { it.first }, detail.choices.map { it.label })
        assertTrue(detail.canSpeak)

        demo.server.answerQuestion(card.threadId, detail.requestId, detail.questionId!!, detail.choices[2].answer)
        advanceTimeBy(2_500)
        assertEquals(DemoScenario.answeredReply("2027-03-14"), demo.shell(DemoScenario.QUESTION).latestVisibleMessage?.text)
        assertTrue(demo.transport.frames.any { """"answers":{"date-format":"Year-Month-Day"}""" in it })
    }

    @Test
    fun resultCardsShowTheLastMessageAndDismissMarksThemSeen() = runTest {
        val demo = Demo(this, start)
        runCurrent()
        val failed = demo.attention().cards[2]
        val done = demo.attention().cards[3]
        assertEquals(CardDetail.Result(DemoScenario.FAILED_TEXT, failed = true), CardDetails.build(failed, demo.shell(failed.threadId), null))
        assertEquals(CardDetail.Result(DemoScenario.DONE_TEXT, failed = false), CardDetails.build(done, demo.shell(done.threadId), null))

        demo.server.markVisited(done.threadId)
        demo.server.markVisited(failed.threadId)
        runCurrent()
        assertEquals(listOf(CardTone.Approval, CardTone.Question), demo.attention().cards.map { it.tone })
    }

    @Test
    fun theRunningThreadStreamsTextThenFinishes() = runTest {
        val demo = Demo(this, start)
        val detail: StateFlow<ThreadDetail?> = demo.server.thread(DemoScenario.RUNNING).stateIn(backgroundScope, SharingStarted.Eagerly, null)
        runCurrent()
        assertEquals(listOf("user"), detail.value?.messages?.map { it.role })

        advanceTimeBy(1_500)
        val first = detail.value!!.messages.last()
        assertTrue(first.streaming)
        assertEquals(DemoScenario.STREAM[0], first.text)

        advanceTimeBy(13_000)
        assertTrue(detail.value!!.messages.last().text.length > first.text.length)

        advanceTimeBy(120_000)
        val last = detail.value!!.messages.last()
        assertEquals(DemoScenario.STREAM.joinToString(""), last.text)
        assertEquals(false, last.streaming)
        assertEquals(CardTone.Done, AttentionRules.tone(demo.shell(DemoScenario.RUNNING)))
        // Four cards are already up, so the fifth is counted, not shown.
        assertEquals(1, demo.attention().moreCount)
        assertEquals(0, demo.attention().workingCount)
    }

    @Test
    fun aThreadWindowShowsTheConversationTheDiffAndTheCommandOutput() = runTest {
        val demo = Demo(this, start)
        val detail: StateFlow<ThreadDetail?> = demo.server.thread(DemoScenario.DONE).stateIn(backgroundScope, SharingStarted.Eagerly, null)
        runCurrent()
        val view = ThreadViews.build(demo.shell(DemoScenario.DONE), detail.value)
        assertEquals(true, view.loaded)
        assertEquals(CardTone.Done, view.tone)
        assertEquals(DemoScenario.DONE_TEXT, view.messages.last().text)
        assertEquals(DemoScenario.DONE_CHANGES.map { it.name }, view.changes.map { it.fileName })
        assertEquals(DemoScenario.DONE_CHANGES.first().diff, view.changes.first().diff)
        assertEquals(listOf(DemoScenario.DONE_COMMAND), view.commands.map { it.input })
        assertEquals(0, view.commands.single().exitCode)
        assertEquals(listOf(DemoScenario.MODEL_FILE), view.models.map { it.fileName })
    }

    @Test
    fun aModelOpensAtAHandySizeAndCannotBeScaledOrCarriedAway() {
        assertEquals(0.4f, ModelPoses.fitScale(longestSide = 2f))
        assertEquals(1f, ModelPoses.fitScale(longestSide = 0f))
        var pose = ModelPoses.move(ModelPose(), dx = 0.01f, scaleBy = 1.2f, yawByDegrees = 30f)
        assertEquals(ModelPose(x = 0.01f, scale = 1.2f, yawDegrees = 30f), pose)
        // Carried too far, it stops with its edge at the wall of its volume.
        pose = ModelPoses.move(ModelPose(), dx = 5f)
        assertEquals(0.1f, pose.x, 1e-6f)
        // Grown to fill the volume, it is back in the middle.
        pose = ModelPoses.move(pose, scaleBy = 10f)
        assertEquals(ModelPoses.MAX_SCALE, pose.scale)
        assertEquals(0f, pose.x)
        assertEquals(ModelPoses.MIN_SCALE, ModelPoses.move(pose, scaleBy = 0.001f).scale)
    }

    @Test
    fun aQuestionThatTakesAMessageIsAnsweredByOne() {
        val questions = """[{"id":"q1","header":"Scope","question":"Which parts?","options":[{"label":"A","description":"a"}],"multiSelect":true},
            {"id":"q2","header":"Name","question":"What name?","options":[]}]"""
        fun detail(capability: String) = ThreadDetail(
            threadId = "t",
            runtimeRequests = listOf(RuntimeRequest("r", "user_input", "pending", ResponseCapability(capability))),
            turnItems = listOf(TurnItem(Json.parseToJsonElement("""{"id":"i","type":"user_input_request","requestId":"r","questions":$questions}""").jsonObject)),
        )
        val shell = ThreadShell(id = "t", title = "T")
        val card = AttentionCard("t", "T", null, CardTone.Question)
        // Two questions do not fit a card, but a request that takes a message still takes spoken words.
        val ask = assertIs<CardDetail.Ask>(CardDetails.build(card, shell, detail("message")))
        assertTrue(ask.byMessage && ask.canSpeak)
        assertTrue(ThreadViews.build(shell, detail("message")).ask!!.byMessage)
        assertTrue(!ThreadViews.build(shell, detail("not_resumable")).ask!!.canAnswer)
        val answers = mapOf("q1" to Answer.Chosen(listOf("A", "B")), "q2" to Answer.Text("Bed"))
        assertEquals("Scope: A, B\nName: Bed", answers.asMessage(ThreadViews.build(shell, detail("live")).ask!!.questions))
    }

    @Test
    fun aRequestTheAppCannotAnswerIsShownInsteadOfLoadingForever() {
        val shell = ThreadShell(id = "t", title = "T")
        val card = AttentionCard("t", "T", null, CardTone.Approval)
        val toolCall = ThreadDetail("t", listOf(RuntimeRequest("r", "dynamic_tool_call", "pending", ResponseCapability("live"))))
        assertEquals(CardDetail.Approval("dynamic_tool_call", "r", canRespond = false), CardDetails.build(card, shell, toolCall))
        assertEquals(CardDetail.Unavailable, CardDetails.build(card, shell, ThreadDetail("t", unavailable = true)))
        assertTrue(ThreadViews.build(shell, ThreadDetail("t", unavailable = true)).unavailable)
    }

    @Test
    fun aSpokenReplyStartsANewTurnWithTheThreadsOwnModel() = runTest {
        val demo = Demo(this, start)
        runCurrent()
        demo.server.sendMessage(demo.shell(DemoScenario.DONE), "Also bump the version in the readme")
        runCurrent()
        val frame = demo.transport.frames.last { "message.dispatch" in it }
        assertTrue(""""modelSelection":{"instanceId":"Agent B","model":"demo"}""" in frame)
        assertTrue(""""dispatchMode":{"type":"start_immediately"}""" in frame)
        advanceTimeBy(2_500)
        assertEquals(DemoScenario.REPLY_TEXT, demo.shell(DemoScenario.DONE).latestVisibleMessage?.text)
    }

    @Test
    fun theDoneThreadCarriesADiffAndCommandOutput() = runTest {
        val demo = Demo(this, start)
        val items = demo.server.thread(DemoScenario.DONE).first().turnItems
        assertEquals(DemoScenario.DONE_CHANGES.map { it.name }, items.filter { it.type == "file_change" }.map { it.string("fileName") })
        assertEquals(DemoScenario.DONE_COMMAND, items.single { it.type == "command_execution" }.string("input"))
    }

    @Test
    fun leavingAThreadInterruptsItsSubscriptionAndChunksAreAcknowledged() = runTest {
        val demo = Demo(this, start)
        demo.server.thread(DemoScenario.DONE).first()
        runCurrent()
        fun requestId(method: String) = demo.transport.frames.first { method in it }.substringAfter(""""id":"""").substringBefore('"')
        val threadRequest = requestId("subscribeThread")
        assertTrue("""{"_tag":"Ack","requestId":"${requestId("subscribeShell")}"}""" in demo.transport.frames)
        assertTrue("""{"_tag":"Interrupt","requestId":"$threadRequest"}""" in demo.transport.frames)
    }

    @Test
    fun anUnknownThreadFailsInsteadOfHanging() = runTest {
        val demo = Demo(this, start)
        assertFailsWith<RpcException> { demo.server.thread("nope").first() }
        assertFailsWith<RpcException> { demo.server.markVisited("nope") }
    }

    @Test
    fun aLiveReplyTakesTheScriptedLinesPlaceAndKnowsWhatWasAsked() = runTest {
        val asked = mutableListOf<ReplyRequest>()
        val demo = Demo(this, start, replier = { request -> asked += request; "I ran it and added two rows." })
        runCurrent()
        demo.server.respondToApproval(DemoScenario.APPROVAL, DemoScenario.APPROVAL_REQUEST, approve = true)
        advanceTimeBy(3_000)
        runCurrent()

        assertEquals("I ran it and added two rows.", demo.shell(DemoScenario.APPROVAL).latestVisibleMessage?.text)
        val request = asked.single()
        assertEquals(ReplyEvent.Approved, request.event)
        assertEquals("Agent A", request.agent)
        assertTrue(DemoScenario.APPROVAL_PROMPT in request.history.last().text)
    }

    @Test
    fun withNoLiveReplyTheDemoSaysItsScriptedLine() = runTest {
        for (replier in listOf(DemoReplier { null }, DemoReplier { error("offline") }, DemoReplier { kotlinx.coroutines.awaitCancellation() })) {
            val demo = Demo(this, start, replier)
            runCurrent()
            demo.server.respondToApproval(DemoScenario.APPROVAL, DemoScenario.APPROVAL_REQUEST, approve = false)
            advanceTimeBy(20_000)
            runCurrent()
            assertEquals(DemoScenario.DECLINED_REPLY, demo.shell(DemoScenario.APPROVAL).latestVisibleMessage?.text)
        }
    }

    @Test
    fun theRelayGetsOnlyTheThreadAndTheUsersWordsAndStaysSilentWhenOffOrUnset() = runTest {
        val posts = mutableListOf<Triple<String, Map<String, String>, String?>>()
        val http = HttpPoster { url, headers, body -> posts += Triple(url, headers, body); HttpReply(200, """{"text":" Done. "}""") }
        val request = ReplyRequest("Agent B", "Choose a date format", ReplyEvent.Answer, "2027-03-14", emptyList())

        assertEquals(null, RelayReplier(http, relayUrl = "").reply(request))
        assertEquals(null, RelayReplier(http, "https://relay.example", enabled = { false }).reply(request))
        assertTrue(posts.isEmpty())

        assertEquals("Done.", RelayReplier(http, "https://relay.example/").reply(request))
        val (url, headers, body) = posts.single()
        assertEquals("https://relay.example/reply", url)
        assertEquals(setOf("content-type", "accept"), headers.keys)
        assertEquals("""{"agent":"Agent B","thread":"Choose a date format","event":"answer","said":"2027-03-14","history":[]}""", body)

        val refused = HttpPoster { _, _, _ -> HttpReply(429, """{"error":"slow_down"}""") }
        assertEquals(null, RelayReplier(refused, "https://relay.example").reply(request))
    }
}
