package com.mkneuffer.neuffxrcode.ui.attention.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mkneuffer.neuffxrcode.R
import com.mkneuffer.neuffxrcode.ui.theme.BrandColors
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text

enum class WorkspaceTab(val label: Int) {
    NeedsYou(R.string.tab_needs_you),
    Threads(R.string.tab_threads),
    About(R.string.tab_about),
}

@Composable
fun WorkspaceTabs(selected: WorkspaceTab, askingCount: Int, onSelect: (WorkspaceTab) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        WorkspaceTab.entries.forEach { tab ->
            val active = tab == selected
            val label = stringResource(tab.label)
            Box(
                modifier = Modifier
                    .heightIn(min = 56.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (active) BrandColors.PlateRaised else Color.Transparent)
                    .clickable { onSelect(tab) }
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (tab == WorkspaceTab.NeedsYou && askingCount > 0) "$label  $askingCount" else label,
                    style = PicoTheme.typography.titleMedium,
                    color = if (active) BrandColors.White else BrandColors.Steel,
                )
            }
        }
    }
}
