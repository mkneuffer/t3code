package com.mkneuffer.neuffxrcode.ui.attention.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text

@Composable
fun CardDetailPanel(expanded: ExpandedCard, onEvent: (Event) -> Unit, bodyMaxHeight: Dp = Dp.Unspecified) {
    val tone = BrandColors.tone(expanded.card.tone)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(BrandColors.Plate)
            // The body arrives a moment after the card opens; ease to its height instead of jumping.
            .animateContentSize(tween(160))
            .padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = listOfNotNull(toneLabel(expanded.card.tone), expanded.card.agent).joinToString("  ·  "),
            style = PicoTheme.typography.labelMedium,
            color = tone,
        )
        Text(expanded.card.title, style = PicoTheme.typography.titleLarge, color = BrandColors.White)

        val detail = expanded.detail
        val body = when {
            detail is CardDetail.Loading -> stringResource(R.string.detail_loading)
            detail is CardDetail.Ask && detail.choices.isEmpty() ->
                detail.body + "\n\n" + stringResource(R.string.detail_open_thread)
            else -> detail.body
        }
        // A long reply scrolls in place so the buttons below it stay in reach, pinned to its newest line.
        Text(
            body,
            style = PicoTheme.typography.bodyLargeMultiline,
            color = BrandColors.White,
            modifier = Modifier.heightIn(max = bodyMaxHeight).verticalScroll(rememberScrollState(), reverseScrolling = true),
        )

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

        val enabled = !expanded.busy
        if (detail is CardDetail.Ask && detail.choices.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                detail.choices.forEachIndexed { index, choice ->
                    Button(onClick = { onEvent(Event.Choose(index)) }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                        Text(choice.label)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { onEvent(Event.Back) }) { Text(stringResource(R.string.action_back)) }
            if (detail is CardDetail.Approval && detail.canRespond) {
                Button(onClick = { onEvent(Event.Deny) }, enabled = enabled) { Text(stringResource(R.string.action_deny)) }
                Button(onClick = { onEvent(Event.Approve) }, enabled = enabled) { Text(stringResource(R.string.action_approve)) }
            }
            if (detail is CardDetail.Result) {
                Button(onClick = { onEvent(Event.Dismiss) }, enabled = enabled) { Text(stringResource(R.string.action_dismiss)) }
            }
            if (expanded.canSpeak) {
                val speak = rememberSpeak(onEvent)
                Button(onClick = speak, enabled = enabled) { Text(stringResource(R.string.voice_speak)) }
            }
        }
    }
}
