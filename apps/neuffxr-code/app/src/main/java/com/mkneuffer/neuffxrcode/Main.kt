package com.mkneuffer.neuffxrcode

import com.mkneuffer.neuffxrcode.ui.attention.AttentionScreen
import com.mkneuffer.neuffxrcode.ui.hud.HUD_STAGE
import com.mkneuffer.neuffxrcode.ui.hud.HudScreen
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.foundation.dsl.DefaultWindowContainer
import com.pico.spatial.ui.foundation.dsl.SpatialAppScope
import com.pico.spatial.ui.foundation.dsl.Stage

fun mainApp(scope: SpatialAppScope) =
    with(scope) {
        // The doorway: what the launcher opens. The HUD is started from here.
        DefaultWindowContainer {
            PicoTheme {
                AttentionScreen()
            }
        }
        // The app itself: cards at the edge of view, in passthrough.
        Stage(HUD_STAGE) {
            PicoTheme {
                HudScreen()
            }
        }
    }
