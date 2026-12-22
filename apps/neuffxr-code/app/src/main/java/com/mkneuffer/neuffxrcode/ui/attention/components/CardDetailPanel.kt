package com.mkneuffer.neuffxrcode.ui.attention.components

import android.os.SystemClock
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mkneuffer.neuffxrcode.R
import com.mkneuffer.neuffxrcode.domain.usecase.CardDetail
import com.mkneuffer.neuffxrcode.domain.usecase.ExpandedCard
import com.mkneuffer.neuffxrcode.domain.usecase.VoiceDraft
import com.mkneuffer.neuffxrcode.ui.attention.Event
import com.mkneuffer.neuffxrcode.ui.theme.BrandColors
import com.mkneuffer.neuffxrcode.ui.theme.RichTextView
import com.mkneuffer.neuffxrcode.ui.theme.plate
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text

/**
 * One thread opened in place. [framed] draws it as its own card; the HUD passes false because its
 * shell already is the card.
 */
@Composable
fun CardDetailPanel(
    expanded: ExpandedCard,
    onEvent: (Event) -> Unit,
    bodyMaxHeight: Dp = Dp.Unspecified,
    framed: Boolean = true,
    /** Opens the thread's own window. */
    onOpenThread: ((String) -> Unit)? = null,
    /** The connection is down: nothing can be sent until it is back. */
    reconnecting: Boolean = false,
) {
    val answer = rememberGuarded(expanded)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (framed) Modifier.plate(RoundedCornerShape(24.dp)) else Modifier)
            // The body arrives a moment after the card opens; ease to its height instead of jumping.
            .animateContentSize(tween(160))
            .padding(if (framed) 28.dp else 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Someone else is stopped while this one is being read. It is offered, not forced on top of what is being read.
        expanded.alsoAsking?.takeIf { expanded.voice is VoiceDraft.Idle }?.let { next ->
            AppButton(
                stringResource(R.string.also_asking, next.title),
                { onEvent(Event.Expand(next.threadId)) },
                Modifier.fillMaxWidth(),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ToneChip(expanded.card.tone)
            expanded.card.byline?.let { Text(it, style = PicoTheme.typography.labelMedium, color = BrandColors.Steel) }
        }
        Text(expanded.card.title, style = PicoTheme.typography.titleLarge, color = BrandColors.White)

        val detail = expanded.detail
        val body = when {
            detail is CardDetail.Loading -> stringResource(R.string.detail_loading)
            detail is CardDetail.Unavailable -> stringResource(R.string.detail_unavailable)
            (detail is CardDetail.Ask && detail.choices.isEmpty()) || (detail is CardDetail.Approval && !detail.canRespond) ->
                detail.body + "\n\n" + stringResource(R.string.detail_open_thread)
            else -> detail.body
        }
        val enabled = !expanded.busy && !reconnecting
        val choices = (detail as? CardDetail.Ask)?.choices.orEmpty().takeIf { expanded.voice is VoiceDraft.Idle }.orEmpty()
        // The text and choices take what height is left and scroll in it, so the buttons below never leave the card.
        // It opens at its first line, except while the agent is still writing: then the newest line stays in view.
        // A plain scroll, not the railed one, whose rail always fills its height.
        val growing = detail is CardDetail.Progress
        val scroll = key(growing) { rememberScrollState() }
        val scope = rememberCoroutineScope()
        val pagePx = with(LocalDensity.current) { bodyMaxHeight.toPx() } * 0.8f
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .then(if (choices.isEmpty()) Modifier.heightIn(max = bodyMaxHeight) else Modifier)
                .verticalScroll(scroll, reverseScrolling = growing),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RichTextView(body)
            choices.forEachIndexed { index, choice ->
                AppButton(choice.label, { answer { onEvent(Event.Choose(index)) } }, Modifier.fillMaxWidth(), enabled = enabled)
            }
        }
        // Nothing else shows that there is more. It keeps its line at the end, so the buttons do not move.
        if (!growing && scroll.maxValue in 1 until Int.MAX_VALUE) {
            // A button, as a pinch is easier than a drag on a short area.
            Box(Modifier.alpha(if (scroll.canScrollForward) 1f else 0f)) {
                AppButton(
                    stringResource(R.string.detail_more_below),
                    { scope.launch { scroll.animateScrollBy(pagePx) } },
                    kind = ButtonKind.Quiet,
                    enabled = scroll.canScrollForward,
                )
            }
        }

        when {
            reconnecting -> Text(
                stringResource(R.string.reconnecting_wait),
                style = PicoTheme.typography.bodyMedium,
                color = BrandColors.Approval,
            )
            expanded.busy -> Text(stringResource(R.string.voice_sending), style = PicoTheme.typography.bodyMedium, color = BrandColors.Steel)
            else -> expanded.error?.let {
                Text(problemText(it), style = PicoTheme.typography.bodyMedium, color = BrandColors.Failed)
            }
        }

        val voice = expanded.voice
        if (voice !is VoiceDraft.Idle) {
            // A spoken reply takes over the card's actions until it is sent or cancelled.
            VoiceReply(voice, onEvent, canSend = !reconnecting)
            return@Column
        }

        val speak = rememberSpeak(expanded.card.threadId) { onEvent(Event.Speak) }
        if (speak.waiting) {
            Text(stringResource(R.string.voice_allow_mic), style = PicoTheme.typography.bodyMedium, color = BrandColors.Body)
        }
        val waysOut: @Composable RowScope.() -> Unit = {
            AppButton(stringResource(R.string.action_back), { onEvent(Event.Back) }, kind = ButtonKind.Quiet)
            if (onOpenThread != null) {
                AppButton(stringResource(R.string.action_open_thread), { onOpenThread(expanded.card.threadId) }, kind = ButtonKind.Quiet)
            }
        }
        val answers: @Composable RowScope.() -> Unit = {
            if (expanded.canSpeak) {
                AppButton(stringResource(R.string.voice_speak), speak.onClick, enabled = enabled)
            }
            if (detail is CardDetail.Approval && detail.canRespond) {
                AppButton(stringResource(R.string.action_deny), { answer { onEvent(Event.Deny) } }, enabled = enabled)
                AppButton(stringResource(R.string.action_approve), { answer { onEvent(Event.Approve) } }, kind = ButtonKind.Primary, enabled = enabled)
            }
            if (detail is CardDetail.Result) {
                AppButton(stringResource(R.string.action_dismiss), { onEvent(Event.Dismiss) }, kind = ButtonKind.Primary, enabled = enabled)
            }
        }
        val gaps = Arrangement.spacedBy(8.dp)
        if (framed) {
            // Ways out on the left, the answer the card is waiting for on the right.
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = gaps) {
                waysOut()
                Spacer(Modifier.weight(1f))
                answers()
            }
        } else {
            // The HUD is too narrow for both on one line. Answers come first, ways out below them.
            val hasAnswers = expanded.canSpeak || detail is CardDetail.Result || (detail is CardDetail.Approval && detail.canRespond)
            if (hasAnswers) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) { answers() }
            }
            Row(horizontalArrangement = gaps) { waysOut() }
        }
    }
}

/** How long a request must have been on screen before a pinch counts as an answer to it. */
private const val GUARD_MS = 600L

/**
 * Runs an answer only once its request has been there long enough to be seen. A card can open by
 * itself, or be replaced by the next one, right under a hand that was already pinching.
 */
@Composable
private fun rememberGuarded(expanded: ExpandedCard): (() -> Unit) -> Unit {
    val request = when (val detail = expanded.detail) {
        is CardDetail.Approval -> detail.requestId
        is CardDetail.Ask -> detail.requestId
        else -> null
    }
    return remember(expanded.card.threadId, request) {
        val since = SystemClock.uptimeMillis();
        { action: () -> Unit -> if (SystemClock.uptimeMillis() - since >= GUARD_MS) action() }
    }
}
