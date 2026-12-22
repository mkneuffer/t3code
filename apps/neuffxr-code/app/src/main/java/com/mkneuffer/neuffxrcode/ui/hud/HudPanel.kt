package com.mkneuffer.neuffxrcode.ui.hud

import com.mkneuffer.neuffxrcode.ui.theme.shell
import com.mkneuffer.neuffxrcode.ui.theme.PillShape
import com.mkneuffer.neuffxrcode.ui.attention.components.ButtonKind
import com.mkneuffer.neuffxrcode.ui.attention.components.AppButton
import com.mkneuffer.neuffxrcode.domain.usecase.AttentionModel
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.mkneuffer.neuffxrcode.data.live.ConnectionState
import com.mkneuffer.neuffxrcode.domain.usecase.AttentionCard
import com.mkneuffer.neuffxrcode.domain.usecase.ExpandedCard
import com.mkneuffer.neuffxrcode.domain.usecase.TourEvent
import com.mkneuffer.neuffxrcode.ui.tour.TourStrip
import com.mkneuffer.neuffxrcode.ui.attention.AttentionUiState
import com.mkneuffer.neuffxrcode.ui.attention.Event
import com.mkneuffer.neuffxrcode.ui.attention.components.CardDetailPanel
import com.mkneuffer.neuffxrcode.ui.attention.components.MoreButton
import com.mkneuffer.neuffxrcode.ui.attention.components.toneLabel
import com.mkneuffer.neuffxrcode.ui.theme.BrandColors
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect

private const val OPEN_MS = 220

val HUD_FRAME_WIDTH = 420.dp

/** The tallest the panel gets. A long reply scrolls inside HUD_BODY_MAX so the card still fits. */
val HUD_FRAME_HEIGHT = 640.dp
private val HUD_BODY_MAX = 200.dp
private val HUD_LIST_MAX = 400.dp
private const val FADE_OUT_MS = 90

/**
 * The HUD. Passive by default: one slim line per thread that is busy or waiting, nothing more.
 * A thread that starts asking for the user opens by itself (the view model decides that), and
 * any line can be opened by hand. Hidden, it is a single pill.
 */
@Composable
fun HudPanel(state: AttentionUiState, onEvent: (Event) -> Unit, onOpenApp: () -> Unit, onOpenThread: (String) -> Unit = {}, onTour: (TourEvent) -> Unit = {}) {
    var hidden by remember { mutableStateOf(false) }
    var all by remember { mutableStateOf(false) }
    val model = state.attention.model
    // The closing card keeps drawing its last content while it fades out.
    val lastOpen = remember { arrayOfNulls<ExpandedCard>(1) }
    state.attention.expanded?.let { lastOpen[0] = it }
    // Something asking for the user brings the HUD back from hidden.
    val openId = state.attention.expanded?.card?.threadId

    Column(Modifier.width(HUD_FRAME_WIDTH), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    // The guided demo's line sits above the HUD and never covers it.
    state.tour?.takeIf { it.step?.onHud == true }?.let { tour ->
        Box(Modifier.shell(RoundedCornerShape(24.dp)).padding(6.dp)) { TourStrip(tour, onTour, compact = true) }
    }
    AnimatedContent(
        targetState = if (hidden && openId == null) HIDDEN else openId,
        transitionSpec = {
            (fadeIn(tween(OPEN_MS, delayMillis = FADE_OUT_MS)) togetherWith fadeOut(tween(FADE_OUT_MS)))
                .using(SizeTransform(clip = false) { _, _ -> tween(OPEN_MS) })
        },
        label = "hud",
    ) { target ->
        when (target) {
            HIDDEN -> HudPill(model, connectionNote(state), onShow = { hidden = false })
            null -> HudShell {
                // A status that is out of date says so.
                connectionNote(state)?.let {
                    Text(
                        it,
                        style = PicoTheme.typography.labelMedium,
                        color = BrandColors.Approval,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
                val rows = if (all) model.statusRows(Int.MAX_VALUE) else model.statusRows()
                val more = model.statusMoreCount()
                if (rows.isEmpty() && state.connection !is ConnectionState.Connecting) {
                    Text(
                        stringResource(R.string.hud_all_clear),
                        style = PicoTheme.typography.bodyMedium,
                        color = BrandColors.Steel,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
                Column(Modifier.heightIn(max = HUD_LIST_MAX).verticalScroll(rememberScrollState())) {
                    rows.forEachIndexed { index, row ->
                        if (index > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(1.dp).background(BrandColors.Hairline))
                        StatusLine(row, onClick = { onEvent(Event.Expand(row.threadId)) })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (more > 0) MoreButton(more, all, onToggle = { all = !all })
                    Spacer(Modifier.weight(1f))
                    AppButton(stringResource(R.string.hud_hide), { hidden = true; all = false }, kind = ButtonKind.Quiet)
                    AppButton(stringResource(R.string.hud_open_app), onOpenApp, kind = ButtonKind.Quiet)
                }
            }
            else -> HudShell {
                (state.attention.expanded ?: lastOpen[0])?.let {
                    CardDetailPanel(it, onEvent, bodyMaxHeight = HUD_BODY_MAX, framed = false, onOpenThread = onOpenThread, reconnecting = state.reconnecting)
                }
            }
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
            .shell(RoundedCornerShape(24.dp))
            .padding(8.dp),
    ) { content() }
}

/** Null while the connection is fine. */
@Composable
private fun connectionNote(state: AttentionUiState): String? = when {
    state.connection is ConnectionState.Connecting -> stringResource(R.string.server_connecting)
    state.connection is ConnectionState.Reconnecting -> stringResource(R.string.hud_reconnecting)
    state.ended != null -> stringResource(R.string.hud_session_ended)
    else -> null
}

/** The HUD put away: what is waiting, in a few words. Tapping it brings the list back. */
@Composable
private fun HudPill(model: AttentionModel, note: String?, onShow: () -> Unit) {
    val asking = model.askingCount
    Row(
        modifier = Modifier
            .heightIn(min = 52.dp)
            .shell(PillShape)
            .spatialHoverEffect().clickable(onClick = onShow)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(8.dp).background(if (asking > 0) BrandColors.Approval else BrandColors.Steel, CircleShape))
        Text(
            text = when {
                note != null -> note
                asking > 0 -> pluralStringResource(R.plurals.hud_show, asking, asking)
                model.workingCount > 0 ->
                    pluralStringResource(R.plurals.agents_working, model.workingCount, model.workingCount)
                else -> stringResource(R.string.hud_all_clear)
            },
            style = PicoTheme.typography.titleMedium,
            color = BrandColors.White,
        )
    }
}

/** One thread, one line: a tone dot, its title, its status. Tall enough to pinch. */
@Composable
private fun StatusLine(row: AttentionCard, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(16.dp))
            .spatialHoverEffect().clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(8.dp).background(BrandColors.tone(row.tone), CircleShape))
        Column(Modifier.weight(1f)) {
            Text(row.title, style = PicoTheme.typography.bodyMedium, color = BrandColors.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            // Which project it belongs to, so two similar tasks are never confused.
            row.project?.let {
                Text(it, style = PicoTheme.typography.labelMedium, color = BrandColors.Steel, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Text(toneLabel(row.tone), style = PicoTheme.typography.labelMedium, color = BrandColors.tone(row.tone))
    }
}
