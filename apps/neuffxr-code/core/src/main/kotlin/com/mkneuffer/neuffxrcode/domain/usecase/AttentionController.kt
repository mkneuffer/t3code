package com.mkneuffer.neuffxrcode.domain.usecase

import com.mkneuffer.neuffxrcode.data.repository.AgentServer
import com.mkneuffer.neuffxrcode.domain.model.ThreadDetail
import com.mkneuffer.neuffxrcode.domain.model.ThreadShell
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant

data class ExpandedCard(
    val card: AttentionCard,
    val detail: CardDetail,
    val busy: Boolean = false,
    val error: String? = null,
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
     * HUD behaviour: a thread that starts asking for the user opens by itself. Closing it with
     * [back] keeps it closed until it asks for something new.
     */
    private val autoExpand: Boolean = false,
) {
    private data class Action(val busy: Boolean = false, val error: String? = null)

    private val threads = MutableStateFlow<List<ThreadShell>?>(null)
    private val expandedId = MutableStateFlow<String?>(null)
    private val action = MutableStateFlow(Action())

    /** Calls for attention that were already shown or put away, so they do not open again. */
    private val offered = HashSet<String>()
    private var firstList = true

    private val detail = expandedId.flatMapLatest { id ->
        if (id == null) flowOf(null)
        else server.thread(id).map<ThreadDetail, ThreadDetail?> { it }.onStart { emit(null) }.catch { emit(null) }
    }

    val state: StateFlow<AttentionState> = combine(threads, expandedId, detail, action) { list, id, detail, action ->
        val shells = list.orEmpty()
        val thread = shells.firstOrNull { it.id == id }
        val tone = thread?.let(AttentionRules::status)
        AttentionState(
            loaded = list != null,
            model = AttentionRules.build(shells, now()),
            expanded = if (thread == null || tone == null) null else {
                val card = AttentionCard(thread.id, thread.title, thread.providerInstanceId, tone)
                val matching = detail?.takeIf { it.threadId == thread.id }
                ExpandedCard(card, CardDetails.build(card, thread, matching), action.busy, action.error)
            },
        )
    }.stateIn(scope, SharingStarted.Eagerly, AttentionState())

    init {
        scope.launch {
            server.threads().collect { list ->
                threads.value = list
                // A card answered somewhere else closes here too, and its detail stream with it.
                val open = expandedId.value
                if (open != null && list.firstOrNull { it.id == open }?.let(AttentionRules::status) == null) back()
                if (autoExpand) offerNext(list)
                firstList = false
            }
        }
    }

    private fun offerNext(list: List<ThreadShell>) {
        val asking = AttentionRules.build(list, now()).cards
        val keys = asking.associateWith { card -> offerKey(card, list.first { it.id == card.threadId }) }
        offered.retainAll(keys.values.toSet())
        // Results that were already waiting when the HUD opened are status, not news.
        if (firstList) {
            keys.filterKeys { it.tone == CardTone.Done || it.tone == CardTone.Failed }.values.forEach(offered::add)
        }
        if (expandedId.value != null || action.value.busy) return
        val next = asking.firstOrNull { keys.getValue(it) !in offered } ?: return
        offered += keys.getValue(next)
        expand(next.threadId)
    }

    // A new request or a new run on the same thread is a new call for attention.
    private fun offerKey(card: AttentionCard, thread: ThreadShell): String =
        listOf(card.threadId, card.tone.name, thread.pendingRuntimeRequest?.id ?: thread.latestRunId.orEmpty()).joinToString("|")

    fun expand(threadId: String) {
        action.value = Action()
        expandedId.value = threadId
    }

    fun back() {
        expandedId.value = null
        action.value = Action()
    }

    fun approve() = respond(approve = true)

    fun deny() = respond(approve = false)

    fun choose(index: Int) = act { open ->
        val ask = open.detail as? CardDetail.Ask ?: return@act false
        val choice = ask.choices.getOrNull(index) ?: return@act false
        server.answerQuestion(open.card.threadId, ask.requestId, ask.questionId ?: return@act false, choice.answer)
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
                    back()
                    // The answer is in; bring up whatever else is asking.
                    if (autoExpand) threads.value?.let(::offerNext)
                } else {
                    action.update { it.copy(busy = false) }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                action.value = Action(error = VoiceDrafts.SEND_FAILED)
            }
        }
    }
}
