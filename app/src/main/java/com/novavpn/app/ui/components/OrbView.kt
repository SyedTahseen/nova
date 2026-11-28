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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.novavpn.app.R
import com.novavpn.app.ui.theme.Nova
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The glowing lime sphere with smoke inside.
 *
 * Same idea as the map pin in Outrun: still images, animated in code. The smoke is two still textures
 * (res/drawable-nodpi/orb_smoke_a.webp and _b.webp, made by tools/generate_orb_textures.py). Three layers
 * (A, B and a mirrored A) each drift on their own slow path, turn a little, breathe in size and fade in and out,
 * so the smoke keeps changing without any video or frame sequence. It is drawn every screen frame, so it is smooth.
 *
 * Inside: dark middle, colour and glow gathered at the edge. [speed] > 1 makes everything move faster.
 */
@Composable
fun OrbView(modifier: Modifier = Modifier, speed: Float = 1f) {
    val smokeA = ImageBitmap.imageResource(R.drawable.orb_smoke_a)
    val smokeB = ImageBitmap.imageResource(R.drawable.orb_smoke_b)

    val infinite = rememberInfiniteTransition(label = "orb")
    // One loop of 90 s. Every motion below uses a whole number of cycles per loop, so it repeats without a jump.
    val t by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween((90000 / speed).toInt(), easing = LinearEasing)),
        label = "t",
    )

    Canvas(modifier) {
        val c = center
        val r = size.minDimension / 2f * 0.76f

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

        // Body: dark olive through the middle, colour and glow gathered at the edge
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

        // Smoke layers, clipped to the sphere. Each texture is drawn 3x the sphere's radius wide, so moving it
        // never uncovers an edge (the texture fades to nothing at its own round edge anyway).
        val side = (3f * r).roundToInt()
        val dst = IntSize(side, side)
        val dstOffset = IntOffset((c.x - side / 2f).roundToInt(), (c.y - side / 2f).roundToInt())

        clipPath(Path().apply { addOval(Rect(c, r)) }) {
            fun drawLayer(img: ImageBitmap, dx: Float, dy: Float, deg: Float, zoom: Float, alpha: Float, mirror: Boolean) {
                withTransform({
                    translate(dx, dy)
                    rotate(deg, c)
                    scale(if (mirror) -zoom else zoom, zoom, c)
                }) {
                    drawImage(
                        image = img,
                        dstOffset = dstOffset,
                        dstSize = dst,
                        alpha = alpha.coerceIn(0f, 1f),
                        filterQuality = FilterQuality.Medium,
                    )
                }
            }

            // A: drifts on a lazy loop, turns a little each way
            drawLayer(
                smokeA,
                dx = 0.18f * r * cos(3f * t), dy = 0.18f * r * sin(4f * t),
                deg = 14f * sin(2f * t), zoom = 1f + 0.06f * sin(5f * t),
                alpha = 0.82f + 0.18f * sin(3f * t + 1f), mirror = false,
            )
            // B: a different picture on a different path, turning the other way
            drawLayer(
                smokeB,
                dx = 0.20f * r * sin(5f * t + 1f), dy = 0.20f * r * cos(3f * t),
                deg = -16f * sin(3f * t + 2f), zoom = 1f + 0.07f * cos(4f * t),
                alpha = 0.72f + 0.28f * sin(2f * t + 2f), mirror = false,
            )
            // C: A again, mirrored, so the same shapes never line up twice
            drawLayer(
                smokeA,
                dx = 0.16f * r * sin(4f * t + 2f), dy = 0.16f * r * cos(5f * t),
                deg = 12f * sin(4f * t + 1f), zoom = 1.05f + 0.05f * sin(3f * t),
                alpha = 0.55f + 0.25f * sin(5f * t + 3f), mirror = true,
            )
        }
    }
}
