package com.mkneuffer.neuffxrcode

import com.mkneuffer.neuffxrcode.data.demo.DemoScenario
import com.mkneuffer.neuffxrcode.data.demo.DemoServer
import com.mkneuffer.neuffxrcode.data.protocol.RpcClient
import com.mkneuffer.neuffxrcode.data.repository.RpcAgentServer
import com.mkneuffer.neuffxrcode.domain.model.ThreadShell
import com.mkneuffer.neuffxrcode.domain.usecase.DemoTour
import com.mkneuffer.neuffxrcode.domain.usecase.TourEvent
import com.mkneuffer.neuffxrcode.domain.usecase.TourState
import com.mkneuffer.neuffxrcode.domain.usecase.TourStep
import com.mkneuffer.neuffxrcode.domain.usecase.Tours
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class DemoTourTest {
    private val start = Instant.parse("2027-01-10T12:00:00Z")

    private class Staged(scope: TestScope, start: Instant, started: Boolean = true) {
        val clock = { start.plusMillis(scope.testScheduler.currentTime) }
        val demo = DemoServer(scope.backgroundScope, clock, stepMillis = 1_000, staged = true)
        val server = RpcAgentServer(RpcClient(demo, scope.backgroundScope), clock)
        val threads = server.threads().stateIn(scope.backgroundScope, SharingStarted.Eagerly, emptyList<ThreadShell>())
        var ended = false
        val tour = DemoTour(scope.backgroundScope, threads, started, demo::cue, demo::restart) { ended = true }
        val step get() = tour.state.value.step
        fun ids() = threads.value.map { it.id }.toSet()
    }

    @Test
    fun theTourWalksFromTheFirstCardToTheModelInTheRoom() = runTest {
        val demo = Staged(this, start)
        runCurrent()
        // It opens small: nothing is asking but the one approval.
        assertEquals(setOf(DemoScenario.APPROVAL, DemoScenario.DONE, DemoScenario.RUNNING), demo.ids())
        assertEquals(TourStep.Intro, demo.step)
        demo.tour.on(TourEvent.Begin)
        assertEquals(TourStep.OpenCard, demo.step)

        // Looking at another card first is fine; the tour waits for the one it points at.
        demo.tour.on(TourEvent.CardOpened(DemoScenario.DONE))
        assertEquals(TourStep.OpenCard, demo.step)
        demo.tour.on(TourEvent.CardOpened(DemoScenario.APPROVAL))
        assertEquals(TourStep.Approve, demo.step)
        demo.server.respondToApproval(DemoScenario.APPROVAL, DemoScenario.APPROVAL_REQUEST, approve = true)
        runCurrent()
        assertEquals(TourStep.StartHud, demo.step)

        demo.tour.on(TourEvent.HudOpened)
        assertEquals(TourStep.HudQuiet, demo.step)
        advanceTimeBy(6_000)
        assertEquals(TourStep.HudQuiet, demo.step)
        // The question arrives while the HUD is up.
        advanceTimeBy(1_500)
        assertEquals(TourStep.HudAnswer, demo.step)
        assertEquals(DemoScenario.SHOP_PROJECT_TITLE, demo.threads.value.first { it.id == DemoScenario.QUESTION }.projectTitle)

        demo.server.answerQuestion(DemoScenario.QUESTION, DemoScenario.QUESTION_REQUEST, DemoScenario.QUESTION_ID, "Year-Month-Day")
        runCurrent()
        assertEquals(TourStep.OpenApp, demo.step)
        demo.tour.on(TourEvent.HudClosed)
        assertEquals(TourStep.OpenThread, demo.step)
        demo.tour.on(TourEvent.ThreadOpened(DemoScenario.RUNNING))
        assertEquals(TourStep.OpenThread, demo.step)
        demo.tour.on(TourEvent.ThreadOpened(DemoScenario.DONE))
        assertEquals(TourStep.ViewInRoom, demo.step)
        demo.tour.on(TourEvent.ModelOpened)
        assertEquals(TourStep.Finished, demo.step)
        // The rest of the demo is there to explore afterwards.
        runCurrent()
        assertEquals(true, DemoScenario.FAILED in demo.ids())
        assertEquals(
            com.mkneuffer.neuffxrcode.domain.usecase.CardTone.Failed,
            com.mkneuffer.neuffxrcode.domain.usecase.AttentionRules.tone(demo.threads.value.first { it.id == DemoScenario.FAILED }),
        )

        demo.tour.on(TourEvent.Skip)
        assertNull(demo.step)
        assertEquals(true, demo.ended)
    }

    @Test
    fun theBusyAgentWaitsForTheTourToBegin() = runTest {
        val demo = Staged(this, start)
        runCurrent()
        fun status() = demo.threads.value.first { it.id == DemoScenario.RUNNING }.status
        // Reading the setup for a long time costs nothing.
        advanceTimeBy(600_000)
        assertEquals("running", status())
        demo.tour.on(TourEvent.Begin)
        advanceTimeBy(60_000)
        assertEquals("running", status())
        advanceTimeBy(120_000)
        assertEquals("completed", status())

        demo.tour.on(TourEvent.Restart)
        advanceTimeBy(600_000)
        assertEquals("running", status())
    }

    @Test
    fun restartingPutsTheDemoBackToItsOpening() = runTest {
        val demo = Staged(this, start)
        runCurrent()
        demo.server.respondToApproval(DemoScenario.APPROVAL, DemoScenario.APPROVAL_REQUEST, approve = true)
        demo.tour.on(TourEvent.End)
        advanceTimeBy(5_000)
        assertEquals(5, demo.ids().size)
        assertNull(demo.threads.value.first { it.id == DemoScenario.APPROVAL }.pendingRuntimeRequest)

        demo.tour.on(TourEvent.Restart)
        runCurrent()
        assertEquals(TourStep.Intro, demo.step)
        assertEquals(setOf(DemoScenario.APPROVAL, DemoScenario.DONE, DemoScenario.RUNNING), demo.ids())
        assertEquals(DemoScenario.APPROVAL_REQUEST, demo.threads.value.first { it.id == DemoScenario.APPROVAL }.pendingRuntimeRequest?.id)
    }

    @Test
    fun withoutTheTourTheWholeDemoIsThere() = runTest {
        val demo = Staged(this, start, started = false)
        runCurrent()
        assertNull(demo.step)
        assertEquals(5, demo.ids().size)
    }

    @Test
    fun aSkippedRequestDoesNotStayInTheWay() = runTest {
        val demo = Staged(this, start)
        runCurrent()
        fun pending(id: String) = demo.threads.value.first { it.id == id }.pendingRuntimeRequest
        demo.tour.on(TourEvent.Begin)
        // Straight to the HUD, with the approval never answered.
        demo.tour.on(TourEvent.HudOpened)
        runCurrent()
        assertNull(pending(DemoScenario.APPROVAL))
        demo.tour.on(TourEvent.Skip)
        runCurrent()
        assertEquals(TourStep.HudAnswer, demo.step)
        assertEquals(DemoScenario.QUESTION_REQUEST, pending(DemoScenario.QUESTION)?.id)
        demo.tour.on(TourEvent.Skip)
        runCurrent()
        assertEquals(TourStep.OpenApp, demo.step)
        assertNull(pending(DemoScenario.QUESTION))
        // The question's own timer, still running, does not bring it back.
        advanceTimeBy(10_000)
        assertNull(pending(DemoScenario.QUESTION))
    }

    @Test
    fun skippingNeverLeavesTheUserOnAStepTheyCannotDo() {
        // Skipping "start the HUD" from the Workspace jumps past the steps that only exist on the HUD.
        assertEquals(TourStep.OpenThread, Tours.reduce(TourState(TourStep.StartHud), TourEvent.Skip).step)
        // On the HUD, the way on from "open the app" is to open the app.
        assertEquals(TourStep.OpenApp, Tours.reduce(TourState(TourStep.OpenApp, hud = true), TourEvent.Skip).step)
        assertEquals(TourStep.OpenThread, Tours.reduce(TourState(TourStep.HudQuiet, hud = true), TourEvent.HudClosed).step)
        assertEquals(TourStep.Finished, Tours.reduce(TourState(TourStep.OpenThread), TourEvent.Skip).step)
        // An ended tour stays ended until it is restarted.
        assertNull(Tours.reduce(TourState(null), TourEvent.CardOpened(DemoScenario.APPROVAL)).step)
        assertEquals(TourStep.Intro, Tours.reduce(TourState(null), TourEvent.Restart).step)
        // The setup moves on only when asked; skipping it lands on the first thing to do.
        assertEquals(TourStep.Intro, Tours.reduce(TourState(TourStep.Intro), TourEvent.HudOpened).step)
        assertEquals(TourStep.OpenCard, Tours.reduce(TourState(TourStep.Intro), TourEvent.Skip).step)
    }
}
