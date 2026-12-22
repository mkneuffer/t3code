package com.mkneuffer.neuffxrcode

import com.mkneuffer.neuffxrcode.data.demo.DemoScenario
import com.mkneuffer.neuffxrcode.data.demo.DemoServer
import com.mkneuffer.neuffxrcode.data.protocol.RpcClient
import com.mkneuffer.neuffxrcode.data.protocol.RpcTransport
import com.mkneuffer.neuffxrcode.data.repository.AgentServer
import com.mkneuffer.neuffxrcode.data.repository.RpcAgentServer
import com.mkneuffer.neuffxrcode.domain.usecase.AttentionController
import com.mkneuffer.neuffxrcode.domain.usecase.CardDetail
import com.mkneuffer.neuffxrcode.domain.usecase.CardTone
import com.mkneuffer.neuffxrcode.domain.usecase.Dictation
import com.mkneuffer.neuffxrcode.domain.usecase.VoiceDraft
import com.mkneuffer.neuffxrcode.domain.usecase.VoiceDrafts
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class AttentionControllerTest {
    private fun TestScope.server(): RpcAgentServer {
        val clock = { Instant.parse("2027-01-10T12:00:00Z").plusMillis(testScheduler.currentTime) }
        return RpcAgentServer(RpcClient(DemoServer(backgroundScope, clock, stepMillis = 1_000), backgroundScope), clock)
    }

    private fun TestScope.controller(
        server: AgentServer = server(),
        autoExpand: Boolean = false,
        dictation: Dictation? = null,
    ): AttentionController {
        val clock = { Instant.parse("2027-01-10T12:00:00Z").plusMillis(testScheduler.currentTime) }
        return AttentionController(server, backgroundScope, clock, autoExpand, dictation).also { runCurrent() }
    }

    /** Hears [words], one more with each call to [hear]. */
    private class ScriptedDictation(private val words: String, private val warmUpMillis: Long = 0) : Dictation, Dictation.Recording {
        private var onPartial: ((String) -> Unit)? = null
        var cancelled = false
        var micOn = false

        override suspend fun start(onPartial: (String) -> Unit, onTaken: () -> Unit): Dictation.Recording {
            delay(warmUpMillis)
            micOn = true
            this.onPartial = onPartial
            return this
        }

        fun hear(partial: String) = onPartial?.invoke(partial)

        override suspend fun stop(): String = words

        override fun cancel() {
            cancelled = true
        }
    }

    @Test
    fun aRequestAnsweredOnTheComputerMakesRoomForTheNextOne() = runTest {
        val server = server()
        val hud = controller(server, autoExpand = true)
        val first = hud.state.value.expanded!!.card
        when (first.threadId) {
            DemoScenario.APPROVAL -> server.respondToApproval(DemoScenario.APPROVAL, DemoScenario.APPROVAL_REQUEST, approve = true)
            else -> server.answerQuestion(DemoScenario.QUESTION, DemoScenario.QUESTION_REQUEST, DemoScenario.QUESTION_ID, "Year-Month-Day")
        }
        runCurrent()
        val next = hud.state.value.expanded!!.card
        assertEquals(setOf(DemoScenario.APPROVAL, DemoScenario.QUESTION), setOf(first.threadId, next.threadId))
        assertEquals(true, next.tone.asks)
    }

    @Test
    fun expandingACardLoadsItsDetailAndBackClosesIt() = runTest {
        val controller = controller()
        assertEquals(4, controller.state.value.model.cards.size)
        assertNull(controller.state.value.expanded)

        controller.expand(DemoScenario.APPROVAL)
        runCurrent()
        assertEquals(DemoScenario.APPROVAL_PROMPT + "\n\n" + DemoScenario.APPROVAL_REASON, controller.state.value.expanded?.detail?.body)

        controller.back()
        runCurrent()
        assertNull(controller.state.value.expanded)
    }

    @Test
    fun approveSendsTheDecisionAndClosesTheCard() = runTest {
        val controller = controller()
        controller.expand(DemoScenario.APPROVAL)
        runCurrent()
        controller.approve()
        runCurrent()
        assertNull(controller.state.value.expanded)
        assertEquals(listOf(CardTone.Question, CardTone.Failed, CardTone.Done), controller.state.value.model.cards.map { it.tone })
        advanceTimeBy(2_500)
        assertEquals(CardTone.Done, controller.state.value.model.cards.first { it.threadId == DemoScenario.APPROVAL }.tone)
    }

    @Test
    fun choosingAnAnswerAndDismissingAResultBothClearTheirCards() = runTest {
        val controller = controller()
        controller.expand(DemoScenario.QUESTION)
        runCurrent()
        assertIs<CardDetail.Ask>(controller.state.value.expanded?.detail)
        controller.choose(0)
        runCurrent()
        assertNull(controller.state.value.expanded)

        controller.expand(DemoScenario.DONE)
        runCurrent()
        assertEquals(CardDetail.Result(DemoScenario.DONE_TEXT, failed = false), controller.state.value.expanded?.detail)
        controller.dismiss()
        runCurrent()
        assertEquals(listOf(DemoScenario.APPROVAL, DemoScenario.FAILED), controller.state.value.model.cards.map { it.threadId })
    }

    @Test
    fun aFailedSendKeepsTheCardOpenWithAnError() = runTest {
        val real = server()
        val broken = object : AgentServer by real {
            override suspend fun respondToApproval(threadId: String, requestId: String, approve: Boolean) = error("offline")
        }
        val controller = controller(broken)
        controller.expand(DemoScenario.APPROVAL)
        runCurrent()
        controller.deny()
        runCurrent()
        assertEquals(VoiceDrafts.SEND_FAILED, controller.state.value.expanded?.error)
        assertEquals(false, controller.state.value.expanded?.busy)
    }

    @Test
    fun anAnswerThatIsNeverConfirmedStopsWaitingAndSaysSo() = runTest {
        val real = server()
        val silent = RpcAgentServer(RpcClient(object : RpcTransport {
            override val incoming = flow<String> { awaitCancellation() }
            override suspend fun send(text: String) = Unit
        }, backgroundScope))
        val dead = object : AgentServer by real {
            override suspend fun respondToApproval(threadId: String, requestId: String, approve: Boolean) =
                silent.respondToApproval(threadId, requestId, approve)
        }
        val controller = controller(dead)
        controller.expand(DemoScenario.APPROVAL)
        runCurrent()
        controller.approve()
        advanceTimeBy(20_000)
        assertEquals(VoiceDrafts.NO_ANSWER, controller.state.value.expanded?.error)
        assertEquals(false, controller.state.value.expanded?.busy)
    }

    @Test
    fun anAnswerOnItsWayKeepsEveryCardsButtonsOff() = runTest {
        val real = server()
        val silent = RpcAgentServer(RpcClient(object : RpcTransport {
            override val incoming = flow<String> { awaitCancellation() }
            override suspend fun send(text: String) = Unit
        }, backgroundScope))
        var sent = 0
        val slow = object : AgentServer by real {
            override suspend fun respondToApproval(threadId: String, requestId: String, approve: Boolean) {
                sent += 1
                silent.respondToApproval(threadId, requestId, approve)
            }
        }
        val controller = controller(slow)
        controller.expand(DemoScenario.APPROVAL)
        runCurrent()
        controller.approve()
        runCurrent()
        // Put away and opened again while the first answer is still out: no second one can follow it.
        controller.back()
        controller.expand(DemoScenario.APPROVAL)
        runCurrent()
        assertEquals(true, controller.state.value.expanded?.busy)
        controller.approve()
        runCurrent()
        assertEquals(1, sent)
        advanceTimeBy(20_000)
        assertEquals(false, controller.state.value.expanded?.busy)
    }

    @Test
    fun onTheHudAThreadThatAsksOpensByItselfAndStaysClosedOncePutAway() = runTest {
        val controller = controller(autoExpand = true)
        // The approval is asking, so it is open without a tap. Old results are only status.
        assertEquals(DemoScenario.APPROVAL, controller.state.value.expanded?.card?.threadId)

        controller.approve()
        runCurrent()
        // Answering it brings up the next thread that is asking.
        assertEquals(DemoScenario.QUESTION, controller.state.value.expanded?.card?.threadId)

        controller.back()
        advanceTimeBy(120_000)
        // Put away by hand, it does not come back. Results, like the approved thread's reply and
        // the stream that finished meanwhile, are status rows and never open themselves.
        assertNull(controller.state.value.expanded)
        val model = controller.state.value.model
        assertEquals(1, model.askingCount)
        // Newest results come first, so the oldest one is the fifth card: off the window's queue,
        // still a row on the HUD.
        assertEquals(1, model.moreCount)
        assertEquals(DemoScenario.DONE, model.statusRows().last().threadId)
        assertEquals(0, model.statusMoreCount())
    }

    @Test
    fun aSnoozedThreadComesBackOnTimeWithoutAnyNewsFromTheServer() = runTest {
        val real = server()
        val snoozing = object : AgentServer by real {
            override fun threads() = real.threads().map { list ->
                list.filter { it.id == DemoScenario.DONE }.map { it.copy(snoozedUntil = "2027-01-10T12:10:00Z", snoozedAt = "2027-01-10T11:59:00Z") }
            }
        }
        val controller = controller(snoozing)
        advanceTimeBy(599_000)
        assertEquals(0, controller.state.value.model.cards.size)
        advanceTimeBy(2_000)
        assertEquals(listOf(DemoScenario.DONE), controller.state.value.model.cards.map { it.threadId })
    }

    @Test
    fun theStatusListKeepsBusyThreadsAheadOfResults() = runTest {
        val model = controller().state.value.model
        assertEquals(
            listOf(DemoScenario.APPROVAL, DemoScenario.QUESTION, DemoScenario.RUNNING, DemoScenario.FAILED, DemoScenario.DONE),
            model.statusRows().map { it.threadId },
        )
        assertEquals(0, model.statusMoreCount())
        assertEquals(2, model.askingCount)
        assertEquals(model.statusRows().map { it.threadId }, model.threads.map { it.threadId })
        assertEquals(CardTone.Working, model.threads.single { it.threadId == DemoScenario.RUNNING }.tone)
    }

    @Test
    fun aBusyThreadCanBeOpenedToReadItsProgress() = runTest {
        val controller = controller()
        assertEquals(listOf(DemoScenario.RUNNING), controller.state.value.model.working.map { it.threadId })
        controller.expand(DemoScenario.RUNNING)
        advanceTimeBy(1_500)
        assertEquals(CardDetail.Progress(DemoScenario.STREAM[0].trim()), controller.state.value.expanded?.detail)
        advanceTimeBy(120_000)
        // It finished while open: the same card now shows the result.
        assertEquals(CardTone.Done, controller.state.value.expanded?.card?.tone)
    }

    @Test
    fun aSpokenAnswerIsShownBeforeItIsSent() = runTest {
        val dictation = ScriptedDictation("use the long form please")
        val controller = controller(dictation = dictation)
        controller.expand(DemoScenario.QUESTION)
        runCurrent()
        assertEquals(true, controller.state.value.expanded?.canSpeak)

        controller.speak()
        runCurrent()
        dictation.hear("use the")
        runCurrent()
        assertEquals(VoiceDraft.Listening("use the"), controller.state.value.expanded?.voice)

        controller.stopSpeaking()
        runCurrent()
        // Nothing has been sent: the question is still open with the words to check.
        assertEquals(VoiceDraft.Ready("use the long form please"), controller.state.value.expanded?.voice)

        controller.sendVoice()
        advanceTimeBy(2_500)
        assertNull(controller.state.value.expanded)
        assertEquals(CardTone.Done, controller.state.value.model.threads.single { it.threadId == DemoScenario.QUESTION }.tone)
    }

    @Test
    fun aSpokenReplyToAFinishedThreadStartsItAgainAndBackDropsADraft() = runTest {
        val dictation = ScriptedDictation("also update the readme")
        val controller = controller(dictation = dictation)
        controller.expand(DemoScenario.APPROVAL)
        runCurrent()
        // An approval is a yes or a no; there is nothing to say.
        assertEquals(false, controller.state.value.expanded?.canSpeak)

        controller.expand(DemoScenario.DONE)
        runCurrent()
        controller.speak()
        runCurrent()
        controller.back()
        assertEquals(true, dictation.cancelled)

        controller.expand(DemoScenario.DONE)
        runCurrent()
        assertEquals(VoiceDraft.Idle, controller.state.value.expanded?.voice)
        controller.speak()
        runCurrent()
        controller.stopSpeaking()
        runCurrent()
        controller.sendVoice()
        runCurrent()
        assertEquals(CardTone.Working, controller.state.value.model.threads.single { it.threadId == DemoScenario.DONE }.tone)
    }

    @Test
    fun cancellingBeforeTheMicrophoneIsReadyNeverSwitchesItOn() = runTest {
        val dictation = ScriptedDictation("hello", warmUpMillis = 2_000)
        val controller = controller(dictation = dictation)
        controller.expand(DemoScenario.DONE)
        runCurrent()
        controller.speak()
        advanceTimeBy(1_000)
        assertEquals(VoiceDraft.Starting, controller.state.value.expanded?.voice)
        controller.back()
        advanceTimeBy(5_000)
        assertEquals(false, dictation.micOn)
    }

    @Test
    fun onTheHudAThreadThatAsksWaitsForTheCardBeingReadAndThenOpens() = runTest {
        val real = server()
        val quiet = MutableStateFlow(true)
        // The two requests are held back until the user is reading something else.
        val late = object : AgentServer by real {
            override fun threads() = combine(real.threads(), quiet) { list, hold ->
                list.filter { !hold || it.pendingRuntimeRequest == null }
            }
        }
        val hud = controller(late, autoExpand = true)
        hud.expand(DemoScenario.DONE)
        runCurrent()
        assertNull(hud.state.value.expanded?.alsoAsking)

        quiet.value = false
        runCurrent()
        assertEquals(DemoScenario.DONE, hud.state.value.expanded?.card?.threadId)
        assertEquals(DemoScenario.APPROVAL, hud.state.value.expanded?.alsoAsking?.threadId)

        // Opened by hand from there and put away, it stays away; the other request gets its turn.
        hud.expand(DemoScenario.APPROVAL)
        runCurrent()
        hud.back()
        runCurrent()
        assertEquals(DemoScenario.QUESTION, hud.state.value.expanded?.card?.threadId)
        hud.back()
        advanceTimeBy(10_000)
        assertNull(hud.state.value.expanded)
    }

    @Test
    fun withoutSpeechNoCardOffersSpeak() = runTest {
        val controller = controller()
        controller.expand(DemoScenario.QUESTION)
        runCurrent()
        assertEquals(false, controller.state.value.expanded?.canSpeak)
        controller.speak()
        assertEquals(VoiceDraft.Idle, controller.state.value.expanded?.voice)
    }
}
