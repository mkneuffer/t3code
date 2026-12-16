package com.mkneuffer.neuffxrcode

import androidx.compose.ui.unit.dp
import com.mkneuffer.neuffxrcode.ui.attention.AttentionScreen
import com.mkneuffer.neuffxrcode.ui.attention.WORKSPACE_WINDOW
import com.mkneuffer.neuffxrcode.ui.hud.HUD_STAGE
import com.mkneuffer.neuffxrcode.ui.hud.HudScreen
import com.mkneuffer.neuffxrcode.ui.thread.CHANGES_WINDOW
import com.mkneuffer.neuffxrcode.ui.thread.OUTPUT_WINDOW
import com.mkneuffer.neuffxrcode.ui.thread.THREAD_ARG
import com.mkneuffer.neuffxrcode.ui.thread.THREAD_WINDOW
import com.mkneuffer.neuffxrcode.ui.thread.ThreadPart
import com.mkneuffer.neuffxrcode.ui.thread.ThreadScreen
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.foundation.dsl.DefaultWindowContainer
import com.pico.spatial.ui.foundation.dsl.Placement
import com.pico.spatial.ui.foundation.dsl.SpatialAppScope
import com.pico.spatial.ui.foundation.dsl.Stage
import com.pico.spatial.ui.foundation.dsl.WindowContainer
import com.pico.spatial.ui.foundation.dsl.WindowContainerSize

fun mainApp(scope: SpatialAppScope) =
    with(scope) {
        // The doorway: what the launcher opens. The HUD is started from here.
        DefaultWindowContainer {
            PicoTheme {
                AttentionScreen()
            }
        }
        // One window per opened thread, beside the Workspace, each with optional companions.
        threadWindow(THREAD_WINDOW, ThreadPart.Conversation, OUTPUT_WINDOW, CHANGES_WINDOW, THREAD_WINDOW, WORKSPACE_WINDOW)
        threadWindow(CHANGES_WINDOW, ThreadPart.Changes, OUTPUT_WINDOW, THREAD_WINDOW)
        threadWindow(OUTPUT_WINDOW, ThreadPart.Output, CHANGES_WINDOW, THREAD_WINDOW)
        // The HUD: status at the edge of view, in passthrough.
        Stage(HUD_STAGE) {
            PicoTheme {
                HudScreen()
            }
        }
    }

private fun SpatialAppScope.threadWindow(id: String, part: ThreadPart, vararg anchors: String) =
    WindowContainer(
        id,
        defaultSize = WindowContainerSize(width = 720.dp, height = 640.dp),
        // Opens to the right of the first open anchor, so a second companion lands beside the first, not on it.
        placement = {
            anchors.firstNotNullOfOrNull { anchor -> containers.lastOrNull { it.id == anchor } }?.let { Placement.right(it) }
                ?: Placement.none()
        },
    ) {
        PicoTheme { ThreadScreen(bundle?.getString(THREAD_ARG), part) }
    }
