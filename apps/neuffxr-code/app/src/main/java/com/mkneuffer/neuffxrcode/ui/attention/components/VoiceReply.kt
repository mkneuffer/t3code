package com.mkneuffer.neuffxrcode.ui.attention.components

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mkneuffer.neuffxrcode.R
import com.mkneuffer.neuffxrcode.domain.usecase.VoiceDraft
import com.mkneuffer.neuffxrcode.domain.usecase.VoiceDrafts
import com.mkneuffer.neuffxrcode.ui.attention.Event
import com.mkneuffer.neuffxrcode.ui.theme.BrandColors
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import kotlinx.coroutines.delay

/** Speak, read what was heard, then Send, Redo or Cancel. Nothing is sent before Send. */
@Composable
fun VoiceReply(voice: VoiceDraft, onEvent: (Event) -> Unit, canSend: Boolean = true) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val (status, words) = when (voice) {
            VoiceDraft.Starting -> R.string.voice_starting to ""
            is VoiceDraft.Listening -> R.string.voice_listening to voice.partial
            VoiceDraft.Transcribing -> R.string.voice_transcribing to ""
            is VoiceDraft.Ready -> R.string.voice_ready to voice.text
            is VoiceDraft.Sending -> R.string.voice_sending to voice.text
            VoiceDraft.Idle -> return@Column
        }
        Text(stringResource(status), style = PicoTheme.typography.labelMedium, color = BrandColors.Steel)
        if (words.isNotEmpty()) {
            Text(words, style = PicoTheme.typography.bodyLargeMultiline, color = BrandColors.Body)
        }
        (voice as? VoiceDraft.Ready)?.error?.let {
            Text(problemText(it), style = PicoTheme.typography.bodyMedium, color = BrandColors.Failed)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // Once sending, the words are on their way and a failure must still be shown: nothing to cancel.
            if (voice !is VoiceDraft.Sending) {
                AppButton(stringResource(R.string.voice_cancel), { onEvent(Event.CancelVoice) }, kind = ButtonKind.Quiet)
            }
            Spacer(Modifier.weight(1f))
            when (voice) {
                is VoiceDraft.Listening ->
                    AppButton(stringResource(R.string.voice_done), { onEvent(Event.StopSpeaking) }, kind = ButtonKind.Primary)
                is VoiceDraft.Ready -> {
                    AppButton(stringResource(R.string.voice_redo), { onEvent(Event.Speak) })
                    AppButton(stringResource(R.string.voice_send), { onEvent(Event.SendVoice) }, kind = ButtonKind.Primary, enabled = canSend)
                }
                else -> Unit
            }
        }
    }
}

/** [waiting] is true from the first ask for the microphone until it is allowed. */
class SpeakButton(val waiting: Boolean, val onClick: () -> Unit)

/**
 * Speak, with the microphone's permission in front of it. The first tap asks with the system's own
 * prompt and listening starts by itself once it is allowed. [target] is what the reply is for: an
 * answer to the prompt that comes after the user has moved on starts nothing.
 */
@Composable
fun rememberSpeak(target: String, onSpeak: () -> Unit): SpeakButton {
    val context = LocalContext.current
    val speak by rememberUpdatedState(onSpeak)
    var waiting by remember(target) { mutableStateOf(false) }
    // Coming back from the prompt or from Settings, however long it took, finds the grant here.
    LifecycleResumeEffect(target, waiting) {
        if (waiting && context.canRecord()) {
            waiting = false
            speak()
        }
        onPauseOrDispose {}
    }
    if (waiting) {
        // PICO's containers hand no permission result to the app, so the grant itself is watched for, for a minute.
        LaunchedEffect(target) {
            repeat(MIC_CHECKS) {
                delay(MIC_CHECK_MS)
                if (context.canRecord()) {
                    waiting = false
                    speak()
                    return@LaunchedEffect
                }
            }
        }
    }
    return SpeakButton(waiting) {
        if (context.canRecord()) {
            waiting = false
            speak()
        } else {
            waiting = true
            context.activity()?.requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), MIC_REQUEST)
        }
    }
}

private fun Context.canRecord() = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

/** Why something did not go out, in words that say what to do next. */
@Composable
fun problemText(problem: String): String = stringResource(
    when (problem) {
        VoiceDrafts.MIC_FAILED -> R.string.voice_mic_failed
        VoiceDrafts.NO_ANSWER -> R.string.send_no_answer
        else -> R.string.send_failed
    },
)

private const val MIC_CHECK_MS = 300L
private const val MIC_CHECKS = 200
private const val MIC_REQUEST = 1

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}
