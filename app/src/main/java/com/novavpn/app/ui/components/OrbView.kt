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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.platform.LocalDensity
import com.novavpn.app.ui.theme.Nova
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

// A planet with two orbit rings, drawn in code (no pictures, no meshes):
//  - the sphere is a gradient with soft blobs of colour sitting on it. The patches are fixed on the planet; the whole
//    globe turns anticlockwise on the screen (one turn per 10 s). A frosted rim, a soft highlight, a darker lower-right
//    and a fine grain give it the matte look of the design.
//  - a soft glow surrounds the planet. It is built from the patches, so it turns, and changes colour, with the globe.
//  - the rings are real 3D circles that wobble slowly on their own. Their far halves are drawn behind the sphere and
//    their near halves in front of it, dimmer the further away they are. Dots travel along them.
// Every period divides LOOP_S, so the clock can wrap without a visible jump.

private const val LOOP_S = 60f
private const val TAU = 6.2831855f
private const val DEG = 0.017453292f
private const val SEGMENTS = 140

/** Colours of the planet. Swap this for another one to recolour everything. */
class PlanetPalette(
    /** Top to bottom colours of the sphere's base gradient. */
    val base: List<Color>,
    /** The soft colour blobs on the surface: violet, magenta, red, orange, yellow in the design. */
    val blobs: List<Color>,
    /** Hue used for the frosted rim. */
    val frost: Color = Color(0xFFE6DDF2),
) {
    companion object {
        /**
         * A planet in the family of [accent]: a base gradient from deep to bright accent, and five patches that drift
         * a little either side of its hue, so the planet keeps its patchy look but belongs to the app's colour.
         */
        fun fromAccent(accent: Color): PlanetPalette {
            val hsv = FloatArray(3)
            android.graphics.Color.colorToHSV(accent.toArgb(), hsv)
            fun tone(dh: Float, ds: Float, dv: Float): Color = Color(
                android.graphics.Color.HSVToColor(
                    floatArrayOf((hsv[0] + dh + 360f) % 360f, (hsv[1] * ds).coerceIn(0f, 1f), (hsv[2] * dv).coerceIn(0f, 1f)),
                ),
            )
            return PlanetPalette(
                base = listOf(tone(-24f, 1f, 0.70f), tone(-10f, 1f, 0.88f), tone(4f, 1f, 1f), tone(18f, 0.95f, 1f)),
                blobs = listOf(
                    tone(-28f, 1f, 0.72f), tone(-14f, 1f, 0.9f), tone(0f, 1f, 1f), tone(14f, 0.95f, 1f), tone(28f, 0.85f, 1f),
                ),
                frost = lerp(Color.White, accent, 0.18f),
            )
        }

        val Design = PlanetPalette(
            base = listOf(Color(0xFF7B5AA6), Color(0xFFC23A85), Color(0xFFEC3F2C), Color(0xFFF48A10)),
            blobs = listOf(
                Color(0xFF8A63B8), Color(0xFFC9348A), Color(0xFFEE3A28), Color(0xFFF58A0E), Color(0xFFF2BA08),
            ),
        )
    }
}

/** A colour blob on the sphere: longitude and latitude in degrees, size in sphere radii, index into palette.blobs. */
private class Blob(val lon: Float, val lat: Float, val size: Float, val color: Int)

private val BLOBS = arrayOf(
    // The side facing us at the start (matches the design)
    Blob(-40f, 55f, 0.80f, 0), Blob(30f, 45f, 0.75f, 1), Blob(40f, -5f, 0.95f, 2),
    Blob(-10f, -30f, 0.85f, 3), Blob(-45f, -50f, 0.75f, 4),
    // The far side, which turns into view
    Blob(150f, 50f, 0.80f, 1), Blob(185f, 0f, 0.95f, 2), Blob(215f, -35f, 0.85f, 3),
    Blob(260f, -55f, 0.70f, 4), Blob(290f, 45f, 0.80f, 0),
)

/** Turns a point on the globe anticlockwise about the screen centre: one turn per 10 s, from the design's start tilt. */
private fun globeTurn(t: Float, out: FloatArray) {
    val a = TAU * t / 10f + 0.3f
    val x = out[0]
    val y = out[1]
    out[0] = x * cos(a) - y * sin(a)
    out[1] = x * sin(a) + y * cos(a)
}

/**
 * The light the planet gives off. Each colour patch throws its own soft halo, pushed out from the centre towards
 * the side of the planet the patch is on, and fading in and out as the patch faces us or turns away. The patches
 * go round with the globe, so the glow turns with it too, and breathes slowly.
 */
