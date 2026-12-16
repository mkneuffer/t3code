package com.mkneuffer.neuffxrcode.ui.connection

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mkneuffer.neuffxrcode.R
import com.mkneuffer.neuffxrcode.ui.attention.components.AppButton
import com.mkneuffer.neuffxrcode.ui.attention.components.ButtonKind
import com.mkneuffer.neuffxrcode.ui.theme.BrandColors
import com.mkneuffer.neuffxrcode.ui.theme.Motion
import com.mkneuffer.neuffxrcode.ui.theme.PillShape
import com.mkneuffer.neuffxrcode.ui.theme.plate
import com.mkneuffer.neuffxrcode.ui.theme.riseIn
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text

private const val STEPS = 5

// One pass of a step's animation. Slow on purpose: it is read, not watched.
private const val LOOP_MS = 7000
private const val BEATS = 4

// Made-up values for the pictures. The code uses the server's own alphabet so it looks right.
private const val SAMPLE_LOCAL = "127.0.0.1:3773"
private const val SAMPLE_ADDRESS = "192.168.1.20:3773"
private const val SAMPLE_CODE = "K7M2Q9XR4TBN"

/**
 * Pairing, shown one step at a time. Each step is a small drawn picture of what to do on the
 * computer, played slowly in a loop until the user moves on. Nothing here is a recording.
 */
@Composable
internal fun ConnectGuide(onDone: () -> Unit, onSkip: () -> Unit, onBack: () -> Unit) {
    var index by rememberSaveable { mutableIntStateOf(0) }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.riseIn(0), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.welcome_connect_title), style = PicoTheme.typography.titleLarge, color = BrandColors.White)
                Text(
                    stringResource(R.string.guide_step, index + 1, STEPS),
                    style = PicoTheme.typography.labelMedium,
                    color = BrandColors.Steel,
                )
            }
            AppButton(stringResource(R.string.guide_skip), onSkip, kind = ButtonKind.Quiet)
        }

        AnimatedContent(
            targetState = index,
            transitionSpec = { Motion.between(initialState, targetState) },
            label = "guide-step",
            modifier = Modifier.riseIn(1).fillMaxWidth(),
        ) { shown ->
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(
                    modifier = Modifier.fillMaxWidth().height(230.dp).plate(RoundedCornerShape(24.dp)).padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val beat = rememberBeat()
                    when (shown) {
                        0 -> StartOnComputer(beat)
                        1 -> OpenSettings(beat)
                        2 -> NetworkAccess(beat)
                        3 -> CreateLink(beat)
                        else -> EnterOnHeadset(beat)
                    }
                }
                Text(
                    text = stringResource(
                        when (shown) {
                            0 -> R.string.guide_start_body
                            1 -> R.string.welcome_step_open
                            2 -> R.string.welcome_step_network
                            3 -> R.string.welcome_step_link
                            else -> R.string.welcome_step_connect
                        },
                    ),
                    style = PicoTheme.typography.bodyMedium,
                    color = BrandColors.Body,
                )
                if (shown == 0) {
                    Text(stringResource(R.string.about_unofficial), style = PicoTheme.typography.labelMedium, color = BrandColors.Steel)
                }
            }
        }

        Row(Modifier.riseIn(2), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AppButton(
                stringResource(R.string.welcome_back),
                onClick = { if (index == 0) onBack() else index -= 1 },
                kind = ButtonKind.Quiet,
            )
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                repeat(STEPS) { dot ->
                    val color by animateColorAsState(
                        if (dot == index) BrandColors.White else BrandColors.PlateRaised,
                        tween(Motion.IN_MS, easing = Motion.Ease),
                        label = "guide-dot",
                    )
                    Box(Modifier.size(8.dp).background(color, CircleShape))
                }
            }
            AppButton(
                stringResource(if (index == STEPS - 1) R.string.guide_done else R.string.guide_next),
                onClick = { if (index == STEPS - 1) onDone() else index += 1 },
                kind = ButtonKind.Primary,
            )
        }
    }
}

