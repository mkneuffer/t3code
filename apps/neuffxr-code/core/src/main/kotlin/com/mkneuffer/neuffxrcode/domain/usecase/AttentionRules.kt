package com.mkneuffer.neuffxrcode.domain.usecase

import com.mkneuffer.neuffxrcode.domain.model.ThreadShell
import java.time.Instant

/** [Working] is a status, not a call for attention: it never makes a card in the queue. */
enum class CardTone {
    Approval, Question, Failed, Done, Working;

    /** The thread is stopped until the user answers. */
    val asks: Boolean get() = this == Approval || this == Question
}

data class AttentionCard(val threadId: String, val title: String, val agent: String?, val tone: CardTone, val project: String? = null) {
    /** "Project · Agent", whichever of the two is known. */
    val byline: String? get() = listOfNotNull(project, agent).joinToString(" · ").ifEmpty { null }
}

/** A row in the list of every thread. [tone] is null for a thread that is idle and seen. */
data class ThreadRow(val threadId: String, val title: String, val agent: String?, val tone: CardTone?, val project: String? = null) {
    val byline: String? get() = listOfNotNull(project, agent).joinToString(" · ").ifEmpty { null }
}

data class AttentionModel(
    val cards: List<AttentionCard> = emptyList(),
    /** Cards that did not fit. */
    val moreCount: Int = 0,
    val workingCount: Int = 0,
    /** Threads that are busy and need nothing, for a passive status list. */
    val working: List<AttentionCard> = emptyList(),
    /** Threads waiting on an approval or an answer, shown or not. */
    val askingCount: Int = 0,
    /** The cards behind [moreCount]. */
    val overflow: List<AttentionCard> = emptyList(),
    /** Every listed thread: asking, then busy, then results, then idle. */
    val threads: List<ThreadRow> = emptyList(),
) {
    /**
     * Rows for a passive status list: what asks first, then what is busy, then results, so a busy
     * thread is never pushed out by finished ones.
     */
    fun statusRows(max: Int = AttentionRules.MAX_CARDS + 1): List<AttentionCard> = allStatusRows().take(max)

    fun statusMoreCount(max: Int = AttentionRules.MAX_CARDS + 1): Int = maxOf(0, allStatusRows().size - max)

    private fun allStatusRows(): List<AttentionCard> {
        val (asking, results) = (cards + overflow).partition { it.tone.asks }
        return asking + working + results
    }
}

/** Which threads ask for the user, in what order. The same list the server's own clients show. */
object AttentionRules {
    const val MAX_CARDS = 4

    private val ACTIVE = setOf("queued", "starting", "running", "waiting")
    private val TERMINAL = setOf("completed", "interrupted", "failed", "cancelled", "rolled_back")

    fun build(threads: List<ThreadShell>, now: Instant): AttentionModel {
        val cards = mutableListOf<AttentionCard>()
        val working = mutableListOf<AttentionCard>()
        val all = mutableListOf<ThreadRow>()
        // Newest first, so within each kind of row the thread in use is at the top.
        for (thread in threads.sortedByDescending { it.lastActiveAt }) {
            if (thread.isPutAway || !thread.lineage.isListed) continue
            all += ThreadRow(thread.id, thread.title, thread.providerInstanceId, status(thread), thread.projectTitle)
            if (isSnoozed(thread, now)) continue
            val tone = tone(thread)
            if (tone != null) {
                cards += AttentionCard(thread.id, thread.title, thread.providerInstanceId, tone, thread.projectTitle)
            } else if (isWorking(thread)) {
                working += AttentionCard(thread.id, thread.title, thread.providerInstanceId, CardTone.Working, thread.projectTitle)
            }
        }
        cards.sortBy { it.tone.ordinal }
        return AttentionModel(
            cards.take(MAX_CARDS), maxOf(0, cards.size - MAX_CARDS), working.size, working, cards.count { it.tone.asks },
            cards.drop(MAX_CARDS),
            all.sortedBy { row ->
                when (row.tone) {
                    CardTone.Approval -> 0
                    CardTone.Question -> 1
                    CardTone.Working -> 2
                    CardTone.Failed -> 3
                    CardTone.Done -> 4
                    null -> 5
                }
            },
        )
    }

