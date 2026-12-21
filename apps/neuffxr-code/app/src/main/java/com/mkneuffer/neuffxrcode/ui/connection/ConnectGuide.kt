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
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mkneuffer.neuffxrcode.R
import com.mkneuffer.neuffxrcode.ui.attention.components.AppButton
import com.mkneuffer.neuffxrcode.ui.attention.components.ButtonKind
import com.mkneuffer.neuffxrcode.ui.theme.BrandColors
import com.mkneuffer.neuffxrcode.ui.theme.Motion
import com.mkneuffer.neuffxrcode.ui.theme.ScrollArea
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
 * The address and code are typed on the steps that show them and land in the shared pairing
 * state, so the last step, the Connect screen and the Server tab all show the same values.
 */
@Composable
internal fun ConnectGuide(state: ConnectionUiState, actions: PairActions, onSkip: () -> Unit, onBack: () -> Unit) {
    var index by rememberSaveable { mutableIntStateOf(0) }
    // Back and Next stay in view below the step, however long it is.
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
    ScrollArea(Modifier.weight(1f).fillMaxWidth(), spacing = 16.dp) {
        Row(Modifier.riseIn(0), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.welcome_connect_title), style = PicoTheme.typography.titleLarge, color = BrandColors.White)
                Text(
                    stringResource(R.string.guide_step, index + 1, STEPS),
                    style = PicoTheme.typography.labelMedium,
                    color = BrandColors.Steel,
                )
            }
            // The last step already is the address and code.
            if (index < STEPS - 1) AppButton(stringResource(R.string.guide_skip), onSkip, kind = ButtonKind.Quiet)
        }

        AnimatedContent(
            targetState = index,
            transitionSpec = { Motion.between(initialState, targetState) },
            label = "guide-step",
            modifier = Modifier.riseIn(1).fillMaxWidth(),
        ) { shown ->
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                // What to do comes first and the picture after it, so the step reads before it plays.
                Text(
                    stringResource(
                        when (shown) {
                            0 -> R.string.guide_title_start
                            1 -> R.string.guide_title_open
                            2 -> R.string.guide_title_network
                            3 -> R.string.guide_title_link
                            else -> R.string.guide_title_connect
                        },
                    ),
                    style = PicoTheme.typography.titleMedium,
                    color = BrandColors.White,
                )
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
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Choice(stringResource(R.string.guide_have_title), stringResource(R.string.guide_have_body), Modifier.weight(1f))
                        Choice(stringResource(R.string.guide_new_title), stringResource(R.string.guide_new_body), Modifier.weight(1f))
                    }
                }
                // The last step has the real fields, so a drawing of them would only repeat them.
                if (shown < STEPS - 1) {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(if (shown == 0) 176.dp else 260.dp).plate(RoundedCornerShape(24.dp)).padding(16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val beat = rememberBeat()
                        when (shown) {
                            0 -> StartOnComputer(beat)
                            1 -> OpenSettings(beat)
                            2 -> NetworkAccess(beat)
                            else -> CreateLink(beat)
                        }
                    }
                }
                when (shown) {
                    0 -> Text(stringResource(R.string.about_unofficial), style = PicoTheme.typography.labelMedium, color = BrandColors.Steel)
                    2 -> AddressField(state, actions, Modifier.fillMaxWidth())
                    3 -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CodeField(state, actions, Modifier.weight(2f), onGo = null)
                        LinkField(state, actions, Modifier.weight(3f))
                    }
                    // What was typed on the earlier steps is already here; blank if those were skipped.
                    STEPS - 1 -> PairFields(state, actions)
                }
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
            // The last step connects from its own fields, so Next stops there.
            if (index < STEPS - 1) {
                AppButton(stringResource(R.string.guide_next), onClick = { index += 1 }, kind = ButtonKind.Primary)
            }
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

// The desktop app's own accent, so the drawn buttons and switch read as the real ones.
private val T3Accent = Color(0xFF3B82F6)
private val Window = Color(0xFF111214)
private val Pane = Color(0xFF18191C)

/** One of the two ways into step one: with T3 Code already installed, or not yet. */
@Composable
private fun Choice(title: String, body: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.plate(RoundedCornerShape(18.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(title, style = PicoTheme.typography.labelMedium, color = BrandColors.White)
        Text(body, style = PicoTheme.typography.bodyMedium, color = BrandColors.Body)
    }
}

/**
 * A drawing of the desktop app's window, laid out like the real one: a sidebar on the left and
 * a page on the right. Plain text and shapes only; nothing is copied from the app's screens.
 */
@Composable
private fun MockWindow(
    title: String,
    sidebar: @Composable ColumnScope.() -> Unit,
    page: @Composable ColumnScope.() -> Unit,
    height: Dp = 186.dp,
) {
    Column(Modifier.fillMaxWidth().background(Window, RoundedCornerShape(14.dp)).border(1.dp, BrandColors.Hairline, RoundedCornerShape(14.dp))) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Tiny(title, bright = false)
            Spacer(Modifier.weight(1f))
            repeat(3) { Box(Modifier.padding(start = 6.dp).size(6.dp).background(BrandColors.PlateRaised, CircleShape)) }
        }
        Row(Modifier.fillMaxWidth().height(height)) {
            Column(Modifier.width(132.dp).fillMaxHeight().background(Pane).padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) { sidebar() }
            Column(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { page() }
        }
    }
}

