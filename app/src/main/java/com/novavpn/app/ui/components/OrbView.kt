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
import androidx.compose.ui.platform.LocalDensity
import com.novavpn.app.ui.theme.Nova
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

// A planet with two orbit rings, drawn in code (no pictures, no meshes). Planet and rings are ONE rigid 3D system:
//  - everything is described in the planet's own frame (y = spin axis). The sphere's colour blobs sit at fixed
//    longitudes/latitudes, fixed on it; ring A lies in the equator, ring B is an inclined orbit whose
//    node slowly swings. Dots travel along the rings.
//  - one shared "pose" (view elevation + roll) and one shared float/drift are then applied to the blobs AND the rings,
//    so when the system leans or drifts, the globe and its rings lean and drift together, like a gyroscope.
//  - ring halves behind the planet are drawn first, then the sphere, then the halves in front, dimmer the further away.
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

/** The globe's own anticlockwise turn on the screen (one turn per 10 s), applied to the patches and the glow only. */
private fun globeTurn(t: Float, out: FloatArray) {
    val a = TAU * t / 10f
    val x = out[0]
    val y = out[1]
    out[0] = x * cos(a) - y * sin(a)
    out[1] = x * sin(a) + y * cos(a)
}

private fun smooth(a: Float, b: Float, x: Float): Float {
    val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * The shared orientation of the whole system: how the planet's frame is leaned towards/away from the viewer
 * ([elev]) and turned on the screen ([roll]). Used for blobs and rings alike.
 */
private class Pose {
    private var ce = 1f; private var se = 0f; private var cr = 1f; private var sr = 0f
    fun set(elev: Float, roll: Float) { ce = cos(elev); se = sin(elev); cr = cos(roll); sr = sin(roll) }

    /** Planet frame (x right, y up/axis, z towards us) -> view frame (same axes), written to [out] at [o]. */
    fun view(x: Float, y: Float, z: Float, out: FloatArray, o: Int) {
        val y1 = y * ce - z * se
        val z1 = y * se + z * ce
        out[o] = x * cr - y1 * sr
        out[o + 1] = x * sr + y1 * cr
        out[o + 2] = z1
    }
}

/** One orbit ring in the planet's frame: a circle of [radius] (sphere radii), inclined [incl] to the equator. */
private class RingPose(val radius: Float, val incl: Float) {
    var node = 0f   // turn about the planet's axis: swings the inclined ring round the planet

    /** Writes screen x, screen y and nearness (0 = far side, 1 = near side) of the point at [theta] into [out]. */
    fun at(theta: Float, pose: Pose, cx: Float, cy: Float, r: Float, out: FloatArray, o: Int) {
        val px = radius * cos(theta) * cos(incl)
        val py = radius * cos(theta) * sin(incl)
        val pz = radius * sin(theta)
        val x = px * cos(node) + pz * sin(node)
        val z = -px * sin(node) + pz * cos(node)
        pose.view(x, py, z, out, o)
        val vz = out[o + 2]
        out[o] = cx + out[o] * r
        out[o + 1] = cy - out[o + 1] * r
        out[o + 2] = (vz / radius + 1f) * 0.5f
    }
}

/** A dot riding a ring: start angle (degrees), turns per LOOP_S (negative = other way), size in radii, brightness. */
private class Dot(val start: Float, val turns: Int, val size: Float, val alpha: Float)

private val RING_A_DOTS = arrayOf(Dot(266f, -3, 0.04f, 1f), Dot(333f, -3, 0.03f, 0.7f), Dot(175f, -3, 0.03f, 0.45f))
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
    val pose = remember { Pose() }
    val ringA = remember { RingPose(radius = 1.25f, incl = 0f) }          // the equator
    val ringB = remember { RingPose(radius = 1.2f, incl = 70f * DEG) }    // an inclined orbit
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
        val r = size.minDimension / 2f * 0.76f
        val stroke = max(r * 0.016f, 1.6f * density)

        // The whole system floats a little, as one piece (all periods divide LOOP_S)
        val c = center + Offset(
            r * 0.025f * sin(TAU * t / 20f + 1f),
            r * 0.035f * sin(TAU * t / 15f),
        )
        // ... and leans as one piece: viewed slightly from below, rocking and rolling gently (rings keep this motion)
        pose.set(
            elev = -(24f + 4f * sin(TAU * t / 20f)) * DEG,
            roll = (-3f + 7f * sin(TAU * t / 30f + 1f)) * DEG,
        )
        // Only the inclined ring's node moves on its own, swinging it round the planet's axis
        ringB.node = (38f + 10f * sin(TAU * t / 30f + 0.5f)) * DEG

        drawGlow(palette, pose, t, c, r, tmp)

        if (rings) {
            drawRing(ringA, pose, RING_A_DOTS, false, t, c, r, stroke, ringColor, pts, tmp)
            drawRing(ringB, pose, RING_B_DOTS, false, t, c, r, stroke, ringColor, pts, tmp)
        }

        drawSphere(palette, pose, t, c, r, grain, layerPaint, tmp)

        if (rings) {
            drawRing(ringA, pose, RING_A_DOTS, true, t, c, r, stroke, ringColor, pts, tmp)
            drawRing(ringB, pose, RING_B_DOTS, true, t, c, r, stroke, ringColor, pts, tmp)
        }
    }
}

