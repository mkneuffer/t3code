package com.mkneuffer.neuffxrcode.ui.connection

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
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
import com.mkneuffer.neuffxrcode.ui.theme.plate
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text

/** The Server tab: which server the app is on, and the way to pair with your own. */
@Composable
fun ConnectionPanel() {
    val viewModel: ConnectionViewModel = viewModel(factory = ConnectionViewModel.Factory)
    val state by viewModel.state.collectAsStateWithLifecycle()
    ConnectionContent(state, viewModel::onLinkChange, viewModel::connect, viewModel::useDemo, viewModel::setLiveReplies)
}

@Composable
fun ConnectionContent(
    state: ConnectionUiState,
    onLinkChange: (String) -> Unit,
    onConnect: () -> Unit,
    onUseDemo: () -> Unit,
    onLiveReplies: (Boolean) -> Unit,
) {
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        when (val connection = state.connection) {
            ConnectionState.Demo -> {
                PairForm(state, onLinkChange, onConnect)
                state.liveReplies?.let { LiveReplies(it, onLiveReplies) }
            }
            is ConnectionState.Connecting -> Paired(stringResource(R.string.server_connecting), connection.host, onUseDemo)
            is ConnectionState.Live -> Paired(stringResource(R.string.server_live), connection.host, onUseDemo)
            is ConnectionState.Reconnecting -> Paired(stringResource(R.string.server_reconnecting), connection.host, onUseDemo)
        }
    }
}

@Composable
private fun PairForm(state: ConnectionUiState, onLinkChange: (String) -> Unit, onConnect: () -> Unit) {
    Text(stringResource(R.string.server_demo_title), style = PicoTheme.typography.titleMedium, color = BrandColors.White)
    Text(stringResource(R.string.server_demo_body), style = PicoTheme.typography.bodyMedium, color = BrandColors.Body)
    PairFields(state, onLinkChange, onConnect)
    Text(stringResource(R.string.server_privacy), style = PicoTheme.typography.labelMedium, color = BrandColors.Steel)
}

/** The link field with Paste and Connect, shared by the Server tab and the first-launch welcome. */
@Composable
internal fun PairFields(state: ConnectionUiState, onLinkChange: (String) -> Unit, onConnect: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .plate(RoundedCornerShape(18.dp))
            .padding(horizontal = 20.dp, vertical = 16.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (state.link.isEmpty()) {
            Text(stringResource(R.string.server_link_hint), style = PicoTheme.typography.bodyMedium, color = BrandColors.Steel)
        }
        BasicTextField(
            value = state.link,
            onValueChange = onLinkChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = !state.pairing,
            textStyle = PicoTheme.typography.bodyMedium.copy(color = BrandColors.White),
            cursorBrush = SolidColor(BrandColors.White),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go, autoCorrectEnabled = false),
            keyboardActions = KeyboardActions(onGo = { onConnect() }),
        )
    }
    state.problem?.let {
        Text(problemText(it), style = PicoTheme.typography.bodyMedium, color = BrandColors.Failed)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        AppButton(
            text = stringResource(R.string.server_paste),
            onClick = { clipboard.getText()?.text?.let(onLinkChange) },
            enabled = !state.pairing,
        )
        AppButton(
            text = stringResource(if (state.pairing) R.string.server_connecting else R.string.server_connect),
            onClick = onConnect,
            kind = ButtonKind.Primary,
            enabled = !state.pairing && state.link.isNotBlank(),
        )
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
    AppButton(stringResource(R.string.server_use_demo), onUseDemo)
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