    fun tone(thread: ThreadShell): CardTone? {
        val request = thread.pendingRuntimeRequest
        if (request != null && request.kind != "user_input" && request.kind != "auth_refresh") {
            return CardTone.Approval
        }
        if (request?.kind == "user_input" || (thread.pendingGuestMessageCount ?: 0) > 0) return CardTone.Question
        val status = runStatus(thread)
        if (status == "failed") {
            // A usage limit always shows. Any other failure settles once the user has seen it.
            val seen = thread.lastErrorClass != "usage_limit" &&
                thread.latestRunId != null &&
                thread.status == "failed" &&
                !isNewer(failedAt(thread), thread.lastVisitedAt)
            return if (seen) null else CardTone.Failed
        }
        return if (hasUnseenCompletion(thread)) CardTone.Done else null
    }

    /** The thread's status for a passive list: its call for attention, else Working, else nothing. */
    fun status(thread: ThreadShell): CardTone? = tone(thread) ?: CardTone.Working.takeIf { isWorking(thread) }

    fun isWorking(thread: ThreadShell): Boolean {
        val status = runStatus(thread)
        if (status == "running" && thread.blockedOnThreadWait == true) return false
        return status == "preparing" || status in ACTIVE
    }

    /** A finished run the user has not opened since. A thread never opened has nothing to mark. */
    fun hasUnseenCompletion(thread: ThreadShell): Boolean {
        if (thread.latestRunId == null) return false
        if (thread.status == "interrupted" || thread.status == "cancelled") return false
        if (thread.latestRunQuiet == true) return false
        val completedAt = parse(completedAt(thread)) ?: return false
        if (thread.lastVisitedAt.isNullOrEmpty()) return false
        val visitedAt = parse(thread.lastVisitedAt) ?: return true
        return completedAt.isAfter(visitedAt)
    }

    fun isSnoozed(thread: ThreadShell, now: Instant): Boolean {
        val wakeAt = parse(thread.snoozedUntil) ?: return false
        if (!wakeAt.isAfter(now)) return false
        return !raisedHandWhileSnoozed(thread)
    }

    /** When the next snoozed thread comes back by itself, or null when none will. */
    fun nextWake(threads: List<ThreadShell>, now: Instant): Instant? =
        threads.filter { !it.isPutAway && isSnoozed(it, now) }.mapNotNull { parse(it.snoozedUntil) }.minOrNull()

    // An approval, a question asked after the snooze, a waiting guest or a new failure wakes a thread early.
    private fun raisedHandWhileSnoozed(thread: ThreadShell): Boolean {
        val request = thread.pendingRuntimeRequest
        if (request != null && request.kind != "user_input") return true
        if (request != null) {
            val askedAt = parse(request.createdAt)
            val snoozedAt = parse(thread.snoozedAt)
            if (askedAt == null || snoozedAt == null || askedAt.isAfter(snoozedAt)) return true
        }
        if ((thread.pendingGuestMessageCount ?: 0) > 0) return true
        if (runStatus(thread) != "failed") return false
        return thread.snoozedAt == null || isNewer(failedAt(thread), thread.snoozedAt)
    }

    private fun runStatus(thread: ThreadShell): String = thread.activityRunStatus ?: thread.status

    private fun completedAt(thread: ThreadShell): String? = thread.latestRunCompletedAt
        ?: thread.updatedAt.takeIf { thread.status == "idle" || thread.status in TERMINAL }

    private fun failedAt(thread: ThreadShell): String? =
        completedAt(thread) ?: thread.latestRunStartedAt ?: thread.latestRunRequestedAt

    // Missing or unreadable times count as newer, so a doubtful card stays visible.
    private fun isNewer(time: String?, than: String?): Boolean {
        val a = parse(time) ?: return true
        val b = parse(than) ?: return true
        return a.isAfter(b)
    }

    private fun parse(time: String?): Instant? =
        time?.takeIf { it.isNotEmpty() }?.let { runCatching { Instant.parse(it) }.getOrNull() }
}
