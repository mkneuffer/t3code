package com.mkneuffer.neuffxrcode.ui.attention.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mkneuffer.neuffxrcode.R
import com.mkneuffer.neuffxrcode.data.live.ConnectionState
import com.mkneuffer.neuffxrcode.ui.attention.AttentionUiState
import com.mkneuffer.neuffxrcode.ui.theme.BrandColors
import com.mkneuffer.neuffxrcode.ui.theme.PillShape
import com.mkneuffer.neuffxrcode.ui.theme.plate
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text

@Composable
fun AttentionHeader(state: AttentionUiState, onStartHud: (() -> Unit)?) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.app_name), style = PicoTheme.typography.titleLarge, color = BrandColors.White)
            val working = state.attention.model.workingCount
            Text(
                text = if (working > 0) pluralStringResource(R.plurals.agents_working, working, working)
                else stringResource(R.string.tagline),
                style = PicoTheme.typography.bodyMedium,
                color = BrandColors.Steel,
            )
        }
        Spacer(Modifier.weight(1f))
        Text(
            text = when (val connection = state.connection) {
                ConnectionState.Demo -> stringResource(R.string.demo_mode)
                is ConnectionState.Connecting -> stringResource(R.string.server_connecting)
                is ConnectionState.Live -> connection.host
                is ConnectionState.Reconnecting -> stringResource(R.string.server_reconnecting)
            },
            style = PicoTheme.typography.labelMedium,
            color = BrandColors.Steel,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .widthIn(max = 220.dp)
                .border(1.dp, BrandColors.HairlineStrong, PillShape)
                .padding(horizontal = 14.dp, vertical = 7.dp),
        )
        if (onStartHud != null) {
            Spacer(Modifier.width(12.dp))
            AppButton(stringResource(R.string.hud_start), onStartHud, kind = ButtonKind.Primary)
        }
    }
}

/** Why the demo is back on screen: the paired server ended the session by itself. */
@Composable
fun SessionEnded(host: String, onOk: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().plate(RoundedCornerShape(20.dp)).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            stringResource(R.string.session_ended, host),
            style = PicoTheme.typography.bodyMedium,
            color = BrandColors.Body,
            modifier = Modifier.weight(1f),
        )
        AppButton(stringResource(R.string.session_ended_ok), onOk)
    }
}

/** What an empty list says before the first threads arrive. A paired server that stays silent gets some help. */
@Composable
fun loadingText(connection: ConnectionState): String =
    if (connection is ConnectionState.Connecting) stringResource(R.string.connecting_to, connection.host) else stringResource(R.string.loading)
