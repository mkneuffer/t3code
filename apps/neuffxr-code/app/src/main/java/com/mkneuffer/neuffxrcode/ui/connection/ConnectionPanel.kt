package com.mkneuffer.neuffxrcode.ui.connection

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mkneuffer.neuffxrcode.R
import com.mkneuffer.neuffxrcode.data.live.ConnectionState
import com.mkneuffer.neuffxrcode.data.live.PairProblem
import com.mkneuffer.neuffxrcode.ui.attention.components.AppButton
import com.mkneuffer.neuffxrcode.ui.attention.components.ButtonKind
import com.mkneuffer.neuffxrcode.ui.theme.BrandColors
import com.mkneuffer.neuffxrcode.ui.theme.Motion
import com.mkneuffer.neuffxrcode.ui.theme.ScrollArea
import com.mkneuffer.neuffxrcode.ui.theme.plate
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text

/** The Server tab: which server the app is on, and the way to pair with your own. */
@Composable
fun ConnectionPanel() {
    val viewModel: ConnectionViewModel = viewModel(factory = ConnectionViewModel.Factory)
    val state by viewModel.state.collectAsStateWithLifecycle()
    val actions = remember(viewModel) { PairActions(viewModel::onAddressChange, viewModel::onCodeChange, viewModel::connect, viewModel::onLinkChange) }
    ConnectionContent(state, actions, viewModel::useDemo, viewModel::setLiveReplies, viewModel::restartTour)
}

@Composable
fun ConnectionContent(
    state: ConnectionUiState,
    actions: PairActions,
    onUseDemo: () -> Unit,
    onLiveReplies: (Boolean) -> Unit,
    onRestartTour: () -> Unit = {},
) {
    // Demo and paired swap in place; a change of status while paired only changes the words.
    AnimatedContent(
        targetState = state.connection == ConnectionState.Demo,
        transitionSpec = { Motion.swap() },
        label = "server",
    ) { demo ->
        ScrollArea(spacing = 16.dp) {
            val connection = state.connection
            when {
                demo -> {
                    PairForm(state, actions)
                    state.liveReplies?.let { LiveReplies(it, onLiveReplies) }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            stringResource(R.string.tour_restart_note),
                            style = PicoTheme.typography.bodyMedium,
                            color = BrandColors.Steel,
                            modifier = Modifier.weight(1f),
                        )
                        AppButton(stringResource(R.string.tour_restart), onRestartTour)
                    }
                }
                connection is ConnectionState.Connecting -> Paired(stringResource(R.string.server_connecting), connection.host, onUseDemo)
                connection is ConnectionState.Live -> Paired(stringResource(R.string.server_live), connection.host, onUseDemo)
                connection is ConnectionState.Reconnecting -> Paired(stringResource(R.string.server_reconnecting), connection.host, onUseDemo)
            }
        }
    }
}

@Composable
private fun PairForm(state: ConnectionUiState, actions: PairActions) {
    Text(stringResource(R.string.server_demo_title), style = PicoTheme.typography.titleMedium, color = BrandColors.White)
    Text(stringResource(R.string.server_demo_body), style = PicoTheme.typography.bodyMedium, color = BrandColors.Body)
    PairFields(state, actions)
    Text(stringResource(R.string.server_privacy), style = PicoTheme.typography.labelMedium, color = BrandColors.Steel)
}

/** Address, code or the whole link, and Connect; the Server tab, the welcome and the guide's last step all use it. */
@Composable
internal fun PairFields(state: ConnectionUiState, actions: PairActions) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AddressField(state, actions, Modifier.weight(3f))
        CodeField(state, actions, Modifier.weight(2f))
    }
    LinkField(state, actions, Modifier.fillMaxWidth())
    state.problem?.let {
        Text(problemText(it), style = PicoTheme.typography.bodyMedium, color = BrandColors.Failed)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        AppButton(
            text = stringResource(if (state.pairing) R.string.server_connecting else R.string.server_connect),
            onClick = actions.onConnect,
            kind = ButtonKind.Primary,
            enabled = !state.pairing && (state.address.isNotBlank() || state.link.isNotBlank()),
        )
    }
}

/** The whole pairing link, typed or pasted with the headset's keyboard; it fills address and code. */
@Composable
internal fun LinkField(state: ConnectionUiState, actions: PairActions, modifier: Modifier = Modifier) {
    Field(
        label = stringResource(R.string.server_link),
        hint = stringResource(R.string.server_link_hint),
        value = state.link,
        onChange = actions.onLink,
        enabled = !state.pairing,
        options = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done, autoCorrectEnabled = false),
        modifier = modifier,
    )
}

