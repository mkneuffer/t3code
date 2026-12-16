package com.mkneuffer.neuffxrcode.ui.attention.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mkneuffer.neuffxrcode.R
import com.mkneuffer.neuffxrcode.ui.theme.BrandColors
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text

/** What the app is, the unofficial notice, and the license texts shipped in the APK. */
@Composable
fun AboutPanel() {
    val context = LocalContext.current
    // The same NOTICE file the repository carries, packaged as a raw resource at build time.
    val notice = remember { context.resources.openRawResource(R.raw.notice).bufferedReader().use { it.readText() } }
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.about_summary), style = PicoTheme.typography.bodyMedium, color = BrandColors.White)
        Text(stringResource(R.string.about_unofficial), style = PicoTheme.typography.bodyMedium, color = BrandColors.White)
        Text(stringResource(R.string.about_license), style = PicoTheme.typography.bodyMedium, color = BrandColors.Steel)
        Text(notice, style = PicoTheme.typography.labelMedium, color = BrandColors.Steel)
    }
}