/**
 * The light the planet gives off. Each colour blob throws its own soft halo, pushed out from the centre towards
 * the side of the planet the blob is on, and fading in and out as the blob turns to face us or away. So as the
 * globe turns, the glow around it turns with it, and breathes slowly.
 */
private fun DrawScope.drawGlow(palette: PlanetPalette, pose: Pose, t: Float, c: Offset, r: Float, tmp: FloatArray) {
    val reach = r * 1.7f
    val breath = 1f + 0.10f * sin(TAU * t / 10f)
    // A faint steady halo so the planet never sits on a bare background
    drawCircle(
        brush = Brush.radialGradient(
            0f to palette.base[2].copy(alpha = 0.10f * breath),
            0.58f to palette.base[2].copy(alpha = 0.10f * breath),
            0.80f to palette.base[2].copy(alpha = 0.035f * breath),
            1f to Color.Transparent,
            center = c, radius = reach,
        ),
        radius = reach, center = c,
    )
    for (b in BLOBS) {
        val lon = b.lon * DEG
        val lat = b.lat * DEG
        pose.view(cos(lat) * sin(lon), sin(lat), cos(lat) * cos(lon), tmp, 0)
        globeTurn(t, tmp)
        val w = smooth(-0.6f, 0.8f, tmp[2])
        if (w <= 0.01f) continue
        val col = palette.blobs[b.color]
        val centre = Offset(c.x + tmp[0] * r * 0.5f, c.y - tmp[1] * r * 0.5f)
        val a = 0.20f * w * breath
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

private fun DrawScope.drawSphere(
    palette: PlanetPalette, pose: Pose, t: Float, c: Offset, r: Float, grain: ShaderBrush, layerPaint: Paint,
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

        // Colour blobs: fixed on the planet, placed by the shared pose, then turned with the globe (the glow follows the same turn)
        for (b in BLOBS) {
            val lon = b.lon * DEG
            val lat = b.lat * DEG
            pose.view(cos(lat) * sin(lon), sin(lat), cos(lat) * cos(lon), tmp, 0)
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
    ring: RingPose, pose: Pose, dots: Array<Dot>, front: Boolean, t: Float, c: Offset, r: Float, stroke: Float,
    color: Color, pts: FloatArray, tmp: FloatArray,
) {
    for (k in 0..SEGMENTS) ring.at(TAU * k / SEGMENTS, pose, c.x, c.y, r, pts, k * 3)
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
        ring.at(d.start * DEG + TAU * d.turns * t / LOOP_S, pose, c.x, c.y, r, tmp, 0)
        val u = tmp[2]
        if ((u >= 0.5f) != front) continue
        drawCircle(
            color = color.copy(alpha = (0.35f + 0.65f * u) * d.alpha),
            radius = max(d.size * r * (0.75f + 0.5f * u), 2.2f),
            center = Offset(tmp[0], tmp[1]),
        )
    }
}
