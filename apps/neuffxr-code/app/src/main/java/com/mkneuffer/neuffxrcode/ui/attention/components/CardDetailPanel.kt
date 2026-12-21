package com.mkneuffer.neuffxrcode.ui.attention.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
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
import com.mkneuffer.neuffxrcode.domain.usecase.VoiceDrafts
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
    /** Opens the thread's own window. Null where there are no windows, as on the HUD. */
    onOpenThread: ((String) -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (framed) Modifier.plate(RoundedCornerShape(24.dp)) else Modifier)
            // The body arrives a moment after the card opens; ease to its height instead of jumping.
            .animateContentSize(tween(160))
            .padding(if (framed) 28.dp else 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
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
        val enabled = !expanded.busy
        val choices = (detail as? CardDetail.Ask)?.choices.orEmpty().takeIf { expanded.voice is VoiceDraft.Idle }.orEmpty()
        // The text and choices take what height is left and scroll in it, so the buttons below never leave the card.
        // It opens at its first line, except while the agent is still writing: then the newest line stays in view.
        // A plain scroll, not the railed one, whose rail always fills its height.
        val growing = detail is CardDetail.Progress
        val scroll = key(growing) { rememberScrollState() }
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .then(if (choices.isEmpty()) Modifier.heightIn(max = bodyMaxHeight) else Modifier)
                .verticalScroll(scroll, reverseScrolling = growing),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RichTextView(body)
            choices.forEachIndexed { index, choice ->
                AppButton(choice.label, { onEvent(Event.Choose(index)) }, Modifier.fillMaxWidth(), enabled = enabled)
            }
        }
        // Nothing else shows that there is more. It keeps its line at the end, so the buttons do not move.
        if (!growing && scroll.maxValue in 1 until Int.MAX_VALUE) {
            Text(
                stringResource(R.string.detail_more_below),
                style = PicoTheme.typography.labelMedium,
                color = BrandColors.Steel,
                modifier = Modifier.alpha(if (scroll.canScrollForward) 1f else 0f),
            )
        }

        expanded.error?.let { error ->
            Text(
                stringResource(if (error == VoiceDrafts.MIC_FAILED) R.string.voice_mic_failed else R.string.send_failed),
                style = PicoTheme.typography.bodyMedium,
                color = BrandColors.Failed,
            )
        }

        val voice = expanded.voice
        if (voice !is VoiceDraft.Idle) {
            // A spoken reply takes over the card's actions until it is sent or cancelled.
            VoiceReply(voice, onEvent)
            return@Column
        }

        // Ways out on the left, the answer the card is waiting for on the right.
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppButton(stringResource(R.string.action_back), { onEvent(Event.Back) }, kind = ButtonKind.Quiet)
            if (onOpenThread != null) {
                AppButton(stringResource(R.string.action_open_thread), { onOpenThread(expanded.card.threadId) }, kind = ButtonKind.Quiet)
            }
            Spacer(Modifier.weight(1f))
            if (expanded.canSpeak) {
                AppButton(stringResource(R.string.voice_speak), rememberSpeak(onEvent), enabled = enabled)
            }
            if (detail is CardDetail.Approval && detail.canRespond) {
                AppButton(stringResource(R.string.action_deny), { onEvent(Event.Deny) }, enabled = enabled)
                AppButton(stringResource(R.string.action_approve), { onEvent(Event.Approve) }, kind = ButtonKind.Primary, enabled = enabled)
            }
            if (detail is CardDetail.Result) {
                AppButton(stringResource(R.string.action_dismiss), { onEvent(Event.Dismiss) }, kind = ButtonKind.Primary, enabled = enabled)
            }
        }
    }
}
