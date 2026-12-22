package com.mkneuffer.neuffxrcode.ui.thread

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mkneuffer.neuffxrcode.data.live.ConnectionState
import com.mkneuffer.neuffxrcode.data.repository.AgentServer
import com.mkneuffer.neuffxrcode.domain.model.Question
import com.mkneuffer.neuffxrcode.domain.model.ThreadDetail
import com.mkneuffer.neuffxrcode.domain.model.ThreadShell
import com.mkneuffer.neuffxrcode.domain.usecase.AnswerDraft
import com.mkneuffer.neuffxrcode.domain.usecase.CardTone
import com.mkneuffer.neuffxrcode.domain.usecase.Dictation
import com.mkneuffer.neuffxrcode.domain.usecase.SpokenReply
import com.mkneuffer.neuffxrcode.domain.usecase.VoiceDraft
import com.mkneuffer.neuffxrcode.domain.usecase.VoiceDrafts
import com.mkneuffer.neuffxrcode.domain.usecase.asMessage
import com.mkneuffer.neuffxrcode.domain.usecase.sendProblem
import com.mkneuffer.neuffxrcode.domain.usecase.ThreadView
import com.mkneuffer.neuffxrcode.domain.usecase.TourEvent
import com.mkneuffer.neuffxrcode.domain.usecase.ThreadViews
import com.mkneuffer.neuffxrcode.platform.ServerConnection
import com.mkneuffer.neuffxrcode.platform.SpatialApplication
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the user is writing in a thread window. [draftFor] is the request the answers belong to. */
data class ComposerState(
    val draft: AnswerDraft = AnswerDraft(),
    val draftFor: String? = null,
    val reply: String = "",
    val sending: Boolean = false,
    /** One of [VoiceDrafts]' problems, or null. */
    val problem: String? = null,
    /** The connection is down: words are kept, but nothing can be sent. */
    val reconnecting: Boolean = false,
    /** A reply being spoken. Its words land in [reply], where they can be corrected before sending. */
    val voice: VoiceDraft = VoiceDraft.Idle,
    val canSpeak: Boolean = false,
    /** The request last answered from here. It stays on screen until the server's next update clears it. */
    val answered: String? = null,
) {
    val canSend: Boolean get() = !sending && !reconnecting

    fun canAnswer(requestId: String): Boolean = canSend && answered != requestId

    /** The answers so far, dropped once the thread asks something else. */
    fun draftFor(requestId: String): AnswerDraft = if (draftFor == requestId) draft else AnswerDraft()
}

/** One thread for one window. It listens to the thread only while a window is showing it. */
class ThreadViewModel(
    private val connection: ServerConnection,
    private val threadId: String,
    dictation: Dictation? = null,
) : ViewModel() {
    /** Where a changed model file can be loaded from, or null when it cannot be shown. */
    fun modelUri(fileName: String): String? = connection.modelUri(fileName)

    private val detail = connection.server.thread(threadId)
        .map<ThreadDetail, ThreadDetail?> { it }
        .onStart { emit(null) }
        .catch { emit(null) }

    private var shell: ThreadShell? = null

    fun onModelOpened() = connection.tourEvent(TourEvent.ModelOpened)

    /** Null until the thread list has it, or once the thread is gone. */
    val state: StateFlow<ThreadView?> = combine(connection.server.threads(), detail) { threads, detail ->
        shell = threads.firstOrNull { it.id == threadId }
        shell?.let { ThreadViews.build(it, detail) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** True once the server's list has arrived without this thread: it was deleted, or the app changed servers. */
    val gone: StateFlow<Boolean> = connection.server.threads()
        .map { threads -> threads.none { it.id == threadId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _composer = MutableStateFlow(ComposerState(canSpeak = dictation != null))
    private val spoken = dictation?.let { SpokenReply(it, viewModelScope) { problem(VoiceDrafts.MIC_FAILED) } }

    val composer: StateFlow<ComposerState> = _composer.asStateFlow()

    init {
        connection.tourEvent(TourEvent.ThreadOpened(threadId))
        viewModelScope.launch {
            // Opening a finished thread reads it, as on the computer. Only what was there when it opened:
            // a window can stay up across the room, so a later result still asks to be seen.
            val opened = state.filterNotNull().first { it.loaded }
            if (!opened.unavailable && (opened.tone == CardTone.Done || opened.tone == CardTone.Failed)) {
                try {
                    connection.server.markVisited(threadId)
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    // Still listed as new; nothing is lost.
                }
            }
        }
        viewModelScope.launch {
            connection.state.collect { server -> _composer.update { it.copy(reconnecting = server is ConnectionState.Reconnecting) } }
        }
        viewModelScope.launch {
            spoken?.draft?.collect { voice ->
                _composer.update { it.copy(voice = voice) }
                if (voice !is VoiceDraft.Ready) return@collect
                _composer.update { it.copy(reply = listOf(it.reply.trim(), voice.text).filter(String::isNotEmpty).joinToString(" "), problem = null) }
                spoken.cancel()
            }
        }
    }

    fun speak() {
        problem(null)
        spoken?.start()
    }

    fun stopSpeaking() {
        spoken?.stop()
    }

    fun cancelVoice() {
        spoken?.cancel()
    }

    override fun onCleared() = cancelVoice()

    private fun problem(problem: String?) = _composer.update { it.copy(problem = problem) }

    fun respond(approve: Boolean) {
        val request = state.value?.approval ?: return
        if (!_composer.value.canAnswer(request.requestId)) return
        send(answering = request.requestId) { respondToApproval(threadId, request.requestId, approve) }
    }

    fun choose(question: Question, value: String) = editDraft { it.toggle(question, value) }

    fun typeAnswer(question: Question, text: String) = editDraft { it.type(question, text) }

    fun sendAnswers() {
        val ask = state.value?.ask ?: return
        if (!_composer.value.canAnswer(ask.requestId)) return
        val answers = _composer.value.draftFor(ask.requestId).answers(ask.questions) ?: return
        if (ask.byMessage) {
            val thread = shell ?: return
            send(answering = ask.requestId) { sendMessage(thread, answers.asMessage(ask.questions)) }
        } else {
            send(answering = ask.requestId) { answerQuestions(threadId, ask.requestId, answers) }
        }
    }

    fun onReply(text: String) = _composer.update { it.copy(reply = text, problem = null) }

    fun sendReply() {
        val thread = shell ?: return
        val text = _composer.value.reply.trim()
        if (text.isEmpty()) return
        send(clearReply = true) { sendMessage(thread, text) }
    }

    private fun editDraft(change: (AnswerDraft) -> AnswerDraft) {
        val requestId = state.value?.ask?.requestId ?: return
        _composer.update { it.copy(draft = change(it.draftFor(requestId)), draftFor = requestId, problem = null) }
    }

    private fun send(clearReply: Boolean = false, answering: String? = null, action: suspend AgentServer.() -> Unit) {
        if (!_composer.value.canSend) return
        _composer.update { it.copy(sending = true, problem = null) }
        viewModelScope.launch {
            val problem = try {
                connection.server.action()
                null
            } catch (e: CancellationException) {
                throw e
            } catch (error: Exception) {
                sendProblem(error)
            }
            _composer.update {
                it.copy(
                    sending = false,
                    problem = problem,
                    reply = if (problem == null && clearReply) "" else it.reply,
                    answered = if (problem == null && answering != null) answering else it.answered,
                )
            }
        }
    }

    companion object {
        fun factory(threadId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as SpatialApplication
                ThreadViewModel(app.connection, threadId, app.dictation)
            }
        }
    }
}
