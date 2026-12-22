package com.mkneuffer.neuffxrcode

import com.mkneuffer.neuffxrcode.domain.model.Lineage
import com.mkneuffer.neuffxrcode.data.repository.Answer
import com.mkneuffer.neuffxrcode.domain.model.PendingRequestSummary
import com.mkneuffer.neuffxrcode.domain.model.Question
import com.mkneuffer.neuffxrcode.domain.model.QuestionOption
import com.mkneuffer.neuffxrcode.domain.usecase.AnswerDraft
import com.mkneuffer.neuffxrcode.domain.model.ThreadShell
import com.mkneuffer.neuffxrcode.domain.usecase.AttentionRules
import com.mkneuffer.neuffxrcode.domain.usecase.CardTone
import com.mkneuffer.neuffxrcode.domain.usecase.VoiceDraft
import com.mkneuffer.neuffxrcode.domain.usecase.VoiceDrafts
import com.mkneuffer.neuffxrcode.domain.usecase.VoiceEvent
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AttentionRulesTest {
    private val now = Instant.parse("2027-01-10T12:00:00Z")
    private val done = ThreadShell(
        id = "t", title = "T", status = "completed", latestRunId = "r",
        latestRunCompletedAt = "2027-01-10T11:00:00Z", lastVisitedAt = "2027-01-10T10:00:00Z",
    )

    @Test
    fun aFinishedRunIsNewOnlyUntilTheUserOpensIt() {
        assertEquals(CardTone.Done, AttentionRules.tone(done))
        assertNull(AttentionRules.tone(done.copy(lastVisitedAt = "2027-01-10T11:30:00Z")))
        assertNull(AttentionRules.tone(done.copy(lastVisitedAt = null)))
        assertNull(AttentionRules.tone(done.copy(status = "interrupted")))
        assertNull(AttentionRules.tone(done.copy(latestRunQuiet = true)))
    }

    @Test
    fun aFailureSettlesOnceSeenButAUsageLimitStays() {
        val failed = done.copy(status = "failed")
        assertEquals(CardTone.Failed, AttentionRules.tone(failed))
        assertNull(AttentionRules.tone(failed.copy(lastVisitedAt = "2027-01-10T11:30:00Z")))
        assertEquals(CardTone.Failed, AttentionRules.tone(failed.copy(lastVisitedAt = "2027-01-10T11:30:00Z", lastErrorClass = "usage_limit")))
    }

    @Test
    fun requestsOutrankEverythingAndSignInPromptsAreNotApprovals() {
        val approval = done.copy(pendingRuntimeRequest = PendingRequestSummary("q", "command"))
        assertEquals(CardTone.Approval, AttentionRules.tone(approval))
        assertEquals(CardTone.Question, AttentionRules.tone(done.copy(pendingRuntimeRequest = PendingRequestSummary("q", "user_input"))))
        assertEquals(CardTone.Done, AttentionRules.tone(done.copy(pendingRuntimeRequest = PendingRequestSummary("q", "auth_refresh"))))
    }

    @Test
    fun hiddenThreadsNeverMakeCards() {
        val threads = listOf(
            done.copy(id = "archived", archivedAt = "2027-01-10T11:00:00Z"),
            done.copy(id = "subagent", lineage = Lineage(relationshipToParent = "subagent")),
            done.copy(id = "side", lineage = Lineage(sideChat = true)),
            done.copy(id = "snoozed", snoozedUntil = "2027-01-10T13:00:00Z", snoozedAt = "2027-01-10T11:30:00Z"),
            done.copy(id = "woke", snoozedUntil = "2027-01-10T11:45:00Z"),
            done.copy(id = "fork", lineage = Lineage(relationshipToParent = "fork")),
        )
        assertEquals(listOf("woke", "fork"), AttentionRules.build(threads, now).cards.map { it.threadId })
    }

    @Test
    fun settledThreadsAreLeftOutAndTheNewestComesFirst() {
        val threads = listOf(
            done.copy(id = "old", latestRunCompletedAt = "2027-01-09T09:00:00Z", lastVisitedAt = "2027-01-09T08:00:00Z"),
            done.copy(id = "settled", settledOverride = "settled"),
            done.copy(id = "kept", settledOverride = "active"),
            done.copy(id = "current", latestRunCompletedAt = "2027-01-10T11:59:00Z"),
        )
        val model = AttentionRules.build(threads, now)
        assertEquals(listOf("current", "kept", "old"), model.cards.map { it.threadId })
        assertEquals(listOf("current", "kept", "old"), model.threads.map { it.threadId })
    }

    @Test
    fun anAnswerDraftIsReadyOnlyWhenEveryQuestionHasAnAnswer() {
        val one = Question("one", options = listOf(QuestionOption("Red"), QuestionOption("Blue", value = "blue")))
        val many = Question("many", options = listOf(QuestionOption("A"), QuestionOption("B")), multiSelect = true)
        val open = Question("open", allowCustomAnswer = true)
        val all = listOf(one, many, open)

        var draft = AnswerDraft().toggle(one, "Red").toggle(one, "blue")
        assertNull(draft.answers(all))
        draft = draft.toggle(many, "A").toggle(many, "B").toggle(many, "A").type(open, " anything ")
        assertEquals(
            mapOf("one" to Answer.Text("blue"), "many" to Answer.Chosen(listOf("B")), "open" to Answer.Text("anything")),
            draft.answers(all),
        )
        // Typed words take the place of a picked option, and the other way round.
        assertEquals(Answer.Text("green"), draft.type(one, "green").answers(all)?.get("one"))
        assertEquals(Answer.Text("Red"), draft.type(one, "green").toggle(one, "Red").answers(all)?.get("one"))
    }

    @Test
    fun aSnoozedThreadWakesForAnApprovalOrANewQuestion() {
        val snoozed = done.copy(snoozedUntil = "2027-01-10T13:00:00Z", snoozedAt = "2027-01-10T11:30:00Z")
        val approval = snoozed.copy(pendingRuntimeRequest = PendingRequestSummary("q", "command"))
        val oldQuestion = snoozed.copy(pendingRuntimeRequest = PendingRequestSummary("q", "user_input", "2027-01-10T11:00:00Z"))
        val newQuestion = snoozed.copy(pendingRuntimeRequest = PendingRequestSummary("q", "user_input", "2027-01-10T11:45:00Z"))
        assertEquals(false, AttentionRules.isSnoozed(approval, now))
        assertEquals(true, AttentionRules.isSnoozed(oldQuestion, now))
        assertEquals(false, AttentionRules.isSnoozed(newQuestion, now))
    }

    @Test
    fun cardsSortByUrgencyAndOverflowIsCounted() {
        val threads = (1..3).map { done.copy(id = "done$it") } +
            done.copy(id = "failed", status = "failed") +
            done.copy(id = "ask", pendingRuntimeRequest = PendingRequestSummary("q", "user_input")) +
            done.copy(id = "approve", pendingRuntimeRequest = PendingRequestSummary("q", "command")) +
            ThreadShell(id = "busy", status = "running", latestRunId = "r") +
            ThreadShell(id = "blocked", status = "running", latestRunId = "r", blockedOnThreadWait = true)
        val model = AttentionRules.build(threads, now)
        assertEquals(listOf("approve", "ask", "failed", "done1"), model.cards.map { it.threadId })
        assertEquals(2, model.moreCount)
        assertEquals(1, model.workingCount)
    }

    @Test
    fun voiceDraftWalksSpeakTranscriptSendAndKeepsTheTextWhenSendingFails() {
        var state: VoiceDraft = VoiceDraft.Idle
        fun on(event: VoiceEvent) { state = VoiceDrafts.reduce(state, event) }
        on(VoiceEvent.Send)
        assertEquals(VoiceDraft.Idle, state)
        on(VoiceEvent.Start); on(VoiceEvent.Partial("use the"))
        assertEquals(VoiceDraft.Listening("use the"), state)
        on(VoiceEvent.Stop); on(VoiceEvent.Transcript(" use the long format "))
        assertEquals(VoiceDraft.Ready("use the long format"), state)
        on(VoiceEvent.Send); on(VoiceEvent.SendFailed())
        assertEquals(VoiceDraft.Ready("use the long format", VoiceDrafts.SEND_FAILED), state)
        on(VoiceEvent.Redo); on(VoiceEvent.MicOn); on(VoiceEvent.Transcript(""))
        assertEquals(VoiceDraft.Idle, state)
        on(VoiceEvent.Start); on(VoiceEvent.MicOn); on(VoiceEvent.Transcript("ok")); on(VoiceEvent.Send); on(VoiceEvent.Sent)
        assertEquals(VoiceDraft.Idle, state)
    }
}
