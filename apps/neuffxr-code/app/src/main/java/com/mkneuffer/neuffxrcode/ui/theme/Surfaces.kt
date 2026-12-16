package com.mkneuffer.neuffxrcode.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

val PillShape = RoundedCornerShape(50)

/** The outer shell of a window or of the HUD: near black, a faint shade from the top, a thin edge. */
fun Modifier.shell(shape: Shape): Modifier = this
    .clip(shape)
    .background(Brush.verticalGradient(listOf(BrandColors.WindowTop, BrandColors.Window)))
    .border(1.dp, BrandColors.HairlineStrong, shape)

/** A card on a shell: one step lighter, outlined by a hairline instead of a shadow. */
fun Modifier.plate(shape: Shape): Modifier = this
    .clip(shape)
    .background(BrandColors.Plate)
    .border(1.dp, BrandColors.Hairline, shape)
