package com.mkneuffer.neuffxrcode.ui.hud

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mkneuffer.neuffxrcode.R
import com.mkneuffer.neuffxrcode.domain.usecase.AttentionCard
import com.mkneuffer.neuffxrcode.domain.usecase.ExpandedCard
import com.mkneuffer.neuffxrcode.ui.attention.AttentionUiState
import com.mkneuffer.neuffxrcode.ui.attention.Event
import com.mkneuffer.neuffxrcode.ui.attention.components.CardDetailPanel
import com.mkneuffer.neuffxrcode.ui.attention.components.toneLabel
import com.mkneuffer.neuffxrcode.ui.theme.BrandColors
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text

private const val OPEN_MS = 220

val HUD_FRAME_WIDTH = 420.dp

/** The tallest the panel gets. A long reply scrolls inside HUD_BODY_MAX so the card still fits. */
val HUD_FRAME_HEIGHT = 480.dp
private val HUD_BODY_MAX = 200.dp
private const val FADE_OUT_MS = 90

/**
 * The HUD. Passive by default: one slim line per thread that is busy or waiting, nothing more.
 * A thread that starts asking for the user opens by itself (the view model decides that), and
 * any line can be opened by hand. Hidden, it is a single pill.
 */
@Composable
fun HudPanel(state: AttentionUiState, onEvent: (Event) -> Unit, onOpenApp: () -> Unit) {
    var hidden by remember { mutableStateOf(false) }
    val model = state.attention.model
    // The closing card keeps drawing its last content while it fades out.
    val lastOpen = remember { arrayOfNulls<ExpandedCard>(1) }
    state.attention.expanded?.let { lastOpen[0] = it }
    // Something asking for the user brings the HUD back from hidden.
    val openId = state.attention.expanded?.card?.threadId

    AnimatedContent(
        targetState = if (hidden && openId == null) HIDDEN else openId,
        transitionSpec = {
            (fadeIn(tween(OPEN_MS, delayMillis = FADE_OUT_MS)) togetherWith fadeOut(tween(FADE_OUT_MS)))
                .using(SizeTransform(clip = false) { _, _ -> tween(OPEN_MS) })
        },
        label = "hud",
    ) { target ->
        when (target) {
            HIDDEN -> Button(onClick = { hidden = false }) {
                val asking = model.askingCount
                Text(
                    when {
                        asking > 0 -> pluralStringResource(R.plurals.hud_show, asking, asking)
                        model.workingCount > 0 ->
                            pluralStringResource(R.plurals.agents_working, model.workingCount, model.workingCount)
                        else -> stringResource(R.string.hud_all_clear)
                    },
                )
            }
            null -> HudShell {
                val rows = model.statusRows()
                val more = model.statusMoreCount()
                if (rows.isEmpty()) {
                    Text(stringResource(R.string.hud_all_clear), style = PicoTheme.typography.bodyMedium, color = BrandColors.Steel)
                }
                rows.forEach { row -> StatusLine(row, onClick = { onEvent(Event.Expand(row.threadId)) }) }
                if (more > 0) {
                    Text(
                        pluralStringResource(R.plurals.more_cards, more, more),
                        style = PicoTheme.typography.bodyMedium,
                        color = BrandColors.Steel,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { hidden = true }) { Text(stringResource(R.string.hud_hide)) }
                    Button(onClick = onOpenApp) { Text(stringResource(R.string.hud_open_app)) }
                }
            }
            else -> HudShell {
                (state.attention.expanded ?: lastOpen[0])?.let { CardDetailPanel(it, onEvent, bodyMaxHeight = HUD_BODY_MAX) }
            }
        }
    }
}

private const val HIDDEN = "\u0000hidden"

@Composable
private fun HudShell(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .width(HUD_FRAME_WIDTH)
            .clip(RoundedCornerShape(28.dp))
            .background(BrandColors.Window)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) { content() }
}

/** One thread, one line: a tone dot, its title, its status. Tall enough to pinch. */
@Composable
private fun StatusLine(row: AttentionCard, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(BrandColors.Plate)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(10.dp).background(BrandColors.tone(row.tone), CircleShape))
        Text(
            text = row.title,
            style = PicoTheme.typography.bodyMedium,
            color = BrandColors.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(toneLabel(row.tone), style = PicoTheme.typography.labelMedium, color = BrandColors.tone(row.tone))
    }
}
