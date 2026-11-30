package com.novavpn.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import com.novavpn.app.ui.theme.Nova
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

private const val STAR_LOOP_S = 60f
private const val STAR_TAU = 6.2831855f

/** One star: position as a fraction of the screen, size (dp), peak brightness, blink period (s) and phase. */
private class Star(val x: Float, val y: Float, val size: Float, val peak: Float, val period: Float, val phase: Float)

// Blink periods all divide STAR_LOOP_S, so the clock can wrap without a jump.
private val PERIODS = floatArrayOf(6f, 10f, 12f, 15f, 20f)

private fun makeStars(count: Int): List<Star> {
    val rnd = java.util.Random(11)
    return List(count) {
        Star(
            x = rnd.nextFloat(),
            y = rnd.nextFloat(),
            size = 0.5f + rnd.nextFloat() * 0.7f,
            peak = 0.30f + rnd.nextFloat() * 0.45f,
            period = PERIODS[rnd.nextInt(PERIODS.size)],
            phase = rnd.nextFloat() * STAR_TAU,
        )
    }
}

/**
 * A sparse field of tiny, dim stars behind the planet. Each one blinks on its own rhythm: it fades up, glints briefly
 * and drops back to nothing, so the sky always looks slightly broken up and no two stars are lit together.
 */
@Composable
fun StarField(modifier: Modifier = Modifier, count: Int = 34) {
    val stars = remember(count) { makeStars(count) }
    val density = LocalDensity.current.density
    val clock = rememberInfiniteTransition(label = "stars")
    val t by clock.animateFloat(
        0f, STAR_LOOP_S,
        infiniteRepeatable(tween((STAR_LOOP_S * 1000).toInt(), easing = LinearEasing), RepeatMode.Restart),
        label = "starClock",
    )
    val colour = Nova.White
    Canvas(modifier) {
        for (s in stars) {
            // Only the top part of each wave is visible, so the star is dark most of the time
            val wave = sin(STAR_TAU * t / s.period + s.phase)
            val a = ((wave - 0.35f) / 0.65f).coerceIn(0f, 1f).pow(1.5f) * s.peak
            if (a < 0.02f) continue
            drawCircle(
                color = colour.copy(alpha = a),
                radius = max(s.size * density, 0.8f),
                center = Offset(s.x * size.width, s.y * size.height),
            )
        }
    }
}
