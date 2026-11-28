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
 *  - inside: soft smoke. Streams of puffs travel along smooth curved flow lines, spreading and fading as they go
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

        // Body: dark olive through the middle 72%, colour and glow gathered at the edge
        drawCircle(
            brush = Brush.radialGradient(
                0f to Nova.OrbDeep,
                0.72f to Nova.OrbDeep,
                0.87f to Nova.OrbMid,
                0.94f to Nova.OrbBright,
                1f to Nova.OrbGlow,
                center = c,
                radius = r,
            ),
            radius = r,
            center = c,
        )

        clipPath(Path().apply { addOval(Rect(c, r)) }) {
            val streams = 7
            val puffs = 12
            for (i in 0 until streams) {
                val loops = 2 + i % 2                                  // whole number -> seamless loop
                // Each stream has one source and one smooth curved flow line that all its puffs follow.
                val sx = c.x + r * (-0.7f + 1.4f * hash(i, 0, 1))
                val sy = c.y + r * (0.05f + 0.75f * hash(i, 0, 2))
                val heading = -PI.toFloat() / 2f + (hash(i, 0, 3) - 0.5f) * 2.2f   // mostly upward, some sideways
                val bend = (hash(i, 0, 4) - 0.5f) * 0.9f * r                       // the flow line curves gently
                val reach = r * (1.0f + 0.4f * hash(i, 0, 5))                      // how far a puff travels in its life
                val dx = cos(heading); val dy = sin(heading)
                val px = -dy; val py = dx
                val tint = lerp(Nova.Lime, Color.White, 0.25f + 0.25f * hash(i, 0, 6))

                for (k in 0 until puffs) {
                    val x = loops * t / tau + i * 0.37f + k.toFloat() / puffs
                    val a = x - floor(x)                                 // age of this puff, 0..1
                    val env = sin(PI.toFloat() * a).let { it * it }      // fade in, fade out
                    if (env < 0.01f) continue

                    // the puff just moves along the flow line: forward + a smooth bend (no wriggling)
                    val cx = sx + dx * reach * a + px * bend * a * a
                    val cy = sy + dy * reach * a + py * bend * a * a
                    val pr = r * (0.07f + 0.16f * a)                     // spreads as it ages

                    drawCircle(
                        brush = Brush.radialGradient(
                            0f to tint.copy(alpha = 0.14f * env),
                            1f to Color.Transparent,
                            center = Offset(cx, cy),
                            radius = pr,
                        ),
                        radius = pr,
                        center = Offset(cx, cy),
                    )
                }
            }
        }
    }
}

/** Repeatable pseudo-random number in 0..1 for an (a, b, slot) triple. */
private fun hash(a: Int, b: Int, slot: Int): Float {
    val v = sin(a * 127.1f + b * 311.7f + slot * 74.7f) * 43758.547f
    return v - floor(v)
}
