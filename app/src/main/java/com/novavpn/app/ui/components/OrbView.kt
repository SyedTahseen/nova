package com.novavpn.app.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalDensity
import com.novavpn.app.ui.theme.Nova
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

// A planet with two orbit rings, drawn in code (no pictures, no meshes):
//  - the sphere is a gradient with soft blobs of colour sitting on it at fixed longitudes/latitudes; as the planet
//    turns, the blobs travel across it with the right foreshortening and fade over the edge, like a real globe.
//    A frosted rim, a soft highlight, a darker lower-right and a fine grain give it the matte look of the design.
//  - the rings are real 3D circles that wobble slowly. Their far halves are drawn behind the sphere and their near
//    halves in front of it, dimmer the further away they are. Dots travel along them.
// Every period divides LOOP_S, so the clock can wrap without a visible jump.

private const val LOOP_S = 60f
private const val TAU = 6.2831855f
private const val DEG = 0.017453292f
private const val SEGMENTS = 140
private const val EQUATOR_VIEW = 23.6f   // degrees below the equator we look from (the main ring's tilt gives this)

/** Colours of the planet. Swap this for another one to recolour everything. */
class PlanetPalette(
    /** Top to bottom colours of the sphere's base gradient. */
    val base: List<Color>,
    /** The soft colour blobs on the surface: violet, magenta, red, orange, yellow in the design. */
    val blobs: List<Color>,
    /** Hue used for the frosted rim. */
    val frost: Color = Color(0xFFE6DDF2),
    /** Pale and deep patches scattered over the surface, so the turning is easy to see. */
    val light: Color = Color(0xFFFFE9D6),
    val dark: Color = Color(0xFF3B0B33),
) {
    companion object {
        val Design = PlanetPalette(
            base = listOf(Color(0xFF7B5AA6), Color(0xFFC23A85), Color(0xFFEC3F2C), Color(0xFFF48A10)),
            blobs = listOf(
                Color(0xFF8A63B8), Color(0xFFC9348A), Color(0xFFEE3A28), Color(0xFFF58A0E), Color(0xFFF2BA08),
            ),
        )
    }
}

/**
 * A patch on the sphere: longitude and latitude in degrees, size in sphere radii, which colour it is
 * (0-4 index palette.blobs, [LIGHT] and [DARK] are the pale and deep patches) and how strong it is.
 */
private class Blob(val lon: Float, val lat: Float, val size: Float, val color: Int, val strength: Float = 0.95f)

private const val LIGHT = 5
private const val DARK = 6

private val BLOBS: Array<Blob> = buildList {
    // Big soft masses of colour: they set the look at the start (matches the design)
    add(Blob(-40f, 55f, 0.80f, 0)); add(Blob(30f, 45f, 0.75f, 1)); add(Blob(40f, -5f, 0.95f, 2))
    add(Blob(-10f, -30f, 0.85f, 3)); add(Blob(-70f, -45f, 0.80f, 4))
    // ... and the same on the far side, which turns into view
    add(Blob(150f, 50f, 0.80f, 1)); add(Blob(185f, 0f, 0.95f, 2)); add(Blob(215f, -35f, 0.85f, 3))
    add(Blob(260f, -55f, 0.70f, 4)); add(Blob(290f, 45f, 0.80f, 0))
    // Smaller patches of every colour, spread all round. They are what makes the turning easy to see.
    val rnd = java.util.Random(11)
    val count = 24
    for (i in 0 until count) {
        val kind = (i * 3) % 7                      // cycles through all seven colours
        add(
            Blob(
                lon = i * 360f / count + rnd.nextFloat() * 10f,
                lat = -70f + rnd.nextFloat() * 140f,
                size = 0.20f + rnd.nextFloat() * 0.26f,
                color = kind,
                strength = when (kind) { LIGHT -> 0.40f; DARK -> 0.45f; else -> 0.85f },
            ),
        )
    }
}.toTypedArray()

