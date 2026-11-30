package com.novavpn.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.RectF
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import androidx.compose.ui.graphics.toArgb
import com.novavpn.app.ui.components.PlanetPalette
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Draws the picture behind the widget text: the app's planet sitting low in the card (cut off by the bottom
 * edge) with two orbit rings and a few dots on them. Drawn in code at the widget's real size so the
 * proportions hold when the widget is resized, and the corners are rounded here too.
 */
internal object WidgetArt {
    /** Corner radius of the widget card, in dp: NovaRadius.Card, and @dimen/nova_radius_card in res/drawable/widget_bg.xml. */
    const val CORNER_DP = 28f

    private const val MAX_PX = 560           // longest side of the bitmap; the ImageView scales it to fit
    private const val SPHERE_RADIUS = 0.378f // orb radius, as a fraction of the shorter side
    private const val SPHERE_TOP = 0.543f    // how far the orb's top sits above the bottom edge, same unit

    /** One orbit: ellipse radii (in orb radii), tilt in degrees, sideways shift, and its dots. */
    private class Ring(
        val rx: Float, val ry: Float, val tilt: Float, val shift: Float,
        val frontStart: Float, val backStart: Float,
        val dots: List<Dot>,
    )

    /** A dot at [angle] degrees along its ring. */
    private class Dot(val angle: Float, val alpha: Float, val radius: Float)

    private val rings = listOf(
        // Wide ring around the middle: its upper half crosses the front of the orb.
        Ring(1.25f, 0.5f, 3f, 0f, 180f, 0f, listOf(Dot(266f, 1f, 0.04f), Dot(333f, 0.7f, 0.03f), Dot(175f, 0.45f, 0.03f))),
        // Tall ring, tilted: its right half crosses the front of the orb.
        Ring(0.6f, 1.2f, 14f, 0.12f, 270f, 90f, listOf(Dot(283f, 0.7f, 0.03f), Dot(20f, 1f, 0.04f))),
    )

