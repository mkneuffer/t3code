package com.mkneuffer.neuffxrcode.ui.attention

import com.mkneuffer.neuffxrcode.data.live.ConnectionState
import com.mkneuffer.neuffxrcode.domain.usecase.AttentionState
import com.mkneuffer.neuffxrcode.domain.usecase.TourState

data class AttentionUiState(
    val attention: AttentionState = AttentionState(),
    val connection: ConnectionState = ConnectionState.Demo,
    /** False on first launch, until the user picks a way in. */
    val welcomed: Boolean = true,
    /** The guided demo, or null when the app is on a real server. */
    val tour: TourState? = null,
    /** The server whose session ended by itself, which is why the demo is showing. */
    val ended: String? = null,
) {
    /** What is on screen may be old, and nothing can be sent until the connection is back. */
    val reconnecting: Boolean get() = connection is ConnectionState.Reconnecting
}

sealed interface Event {
    /** The notice about an ended session has been read. */
    data object DismissEnded : Event
    data class Expand(val threadId: String) : Event
    data object Back : Event
    data object Approve : Event
    data object Deny : Event
    data class Choose(val index: Int) : Event
    data object Dismiss : Event

    /** Start a spoken reply, or start it over. */
    data object Speak : Event
    data object StopSpeaking : Event
    data object CancelVoice : Event
    data object SendVoice : Event
}
