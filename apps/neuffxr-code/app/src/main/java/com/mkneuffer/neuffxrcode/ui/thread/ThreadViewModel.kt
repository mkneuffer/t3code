package com.mkneuffer.neuffxrcode.ui.thread

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mkneuffer.neuffxrcode.data.repository.AgentServer
import com.mkneuffer.neuffxrcode.domain.model.Question
import com.mkneuffer.neuffxrcode.domain.model.ThreadDetail
import com.mkneuffer.neuffxrcode.domain.model.ThreadShell
import com.mkneuffer.neuffxrcode.domain.usecase.AnswerDraft
import com.mkneuffer.neuffxrcode.domain.usecase.asMessage
import com.mkneuffer.neuffxrcode.domain.usecase.ThreadView
import com.mkneuffer.neuffxrcode.domain.usecase.TourEvent
import com.mkneuffer.neuffxrcode.domain.usecase.ThreadViews
import com.mkneuffer.neuffxrcode.platform.ServerConnection
import com.mkneuffer.neuffxrcode.platform.SpatialApplication
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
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
    val failed: Boolean = false,
) {
    /** The answers so far, dropped once the thread asks something else. */
    fun draftFor(requestId: String): AnswerDraft = if (draftFor == requestId) draft else AnswerDraft()
}

/** One thread for one window. It listens to the thread only while a window is showing it. */
class ThreadViewModel(private val connection: ServerConnection, private val threadId: String) : ViewModel() {
    /** Where a changed model file can be loaded from, or null when it cannot be shown. */
    fun modelUri(fileName: String): String? = connection.modelUri(fileName)

    private val detail = connection.server.thread(threadId)
        .map<ThreadDetail, ThreadDetail?> { it }
        .onStart { emit(null) }
        .catch { emit(null) }

    private var shell: ThreadShell? = null

    init {
        connection.tourEvent(TourEvent.ThreadOpened(threadId))
    }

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

    private val _composer = MutableStateFlow(ComposerState())
    val composer: StateFlow<ComposerState> = _composer.asStateFlow()

    fun respond(approve: Boolean) {
        val request = state.value?.approval ?: return
        send { respondToApproval(threadId, request.requestId, approve) }
    }

    fun choose(question: Question, value: String) = editDraft { it.toggle(question, value) }

    fun typeAnswer(question: Question, text: String) = editDraft { it.type(question, text) }

    fun sendAnswers() {
        val ask = state.value?.ask ?: return
        val answers = _composer.value.draftFor(ask.requestId).answers(ask.questions) ?: return
        if (ask.byMessage) {
            val thread = shell ?: return
            send { sendMessage(thread, answers.asMessage(ask.questions)) }
        } else {
            send { answerQuestions(threadId, ask.requestId, answers) }
        }
    }

    fun onReply(text: String) = _composer.update { it.copy(reply = text, failed = false) }

    fun sendReply() {
        val thread = shell ?: return
        val text = _composer.value.reply.trim()
        if (text.isEmpty()) return
        send(clearReply = true) { sendMessage(thread, text) }
    }

    private fun editDraft(change: (AnswerDraft) -> AnswerDraft) {
        val requestId = state.value?.ask?.requestId ?: return
        _composer.update { it.copy(draft = change(it.draftFor(requestId)), draftFor = requestId, failed = false) }
    }

    private fun send(clearReply: Boolean = false, action: suspend AgentServer.() -> Unit) {
        if (_composer.value.sending) return
        _composer.update { it.copy(sending = true, failed = false) }
        viewModelScope.launch {
            val ok = try {
                connection.server.action()
                true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            _composer.update { it.copy(sending = false, failed = !ok, reply = if (ok && clearReply) "" else it.reply) }
        }
    }

    companion object {
        fun factory(threadId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer { ThreadViewModel((this[APPLICATION_KEY] as SpatialApplication).connection, threadId) }
        }
    }
}
