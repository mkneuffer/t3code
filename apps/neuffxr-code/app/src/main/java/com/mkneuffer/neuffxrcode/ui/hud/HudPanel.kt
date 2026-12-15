package com.mkneuffer.neuffxrcode.ui.hud

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mkneuffer.neuffxrcode.R
import com.mkneuffer.neuffxrcode.ui.attention.AttentionUiState
import com.mkneuffer.neuffxrcode.ui.attention.Event
import com.mkneuffer.neuffxrcode.ui.attention.components.CardDetailPanel
import com.mkneuffer.neuffxrcode.ui.attention.components.CardList
import com.mkneuffer.neuffxrcode.ui.theme.BrandColors
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text

/**
 * The HUD's content. Hidden, it is one small pill; shown, the cards, or the open card.
 * It is stateless apart from the hide toggle, which is purely a matter of what is drawn.
 */
@Composable
fun HudPanel(state: AttentionUiState, onEvent: (Event) -> Unit, onExit: () -> Unit) {
    var hidden by remember { mutableStateOf(false) }
    val waiting = state.attention.model.cards.size + state.attention.model.moreCount

    if (hidden) {
        Button(onClick = { hidden = false }) {
            Text(pluralStringResource(R.plurals.hud_show, waiting, waiting))
        }
        return
    }

    Column(
        modifier = Modifier
            .width(480.dp)
            .clip(RoundedCornerShape(32.dp))
            .background(BrandColors.Window)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val working = state.attention.model.workingCount
            Text(
                text = if (working > 0) pluralStringResource(R.plurals.agents_working, working, working)
                else stringResource(R.string.app_name),
                style = PicoTheme.typography.bodyMedium,
                color = BrandColors.Steel,
            )
            Spacer(Modifier.weight(1f))
            Button(onClick = { hidden = true }) { Text(stringResource(R.string.hud_hide)) }
            Button(onClick = onExit) { Text(stringResource(R.string.hud_exit)) }
        }
        val expanded = state.attention.expanded
        if (expanded != null) {
            CardDetailPanel(expanded, onEvent)
        } else {
            CardList(state.attention, onEvent)
        }
    }
}
