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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import com.novavpn.app.ui.theme.Nova
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private const val LOOP_S = 60f
private const val SLOT_S = 2.4f          // a new shooting star may start every slot (divides LOOP_S)
private const val LIFE_S = 3.8f          // how long one star takes to cross the sky
private const val TAU = 6.2831855f

/**
 * One shooting star. It starts just outside the screen at [edge] (0..1 round the perimeter) and flies in a straight
 * line towards a point ([aimX], [aimY]) in the middle part of the screen, at [speed] screen-widths per second.
 */
private class Shooter(
    val start: Float, val edge: Float, val aimX: Float, val aimY: Float, val speed: Float, val peak: Float,
    /** true = flies in front of the planet, false = behind it */
    val front: Boolean,
)

private val SHOOTERS: List<Shooter> = run {
    val rnd = java.util.Random(23)
    List((LOOP_S / SLOT_S).toInt()) {
        Shooter(
            // Small jitter only: a star starts every 2.4-2.9 s and lives 3.8 s, so the sky never goes empty
            start = it * SLOT_S + rnd.nextFloat() * 0.5f,
            edge = rnd.nextFloat(),
            aimX = 0.2f + rnd.nextFloat() * 0.6f,
            aimY = 0.15f + rnd.nextFloat() * 0.55f,
            speed = 0.24f + rnd.nextFloat() * 0.10f,
            peak = 0.5f + rnd.nextFloat() * 0.4f,
            front = rnd.nextFloat() < 0.45f,
        )
    }
}

private fun fade(u: Float): Float {
    val inn = (u / 0.3f).coerceIn(0f, 1f)
    val out = ((LIFE_S - u) / 0.7f).coerceIn(0f, 1f)
    return inn * out
}

/**
 * Faint shooting stars drifting across the sky: a tiny bright point with a short soft tail, flying straight across
 * the screen in a few seconds from a random side. Use two layers: [front] = false behind the planet, true in front of
 * it (each star belongs to one layer, so some pass behind the planet and some over it).
 */
@Composable
fun ShootingStars(modifier: Modifier = Modifier, front: Boolean = false) {
    val density = LocalDensity.current.density
    val clock = rememberInfiniteTransition(label = "shootingStars")
    val t by clock.animateFloat(
        0f, LOOP_S,
        infiniteRepeatable(tween((LOOP_S * 1000).toInt(), easing = LinearEasing), RepeatMode.Restart),
        label = "shootingClock",
    )
    val colour = Nova.White
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val tail = 16f * density
        for (s in SHOOTERS) {
            if (s.front != front) continue
            val u = ((t - s.start) % LOOP_S + LOOP_S) % LOOP_S
            if (u > LIFE_S) continue
            // Start point on the perimeter, a little outside the screen
            val e = s.edge * 4f
            val side = e.toInt().coerceAtMost(3)
            val f = e - side
            val margin = 0.06f
            val sx = when (side) { 0 -> f * w; 1 -> w * (1f + margin); 2 -> (1f - f) * w; else -> -w * margin }
            val sy = when (side) { 0 -> -h * margin; 1 -> f * h; 2 -> h * (1f + margin); else -> (1f - f) * h }
            var dx = s.aimX * w - sx
            var dy = s.aimY * h - sy
            val len = hypot(dx, dy)
            dx /= len; dy /= len
            val dist = s.speed * w * u
            val head = Offset(sx + dx * dist, sy + dy * dist)
            val a = fade(u) * s.peak
            if (a < 0.02f) continue
            val back = Offset(head.x - dx * tail, head.y - dy * tail)
            drawLine(
                brush = Brush.linearGradient(
                    0f to colour.copy(alpha = a * 0.55f), 1f to Color.Transparent,
                    start = head, end = back,
                ),
                start = head, end = back, strokeWidth = 1f * density, cap = StrokeCap.Round,
            )
            drawCircle(colour.copy(alpha = a), radius = 1.1f * density, center = head)
        }
    }
}
