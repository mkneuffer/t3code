package com.mkneuffer.neuffxrcode.ui.tour

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mkneuffer.neuffxrcode.R
import com.mkneuffer.neuffxrcode.data.demo.DemoScenario
import com.mkneuffer.neuffxrcode.domain.usecase.TourChapter
import com.mkneuffer.neuffxrcode.domain.usecase.TourEvent
import com.mkneuffer.neuffxrcode.domain.usecase.TourState
import com.mkneuffer.neuffxrcode.domain.usecase.TourStep
import com.mkneuffer.neuffxrcode.ui.attention.components.AppButton
import com.mkneuffer.neuffxrcode.ui.attention.components.ButtonKind
import com.mkneuffer.neuffxrcode.ui.theme.BrandColors
import com.mkneuffer.neuffxrcode.ui.theme.Motion
import com.mkneuffer.neuffxrcode.ui.theme.PillShape
import com.mkneuffer.neuffxrcode.ui.theme.plate
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text

/**
 * The guided demo's direction: what to do now, and which of the app's reasons it shows. [compact]
 * is for the HUD, where it must stay small. Each step swaps in with the app's usual short transition.
 */
@Composable
fun TourStrip(
    tour: TourState,
    onEvent: (TourEvent) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    /** From the recap to pairing the user's own computer. */
    onConnect: () -> Unit = {},
) {
    val shown = tour.step ?: return
    AnimatedContent(targetState = shown, transitionSpec = { Motion.swap() }, label = "tour", modifier = modifier) { step ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .plate(RoundedCornerShape(if (compact) 18.dp else 22.dp))
                .padding(horizontal = if (compact) 14.dp else 22.dp, vertical = if (compact) 12.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
        ) {
            when (step) {
                TourStep.Intro -> Intro(onEvent)
                TourStep.Finished -> Finished(onEvent, onConnect)
                else -> Step(step, compact, onEvent)
            }
        }
    }
}

@Composable
private fun Step(step: TourStep, compact: Boolean, onEvent: (TourEvent) -> Unit) {
    val chapter = step.chapter ?: return
    // Two lines at most, so the card the step points at still fits below it.
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Pill(stringResource(R.string.tour_chapter, chapter.ordinal + 1, stringResource(name(chapter))))
        Text(
            stringResource(title(step)),
            style = PicoTheme.typography.titleMedium,
            color = BrandColors.White,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!compact) WaysOut(step, onEvent)
    }
    Text(stringResource(body(step)), style = PicoTheme.typography.bodyMedium, color = BrandColors.Body)
    // The HUD is too narrow to share the title's line, so its buttons get a line of their own.
    if (compact) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) { WaysOut(step, onEvent) }
    }
}

/** The setup: what the demo is, which projects are in it, and what the chapters will show. */
@Composable
private fun Intro(onEvent: (TourEvent) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Pill(stringResource(R.string.tour_label))
        Spacer(Modifier.weight(1f))
        AppButton(stringResource(R.string.tour_end), { onEvent(TourEvent.End) }, kind = ButtonKind.Quiet)
        AppButton(stringResource(R.string.tour_begin), { onEvent(TourEvent.Begin) }, kind = ButtonKind.Primary)
    }
    Text(stringResource(R.string.tour_intro_title), style = PicoTheme.typography.titleMedium, color = BrandColors.White)
    Text(stringResource(R.string.tour_intro_body), style = PicoTheme.typography.bodyMedium, color = BrandColors.Body)
    Heading(stringResource(R.string.tour_intro_projects))
    DemoScenario.PROJECT_BLURBS.forEach { (project, blurb) -> Line(project, blurb) }
    Heading(stringResource(R.string.tour_intro_chapters))
    TourChapter.entries.forEach { Line("${it.ordinal + 1}. ${stringResource(name(it))}", stringResource(why(it))) }
}