/**
 * Which beat of the loop a picture is on, 0 until [BEATS] - 1. Only a change of beat redraws the
 * picture; the easing between beats is done by the picture's own one-shot animations.
 */
@Composable
private fun rememberBeat(): Int {
    val clock = rememberInfiniteTransition(label = "guide-loop")
    val time = clock.animateFloat(
        initialValue = 0f,
        targetValue = BEATS.toFloat(),
        animationSpec = infiniteRepeatable(tween(LOOP_MS, easing = LinearEasing), RepeatMode.Restart),
        label = "guide-time",
    )
    val beat by remember { derivedStateOf { time.value.toInt().coerceIn(0, BEATS - 1) } }
    return beat
}

/**
 * Step 0: what this connects to. A plain computer with a window named in text, a thread
 * appearing in it, and the headset joining. No logo or artwork from the server's project.
 */
@Composable
private fun StartOnComputer(beat: Int) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(
            modifier = Modifier.weight(1f).background(BrandColors.Ink, RoundedCornerShape(14.dp)).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(3) { Box(Modifier.size(7.dp).background(BrandColors.PlateRaised, CircleShape)) }
                Spacer(Modifier.size(6.dp))
                Label(stringResource(R.string.guide_mock_t3), bright = beat >= 1)
            }
            Spot(on = beat == 2, fill = true) {
                Row(
                    modifier = Modifier.alpha(fade(beat >= 2)).fillMaxWidth().background(BrandColors.Plate, RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(Modifier.size(width = 3.dp, height = 16.dp).background(BrandColors.White, PillShape))
                    Label(stringResource(R.string.guide_mock_thread), bright = true)
                }
            }
        }
        Text("—", style = PicoTheme.typography.titleMedium, color = BrandColors.Steel, modifier = Modifier.alpha(fade(beat >= 3)))
        Spot(on = beat >= 3) {
            Text(
                stringResource(R.string.guide_mock_headset),
                style = PicoTheme.typography.labelMedium,
                color = BrandColors.White,
                modifier = Modifier.alpha(fade(beat >= 3)).background(BrandColors.PlateRaised, PillShape).padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

/** Step 1: the settings page to find. */
@Composable
private fun OpenSettings(beat: Int) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Spot(on = beat == 1) { Label(stringResource(R.string.guide_mock_settings), bright = beat >= 1) }
            Label("/", bright = false)
            Spot(on = beat >= 2) { Label(stringResource(R.string.guide_mock_sharing), bright = beat >= 2) }
        }
        MockRow(stringResource(R.string.guide_mock_version), SAMPLE_LOCAL, Modifier.alpha(fade(beat >= 2)))
        MockRow(stringResource(R.string.guide_mock_network), null, Modifier.alpha(fade(beat >= 2))) { Switch(on = false) }
    }
}

/** Step 2: the switch goes on, and the line under it shows the address to type. */
@Composable
private fun NetworkAccess(beat: Int) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        MockRow(stringResource(R.string.guide_mock_version), SAMPLE_LOCAL)
        Spot(on = beat >= 1, fill = true) {
            MockRow(
                stringResource(R.string.guide_mock_network),
                if (beat >= 2) stringResource(R.string.guide_mock_reachable, SAMPLE_ADDRESS) else stringResource(R.string.guide_mock_local_only),
                bright = beat >= 2,
            ) { Switch(on = beat >= 1) }
        }
    }
}

