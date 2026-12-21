package com.mkneuffer.neuffxrcode.domain.usecase

import com.mkneuffer.neuffxrcode.data.demo.DemoCue
import com.mkneuffer.neuffxrcode.data.demo.DemoScenario
import com.mkneuffer.neuffxrcode.domain.model.ThreadShell
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

/**
 * The guided demo, one thing to do at a time, in three chapters that each show one reason to use
 * the app. After the setup: answer an agent from the Workspace; step away into the HUD, watch a
 * question arrive there and answer it; come back and look at what an agent made, in the room.
 */
enum class TourStep {
    Intro, OpenCard, Approve, StartHud, HudQuiet, HudAnswer, OpenApp, OpenThread, ViewInRoom, Finished;

    /** Shown on the HUD; the others are shown in the Workspace. */
    val onHud: Boolean get() = this == HudQuiet || this == HudAnswer || this == OpenApp

    /** The chapter the step belongs to; null for the setup and the end. */
    val chapter: TourChapter? get() = when (this) {
        OpenCard, Approve -> TourChapter.AnswerAnywhere
        StartHud, HudQuiet, HudAnswer, OpenApp -> TourChapter.RoomBack
        OpenThread, ViewInRoom -> TourChapter.WorkAround
        Intro, Finished -> null
    }
}

/** Why the app is worth wearing, one chapter of the tour each. */
enum class TourChapter { AnswerAnywhere, RoomBack, WorkAround }

sealed interface TourEvent {
    /** On from the setup. */
    data object Begin : TourEvent
    data class CardOpened(val threadId: String) : TourEvent
    data object HudOpened : TourEvent
    data object HudClosed : TourEvent
    data class ThreadOpened(val threadId: String) : TourEvent
    data object ModelOpened : TourEvent

    /** What the demo's threads say: is the approval still waiting, has the question come, is it answered. */
    data class Threads(val approvalPending: Boolean, val questionPending: Boolean, val questionAnswered: Boolean) : TourEvent

    /** Move on without doing the step. */
    data object Skip : TourEvent
    data object End : TourEvent
    data object Restart : TourEvent
}

/** [step] is null once the tour has ended. [hud] is tracked either way. */
data class TourState(val step: TourStep? = TourStep.Intro, val hud: Boolean = false)

object Tours {
    fun reduce(state: TourState, event: TourEvent): TourState {
        val hud = when (event) {
            TourEvent.HudOpened -> true
            TourEvent.HudClosed -> false
            else -> state.hud
        }
        if (event == TourEvent.Restart) return TourState(TourStep.Intro, hud)
        val step = state.step ?: return state.copy(hud = hud)
        val next: TourStep? = when (event) {
            TourEvent.Begin -> if (step == TourStep.Intro) TourStep.OpenCard else step
            is TourEvent.CardOpened ->
                if (step == TourStep.OpenCard && event.threadId == DemoScenario.APPROVAL) TourStep.Approve else step
            is TourEvent.Threads -> when {
                step in TourStep.OpenCard..TourStep.Approve && !event.approvalPending -> if (hud) TourStep.HudQuiet else TourStep.StartHud
                (step == TourStep.HudQuiet || step == TourStep.HudAnswer) && event.questionAnswered -> TourStep.OpenApp
                step == TourStep.HudQuiet && event.questionPending -> TourStep.HudAnswer
                else -> step
            }
            TourEvent.HudOpened -> if (step in TourStep.OpenCard..TourStep.StartHud) TourStep.HudQuiet else step
            // Leaving the HUD early still moves on: the rest of the tour is in the Workspace.
            TourEvent.HudClosed -> if (step.onHud) TourStep.OpenThread else step
            is TourEvent.ThreadOpened ->
                if (step == TourStep.OpenThread && event.threadId == DemoScenario.DONE) TourStep.ViewInRoom else step
            TourEvent.ModelOpened -> if (step == TourStep.OpenThread || step == TourStep.ViewInRoom) TourStep.Finished else step
            TourEvent.Skip -> when {
                step == TourStep.Finished -> null
                // The HUD steps make no sense outside it.
                step == TourStep.StartHud && !hud -> TourStep.OpenThread
                step == TourStep.OpenApp && hud -> step
                // Without the thread's window there is no View in room to point at.
                step == TourStep.OpenThread -> TourStep.Finished
                else -> TourStep.entries[step.ordinal + 1]
            }
            TourEvent.End -> null
            TourEvent.Restart -> TourStep.Intro
        }
        return TourState(next, hud)
    }
}

/**
 * Runs the tour against the demo: watches its threads, and asks the demo for the next thing to
 * happen at the right moment ([cue]) or to start over ([restart]).
 */
class DemoTour(
    private val scope: CoroutineScope,
    threads: Flow<List<ThreadShell>>,
    started: Boolean,
    private val cue: (DemoCue, afterSteps: Int) -> Unit,
    private val restart: () -> Unit,
    private val onEnded: () -> Unit = {},
) {
    private val _state = MutableStateFlow(TourState(if (started) TourStep.Intro else null))
    val state: StateFlow<TourState> = _state.asStateFlow()

    init {
        // Without the tour the whole demo is there to explore.
        if (!started) everything()
        scope.launch {
            threads.catch { }.collect { list ->
                val approval = list.firstOrNull { it.id == DemoScenario.APPROVAL } ?: return@collect
                val question = list.firstOrNull { it.id == DemoScenario.QUESTION }
                on(
                    TourEvent.Threads(
                        approvalPending = approval.pendingRuntimeRequest != null,
                        questionPending = question?.pendingRuntimeRequest != null,
                        questionAnswered = question != null && question.pendingRuntimeRequest == null,
                    ),
                )
            }
        }
    }

    @Synchronized
    fun on(event: TourEvent) {
        val before = _state.value
        if (event == TourEvent.Restart) restart()
        val after = Tours.reduce(before, event)
        if (after == before) return
        _state.value = after
        if (after.step == before.step) return
        if (before.step == TourStep.Intro) cue(DemoCue.Work, 0)
        when (after.step) {
            // Skipped or passed over, a request is answered for the user, or its card would sit in the way of what comes next.
            TourStep.StartHud -> cue(DemoCue.Approve, 0)
            // The question arrives a little after the HUD goes quiet, so it is seen to open by itself.
            TourStep.HudQuiet -> {
                cue(DemoCue.Approve, 0)
                cue(DemoCue.Question, QUIET_STEPS)
            }
            TourStep.HudAnswer -> cue(DemoCue.Question, 0)
            TourStep.OpenApp -> cue(DemoCue.Answer, 0)
            // What the tour points at next comes to the top of the list.
            TourStep.OpenThread -> cue(DemoCue.ModelDone, 0)
            TourStep.Finished, null -> {
                everything()
                if (after.step == null) onEnded()
            }
            else -> Unit
        }
    }

    private fun everything() {
        cue(DemoCue.Work, 0)
        cue(DemoCue.Question, 0)
        cue(DemoCue.Failed, 0)
    }

    companion object {
        /** How long the HUD stays quiet before the question comes, in demo steps. */
        const val QUIET_STEPS = 7
    }
}
