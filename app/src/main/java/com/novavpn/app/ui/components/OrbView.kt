package com.novavpn.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.res.imageResource
import com.novavpn.app.R
import com.novavpn.app.data.OrbTint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.novavpn.app.ui.theme.Nova
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt

// One image (res/drawable-nodpi/orb.webp: the sphere fills the square edge to edge) is flowed in code.
//
// The picture is laid on a grid of points, and every point drifts along a fixed, smooth, swirling current (a
// divergence-free field, so ribbons slide past each other instead of bunching up). Two copies drift on, half a
// cycle apart; each fades in at the start of its drift and out at the end, and while one fades out the other is
// already fading in. So the motion never runs back and forth and never restarts visibly: the ribbons keep
// travelling, and the loop closes by itself. The rim is held still by weighting the current to zero there.
private const val GRID = 40                 // cells per side of the grid
private const val FLOW_AMP = 0.28f          // how far a point drifts in one cycle, in sphere radii
private const val SWIRL = 0.5f              // extra turning around the centre
private const val PERIOD_MS = 10000f        // one drift cycle
private const val RIM_START = 0.65f         // drift fades to zero between these two radii
private const val RIM_END = 0.93f

// Stream function waves (kx, ky, phase, amplitude)
private val WAVES = arrayOf(
    floatArrayOf(2.1f, 1.3f, 0.4f, 1.0f),
    floatArrayOf(-1.7f, 2.6f, 2.0f, 0.8f),
    floatArrayOf(3.0f, -0.9f, 4.1f, 0.6f),
    floatArrayOf(0.8f, -3.2f, 5.3f, 0.5f),
    floatArrayOf(-2.8f, -2.0f, 1.2f, 0.4f),
)

