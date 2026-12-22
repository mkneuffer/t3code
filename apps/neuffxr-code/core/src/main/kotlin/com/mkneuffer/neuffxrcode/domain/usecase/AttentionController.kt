package com.mkneuffer.neuffxrcode.domain.usecase

import com.mkneuffer.neuffxrcode.data.protocol.RpcNoAnswer
import com.mkneuffer.neuffxrcode.data.repository.AgentServer
import com.mkneuffer.neuffxrcode.domain.model.ThreadDetail
import com.mkneuffer.neuffxrcode.domain.model.ThreadShell
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant

data class ExpandedCard(
    val card: AttentionCard,
    val detail: CardDetail,
    val busy: Boolean = false,
    val error: String? = null,
    /** Whether a spoken reply can be sent from this card. */
    val canSpeak: Boolean = false,
    val voice: VoiceDraft = VoiceDraft.Idle,
    /** On the HUD, a thread that started asking while this one was being read. It waits its turn. */
    val alsoAsking: AttentionCard? = null,
)

data class AttentionState(
    /** False until the first thread list arrives. */
    val loaded: Boolean = false,
    val model: AttentionModel = AttentionModel(),
    val expanded: ExpandedCard? = null,
)

/**
 * The attention queue's state and actions, free of any UI toolkit. It listens to the thread
 * list always, and to one thread's detail only while that thread's card is open.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AttentionController(
    private val server: AgentServer,
    private val scope: CoroutineScope,
    private val now: () -> Instant = Instant::now,
    /**
     * HUD behaviour: a thread that stops for an approval or an answer opens by itself. Closing it
     * with [back] keeps it closed until it asks for something new. Results never open themselves.
     */
    private val autoExpand: Boolean = false,
    /** Null where speech is not available; cards then offer no Speak. */
    dictation: Dictation? = null,
) {
    private data class Action(val busy: Boolean = false, val error: String? = null)

    private val threads = MutableStateFlow<List<ThreadShell>?>(null)
    /** Moves when a snoozed thread comes back, which changes the queue although the list is the same. */
    private val woken = MutableStateFlow(0)
    private val expandedId = MutableStateFlow<String?>(null)
    private val action = MutableStateFlow(Action())
    private val spoken = dictation?.let { SpokenReply(it, scope) { action.value = Action(error = VoiceDrafts.MIC_FAILED) } }
    private val voice: StateFlow<VoiceDraft> = spoken?.draft ?: MutableStateFlow(VoiceDraft.Idle)

    /** Calls for attention that were already shown or put away, so they do not open again. */
    private val offered = HashSet<String>()

    private val detail = expandedId.flatMapLatest { id ->
        if (id == null) flowOf(null)
        else server.thread(id).map<ThreadDetail, ThreadDetail?> { it }.onStart { emit(null) }.catch { emit(null) }
    }

    val state: StateFlow<AttentionState> = combine(combine(threads, woken) { list, _ -> list }, expandedId, detail, action, voice) { list, id, detail, action, voice ->
        val shells = list.orEmpty()
        val thread = shells.firstOrNull { it.id == id }
        val tone = thread?.let(AttentionRules::status)
        val model = AttentionRules.build(shells, now())
        AttentionState(
            loaded = list != null,
            model = model,
            expanded = if (thread == null || tone == null) null else {
                val card = AttentionCard(thread.id, thread.title, thread.providerInstanceId, tone, thread.projectTitle)
                val matching = detail?.takeIf { it.threadId == thread.id }
                val built = CardDetails.build(card, thread, matching)
                val alsoAsking = if (autoExpand && !tone.asks) model.cards.firstOrNull { it.tone.asks && it.threadId != id } else null
                ExpandedCard(card, built, action.busy, action.error, spoken != null && canSpeak(built), voice, alsoAsking)
            },
        )
    }.stateIn(scope, SharingStarted.Eagerly, AttentionState())

    init {
        scope.launch {
            server.threads().collect { list ->
                val before = threads.value
                threads.value = list
                // A card answered somewhere else closes here too, and its detail stream with it.
                // An answer being sent from here closes its own card once it is through.
                val open = expandedId.value
                if (open != null) {
                    val tone = list.firstOrNull { it.id == open }?.let(AttentionRules::status)
                    val asked = before?.firstOrNull { it.id == open }?.let(AttentionRules::status)?.asks == true
                    val sending = action.value.busy || voice.value is VoiceDraft.Sending
                    if (tone == null || (asked && !tone.asks && !sending)) back()
                }
                if (autoExpand) offerNext(list)
            }
        }
        scope.launch { threads.collectLatest { list -> list?.let { wakeSnoozed(it) } } }
    }

    private suspend fun wakeSnoozed(list: List<ThreadShell>) {
        while (true) {
            val at = AttentionRules.nextWake(list, now()) ?: return
            delay(Duration.between(now(), at).toMillis().coerceAtLeast(0) + 1)
            woken.update { it + 1 }
            if (autoExpand) offerNext(list)
        }
    }

    private fun offerNext(list: List<ThreadShell>) {
        val asking = AttentionRules.build(list, now()).let { it.cards + it.overflow }.filter { it.tone.asks }
        val keys = asking.associateWith { card -> offerKey(card.threadId, card.tone, list.first { it.id == card.threadId }) }
        offered.retainAll(keys.values.toSet())
        if (expandedId.value != null || action.value.busy) return
        val next = asking.firstOrNull { keys.getValue(it) !in offered } ?: return
        expand(next.threadId)
    }

    // A new request or a new run on the same thread is a new call for attention.
    private fun offerKey(threadId: String, tone: CardTone, thread: ThreadShell): String =
        listOf(threadId, tone.name, thread.pendingRuntimeRequest?.id ?: thread.latestRunId.orEmpty()).joinToString("|")

    fun expand(threadId: String) {
        cancelVoice()
        // An answer still on its way keeps the buttons off everywhere, or a second one could follow it.
        action.update { Action(busy = it.busy) }
        // Opened by hand counts as shown, or it would open again right after being put away.
        if (autoExpand) threads.value?.firstOrNull { it.id == threadId }?.let { thread ->
            AttentionRules.status(thread)?.takeIf { it.asks }?.let { offered += offerKey(threadId, it, thread) }
        }
        expandedId.value = threadId
    }

    fun back() {
        cancelVoice()
        expandedId.value = null
        action.update { Action(busy = it.busy) }
        // Something may have started asking while this card was open.
        if (autoExpand) threads.value?.let(::offerNext)
    }

    // A question takes the words as its answer; a finished or failed thread takes them as a new message.
    private fun canSpeak(detail: CardDetail): Boolean =
        (detail is CardDetail.Ask && detail.canSpeak && (detail.byMessage || detail.questionId != null)) || detail is CardDetail.Result

    /** Starts a spoken reply, or starts it over from a transcript. */
    fun speak() {
        if (state.value.expanded?.canSpeak != true) return
        action.update { Action(busy = it.busy) }
        spoken?.start()
    }

    fun stopSpeaking() {
        spoken?.stop()
    }

    fun cancelVoice() {
        spoken?.cancel()
    }

    fun sendVoice() {
        val open = state.value.expanded ?: return
        val ready = voice.value as? VoiceDraft.Ready ?: return
        val thread = threads.value?.firstOrNull { it.id == open.card.threadId } ?: return
        spoken?.on(VoiceEvent.Send)
        scope.launch {
            try {
                val detail = open.detail
                if (detail is CardDetail.Ask && !detail.byMessage) {
                    server.answerQuestion(thread.id, detail.requestId, detail.questionId!!, ready.text)
                } else {
                    server.sendMessage(thread, ready.text)
                }
                spoken?.on(VoiceEvent.Sent)
                // As in act: another card may be open by now.
                if (expandedId.value == open.card.threadId) back()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                spoken?.on(VoiceEvent.SendFailed(sendProblem(error)))
            }
        }
    }

    fun approve() = respond(approve = true)

    fun deny() = respond(approve = false)

    fun choose(index: Int) = act { open ->
        val ask = open.detail as? CardDetail.Ask ?: return@act false
        val choice = ask.choices.getOrNull(index) ?: return@act false
        if (ask.byMessage) {
            val thread = threads.value?.firstOrNull { it.id == open.card.threadId } ?: return@act false
            server.sendMessage(thread, choice.answer)
        } else {
            server.answerQuestion(open.card.threadId, ask.requestId, ask.questionId ?: return@act false, choice.answer)
        }
        true
    }

    /** Marks a finished or failed thread as seen, which takes its card down. */
    fun dismiss() = act { open ->
        if (open.detail !is CardDetail.Result) return@act false
        server.markVisited(open.card.threadId)
        true
    }

    private fun respond(approve: Boolean) = act { open ->
        val approval = open.detail as? CardDetail.Approval ?: return@act false
        if (!approval.canRespond) return@act false
        server.respondToApproval(open.card.threadId, approval.requestId, approve)
        true
    }

    private fun act(block: suspend (ExpandedCard) -> Boolean) {
        val open = state.value.expanded ?: return
        if (action.value.busy) return
        action.value = Action(busy = true)
        scope.launch {
            try {
                val sent = block(open)
                if (sent) {
                    // Another card may have been opened while this answer was on its way.
                    action.value = Action()
                    if (expandedId.value == open.card.threadId) back()
                } else {
                    action.update { it.copy(busy = false) }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                action.value = Action(error = sendProblem(error).takeIf { expandedId.value == open.card.threadId })
            }
        }
    }
}

/** What to tell the user when a send did not go through, or may not have. */
fun sendProblem(error: Exception): String = if (error is RpcNoAnswer) VoiceDrafts.NO_ANSWER else VoiceDrafts.SEND_FAILED
