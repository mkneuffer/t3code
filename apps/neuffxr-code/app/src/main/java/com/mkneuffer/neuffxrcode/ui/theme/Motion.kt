package com.mkneuffer.neuffxrcode.ui.theme

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * The app's one set of movements. Everything that appears, leaves or changes place uses these, so
 * the whole app moves the same way: quick out, eased in, once, and then still.
 */
object Motion {
    const val IN_MS = 320
    const val OUT_MS = 110
    const val STAGGER_MS = 55

    /** Starts fast and settles gently. */
    val Ease = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** Going deeper: the new screen arrives from the right as the old one slips left. */
    fun forward(): ContentTransform = slide(1)

    /** Going back: the mirror of [forward]. */
    fun back(): ContentTransform = slide(-1)

    /** Moving between neighbours, such as tabs: [forward] when [to] is after [from], else [back]. */
    fun between(from: Int, to: Int): ContentTransform = slide(if (to >= from) 1 else -1)

    /** One thing replaced by another in place: the new one grows in slightly as it fades up. */
    fun swap(): ContentTransform =
        (fadeIn(tween(IN_MS, delayMillis = OUT_MS / 2, easing = Ease)) +
            scaleIn(tween(IN_MS, delayMillis = OUT_MS / 2, easing = Ease), initialScale = 0.96f)) togetherWith
            (fadeOut(tween(OUT_MS)) + scaleOut(tween(OUT_MS), targetScale = 1.02f))

    // The new screen starts fading up halfway through the old one leaving, so the window never dips dark.
    private fun slide(direction: Int): ContentTransform =
        (fadeIn(tween(IN_MS, delayMillis = OUT_MS / 2, easing = Ease)) +
            slideInHorizontally(tween(IN_MS + OUT_MS, easing = Ease)) { direction * it / 10 }) togetherWith
            (fadeOut(tween(OUT_MS)) + slideOutHorizontally(tween(OUT_MS)) { -direction * it / 20 })
}

/**
 * Fades this in while it rises into place, once, when it first shows. Give the pieces of a screen
 * rising [index] values and they arrive one after another.
 */
@Composable
fun Modifier.riseIn(index: Int = 0): Modifier {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(index.coerceAtMost(8) * Motion.STAGGER_MS.toLong())
        progress.animateTo(1f, tween(Motion.IN_MS, easing = Motion.Ease))
    }
    return graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * 18.dp.toPx()
    }
}
