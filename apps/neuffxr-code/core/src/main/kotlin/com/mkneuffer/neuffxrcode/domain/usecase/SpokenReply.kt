package com.mkneuffer.neuffxrcode.domain.usecase

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One spoken reply, from the first tap on Speak to its words. Cards and thread windows each have one. */
class SpokenReply(
    private val dictation: Dictation,
    private val scope: CoroutineScope,
    private val onMicFailed: () -> Unit,
) {
    private val _draft = MutableStateFlow<VoiceDraft>(VoiceDraft.Idle)
    val draft: StateFlow<VoiceDraft> = _draft.asStateFlow()

    private var starting: Job? = null
    private var recording: Dictation.Recording? = null

    /** Moves with every start and cancel, so an attempt that was given up cannot touch the next one. */
    @Volatile private var attempt = 0

    /** Starts listening, or starts over from a transcript. */
    fun start() {
        val before = _draft.value
        val next = VoiceDrafts.reduce(before, if (before is VoiceDraft.Ready) VoiceEvent.Redo else VoiceEvent.Start)
        if (next == before) return
        _draft.value = next
        val mine = ++attempt
        starting = scope.launch {
            try {
                recording = dictation.start(
                    onPartial = { heard -> if (mine == attempt) on(VoiceEvent.Partial(heard)) },
                    onTaken = { if (mine == attempt) cancel() },
                )
                on(VoiceEvent.MicOn)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _draft.value = VoiceDraft.Idle
                onMicFailed()
            }
        }
    }

    fun stop() {
        val recording = recording ?: return
        if (_draft.value !is VoiceDraft.Listening) return
        on(VoiceEvent.Stop)
        this.recording = null
        val mine = attempt
        scope.launch {
            val text = try {
                recording.stop()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                ""
            }
            if (mine == attempt) on(VoiceEvent.Transcript(text))
        }
    }

    /** Drops the words and lets go of the microphone, also while it is still being switched on. */
    fun cancel() {
        attempt += 1
        starting?.cancel()
        starting = null
        recording?.cancel()
        recording = null
        _draft.value = VoiceDraft.Idle
    }

    fun on(event: VoiceEvent) = _draft.update { VoiceDrafts.reduce(it, event) }
}