    /** Returns the art for a card of [widthDp] x [heightDp], or null if it couldn't be drawn. */
    fun render(ctx: Context, widthDp: Int, heightDp: Int, on: Boolean): Bitmap? = runCatching {
        val density = ctx.resources.displayMetrics.density
        var w = (widthDp * density).roundToInt().coerceAtLeast(1)
        var h = (heightDp * density).roundToInt().coerceAtLeast(1)
        val scale = if (max(w, h) > MAX_PX) MAX_PX.toFloat() / max(w, h) else 1f
        w = (w * scale).roundToInt().coerceAtLeast(1)
        h = (h * scale).roundToInt().coerceAtLeast(1)

        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val base = min(w, h).toFloat()
        val r = SPHERE_RADIUS * base
        val cx = w / 2f
        val cy = h - SPHERE_TOP * base + r

        // Round the corners; everything below is cut to the card.
        val corner = CORNER_DP * density * scale
        canvas.clipPath(Path().apply { addRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), corner, corner, Path.Direction.CW) })

        val ringColor = if (on) Color.WHITE else 0xFFB0AEBB.toInt()
        val dimAlpha = if (on) 0.30f else 0.18f
        val outsideAlpha = if (on) 0.45f else 0.30f
        val frontAlpha = if (on) 0.95f else 0.50f
        val stroke = max(0.005f * base, 1.2f)

        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
        }

        fun arc(ring: Ring, start: Float, alpha: Float) {
            line.color = withAlpha(ringColor, alpha)
            val ox = cx + ring.shift * r
            canvas.save()
            canvas.rotate(ring.tilt, ox, cy)
            canvas.drawArc(RectF(ox - ring.rx * r, cy - ring.ry * r, ox + ring.rx * r, cy + ring.ry * r), start, 180f, false, line)
            canvas.restore()
        }

        // 0. Glow around the planet (only while the VPN is on).
        val pal = PlanetPalette.Design
        if (on) drawGlow(canvas, cx, cy, r, pal)

        // 1. Rings behind the orb.
        rings.forEach { arc(it, it.frontStart, dimAlpha); arc(it, it.backStart, dimAlpha) }

        // 2. The orb itself (greyed out while the VPN is off).
        drawPlanet(canvas, cx, cy, r, on, pal)

        // 3. Front arcs: soft outside the orb, bright where they cross it.
        rings.forEach { arc(it, it.frontStart, outsideAlpha) }
        canvas.save()
        canvas.clipPath(Path().apply { addCircle(cx, cy, r, Path.Direction.CW) })
        rings.forEach { arc(it, it.frontStart, frontAlpha) }
        canvas.restore()

        // 4. Dots.
        val dot = Paint(Paint.ANTI_ALIAS_FLAG)
        rings.forEach { ring ->
            val ox = cx + ring.shift * r
            val tilt = Math.toRadians(ring.tilt.toDouble())
            ring.dots.forEach { d ->
                val t = Math.toRadians(d.angle.toDouble())
                val x = ring.rx * r * cos(t)
                val y = ring.ry * r * sin(t)
                val px = ox + (x * cos(tilt) - y * sin(tilt)).toFloat()
                val py = cy + (x * sin(tilt) + y * cos(tilt)).toFloat()
                dot.color = withAlpha(ringColor, d.alpha * if (on) 1f else 0.8f)
                canvas.drawCircle(px, py, max(d.radius * r, 2.2f), dot)
            }
        }
        bmp
    }.getOrNull()

    private fun drawGlow(canvas: Canvas, cx: Float, cy: Float, r: Float, pal: PlanetPalette) {
        val reach = r * 1.5f
        val col = pal.base[2].toArgb()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, cy, reach, intArrayOf(withAlpha(col, 0.05f), withAlpha(col, 0.05f), withAlpha(col, 0.015f), 0),
                floatArrayOf(0f, 0.58f, 0.80f, 1f), Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(cx, cy, reach, paint)
    }

    /** The planet, painted like the app's: a gradient sphere with soft colour blobs, a frosted rim and a highlight. */
    private fun drawPlanet(canvas: Canvas, cx: Float, cy: Float, r: Float, on: Boolean, pal: PlanetPalette) {
        // Greyed out while the VPN is off
        fun tone(c: androidx.compose.ui.graphics.Color): Int {
            val argb = c.toArgb()
            if (on) return argb
            val g = (0.3f * Color.red(argb) + 0.59f * Color.green(argb) + 0.11f * Color.blue(argb)) * 0.55f
            return Color.rgb(g.roundToInt(), g.roundToInt(), g.roundToInt())
        }
        canvas.save()
        canvas.clipPath(Path().apply { addCircle(cx, cy, r, Path.Direction.CW) })

        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cx - r * 0.3f, cy - r, cx + r * 0.3f, cy + r,
                pal.base.map { tone(it) }.toIntArray(), null, Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(cx, cy, r, fill)

        // Blobs on the side facing us: x, y (in radii from centre, y up), size, palette index
        val blobs = arrayOf(
            floatArrayOf(-0.45f, 0.55f, 0.8f, 0f), floatArrayOf(0.4f, 0.55f, 0.75f, 1f), floatArrayOf(0.6f, 0f, 0.95f, 2f),
            floatArrayOf(-0.1f, -0.45f, 0.85f, 3f), floatArrayOf(-0.5f, -0.6f, 0.75f, 4f),
        )
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        for (b in blobs) {
            val col = tone(pal.blobs[b[3].toInt()])
            val bx = cx + b[0] * r
            val by = cy - b[1] * r
            val br = b[2] * r * 0.9f
            p.shader = RadialGradient(
                bx, by, br, intArrayOf(withAlpha(col, 0.95f), withAlpha(col, 0.57f), 0),
                floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(bx, by, br, p)
        }

        // Frosted rim
        val frost = if (on) pal.frost.toArgb() else Color.rgb(200, 200, 205)
        p.shader = RadialGradient(
            cx, cy, r, intArrayOf(0, 0, withAlpha(frost, 0.32f)), floatArrayOf(0f, 0.72f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, r, p)
        // Soft highlight, upper left
        p.shader = RadialGradient(
            cx - r * 0.45f, cy - r * 0.5f, r * 0.9f, intArrayOf(withAlpha(Color.WHITE, 0.20f), 0),
            null, Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, r, p)
        // Darker lower right
        p.shader = RadialGradient(
            cx + r * 0.5f, cy + r * 0.5f, r * 1.4f, intArrayOf(0, 0, withAlpha(Color.BLACK, 0.28f)),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, r, p)
        // Dim it a little so it sits quietly on the dark card
        p.shader = null
        p.color = withAlpha(Color.BLACK, 0.32f)
        canvas.drawCircle(cx, cy, r, p)
        canvas.restore()
    }

    private fun withAlpha(color: Int, alpha: Float): Int =
        Color.argb((alpha.coerceIn(0f, 1f) * 255).roundToInt(), Color.red(color), Color.green(color), Color.blue(color))
}