private fun smooth(a: Float, b: Float, x: Float): Float {
    val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** One orbit ring: a circle of [radius] (in sphere radii) tilted in 3D, [shift] sideways from the centre. */
private class RingPose(val radius: Float, val shift: Float) {
    var tilt = 0f   // about the horizontal axis: squashes the circle into a wide ellipse
    var yaw = 0f    // about the vertical axis: squashes it into a tall ellipse
    var roll = 0f   // turn on the screen

    /** Writes screen x, screen y and nearness (0 = far side, 1 = near side) of the point at [theta] into [out]. */
    fun at(theta: Float, cx: Float, cy: Float, r: Float, out: FloatArray, o: Int) {
        val x0 = radius * cos(theta)
        val y0 = radius * sin(theta)
        val y1 = y0 * cos(tilt)
        val z1 = y0 * sin(tilt)
        val x2 = x0 * cos(yaw) + z1 * sin(yaw)
        val z2 = -x0 * sin(yaw) + z1 * cos(yaw)
        val x3 = x2 * cos(roll) - y1 * sin(roll) + shift
        val y3 = x2 * sin(roll) + y1 * cos(roll)
        out[o] = cx + x3 * r
        out[o + 1] = cy + y3 * r
        out[o + 2] = (z2 / radius + 1f) * 0.5f
    }
}

/** A dot riding a ring: start angle (degrees), turns per LOOP_S (negative = other way), size in radii, brightness. */
private class Dot(val start: Float, val turns: Int, val size: Float, val alpha: Float)

private val RING_A_DOTS = arrayOf(Dot(266f, 3, 0.04f, 1f), Dot(333f, 3, 0.03f, 0.7f), Dot(175f, 3, 0.03f, 0.45f))
private val RING_B_DOTS = arrayOf(Dot(283f, -4, 0.03f, 0.7f), Dot(20f, -4, 0.04f, 1f))

private fun grainBrush(): ShaderBrush {
    val n = 192
    val px = IntArray(n * n)
    val rnd = java.util.Random(7)
    for (i in px.indices) {
        val v = if (rnd.nextBoolean()) 255 else 0
        px[i] = (rnd.nextInt(56) shl 24) or (v shl 16) or (v shl 8) or v
    }
    val bmp = Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888)
    return ShaderBrush(ImageShader(bmp.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
}

/**
 * The planet with its rings. The sphere is drawn at 76% of the view's size, leaving room for the rings.
 * [speed] > 1 makes everything move faster (used while connecting). [rings] = false draws the sphere alone.
 */
@Composable
fun OrbView(
    modifier: Modifier = Modifier,
    speed: Float = 1f,
    rings: Boolean = true,
    palette: PlanetPalette = PlanetPalette.Design,
) {
    val grain = remember { grainBrush() }
    val layerPaint = remember { Paint() }
    val ringA = remember { RingPose(radius = 1.25f, shift = 0f) }
    val ringB = remember { RingPose(radius = 1.2f, shift = 0f) }
    val pts = remember { FloatArray((SEGMENTS + 1) * 3) }
    val tmp = remember { FloatArray(3) }
    val density = LocalDensity.current.density

    // Time in seconds, wrapped at LOOP_S. Speed changes ease in so the motion never jumps.
    var time by remember { mutableFloatStateOf(0f) }
    val easedSpeed by animateFloatAsState(speed, tween(700), label = "orbSpeed")
    val speedNow = rememberUpdatedState(easedSpeed)
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            androidx.compose.runtime.withFrameNanos { now ->
                if (last != 0L) {
                    val dt = ((now - last) / 1e9f).coerceAtMost(0.1f)
                    time = (time + dt * speedNow.value) % LOOP_S
                }
                last = now
            }
        }
    }

    val ringColor = if (Nova.isDark) Color.White else Color(0xFF2B2B31)

    Canvas(modifier) {
        val t = time
        val c = center
        val r = size.minDimension / 2f * 0.76f
        val stroke = max(r * 0.016f, 1.6f * density)

        // Slow wobble of the rings (all periods divide LOOP_S)
        ringA.tilt = -(66f + 5f * sin(TAU * t / 20f)) * DEG
        ringA.roll = (-2f + 8f * sin(TAU * t / 30f + 1f)) * DEG
        ringB.yaw = -(60f + 14f * sin(TAU * t / 30f + 0.5f)) * DEG
        ringB.roll = (14f + 6f * sin(TAU * t / 20f + 2f)) * DEG

        if (rings) {
            drawRing(ringA, RING_A_DOTS, false, t, c, r, stroke, ringColor, pts, tmp)
            drawRing(ringB, RING_B_DOTS, false, t, c, r, stroke, ringColor, pts, tmp)
        }

        drawSphere(palette, t, c, r, grain, layerPaint, ringA.tilt, ringA.roll)

        if (rings) {
            drawRing(ringA, RING_A_DOTS, true, t, c, r, stroke, ringColor, pts, tmp)
            drawRing(ringB, RING_B_DOTS, true, t, c, r, stroke, ringColor, pts, tmp)
        }
    }
}