/** Step 3: Create link, and the part of the link that is the code. */
@Composable
private fun CreateLink(beat: Int) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label(stringResource(R.string.guide_mock_clients), bright = true)
            Spacer(Modifier.weight(1f))
            Spot(on = beat == 1) {
                Text(
                    stringResource(R.string.guide_mock_create),
                    style = PicoTheme.typography.labelMedium,
                    color = BrandColors.Ink,
                    modifier = Modifier.background(BrandColors.White, PillShape).padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
        Row(
            modifier = Modifier.alpha(fade(beat >= 2)).fillMaxWidth().background(BrandColors.Ink, RoundedCornerShape(14.dp)).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("…/pair#token=", style = PicoTheme.typography.bodyMedium, color = BrandColors.Steel, maxLines = 1)
            Spot(on = beat >= 3) {
                Text(SAMPLE_CODE, style = PicoTheme.typography.titleMedium, color = BrandColors.White, maxLines = 1)
            }
        }
        Label(stringResource(R.string.guide_mock_code_note), bright = false, modifier = Modifier.alpha(fade(beat >= 3)))
    }
}

/** Step 4: the two values typed into this app, then Connect. */
@Composable
private fun EnterOnHeadset(beat: Int) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MockField(stringResource(R.string.server_address), SAMPLE_ADDRESS, filled = beat >= 1, modifier = Modifier.weight(3f))
            MockField(stringResource(R.string.server_code), SAMPLE_CODE, filled = beat >= 2, modifier = Modifier.weight(2f))
        }
        Spot(on = beat >= 3) {
            Text(
                stringResource(R.string.server_connect),
                style = PicoTheme.typography.labelMedium,
                color = BrandColors.Ink,
                modifier = Modifier.background(BrandColors.White, PillShape).padding(horizontal = 18.dp, vertical = 9.dp),
            )
        }
    }
}

@Composable
private fun MockRow(
    title: String,
    detail: String?,
    modifier: Modifier = Modifier,
    bright: Boolean = false,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        modifier = modifier.fillMaxWidth().background(BrandColors.Ink, RoundedCornerShape(14.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Label(title, bright = true)
            if (detail != null) Label(detail, bright = bright)
        }
        trailing()
    }
}

@Composable
private fun MockField(label: String, value: String, filled: Boolean, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Label(label, bright = false)
        Spot(on = filled, fill = true) {
            Box(Modifier.fillMaxWidth().background(BrandColors.Ink, RoundedCornerShape(14.dp)).padding(horizontal = 16.dp, vertical = 14.dp)) {
                Text(value, style = PicoTheme.typography.bodyMedium, color = BrandColors.White, maxLines = 1, modifier = Modifier.alpha(fade(filled)))
            }
        }
    }
}

@Composable
private fun Label(text: String, bright: Boolean, modifier: Modifier = Modifier) {
    val color by animateColorAsState(if (bright) BrandColors.White else BrandColors.Steel, tween(400), label = "guide-label")
    Text(text, style = PicoTheme.typography.labelMedium, color = color, maxLines = 1, modifier = modifier)
}

@Composable
private fun Switch(on: Boolean) {
    val track by animateColorAsState(if (on) BrandColors.White else BrandColors.PlateRaised, tween(400), label = "guide-switch")
    val thumb by animateDpAsState(if (on) 22.dp else 0.dp, tween(400, easing = Motion.Ease), label = "guide-thumb")
    Box(Modifier.size(width = 50.dp, height = 28.dp).background(track, PillShape).padding(3.dp)) {
        Box(Modifier.offset(x = thumb).size(22.dp).background(if (on) BrandColors.Ink else BrandColors.Steel, CircleShape))
    }
}

/** Rings the thing to look at. The ring eases in and out; it never blinks. */
@Composable
private fun Spot(on: Boolean, fill: Boolean = false, content: @Composable () -> Unit) {
    val ring by animateColorAsState(if (on) BrandColors.White else Color.Transparent, tween(450), label = "guide-ring")
    Box(
        modifier = (if (fill) Modifier.fillMaxWidth() else Modifier)
            .border(2.dp, ring, RoundedCornerShape(18.dp))
            .padding(5.dp),
    ) { content() }
}

@Composable
private fun fade(shown: Boolean): Float {
    val alpha by animateFloatAsState(if (shown) 1f else 0f, tween(450), label = "guide-fade")
    return alpha
}
