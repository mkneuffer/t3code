package com.mkneuffer.neuffxrcode.ui.attention.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mkneuffer.neuffxrcode.R
import com.mkneuffer.neuffxrcode.ui.theme.BrandColors
import com.mkneuffer.neuffxrcode.ui.theme.Motion
import com.mkneuffer.neuffxrcode.ui.theme.PillShape
import com.mkneuffer.neuffxrcode.ui.theme.plate
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect

enum class WorkspaceTab(val label: Int) {
    NeedsYou(R.string.tab_needs_you),
    Threads(R.string.tab_threads),
    Server(R.string.tab_server),
    About(R.string.tab_about),
}

/** One dark track with the open tab raised on it. */
@Composable
fun WorkspaceTabs(selected: WorkspaceTab, askingCount: Int, onSelect: (WorkspaceTab) -> Unit) {
    Row(
        modifier = Modifier.plate(PillShape).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        WorkspaceTab.entries.forEach { tab ->
            val active = tab == selected
            val fill by animateColorAsState(if (active) BrandColors.PlateRaised else Color.Transparent, tween(Motion.IN_MS, easing = Motion.Ease), label = "tab-fill")
            val ink by animateColorAsState(if (active) BrandColors.White else BrandColors.Steel, tween(Motion.IN_MS, easing = Motion.Ease), label = "tab-ink")
            Row(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(PillShape)
                    .background(fill)
                    .spatialHoverEffect().clickable { onSelect(tab) }
                    .padding(horizontal = 22.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(tab.label),
                    style = PicoTheme.typography.titleMedium,
                    color = ink,
                )
                if (tab == WorkspaceTab.NeedsYou && askingCount > 0) {
                    Text(
                        text = askingCount.toString(),
                        style = PicoTheme.typography.labelMedium,
                        color = BrandColors.Ink,
                        modifier = Modifier.background(BrandColors.White, PillShape).padding(horizontal = 9.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}