@Composable
private fun Finished(onEvent: (TourEvent) -> Unit, onConnect: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Pill(stringResource(R.string.tour_label))
        Text(
            stringResource(R.string.tour_finished_title),
            style = PicoTheme.typography.titleMedium,
            color = BrandColors.White,
        )
    }
    Heading(stringResource(R.string.tour_finished_recap))
    listOf(R.string.tour_finished_anywhere, R.string.tour_finished_room, R.string.tour_finished_around).forEach {
        Text("\u2713  " + stringResource(it), style = PicoTheme.typography.bodyMedium, color = BrandColors.White)
    }
    Text(
        stringResource(R.string.tour_finished_body),
        style = PicoTheme.typography.bodyMedium,
        color = BrandColors.Body,
        modifier = Modifier.padding(top = 6.dp),
    )
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppButton(stringResource(R.string.tour_restart), { onEvent(TourEvent.Restart) }, kind = ButtonKind.Quiet)
        Spacer(Modifier.weight(1f))
        AppButton(stringResource(R.string.tour_explore), { onEvent(TourEvent.End) })
        AppButton(stringResource(R.string.welcome_connect_button), onConnect, kind = ButtonKind.Primary)
    }
}

@Composable
private fun Pill(text: String) {
    Text(
        text,
        style = PicoTheme.typography.labelMedium,
        color = BrandColors.Ink,
        modifier = Modifier.background(BrandColors.White, PillShape).padding(horizontal = 10.dp, vertical = 3.dp),
    )
}

@Composable
private fun Heading(text: String) {
    Text(text, style = PicoTheme.typography.labelMedium, color = BrandColors.Steel, modifier = Modifier.padding(top = 6.dp))
}

@Composable
private fun Line(name: String, detail: String) {
    Column {
        Text(name, style = PicoTheme.typography.bodyMedium, color = BrandColors.White)
        Text(detail, style = PicoTheme.typography.bodyMedium, color = BrandColors.Body)
    }
}

@Composable
private fun WaysOut(step: TourStep, onEvent: (TourEvent) -> Unit) {
    AppButton(stringResource(R.string.tour_end), { onEvent(TourEvent.End) }, kind = ButtonKind.Quiet)
    // Opening the app is the only way on from that step, so there is nothing to skip to.
    if (step != TourStep.OpenApp) {
        AppButton(stringResource(R.string.tour_skip), { onEvent(TourEvent.Skip) }, kind = ButtonKind.Quiet)
    }
}

private fun name(chapter: TourChapter): Int = when (chapter) {
    TourChapter.AnswerAnywhere -> R.string.tour_chapter_anywhere
    TourChapter.RoomBack -> R.string.tour_chapter_room
    TourChapter.WorkAround -> R.string.tour_chapter_around
}

private fun why(chapter: TourChapter): Int = when (chapter) {
    TourChapter.AnswerAnywhere -> R.string.tour_chapter_anywhere_why
    TourChapter.RoomBack -> R.string.tour_chapter_room_why
    TourChapter.WorkAround -> R.string.tour_chapter_around_why
}

private fun title(step: TourStep): Int = when (step) {
    TourStep.OpenCard -> R.string.tour_open_card_title
    TourStep.Approve -> R.string.tour_approve_title
    TourStep.StartHud -> R.string.tour_start_hud_title
    TourStep.HudQuiet -> R.string.tour_hud_quiet_title
    TourStep.HudAnswer -> R.string.tour_hud_answer_title
    TourStep.OpenApp -> R.string.tour_open_app_title
    TourStep.OpenThread -> R.string.tour_open_thread_title
    TourStep.ViewInRoom -> R.string.tour_view_title
    TourStep.Intro -> R.string.tour_intro_title
    TourStep.Finished -> R.string.tour_finished_title
}

private fun body(step: TourStep): Int = when (step) {
    TourStep.OpenCard -> R.string.tour_open_card_body
    TourStep.Approve -> R.string.tour_approve_body
    TourStep.StartHud -> R.string.tour_start_hud_body
    TourStep.HudQuiet -> R.string.tour_hud_quiet_body
    TourStep.HudAnswer -> R.string.tour_hud_answer_body
    TourStep.OpenApp -> R.string.tour_open_app_body
    TourStep.OpenThread -> R.string.tour_open_thread_body
    TourStep.ViewInRoom -> R.string.tour_view_body
    TourStep.Intro -> R.string.tour_intro_body
    TourStep.Finished -> R.string.tour_finished_body
}
