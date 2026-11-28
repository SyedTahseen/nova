package com.novavpn.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import com.novavpn.app.ui.theme.Nova
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * The glowing lime sphere. Plain Canvas drawing (no shaders), so it is light and works on every API level.
 *
 *  - outer ~15% of the radius: bright glowing edge (from the base gradient)
 *  - inside: soft translucent smoke rays that fade in, drift and fade out; they sweep around the middle, so the
 *    centre is left slightly clear without any dark disc
 *
 * [speed] > 1 makes the smoke move faster (used while connecting).
 */
@Composable
fun OrbView(modifier: Modifier = Modifier, speed: Float = 1f) {
    val infinite = rememberInfiniteTransition(label = "orb")
    val t by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween((48000 / speed).toInt(), easing = LinearEasing)),
        label = "t",
    )

    Canvas(modifier) {
        val c = center
        val r = size.minDimension / 2f * 0.76f
        val tau = 2f * PI.toFloat()

        // Outer glow
        drawCircle(
            brush = Brush.radialGradient(
                0f to Nova.Lime.copy(alpha = 0.42f),
                0.55f to Nova.Lime.copy(alpha = 0.14f),
                1f to Color.Transparent,
                center = c,
                radius = r * 1.5f,
            ),
            radius = r * 1.5f,
            center = c,
        )

        // Body: dark olive inside, bright glowing band over the outer ~15%
        drawCircle(
            brush = Brush.radialGradient(
                0f to Nova.OrbDeep,
                0.5f to Nova.OrbMid,
                0.85f to Nova.OrbBright,
                1f to Nova.OrbGlow,
                center = c,
                radius = r,
            ),
            radius = r,
            center = c,
        )

        clipPath(Path().apply { addOval(Rect(c, r)) }) {
            val count = 9
            for (i in 0 until count) {
                val n = 2 + i % 3                                  // 2–4 lives per loop -> seamless repeat
                val x = n * t / tau + i * 0.37f
                val u = x - floor(x)                               // progress through this life, 0..1
                val life = ((floor(x).toInt() % n) + n) % n        // which life (new random layout each time)
                val env = sin(PI.toFloat() * u).let { it * it }    // fade in, fade out
                if (env < 0.01f) continue

                // Where it lives: ring-shaped zone between 0.45r and 0.80r, so the very middle stays clear.
                val ang0 = hash(i, life, 1) * tau
                val rad0 = 0.45f + 0.35f * hash(i, life, 2)
                val sweep = (hash(i, life, 3) - 0.5f) * 1.6f       // slowly slides around the middle
                val a = ang0 + sweep * (u - 0.5f)
                val hx = c.x + cos(a) * r * rad0
                val hy = c.y + sin(a) * r * rad0

                // Direction: roughly sideways to the radius (sweeping round the centre), tilted a little.
                val dirA = a + PI.toFloat() / 2f + (hash(i, life, 4) - 0.5f) * 1.0f + 0.5f * (u - 0.5f)
                val dx = cos(dirA); val dy = sin(dirA)
                val px = -dy; val py = dx
                val len = r * (0.6f + 0.4f * hash(i, life, 5))
                val amp = r * (0.06f + 0.10f * hash(i, life, 6))
                val seed = hash(i, life, 7) * tau

                // four points along the ray, nudged sideways by a travelling wave -> a gentle S that keeps moving
                fun q(j: Int): Offset {
                    val along = (j - 1.5f) * len / 3f
                    val wob = amp * sin(tau * (u + 0.27f * j) + seed)
                    return Offset(hx + dx * along + px * wob, hy + dy * along + py * wob)
                }
                val q0 = q(0); val q1 = q(1); val q2 = q(2); val q3 = q(3)
                val path = Path().apply {
                    moveTo(q0.x, q0.y)
                    cubicTo(q1.x, q1.y, q2.x, q2.y, q3.x, q3.y)
                }

                val tint = lerp(Nova.Lime, Color.White, (i % 4) / 5f)
                val w = r * (0.09f + 0.05f * hash(i, life, 8)) * (0.7f + 0.8f * u)   // spreads as it ages

                // feathered edge -> body -> brighter core: reads as translucent smoke, not a line
                drawPath(path, tint.copy(alpha = 0.07f * env), style = Stroke(w * 1.7f, cap = StrokeCap.Round))
                drawPath(path, tint.copy(alpha = 0.12f * env), style = Stroke(w, cap = StrokeCap.Round))
                drawPath(path, tint.copy(alpha = 0.17f * env), style = Stroke(w * 0.4f, cap = StrokeCap.Round))
            }
        }
    }
}

/** Repeatable pseudo-random number in 0..1 for an (a, b, slot) triple. */
private fun hash(a: Int, b: Int, slot: Int): Float {
    val v = sin(a * 127.1f + b * 311.7f + slot * 74.7f) * 43758.547f
    return v - floor(v)
}