private fun DrawScope.drawGlow(palette: PlanetPalette, t: Float, c: Offset, r: Float, tmp: FloatArray) {
    val reach = r * 1.5f
    val breath = 1f + 0.10f * sin(TAU * t / 10f)
    // A faint steady halo so the planet never sits on a bare background
    drawCircle(
        brush = Brush.radialGradient(
            0f to palette.base[2].copy(alpha = 0.06f * breath),
            0.58f to palette.base[2].copy(alpha = 0.06f * breath),
            0.80f to palette.base[2].copy(alpha = 0.02f * breath),
            1f to Color.Transparent,
            center = c, radius = reach,
        ),
        radius = reach, center = c,
    )
    for (b in BLOBS) {
        val lat = b.lat * DEG
        val lon = b.lon * DEG
        tmp[0] = cos(lat) * sin(lon); tmp[1] = sin(lat); tmp[2] = cos(lat) * cos(lon)
        globeTurn(t, tmp)
        val w = smooth(-0.6f, 0.8f, tmp[2])
        if (w <= 0.01f) continue
        val col = palette.blobs[b.color]
        val centre = Offset(c.x + tmp[0] * r * 0.5f, c.y - tmp[1] * r * 0.5f)
        val a = 0.12f * w * breath
        drawCircle(
            brush = Brush.radialGradient(
                0f to col.copy(alpha = a),
                0.58f to col.copy(alpha = a),
                0.80f to col.copy(alpha = a * 0.3f),
                1f to Color.Transparent,
                center = centre, radius = reach * b.size,
            ),
            radius = reach * b.size, center = centre,
        )
    }
}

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
 * The planet with its rings, coloured from the app's accent colour. The sphere is drawn at 76% of the view's size, leaving room for the rings.
 * [speed] > 1 makes everything move faster (used while connecting). [rings] = false draws the sphere alone.
 */
@Composable
fun OrbView(
    modifier: Modifier = Modifier,
    speed: Float = 1f,
    rings: Boolean = true,
    palette: PlanetPalette = remember(Nova.Lime) { PlanetPalette.fromAccent(Nova.Lime) },
) {
    val grain = remember { grainBrush() }
    val layerPaint = remember { Paint() }
    val ringA = remember { RingPose(radius = 1.25f, shift = 0f) }
    val ringB = remember { RingPose(radius = 1.2f, shift = 0.12f) }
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

        drawGlow(palette, t, c, r, tmp)

        if (rings) {
            drawRing(ringA, RING_A_DOTS, false, t, c, r, stroke, ringColor, pts, tmp)
            drawRing(ringB, RING_B_DOTS, false, t, c, r, stroke, ringColor, pts, tmp)
        }

        drawSphere(palette, t, c, r, grain, layerPaint, tmp)

        if (rings) {
            drawRing(ringA, RING_A_DOTS, true, t, c, r, stroke, ringColor, pts, tmp)
            drawRing(ringB, RING_B_DOTS, true, t, c, r, stroke, ringColor, pts, tmp)
        }
    }
}

private fun DrawScope.drawSphere(
    palette: PlanetPalette, t: Float, c: Offset, r: Float, grain: ShaderBrush, layerPaint: Paint,
    tmp: FloatArray,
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

        // Colour patches: fixed on the planet, turned anticlockwise with the globe
        for (b in BLOBS) {
            val lon = b.lon * DEG
            val lat = b.lat * DEG
            tmp[0] = cos(lat) * sin(lon); tmp[1] = sin(lat); tmp[2] = cos(lat) * cos(lon)
            globeTurn(t, tmp)
            val sx = tmp[0]
            val sy = tmp[1]
            val z = tmp[2]
            if (z <= -0.05f) continue
            val alpha = smooth(-0.05f, 0.55f, z) * 0.95f
            val col = palette.blobs[b.color]
            val centre = Offset(c.x + sx * r, c.y - sy * r)
            drawCircle(
                brush = Brush.radialGradient(
                    0f to col.copy(alpha = alpha),
                    0.55f to col.copy(alpha = alpha * 0.6f),
                    1f to col.copy(alpha = 0f),
                    center = centre, radius = r * b.size * (0.5f + 0.5f * z),
                ),
                radius = r * b.size * (0.5f + 0.5f * z), center = centre, blendMode = BlendMode.SrcAtop,
            )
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
