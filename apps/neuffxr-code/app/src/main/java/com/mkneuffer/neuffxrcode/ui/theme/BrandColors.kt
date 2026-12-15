package com.mkneuffer.neuffxrcode.ui.theme

import androidx.compose.ui.graphics.Color
import com.mkneuffer.neuffxrcode.domain.usecase.CardTone

/** The palette from docs/BRAND.md. Everything is a shade of black; only card tones carry colour. */
object BrandColors {
    /** The window itself. Slightly see-through so the room is still felt behind it. */
    val Window = Color(0xF20B0C0E)
    /** Cards and panels, one step up from the window. */
    val Plate = Color(0xFF1E1F23)
    /** Pills and other small raised parts. */
    val PlateRaised = Color(0xFF2A2C31)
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
        CardTone.Working -> Steel
    }
}
