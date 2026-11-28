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
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.novavpn.app.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// The design frame (tools/orb_design_frame.png) is split into two images by tools/generate_orb_assets.py:
//   orb_base     1170 px square: glowing edge + bloom + plain dark body. Sphere radius is 443 px in it.
//   orb_ribbons   780 px square: the glowing ribbons from inside the sphere, as colour + transparency, same scale.
private const val BASE_PX = 1170f
private const val RIBBONS_PX = 780f
private const val SPHERE_R_PX = 443f

/**
 * The glowing lime orb from the design: overlapping translucent light ribbons inside a bright glowing edge.
 *
 * Like the map pin in Outrun, it is still images animated in code (no video, no frame sequence), so it is drawn
 * on every screen frame and stays smooth. At t = 0 the two images lie exactly on top of each other and give the
 * design frame back; after that the ribbons slowly turn, drift and swell, and two more copies of them (mirrored
 * and turned over) fade in and out on their own slow cycles, so the ribbons keep crossing and re-forming.
 * The edge and bloom never move.
 *
 * [speed] > 1 makes everything move faster (used while connecting).
 */
@Composable
fun OrbView(modifier: Modifier = Modifier, speed: Float = 1f) {
    val base = ImageBitmap.imageResource(R.drawable.orb_base)
    val ribbons = ImageBitmap.imageResource(R.drawable.orb_ribbons)

    val infinite = rememberInfiniteTransition(label = "orb")
    // One loop of 90 s. Every motion below is a whole number of cycles per loop, so it repeats without a jump,
    // and every motion is zero at t = 0, so the loop always passes through the exact design frame.
    val t by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween((90000 / speed).toInt(), easing = LinearEasing)),
        label = "t",
    )

    Canvas(modifier) {
        val c = center
        val r = size.minDimension / 2f * 0.76f      // sphere radius on screen
        val px = r / SPHERE_R_PX                    // screen pixels per image pixel

        fun place(imgPx: Float): Pair<IntOffset, IntSize> {
            val side = (imgPx * px).roundToInt()
            return IntOffset((c.x - side / 2f).roundToInt(), (c.y - side / 2f).roundToInt()) to IntSize(side, side)
        }

        // Edge, bloom and dark body: exactly as designed, never moves.
        val (baseOffset, baseSize) = place(BASE_PX)
        drawImage(image = base, dstOffset = baseOffset, dstSize = baseSize, filterQuality = FilterQuality.Medium)

        val (ribOffset, ribSize) = place(RIBBONS_PX)
        fun ribbonLayer(dx: Float, dy: Float, deg: Float, zoom: Float, alpha: Float, mirror: Boolean) {
            if (alpha <= 0.01f) return
            withTransform({
                translate(dx, dy)
                rotate(deg, c)
                scale(if (mirror) -zoom else zoom, zoom, c)
            }) {
                drawImage(
                    image = ribbons,
                    dstOffset = ribOffset,
                    dstSize = ribSize,
                    alpha = alpha.coerceIn(0f, 1f),
                    filterQuality = FilterQuality.Medium,
                )
            }
        }

        // Main ribbons: the design's own, slowly turning and drifting (all zero at t = 0).
        ribbonLayer(
            dx = 0.04f * r * sin(3f * t), dy = 0.04f * r * sin(2f * t),
            deg = 20f * sin(2f * t), zoom = 1f + 0.03f * sin(4f * t),
            alpha = 1f, mirror = false,
        )
        // Mirrored copy: fades in and out (0 at t = 0), turning the other way.
        ribbonLayer(
            dx = 0.05f * r * sin(5f * t), dy = -0.04f * r * sin(3f * t),
            deg = -22f * sin(3f * t), zoom = 1.02f + 0.03f * (1f - cos(4f * t)) / 2f,
            alpha = 0.30f * (1f - cos(3f * t)) / 2f, mirror = true,
        )
        // Turned-over copy: slower cycle.
        ribbonLayer(
            dx = -0.04f * r * sin(4f * t), dy = 0.05f * r * sin(5f * t),
            deg = 170f + 14f * sin(5f * t), zoom = 1.04f + 0.03f * (1f - cos(2f * t)) / 2f,
            alpha = 0.25f * (1f - cos(2f * t)) / 2f, mirror = false,
        )
    }
}
