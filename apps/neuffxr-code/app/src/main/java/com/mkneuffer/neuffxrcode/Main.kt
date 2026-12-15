package com.mkneuffer.neuffxrcode

import com.mkneuffer.neuffxrcode.ui.attention.AttentionScreen
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.foundation.dsl.DefaultWindowContainer
import com.pico.spatial.ui.foundation.dsl.SpatialAppScope

fun mainApp(scope: SpatialAppScope) =
    with(scope) {
        DefaultWindowContainer {
            PicoTheme {
                AttentionScreen()
            }
        }
    }
