package com.mkneuffer.neuffxrcode.ui.attention.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mkneuffer.neuffxrcode.R
import com.mkneuffer.neuffxrcode.domain.usecase.AttentionCard
import com.mkneuffer.neuffxrcode.domain.usecase.AttentionState
import com.mkneuffer.neuffxrcode.domain.usecase.CardTone
import com.mkneuffer.neuffxrcode.ui.attention.Event
import com.mkneuffer.neuffxrcode.ui.theme.BrandColors
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text

@Composable
fun CardList(state: AttentionState, onEvent: (Event) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when {
            !state.loaded -> Notice(stringResource(R.string.loading))
            state.model.cards.isEmpty() -> Notice(stringResource(R.string.all_clear))
            else -> state.model.cards.forEach { card ->
                CardRow(card, onClick = { onEvent(Event.Expand(card.threadId)) })
            }
        }
        val more = state.model.moreCount
        if (more > 0) Notice(pluralStringResource(R.plurals.more_cards, more, more))
    }
}

/** Every thread, whatever its state. Only a thread with something to show opens. */
@Composable
fun ThreadList(state: AttentionState, onEvent: (Event) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when {
            !state.loaded -> Notice(stringResource(R.string.loading))
            state.model.threads.isEmpty() -> Notice(stringResource(R.string.no_threads))
            else -> state.model.threads.forEach { row ->
                val tone = row.tone
                if (tone == null) {
                    QuietRow(row.title, listOfNotNull(stringResource(R.string.tone_idle), row.agent).joinToString("  ·  "))
                } else {
                    CardRow(
                        AttentionCard(row.threadId, row.title, row.agent, tone),
                        onClick = { onEvent(Event.Expand(row.threadId)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun QuietRow(title: String, status: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 88.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(BrandColors.Plate)
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.size(14.dp).background(BrandColors.PlateRaised, CircleShape))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = PicoTheme.typography.titleMedium, color = BrandColors.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(status, style = PicoTheme.typography.bodyMedium, color = BrandColors.Steel)
        }
    }
}

@Composable
private fun Notice(text: String) {
    Text(text, style = PicoTheme.typography.bodyMedium, color = BrandColors.Steel, modifier = Modifier.padding(8.dp))
}

@Composable
fun CardRow(card: AttentionCard, onClick: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 88.dp)
            .clip(shape)
            .background(BrandColors.Plate)
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.size(14.dp).background(BrandColors.tone(card.tone), CircleShape))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = card.title,
                style = PicoTheme.typography.titleMedium,
                color = BrandColors.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOfNotNull(toneLabel(card.tone), card.agent).joinToString("  ·  "),
                style = PicoTheme.typography.bodyMedium,
                color = BrandColors.tone(card.tone),
            )
        }
    }
}

@Composable
fun toneLabel(tone: CardTone): String = stringResource(
    when (tone) {
        CardTone.Approval -> R.string.tone_approval
        CardTone.Question -> R.string.tone_question
        CardTone.Failed -> R.string.tone_failed
        CardTone.Done -> R.string.tone_done
        CardTone.Working -> R.string.tone_working
    },
)
