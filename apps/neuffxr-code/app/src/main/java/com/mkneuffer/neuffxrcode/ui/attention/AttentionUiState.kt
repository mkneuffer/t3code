package com.mkneuffer.neuffxrcode.ui.attention

import com.mkneuffer.neuffxrcode.domain.usecase.AttentionState

data class AttentionUiState(
    val attention: AttentionState = AttentionState(),
    val isDemo: Boolean = true,
)

sealed interface Event {
    data class Expand(val threadId: String) : Event
    data object Back : Event
    data object Approve : Event
    data object Deny : Event
    data class Choose(val index: Int) : Event
    data object Dismiss : Event
}
