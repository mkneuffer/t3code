package com.mkneuffer.neuffxrcode.domain.usecase

/** The voice reply on a card: speak, read the transcript, then send, redo or cancel. */
sealed interface VoiceDraft {
    data object Idle : VoiceDraft
    /** The microphone is being switched on; nothing is heard yet. */
    data object Starting : VoiceDraft
    data class Listening(val partial: String = "") : VoiceDraft
    data object Transcribing : VoiceDraft
    data class Ready(val text: String, val error: String? = null) : VoiceDraft
    data class Sending(val text: String) : VoiceDraft
}

sealed interface VoiceEvent {
    data object Start : VoiceEvent
    data object MicOn : VoiceEvent
    data class Partial(val text: String) : VoiceEvent
    data object Stop : VoiceEvent
    data class Transcript(val text: String) : VoiceEvent
    data object Redo : VoiceEvent
    data object Cancel : VoiceEvent
    data object Send : VoiceEvent
    data object Sent : VoiceEvent
    data class SendFailed(val error: String = VoiceDrafts.SEND_FAILED) : VoiceEvent
}

object VoiceDrafts {
    const val MIC_FAILED = "The microphone could not start."
    const val SEND_FAILED = "Could not send."

    /** Sent, but the server never said it arrived, so sending again might say it twice. */
    const val NO_ANSWER = "No answer from the server."

    /** Events that do not fit the current state are ignored, so a late callback cannot corrupt it. */
    fun reduce(state: VoiceDraft, event: VoiceEvent): VoiceDraft = when (event) {
        VoiceEvent.Cancel -> VoiceDraft.Idle
        VoiceEvent.Start -> if (state is VoiceDraft.Idle) VoiceDraft.Starting else state
        VoiceEvent.Redo -> if (state is VoiceDraft.Ready) VoiceDraft.Starting else state
        VoiceEvent.MicOn -> if (state is VoiceDraft.Starting) VoiceDraft.Listening() else state
        is VoiceEvent.Partial -> if (state is VoiceDraft.Listening || state is VoiceDraft.Starting) VoiceDraft.Listening(event.text) else state
        VoiceEvent.Stop -> if (state is VoiceDraft.Listening) VoiceDraft.Transcribing else state
        is VoiceEvent.Transcript -> when {
            state !is VoiceDraft.Listening && state !is VoiceDraft.Transcribing -> state
            event.text.isBlank() -> VoiceDraft.Idle
            else -> VoiceDraft.Ready(event.text.trim())
        }
        VoiceEvent.Send -> if (state is VoiceDraft.Ready) VoiceDraft.Sending(state.text) else state
        VoiceEvent.Sent -> if (state is VoiceDraft.Sending) VoiceDraft.Idle else state
        is VoiceEvent.SendFailed -> if (state is VoiceDraft.Sending) VoiceDraft.Ready(state.text, event.error) else state
    }
}
