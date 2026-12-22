package com.mkneuffer.neuffxrcode.ui.attention.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import com.mkneuffer.neuffxrcode.domain.usecase.AttentionState
import com.mkneuffer.neuffxrcode.domain.usecase.ExpandedCard
import com.mkneuffer.neuffxrcode.ui.attention.Event
import com.mkneuffer.neuffxrcode.ui.theme.Motion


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
    reconnecting: Boolean = false,
    list: @Composable () -> Unit = { CardList(state, onEvent) },
) {
    // The closing card keeps drawing its last content while it fades out.
    val lastOpen = remember { arrayOfNulls<ExpandedCard>(1) }
    state.expanded?.let { lastOpen[0] = it }

    AnimatedContent(
        targetState = state.expanded?.card?.threadId,
        transitionSpec = {
            Motion.swap().using(SizeTransform(clip = false) { _, _ -> tween(Motion.IN_MS, easing = Motion.Ease) })
        },
        label = "attention-body",
    ) { openId ->
        val open = if (openId == null) null else state.expanded ?: lastOpen[0]
        if (open != null) CardDetailPanel(open, onEvent, bodyMaxHeight = BODY_MAX, onOpenThread = onOpenThread, reconnecting = reconnecting) else list()
    }
}