@Composable
private fun Side(text: String, selected: Boolean = false, ring: Boolean = false, heading: Boolean = false) {
    val fill by animateColorAsState(if (selected) BrandColors.PlateRaised else Color.Transparent, tween(400), label = "guide-side")
    val edge by animateColorAsState(if (ring) BrandColors.White else Color.Transparent, tween(450), label = "guide-side-ring")
    Box(Modifier.fillMaxWidth().background(fill, RoundedCornerShape(6.dp)).border(1.5.dp, edge, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 3.dp)) {
        Tiny(text, bright = selected || !heading && ring, dim = heading)
    }
}

@Composable
private fun SettingsSidebar(sharing: Boolean, ringSharing: Boolean) {
    Side(stringResource(R.string.guide_mock_general), selected = !sharing)
    Side(stringResource(R.string.guide_mock_appearance))
    Side(stringResource(R.string.guide_mock_providers))
    Side(stringResource(R.string.guide_mock_connections), heading = true)
    Side(stringResource(R.string.guide_mock_environments))
    Side(stringResource(R.string.guide_mock_sharing), selected = sharing, ring = ringSharing)
}

/** The Sharing & access page: the machine, its version, and the Network access switch. */
@Composable
private fun SharingPage(networkOn: Boolean, showReachable: Boolean, ringSwitch: Boolean) {
    Tiny(stringResource(R.string.guide_mock_machine), bright = true, big = true)
    PageRow(stringResource(R.string.guide_mock_version), "0.1.16 · http://$SAMPLE_LOCAL/")
    Ring(on = ringSwitch) {
        PageRow(
            stringResource(R.string.guide_mock_network),
            if (showReachable) stringResource(R.string.guide_mock_reachable, SAMPLE_ADDRESS) else stringResource(R.string.guide_mock_local_only),
            bright = showReachable,
        ) { Switch(on = networkOn) }
    }
}

@Composable
private fun PageRow(title: String, detail: String?, bright: Boolean = false, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Tiny(title, bright = true)
            if (detail != null) Tiny(detail, bright = bright, dim = !bright)
        }
        trailing()
    }
}