@Composable
internal fun AddressField(state: ConnectionUiState, actions: PairActions, modifier: Modifier = Modifier) {
    Field(
        label = stringResource(R.string.server_address),
        hint = stringResource(R.string.server_address_hint),
        value = state.address,
        onChange = actions.onAddress,
        enabled = !state.pairing,
        options = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next, autoCorrectEnabled = false),
        modifier = modifier,
    )
}

@Composable
internal fun CodeField(state: ConnectionUiState, actions: PairActions, modifier: Modifier = Modifier, onGo: (() -> Unit)? = actions.onConnect) {
    Field(
        label = stringResource(R.string.server_code),
        hint = stringResource(R.string.server_code_hint),
        value = state.code,
        onChange = actions.onCode,
        enabled = !state.pairing,
        options = KeyboardOptions(
            capitalization = KeyboardCapitalization.Characters,
            keyboardType = KeyboardType.Ascii,
            imeAction = if (onGo != null) ImeAction.Go else ImeAction.Done,
            autoCorrectEnabled = false,
        ),
        onGo = onGo,
        modifier = modifier,
    )
}

/** What the pairing fields can do. */
class PairActions(
    val onAddress: (String) -> Unit,
    val onCode: (String) -> Unit,
    val onConnect: () -> Unit,
    val onLink: (String) -> Unit,
)

@Composable
internal fun Field(
    label: String,
    hint: String,
    value: String,
    onChange: (String) -> Unit,
    enabled: Boolean,
    options: KeyboardOptions,
    modifier: Modifier = Modifier,
    onGo: (() -> Unit)? = null,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = PicoTheme.typography.labelMedium, color = BrandColors.Steel)
        val focus = remember { FocusRequester() }
        val keyboard = LocalSoftwareKeyboardController.current
        // The whole box takes the pinch, not only the line of text inside it.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .plate(RoundedCornerShape(18.dp))
                .clickable(enabled = enabled, interactionSource = null, indication = null) {
                    focus.requestFocus()
                    keyboard?.show()
                }
                .padding(horizontal = 20.dp, vertical = 16.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (value.isEmpty()) Text(hint, style = PicoTheme.typography.bodyMedium, color = BrandColors.Steel, maxLines = 1)
            BasicTextField(
                value = value,
                onValueChange = onChange,
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                singleLine = true,
                enabled = enabled,
                textStyle = PicoTheme.typography.bodyMedium.copy(color = BrandColors.White),
                cursorBrush = SolidColor(BrandColors.White),
                keyboardOptions = options,
                keyboardActions = KeyboardActions(onGo = { onGo?.invoke() }),
            )
        }
    }
}

/** The one place demo mode can use the network, with its switch and what it sends. */
@Composable
private fun LiveReplies(on: Boolean, onChange: (Boolean) -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().plate(RoundedCornerShape(18.dp)).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                stringResource(R.string.live_replies_title),
                style = PicoTheme.typography.titleMedium,
                color = BrandColors.White,
                modifier = Modifier.weight(1f),
            )
            AppButton(
                text = stringResource(if (on) R.string.live_replies_on else R.string.live_replies_off),
                onClick = { onChange(!on) },
                kind = if (on) ButtonKind.Primary else ButtonKind.Secondary,
            )
        }
        Text(stringResource(R.string.live_replies_body), style = PicoTheme.typography.labelMedium, color = BrandColors.Steel)
    }
}

@Composable
private fun Paired(status: String, host: String, onUseDemo: () -> Unit) {
    Text(status, style = PicoTheme.typography.titleMedium, color = BrandColors.White)
    Text(host, style = PicoTheme.typography.bodyMedium, color = BrandColors.Body)
    Text(stringResource(R.string.server_paired_body), style = PicoTheme.typography.bodyMedium, color = BrandColors.Steel)
    // Leaving forgets the session and a code works once, so one stray pinch must not cost a new code.
    var confirming by remember { mutableStateOf(false) }
    if (!confirming) {
        AppButton(stringResource(R.string.server_use_demo), { confirming = true })
    } else {
        Text(stringResource(R.string.server_unpair_confirm), style = PicoTheme.typography.bodyMedium, color = BrandColors.Body)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppButton(stringResource(R.string.voice_cancel), { confirming = false }, kind = ButtonKind.Quiet)
            AppButton(stringResource(R.string.server_unpair_yes), onUseDemo)
        }
    }
}

@Composable
private fun problemText(problem: PairProblem): String = stringResource(
    when (problem) {
        PairProblem.NotALink -> R.string.server_problem_not_a_link
        PairProblem.NotSecure -> R.string.server_problem_not_secure
        PairProblem.Refused -> R.string.server_problem_refused
        PairProblem.Unreachable -> R.string.server_problem_unreachable
        PairProblem.Unexpected -> R.string.server_problem_unexpected
    },
)
