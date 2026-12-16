package com.mkneuffer.neuffxrcode.ui.connection

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mkneuffer.neuffxrcode.R
import com.mkneuffer.neuffxrcode.ui.attention.components.AppButton
import com.mkneuffer.neuffxrcode.ui.theme.BrandColors
import com.mkneuffer.neuffxrcode.ui.theme.plate
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text

/** First launch: what the app is, and the two ways in. Connecting your own computer leads. */
@Composable
fun WelcomePanel() {
    val viewModel: ConnectionViewModel = viewModel(factory = ConnectionViewModel.Factory)
    val state by viewModel.state.collectAsStateWithLifecycle()
    WelcomeContent(state, viewModel::onLinkChange, viewModel::connect, viewModel::tryDemo)
}

@Composable
fun WelcomeContent(
    state: ConnectionUiState,
    onLinkChange: (String) -> Unit,
    onConnect: () -> Unit,
    onTryDemo: () -> Unit,
) {
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.welcome_title), style = PicoTheme.typography.titleLarge, color = BrandColors.White)
            Text(stringResource(R.string.welcome_body), style = PicoTheme.typography.bodyMedium, color = BrandColors.Body)
        }

        Column(
            modifier = Modifier.fillMaxWidth().plate(RoundedCornerShape(24.dp)).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(R.string.welcome_connect_title),
                    style = PicoTheme.typography.titleMedium,
                    color = BrandColors.White,
                )
                Text(
                    stringResource(R.string.welcome_recommended),
                    style = PicoTheme.typography.labelMedium,
                    color = BrandColors.Done,
                    maxLines = 1,
                    modifier = Modifier
                        .background(BrandColors.Done.copy(alpha = 0.14f), RoundedCornerShape(50))
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
            Text(stringResource(R.string.welcome_connect_body), style = PicoTheme.typography.bodyMedium, color = BrandColors.Body)
            PairFields(state, onLinkChange, onConnect)
            Text(stringResource(R.string.server_privacy), style = PicoTheme.typography.labelMedium, color = BrandColors.Steel)
        }

        Row(
            modifier = Modifier.fillMaxWidth().plate(RoundedCornerShape(24.dp)).padding(24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.welcome_demo_title), style = PicoTheme.typography.titleMedium, color = BrandColors.White)
                Text(
                    text = stringResource(R.string.welcome_demo_body) +
                        if (state.liveReplies != null) " " + stringResource(R.string.welcome_demo_live) else "",
                    style = PicoTheme.typography.bodyMedium,
                    color = BrandColors.Steel,
                )
            }
            AppButton(stringResource(R.string.welcome_demo_button), onTryDemo, enabled = !state.pairing)
        }

        Text(stringResource(R.string.welcome_later), style = PicoTheme.typography.labelMedium, color = BrandColors.Steel)
    }
}
