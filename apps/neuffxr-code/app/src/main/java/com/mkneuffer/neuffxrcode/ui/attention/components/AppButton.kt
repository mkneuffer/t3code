package com.mkneuffer.neuffxrcode.ui.attention.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mkneuffer.neuffxrcode.domain.usecase.CardTone
import com.mkneuffer.neuffxrcode.ui.theme.BrandColors
import com.mkneuffer.neuffxrcode.ui.theme.HoverLift
import com.mkneuffer.neuffxrcode.ui.theme.PillShape
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect

/** [Primary] is the one action a card is asking for; there is at most one per card. */
enum class ButtonKind { Primary, Secondary, Quiet }

/** The app's own button: white for the main action, charcoal for the rest, bare for ways out. */
@Composable
fun AppButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.Secondary,
    enabled: Boolean = true,
) {
    val fill = when (kind) {
        ButtonKind.Primary -> BrandColors.White
        ButtonKind.Secondary -> BrandColors.PlateRaised
        ButtonKind.Quiet -> Color.Transparent
    }
    HoverLift(
        onClick = onClick,
        modifier = modifier.alpha(if (enabled) 1f else 0.4f),
        surface = Modifier
            .heightIn(min = 52.dp)
            .clip(PillShape)
            .background(fill)
            .then(if (kind == ButtonKind.Secondary) Modifier.border(1.dp, BrandColors.Hairline, PillShape) else Modifier),
        padding = PaddingValues(horizontal = if (kind == ButtonKind.Quiet) 16.dp else 24.dp),
        enabled = enabled,
    ) {
        Text(
            text = text,
            style = PicoTheme.typography.titleMedium,
            color = when (kind) {
                ButtonKind.Primary -> BrandColors.Ink
                ButtonKind.Secondary -> BrandColors.White
                ButtonKind.Quiet -> BrandColors.Steel
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A thread's status as a small tinted label. The only place colour appears. */
@Composable
fun ToneChip(tone: CardTone, modifier: Modifier = Modifier) {
    val color = BrandColors.tone(tone)
    Text(
        text = toneLabel(tone),
        style = PicoTheme.typography.labelMedium,
        color = color,
        maxLines = 1,
        modifier = modifier
            .background(color.copy(alpha = 0.14f), PillShape)
            .padding(horizontal = 12.dp, vertical = 5.dp),
    )
}
