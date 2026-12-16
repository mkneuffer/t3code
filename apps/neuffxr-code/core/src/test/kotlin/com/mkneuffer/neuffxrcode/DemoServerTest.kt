package com.mkneuffer.neuffxrcode

import com.mkneuffer.neuffxrcode.data.demo.DemoScenario
import com.mkneuffer.neuffxrcode.data.demo.DemoServer
import com.mkneuffer.neuffxrcode.data.protocol.RpcClient
import com.mkneuffer.neuffxrcode.data.protocol.RpcException
import com.mkneuffer.neuffxrcode.data.protocol.RpcTransport
import com.mkneuffer.neuffxrcode.data.repository.RpcAgentServer
import com.mkneuffer.neuffxrcode.domain.model.ThreadDetail
import com.mkneuffer.neuffxrcode.domain.model.ThreadShell
import com.mkneuffer.neuffxrcode.domain.usecase.AttentionModel
import com.mkneuffer.neuffxrcode.domain.usecase.AttentionRules
import com.mkneuffer.neuffxrcode.domain.usecase.ModelPose
import com.mkneuffer.neuffxrcode.domain.usecase.ModelPoses
import com.mkneuffer.neuffxrcode.domain.usecase.ThreadViews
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

    private class Demo(scope: TestScope, start: Instant) {
        val clock = { start.plusMillis(scope.testScheduler.currentTime) }
        val transport = Sent(DemoServer(scope.backgroundScope, clock, stepMillis = 1_000))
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
        assertEquals(CardDetail.Approval(DemoScenario.APPROVAL_PROMPT, DemoScenario.APPROVAL_REQUEST, canRespond = true), detail)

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
        assertEquals(emptyList(), detail.value?.messages)

        advanceTimeBy(1_500)
        val first = detail.value!!.messages.single()
        assertTrue(first.streaming)
        assertEquals(DemoScenario.STREAM[0], first.text)

        advanceTimeBy(9_000)
        assertTrue(detail.value!!.messages.single().text.length > first.text.length)

        advanceTimeBy(120_000)
        val last = detail.value!!.messages.single()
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
        assertEquals(0.15f, ModelPoses.fitScale(longestSide = 2f))
        assertEquals(1f, ModelPoses.fitScale(longestSide = 0f))
        var pose = ModelPoses.move(ModelPose(), dx = 0.1f, scaleBy = 1.2f, yawByDegrees = 30f)
        assertEquals(ModelPose(x = 0.1f, scale = 1.2f, yawDegrees = 30f), pose)
        // Carried too far, it stops with its edge at the wall of its volume.
        pose = ModelPoses.move(ModelPose(), dx = 5f)
        assertEquals(0.15f, pose.x, 1e-6f)
        // Grown to fill the volume, it is back in the middle.
        pose = ModelPoses.move(pose, scaleBy = 10f)
        assertEquals(ModelPoses.MAX_SCALE, pose.scale)
        assertEquals(0f, pose.x)
        assertEquals(ModelPoses.MIN_SCALE, ModelPoses.move(pose, scaleBy = 0.001f).scale)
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
}
