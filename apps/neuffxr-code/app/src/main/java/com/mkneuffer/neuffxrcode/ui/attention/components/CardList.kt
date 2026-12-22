package com.mkneuffer.neuffxrcode.ui.attention.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mkneuffer.neuffxrcode.R
import com.mkneuffer.neuffxrcode.data.demo.DemoScenario
import com.mkneuffer.neuffxrcode.domain.usecase.AttentionCard
import com.mkneuffer.neuffxrcode.domain.usecase.AttentionState
import com.mkneuffer.neuffxrcode.domain.usecase.CardTone
import com.mkneuffer.neuffxrcode.ui.attention.Event
import com.mkneuffer.neuffxrcode.ui.theme.BrandColors
import com.mkneuffer.neuffxrcode.ui.theme.HoverLift
import com.mkneuffer.neuffxrcode.ui.theme.PillShape
import com.mkneuffer.neuffxrcode.ui.theme.plate
import com.mkneuffer.neuffxrcode.ui.theme.riseIn
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect

@Composable
fun CardList(state: AttentionState, onEvent: (Event) -> Unit, loading: String = stringResource(R.string.loading)) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when {
            !state.loaded -> Notice(loading)
            state.model.cards.isEmpty() -> Notice(stringResource(R.string.all_clear))
            else -> {
                var all by rememberSaveable { mutableStateOf(false) }
                val model = state.model
                val shown = if (all) model.cards + model.overflow else model.cards
                shown.forEachIndexed { index, card ->
                    key(card.threadId) {
                        CardRow(card, onClick = { onEvent(Event.Expand(card.threadId)) }, modifier = Modifier.riseIn(index))
                    }
                }
                if (model.moreCount > 0) MoreButton(model.moreCount, all, onToggle = { all = !all })
            }
        }
    }
}

/** Every thread, whatever its state. One with something to show opens in place; a quiet one opens its window. */
@Composable
fun ThreadList(
    state: AttentionState,
    onEvent: (Event) -> Unit,
    onOpenThread: (String) -> Unit,
    loading: String = stringResource(R.string.loading),
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when {
            !state.loaded -> Notice(loading)
            state.model.threads.isEmpty() -> Notice(stringResource(R.string.no_threads))
            else -> {
                // Grouped by project, in the order each project first appears, so what needs you stays on top.
                val groups = state.model.threads.groupBy { it.project }
                var index = 0
                groups.forEach { (project, rows) ->
                    if (project != null && groups.size > 1) {
                        Column(Modifier.padding(start = 8.dp, top = 8.dp)) {
                            Text(project, style = PicoTheme.typography.labelMedium, color = BrandColors.Steel)
                            // Demo projects say what they are; a real project's name is the user's own.
                            DemoScenario.PROJECT_BLURBS[project]?.let {
                                Text(it, style = PicoTheme.typography.bodyMedium, color = BrandColors.Body)
                            }
                        }
                    }
                    rows.forEach { row ->
                        key(row.threadId) {
                            val tone = row.tone
                            // Under a project heading the row need not repeat the project.
                            val byline = if (groups.size > 1) row.agent else row.byline
                            Box(Modifier.riseIn(index++)) {
                                if (tone == null) {
                                    QuietRow(row.title, byline, onClick = { onOpenThread(row.threadId) })
                                } else {
                                    ThreadRowShell(tone, row.title, byline, onClick = { onEvent(Event.Expand(row.threadId)) })
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Brings in the rows that did not fit, or puts them away again. */
@Composable
fun MoreButton(count: Int, all: Boolean, onToggle: () -> Unit) = AppButton(
    if (all) stringResource(R.string.show_fewer) else pluralStringResource(R.plurals.more_cards, count, count),
    onToggle,
    kind = ButtonKind.Quiet,
)

@Composable
private fun QuietRow(title: String, agent: String?, onClick: () -> Unit) {
    ThreadRowShell(null, title, agent, onClick)
}

@Composable
private fun Notice(text: String) {
    Text(text, style = PicoTheme.typography.bodyMedium, color = BrandColors.Steel, modifier = Modifier.padding(8.dp))
}

@Composable
fun CardRow(card: AttentionCard, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier) {
        ThreadRowShell(card.tone, card.title, card.byline, onClick)
    }
}

/** A thread as a row: a slim tone mark, its title and agent, and its status as a chip. */
@Composable
private fun ThreadRowShell(tone: CardTone?, title: String, agent: String?, onClick: () -> Unit) = HoverLift(
    onClick = onClick,
    modifier = Modifier.fillMaxWidth(),
    surface = Modifier.fillMaxWidth().heightIn(min = 80.dp).plate(RoundedCornerShape(20.dp)),
    padding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
    // A wide row grows less than a button, or its ends would cross its neighbours.
    grow = 1.015f,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            Modifier
                .size(width = 4.dp, height = 36.dp)
                .background(tone?.let(BrandColors::tone) ?: BrandColors.PlateRaised, PillShape),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = PicoTheme.typography.titleMedium,
                color = BrandColors.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (agent != null) Text(agent, style = PicoTheme.typography.bodyMedium, color = BrandColors.Steel, maxLines = 1)
        }
        if (tone != null) {
            ToneChip(tone)
        } else {
            Text(stringResource(R.string.tone_idle), style = PicoTheme.typography.labelMedium, color = BrandColors.Steel)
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
