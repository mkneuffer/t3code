package com.mkneuffer.neuffxrcode.ui.theme

import androidx.compose.ui.graphics.Color
import com.mkneuffer.neuffxrcode.domain.usecase.CardTone

/** The palette from docs/BRAND.md. Card tones sit on the dark plate, never on bare glass. */
object BrandColors {
    val Plate = Color(0xE6131416)
    val PlateRaised = Color(0xFF1E1F23)
    val White = Color(0xFFF5F5F7)
    val Steel = Color(0xFF9A9EA8)
    val Approval = Color(0xFFFFB84D)
    val Question = Color(0xFFC9A2FF)
    val Failed = Color(0xFFFF6B6B)
    val Done = Color(0xFF6EE7A0)

    fun tone(tone: CardTone): Color = when (tone) {
        CardTone.Approval -> Approval
        CardTone.Question -> Question
        CardTone.Failed -> Failed
        CardTone.Done -> Done
    }
}