@Composable
private fun AccentButton(text: String, ring: Boolean, modifier: Modifier = Modifier) {
    Ring(on = ring) {
        Text(
            text,
            style = PicoTheme.typography.labelMedium.copy(fontSize = 11.sp),
            color = Color.White,
            maxLines = 1,
            modifier = modifier.background(T3Accent, RoundedCornerShape(7.dp)).padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

/**
 * Step 0: what this connects to. The app's main window with a project and a thread in its
 * sidebar, named only in plain text, and then this headset joining it.
 */
@Composable
private fun StartOnComputer(beat: Int) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.weight(1f)) {
            MockWindow(
                // Shorter than the others: this step has the most to read, and all of it fits without scrolling.
                height = 104.dp,
                title = stringResource(R.string.guide_mock_t3),
                sidebar = {
                    Side(stringResource(R.string.guide_mock_project), heading = true)
                    Box(Modifier.alpha(fade(beat >= 1))) { Side(stringResource(R.string.guide_mock_thread), selected = true, ring = beat == 1) }
                },
                page = {
                    Spacer(Modifier.weight(1f))
                    Box(Modifier.alpha(fade(beat >= 2))) { Tiny(stringResource(R.string.guide_mock_working), bright = true) }
                    Box(Modifier.fillMaxWidth().background(Pane, RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Tiny(stringResource(R.string.guide_mock_ask), bright = false, dim = true)
                    }
                },
            )
        }
        Text("—", style = PicoTheme.typography.titleMedium, color = BrandColors.Steel, modifier = Modifier.alpha(fade(beat >= 3)))
        Ring(on = beat >= 3) {
            Text(
                stringResource(R.string.guide_mock_headset),
                style = PicoTheme.typography.labelMedium,
                color = BrandColors.White,
                modifier = Modifier.alpha(fade(beat >= 3)).background(BrandColors.PlateRaised, PillShape).padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }
    }
}

/** Step 1: Settings at the bottom of the sidebar, then Sharing & access in its list. */
@Composable
private fun OpenSettings(beat: Int) {
    MockWindow(
        title = if (beat >= 1) stringResource(R.string.guide_mock_settings_path) else stringResource(R.string.guide_mock_t3),
        sidebar = {
            if (beat == 0) {
                Side(stringResource(R.string.guide_mock_project), heading = true)
                Side(stringResource(R.string.guide_mock_thread))
                Spacer(Modifier.weight(1f))
                Side(stringResource(R.string.guide_mock_settings), ring = true)
            } else {
                SettingsSidebar(sharing = beat >= 2, ringSharing = beat == 2)
            }
        },
        page = { if (beat >= 3) SharingPage(networkOn = false, showReachable = false, ringSwitch = false) },
    )
}

/** Step 2: the switch goes on, and the line under it shows the address to type. */
@Composable
private fun NetworkAccess(beat: Int) {
    MockWindow(
        title = stringResource(R.string.guide_mock_settings_path),
        sidebar = { SettingsSidebar(sharing = true, ringSharing = false) },
        page = { SharingPage(networkOn = beat >= 1, showReachable = beat >= 2, ringSwitch = beat >= 1) },
    )
}

/** Step 3: Create link, Create link again in the box, and the code at the end of the link. */
@Composable
private fun CreateLink(beat: Int) {
    MockWindow(
        title = stringResource(R.string.guide_mock_settings_path),
        sidebar = { SettingsSidebar(sharing = true, ringSharing = false) },
        page = {
            when (beat) {
                0, 1 -> {
                    Tiny(stringResource(R.string.guide_mock_machine), bright = true, big = true)
                    PageRow(stringResource(R.string.guide_mock_network), stringResource(R.string.guide_mock_reachable, SAMPLE_ADDRESS), bright = true) { Switch(on = true) }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Tiny(stringResource(R.string.guide_mock_clients), bright = true, modifier = Modifier.weight(1f))
                        AccentButton(stringResource(R.string.guide_mock_create), ring = beat == 1)
                    }
                }
                2 -> Column(
                    Modifier.fillMaxWidth().background(Pane, RoundedCornerShape(10.dp)).border(1.dp, BrandColors.Hairline, RoundedCornerShape(10.dp)).padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Tiny(stringResource(R.string.guide_mock_dialog), bright = true, big = true)
                    Tiny(stringResource(R.string.guide_mock_permissions), bright = false, dim = true)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                        Tiny(stringResource(R.string.guide_mock_cancel), bright = false)
                        AccentButton(stringResource(R.string.guide_mock_create_plain), ring = true)
                    }
                }
                else -> {
                    PageRow(stringResource(R.string.guide_mock_pairing_link), stringResource(R.string.guide_mock_expires))
                    Ring(on = true) {
                        Row(Modifier.fillMaxWidth().background(Pane, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 6.dp)) {
                            Tiny("http://$SAMPLE_ADDRESS/pair#token=", bright = false, dim = true)
                            Tiny(SAMPLE_CODE, bright = true)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Tiny(stringResource(R.string.guide_mock_copy_link), bright = false)
                        Tiny(stringResource(R.string.guide_mock_copy_code), bright = false)
                    }
                    Tiny(stringResource(R.string.guide_mock_code_note), bright = true)
                }
            }
        },
    )
}

@Composable
private fun Tiny(text: String, bright: Boolean, modifier: Modifier = Modifier, dim: Boolean = false, big: Boolean = false) {
    val color by animateColorAsState(
        when {
            bright -> BrandColors.White
            dim -> BrandColors.Steel.copy(alpha = 0.7f)
            else -> BrandColors.Steel
        },
        tween(400),
        label = "guide-tiny",
    )
    Text(text, style = PicoTheme.typography.labelMedium.copy(fontSize = if (big) 13.sp else 10.5.sp), color = color, maxLines = 1, modifier = modifier)
}

/** Rings a small part of the drawing. */
@Composable
private fun Ring(on: Boolean, content: @Composable () -> Unit) {
    val ring by animateColorAsState(if (on) BrandColors.White else Color.Transparent, tween(450), label = "guide-ring-small")
    Box(Modifier.border(1.5.dp, ring, RoundedCornerShape(9.dp)).padding(3.dp)) { content() }
}

@Composable
private fun Switch(on: Boolean) {
    val track by animateColorAsState(if (on) T3Accent else BrandColors.PlateRaised, tween(400), label = "guide-switch")
    val thumb by animateDpAsState(if (on) 14.dp else 0.dp, tween(400, easing = Motion.Ease), label = "guide-thumb")
    Box(Modifier.size(width = 36.dp, height = 22.dp).background(track, PillShape).padding(3.dp)) {
        Box(Modifier.offset(x = thumb).size(16.dp).background(if (on) Color.White else BrandColors.Steel, CircleShape))
    }
}

@Composable
private fun fade(shown: Boolean): Float {
    val alpha by animateFloatAsState(if (shown) 1f else 0f, tween(450), label = "guide-fade")
    return alpha
}
