package com.mkneuffer.neuffxrcode.ui.attention

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mkneuffer.neuffxrcode.ui.attention.components.AttentionHeader
import com.mkneuffer.neuffxrcode.ui.attention.components.CardDetailPanel
import com.mkneuffer.neuffxrcode.ui.attention.components.CardList

@Composable
fun AttentionScreen() {
    val viewModel: AttentionViewModel = viewModel(factory = AttentionViewModel.Factory)
    val state by viewModel.state.collectAsStateWithLifecycle()
    AttentionContent(state, viewModel::onEvent)
}

@Composable
fun AttentionContent(state: AttentionUiState, onEvent: (Event) -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        AttentionHeader(state)
        val expanded = state.attention.expanded
        if (expanded != null) {
            CardDetailPanel(expanded, onEvent)
        } else {
            CardList(state.attention, onEvent)
        }
    }
}
