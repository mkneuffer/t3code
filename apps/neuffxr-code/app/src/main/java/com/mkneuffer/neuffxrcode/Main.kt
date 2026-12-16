package com.mkneuffer.neuffxrcode

import com.mkneuffer.neuffxrcode.ui.thread.MODEL_URI_ARG
import com.mkneuffer.neuffxrcode.ui.thread.MODEL_WINDOW
import com.mkneuffer.neuffxrcode.ui.thread.ModelScreen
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
import com.pico.spatial.ui.foundation.dsl.Form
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
        // One window per opened thread, to the right of the last one (or of the Workspace).
        threadWindow(THREAD_WINDOW, ThreadPart.Conversation, THREAD_SIZE, beside = listOf(THREAD_WINDOW, WORKSPACE_WINDOW))
        // Companions are smaller and open under their thread, so everything stays in front of the user.
        // The second one lands beside the first, not on it.
        threadWindow(CHANGES_WINDOW, ThreadPart.Changes, COMPANION_SIZE, beside = listOf(OUTPUT_WINDOW), below = THREAD_WINDOW)
        threadWindow(OUTPUT_WINDOW, ThreadPart.Output, COMPANION_SIZE, beside = listOf(CHANGES_WINDOW), below = THREAD_WINDOW)
        // A model from a thread, as a volume in front of you at eye level. Placed beside the thread
        // window, the system put it several metres off by the wall, or on the floor, and it was easy to miss.
        WindowContainer(
            MODEL_WINDOW,
            form = Form.Volumetric,
            defaultSize = WindowContainerSize(width = 1000.dp, height = 1000.dp, depth = 1000.dp),
            enableMaterialBackground = false,
            placement = { Placement.none() },
        ) {
            PicoTheme { ModelScreen(bundle?.getString(MODEL_URI_ARG)) }
        }
        // The HUD: status at the edge of view, in passthrough.
        Stage(HUD_STAGE) {
            PicoTheme {
                HudScreen()
            }
        }
    }

private val THREAD_SIZE = WindowContainerSize(width = 720.dp, height = 640.dp)
private val COMPANION_SIZE = WindowContainerSize(width = 720.dp, height = 420.dp)

private fun SpatialAppScope.threadWindow(
    id: String,
    part: ThreadPart,
    size: WindowContainerSize,
    beside: List<String>,
    below: String? = null,
) =
    WindowContainer(
        id,
        defaultSize = size,
        // The app draws its own dark shell; the system's light glass would show at the corners.
        enableMaterialBackground = false,
        placement = {
            val side = beside.firstNotNullOfOrNull { anchor -> containers.lastOrNull { it.id == anchor } }
            val above = below?.let { anchor -> containers.lastOrNull { it.id == anchor } }
            when {
                side != null -> Placement.right(side)
                above != null -> Placement.bottom(above)
                else -> Placement.none()
            }
        },
    ) {
        PicoTheme { ThreadScreen(bundle?.getString(THREAD_ARG), part) }
    }