private fun DrawScope.drawSphere(
    palette: PlanetPalette, t: Float, c: Offset, r: Float, grain: ShaderBrush, layerPaint: Paint,
    tilt: Float, roll: Float,
) {
    val bounds = Rect(c.x - r, c.y - r, c.x + r, c.y + r)
    drawIntoCanvas { canvas ->
        // Everything below is drawn into one layer. The base disc comes first; every later piece uses SrcAtop, so it
        // only lands where the disc is. That keeps the edge smooth, with no clip edge to leave a line.
        canvas.saveLayer(bounds, layerPaint)

        drawCircle(
            brush = Brush.linearGradient(
                colors = palette.base,
                start = Offset(c.x - r * 0.3f, c.y - r),
                end = Offset(c.x + r * 0.3f, c.y + r),
            ),
            radius = r, center = c,
        )

        // Colour blobs, carried round by the planet's spin. The planet is turned in space exactly like the main ring
        // (same tilt, same roll), so its equator lies in the ring's plane and its axis stands square to it.
        val spin = TAU * t / 20f
        val cosT = cos(tilt); val sinT = sin(tilt)
        val cosR = cos(roll); val sinR = sin(roll)
        for (b in BLOBS) {
            val lam = (-90f + b.lon) * DEG + spin          // -90 faces us; the spin carries the blob round
            val phi = (b.lat - EQUATOR_VIEW) * DEG         // the equator is seen from this far below
            val x0 = cos(phi) * cos(lam)
            val y0 = cos(phi) * sin(lam)
            val z0 = -sin(phi)                             // north is up
            val y1 = y0 * cosT - z0 * sinT
            val z = y0 * sinT + z0 * cosT                  // > 0 on the side facing us
            val x = x0 * cosR - y1 * sinR
            val y = x0 * sinR + y1 * cosR
            val alpha = smooth(-0.35f, 0.45f, z) * b.strength
            if (alpha <= 0.004f) continue
            // Past the edge the blob slides outward instead of showing through the sphere
            val rho = hypot(x, y)
            val dist = if (z >= 0f) rho else 2f - rho
            val angle = if (rho > 1e-4f) atan2(y, x) else 0f
            val centre = Offset(c.x + cos(angle) * dist * r, c.y + sin(angle) * dist * r)
            val col = when (b.color) { LIGHT -> palette.light; DARK -> palette.dark; else -> palette.blobs[b.color] }
            val radius = r * b.size
            // Foreshortened along the way to the centre, like a patch on a real globe
            withTransform({
                translate(centre.x, centre.y)
                rotate(angle / DEG, Offset.Zero)
                scale(max(z, 0.15f), 1f, Offset.Zero)
            }) {
                drawCircle(
                    brush = Brush.radialGradient(
                        0f to col.copy(alpha = alpha),
                        0.5f to col.copy(alpha = alpha * 0.85f),
                        1f to col.copy(alpha = 0f),
                        center = Offset.Zero, radius = radius,
                    ),
                    radius = radius, center = Offset.Zero, blendMode = BlendMode.SrcAtop,
                )
            }
        }

        // Frosted rim
        drawCircle(
            brush = Brush.radialGradient(
                0f to Color.Transparent, 0.72f to Color.Transparent, 1f to palette.frost.copy(alpha = 0.32f),
                center = c, radius = r,
            ),
            radius = r, center = c, blendMode = BlendMode.SrcAtop,
        )
        // Soft highlight, upper left
        val hi = Offset(c.x - r * 0.45f, c.y - r * 0.5f)
        drawCircle(
            brush = Brush.radialGradient(
                0f to Color.White.copy(alpha = 0.20f), 1f to Color.Transparent, center = hi, radius = r * 0.9f,
            ),
            radius = r, center = c, blendMode = BlendMode.SrcAtop,
        )
        // Darker lower right
        val lo = Offset(c.x + r * 0.5f, c.y + r * 0.5f)
        drawCircle(
            brush = Brush.radialGradient(
                0f to Color.Transparent, 0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.28f),
                center = lo, radius = r * 1.4f,
            ),
            radius = r, center = c, blendMode = BlendMode.SrcAtop,
        )
        // Grain
        drawCircle(brush = grain, radius = r, center = c, blendMode = BlendMode.SrcAtop)

        canvas.restore()
    }
}

/** Draws the far half ([front] = false, behind the sphere) or the near half (in front) of a ring, with its dots. */
private fun DrawScope.drawRing(
    ring: RingPose, dots: Array<Dot>, front: Boolean, t: Float, c: Offset, r: Float, stroke: Float,
    color: Color, pts: FloatArray, tmp: FloatArray,
) {
    for (k in 0..SEGMENTS) ring.at(TAU * k / SEGMENTS, c.x, c.y, r, pts, k * 3)
    for (k in 0 until SEGMENTS) {
        val u = (pts[k * 3 + 2] + pts[k * 3 + 5]) * 0.5f
        if ((u >= 0.5f) != front) continue
        drawLine(
            color = color.copy(alpha = 0.10f + 0.88f * u.pow(1.6f)),
            start = Offset(pts[k * 3], pts[k * 3 + 1]),
            end = Offset(pts[k * 3 + 3], pts[k * 3 + 4]),
            strokeWidth = stroke * (0.7f + 0.5f * u),
            cap = StrokeCap.Butt,
        )
    }
    for (d in dots) {
        ring.at((d.start * DEG + TAU * d.turns * t / LOOP_S), c.x, c.y, r, tmp, 0)
        val u = tmp[2]
        if ((u >= 0.5f) != front) continue
        drawCircle(
            color = color.copy(alpha = (0.35f + 0.65f * u) * d.alpha),
            radius = max(d.size * r * (0.75f + 0.5f * u), 2.2f),
            center = Offset(tmp[0], tmp[1]),
        )
    }
}