private fun smoothstep(a: Float, b: Float, x: Float): Float {
    val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** Grid points in sphere units (-1..1) and how far each drifts in one cycle. */
private class Current {
    private val n = (GRID + 1) * (GRID + 1)
    val baseU = FloatArray(n)
    val baseV = FloatArray(n)
    val driftU = FloatArray(n)
    val driftV = FloatArray(n)

    init {
        val rawU = FloatArray(n)
        val rawV = FloatArray(n)
        var max = 0f
        for (j in 0..GRID) for (i in 0..GRID) {
            val k = j * (GRID + 1) + i
            val u = i * 2f / GRID - 1f
            val v = j * 2f / GRID - 1f
            baseU[k] = u; baseV[k] = v
            var gu = 0f; var gv = 0f
            for (w in WAVES) {
                val c = cos(w[0] * u + w[1] * v + w[2])
                gu += w[3] * w[0] * c
                gv += w[3] * w[1] * c
            }
            rawU[k] = gv; rawV[k] = -gu                 // rotate the gradient: a divergence-free current
            if (hypot(u, v) <= 1f) max = maxOf(max, hypot(rawU[k], rawV[k]))
        }
        for (k in 0 until n) {
            val u = baseU[k]; val v = baseV[k]
            val r = hypot(u, v)
            val turn = SWIRL * (1f - smoothstep(0f, 0.9f, r))
            val still = 1f - smoothstep(RIM_START, RIM_END, r)
            driftU[k] = (rawU[k] / max - v * turn) * still * FLOW_AMP
            driftV[k] = (rawV[k] / max + u * turn) * still * FLOW_AMP
        }
    }
}

/**
 * The glowing lime orb from the design. The ribbons inside the sphere flow freely while the bright rim stays put,
 * and a soft bloom is drawn around it. The sphere is drawn at 76% of the view's size, leaving room for the bloom.
 * [speed] > 1 makes it flow faster (used while connecting).
 */
@Composable
fun OrbView(modifier: Modifier = Modifier, speed: Float = 1f) {
    val image = ImageBitmap.imageResource(R.drawable.orb)
    val source = remember(image) { image.asAndroidBitmap() }
    // The picture is lime; for any other accent it is recoloured once (off the main thread) and cached.
    val accent = Nova.CurrentAccent
    val bitmap by produceState<android.graphics.Bitmap?>(
        initialValue = if (accent == com.novavpn.app.data.AccentChoice.Lime) source else null,
        source, accent,
    ) {
        value = if (accent == com.novavpn.app.data.AccentChoice.Lime) source
        else withContext(Dispatchers.Default) { OrbTint.tinted(source, accent) }
    }
    val current = remember { Current() }
    val verts = remember { FloatArray((GRID + 1) * (GRID + 1) * 2) }
    // ADD blends the two copies by plain addition (premultiplied), so weights that sum to 1 give exactly the
    // picture's own opacity at every moment. Normal source-over would dip in opacity mid-crossfade.
    val paint = remember {
        android.graphics.Paint().apply {
            isFilterBitmap = true
            xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.ADD)
        }
    }

    val infinite = rememberInfiniteTransition(label = "orb")
    val t by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween((PERIOD_MS / speed).toInt(), easing = LinearEasing)),
        label = "t",
    )

    Canvas(modifier) {
        val c = center
        val r = size.minDimension / 2f * 0.76f      // sphere radius on screen

        // Bloom around the rim
        drawCircle(
            brush = Brush.radialGradient(
                0.0f to Color.Transparent,                  // nothing behind the sphere: its middle is transparent
                0.70f to Color.Transparent,
                0.757f to Nova.Lime.copy(alpha = 0.45f),    // brightest right at the rim (1 / 1.32), no gap
                0.80f to Nova.Lime.copy(alpha = 0.22f),
                0.87f to Nova.Lime.copy(alpha = 0.07f),
                0.94f to Nova.Lime.copy(alpha = 0.02f),
                1.0f to Color.Transparent,
                center = c,
                radius = r * 1.32f,
            ),
            radius = r * 1.32f,
            center = c,
        )

        // Light theme: the picture's middle is see-through and pale ribbons vanish on a pale screen, so a dark disc
        // goes behind the sphere to give them the same contrast as on the dark theme.
        if (!Nova.isDark) {
            drawCircle(color = Color(0xFF0B0D00), radius = r * 0.985f, center = c)
        }

        // Two moving copies, half a cycle apart, drawn into their own layer and added together. Their weights
        // always sum to one. The mesh only moves points inside the rim, so the rim itself stays still without any
        // separate "still" copy or clip edge (that clip edge was the thin ring around the orb).
        val p2 = (t + 0.5f) % 1f
        val w2 = smoothstep(0f, 1f, 1f - abs(2f * p2 - 1f))
        val bmp = bitmap ?: return@Canvas      // recolouring the picture for a new accent; the bloom shows meanwhile
        drawIntoCanvas { canvas ->
            val nc = canvas.nativeCanvas
            val save = nc.saveLayer(c.x - r * 1.05f, c.y - r * 1.05f, c.x + r * 1.05f, c.y + r * 1.05f, null)
            drawCopy(bmp, current, verts, paint, t, 1f - w2, c.x, c.y, r)
            drawCopy(bmp, current, verts, paint, p2, w2, c.x, c.y, r)
            nc.restoreToCount(save)
        }
    }
}

private fun DrawScope.drawCopy(
    bitmap: android.graphics.Bitmap,
    current: Current,
    verts: FloatArray,
    paint: android.graphics.Paint,
    phase: Float,
    weight: Float,
    cx: Float,
    cy: Float,
    r: Float,
) {
    if (weight <= 0.003f) return
    for (k in current.baseU.indices) {
        verts[2 * k] = cx + (current.baseU[k] + current.driftU[k] * phase) * r
        verts[2 * k + 1] = cy + (current.baseV[k] + current.driftV[k] * phase) * r
    }
    paint.alpha = (weight * 255f).roundToInt().coerceIn(0, 255)
    drawIntoCanvas { it.nativeCanvas.drawBitmapMesh(bitmap, GRID, GRID, verts, 0, null, 0, paint) }
}
