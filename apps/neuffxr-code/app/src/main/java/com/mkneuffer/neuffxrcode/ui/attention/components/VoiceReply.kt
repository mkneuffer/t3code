package com.mkneuffer.neuffxrcode.ui.attention.components

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mkneuffer.neuffxrcode.R
import com.mkneuffer.neuffxrcode.domain.usecase.VoiceDraft
import com.mkneuffer.neuffxrcode.ui.attention.Event
import com.mkneuffer.neuffxrcode.ui.theme.BrandColors
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text

/** Speak, read what was heard, then Send, Redo or Cancel. Nothing is sent before Send. */
@Composable
fun VoiceReply(voice: VoiceDraft, onEvent: (Event) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val (status, words) = when (voice) {
            is VoiceDraft.Listening -> R.string.voice_listening to voice.partial
            VoiceDraft.Transcribing -> R.string.voice_transcribing to ""
            is VoiceDraft.Ready -> R.string.voice_ready to voice.text
            is VoiceDraft.Sending -> R.string.voice_sending to voice.text
            VoiceDraft.Idle -> return@Column
        }
        Text(stringResource(status), style = PicoTheme.typography.labelMedium, color = BrandColors.Steel)
        if (words.isNotEmpty()) {
            Text(words, style = PicoTheme.typography.bodyLargeMultiline, color = BrandColors.White)
        }
        if (voice is VoiceDraft.Ready && voice.error != null) {
            Text(stringResource(R.string.send_failed), style = PicoTheme.typography.bodyMedium, color = BrandColors.Failed)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when (voice) {
                is VoiceDraft.Listening -> {
                    Button(onClick = { onEvent(Event.StopSpeaking) }) { Text(stringResource(R.string.voice_done)) }
                    Button(onClick = { onEvent(Event.CancelVoice) }) { Text(stringResource(R.string.voice_cancel)) }
                }
                is VoiceDraft.Ready -> {
                    Button(onClick = { onEvent(Event.SendVoice) }) { Text(stringResource(R.string.voice_send)) }
                    Button(onClick = { onEvent(Event.Speak) }) { Text(stringResource(R.string.voice_redo)) }
                    Button(onClick = { onEvent(Event.CancelVoice) }) { Text(stringResource(R.string.voice_cancel)) }
                }
                else -> Button(onClick = { onEvent(Event.CancelVoice) }) { Text(stringResource(R.string.voice_cancel)) }
            }
        }
    }
}

/**
 * Starts a spoken reply once the microphone is allowed. The first tap asks for the microphone
 * with the system's own prompt; the next tap listens.
 */
@Composable
fun rememberSpeak(onEvent: (Event) -> Unit): () -> Unit {
    val context = LocalContext.current
    return {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            onEvent(Event.Speak)
        } else {
            context.activity()?.requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), MIC_REQUEST)
        }
    }
}

private const val MIC_REQUEST = 1

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}
