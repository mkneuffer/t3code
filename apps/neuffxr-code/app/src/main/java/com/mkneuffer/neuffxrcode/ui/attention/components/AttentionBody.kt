package com.mkneuffer.neuffxrcode.ui.attention.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import com.mkneuffer.neuffxrcode.domain.usecase.AttentionState
import com.mkneuffer.neuffxrcode.domain.usecase.ExpandedCard
import com.mkneuffer.neuffxrcode.ui.attention.Event

private const val OPEN_MS = 220
private const val FADE_OUT_MS = 90

// Keeps a long reply from pushing the card's buttons out of the window.
private val BODY_MAX = 160.dp

/**
 * The card list, or the one open card. Opening and closing is a single short cross-fade with
 * the height easing to its new value, so nothing jumps. It runs once per change and then stops.
 */
@Composable
fun AttentionBody(
    state: AttentionState,
    onEvent: (Event) -> Unit,
    onOpenThread: ((String) -> Unit)? = null,
    list: @Composable () -> Unit = { CardList(state, onEvent) },
) {
    // The closing card keeps drawing its last content while it fades out.
    val lastOpen = remember { arrayOfNulls<ExpandedCard>(1) }
    state.expanded?.let { lastOpen[0] = it }

    AnimatedContent(
        targetState = state.expanded?.card?.threadId,
        transitionSpec = {
            (fadeIn(tween(OPEN_MS, delayMillis = FADE_OUT_MS)) togetherWith fadeOut(tween(FADE_OUT_MS)))
                .using(SizeTransform(clip = false) { _, _ -> tween(OPEN_MS) })
        },
        label = "attention-body",
    ) { openId ->
        val open = if (openId == null) null else state.expanded ?: lastOpen[0]
        if (open != null) CardDetailPanel(open, onEvent, bodyMaxHeight = BODY_MAX, onOpenThread = onOpenThread) else list()
    }
}
