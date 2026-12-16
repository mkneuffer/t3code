package com.mkneuffer.neuffxrcode.ui.attention.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mkneuffer.neuffxrcode.R
import com.mkneuffer.neuffxrcode.ui.attention.AttentionUiState
import com.mkneuffer.neuffxrcode.ui.theme.BrandColors
import com.mkneuffer.neuffxrcode.ui.theme.PillShape
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text

@Composable
fun AttentionHeader(state: AttentionUiState, onStartHud: () -> Unit) {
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
        if (state.isDemo) {
            Text(
                text = stringResource(R.string.demo_mode),
                style = PicoTheme.typography.labelMedium,
                color = BrandColors.Steel,
                modifier = Modifier
                    .border(1.dp, BrandColors.HairlineStrong, PillShape)
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            )
            Spacer(Modifier.width(12.dp))
        }
        AppButton(stringResource(R.string.hud_start), onStartHud, kind = ButtonKind.Primary)
    }
}
