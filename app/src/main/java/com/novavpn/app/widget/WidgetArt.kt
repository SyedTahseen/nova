package com.novavpn.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Draws the picture behind the widget text: the app's orb sitting low in the card (cut off by the bottom
 * edge) with two orbit rings and a few dots on them. Drawn in code at the widget's real size so the
 * proportions hold when the widget is resized, and the corners are rounded here too.
 */
internal object WidgetArt {
    /** Corner radius of the widget card, in dp. Keep in step with res/drawable/widget_bg.xml. */
    const val CORNER_DP = 22f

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

        // 1. Rings behind the orb.
        rings.forEach { arc(it, it.frontStart, dimAlpha); arc(it, it.backStart, dimAlpha) }

        // 2. The orb itself (greyed out while the VPN is off).
        drawOrb(canvas, RectF(cx - r, cy - r, cx + r, cy + r), on)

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

    /** The planet as one still frame of the app's: gradient sphere, colour patches, frosted rim, shading, grain. */
    private fun drawOrb(canvas: Canvas, dst: RectF, on: Boolean) {
        val cx = dst.centerX(); val cy = dst.centerY(); val r = dst.width() / 2f
        val layerPaint = Paint()
        if (!on) {
            // Greyed out while the VPN is off
            val grey = ColorMatrix().apply { setSaturation(0f) }
            grey.postConcat(ColorMatrix(floatArrayOf(.55f, 0f, 0f, 0f, 0f, 0f, .55f, 0f, 0f, 0f, 0f, 0f, .55f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)))
            layerPaint.colorFilter = ColorMatrixColorFilter(grey)
        }
        // Everything is drawn into one layer: the base disc first, then the rest only where the disc is
        // (SRC_ATOP), so the edge stays smooth.
        val save = canvas.saveLayer(dst, layerPaint)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        p.shader = LinearGradient(
            cx - r * 0.3f, cy - r, cx + r * 0.3f, cy + r,
            intArrayOf(0xFF7B5AA6.toInt(), 0xFFC23A85.toInt(), 0xFFEC3F2C.toInt(), 0xFFF48A10.toInt()),
            null, Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, r, p)

        p.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
        fun glow(x: Float, y: Float, radius: Float, color: Int, alpha: Float) {
            p.shader = RadialGradient(
                x, y, radius,
                intArrayOf(withAlpha(color, alpha), withAlpha(color, alpha * 0.6f), withAlpha(color, 0f)),
                floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(x, y, radius, p)
        }
        // Colour patches, placed as the app's planet shows them at the start
        glow(cx - 0.57f * r, cy - 0.72f * r, 0.80f * r, 0xFF8A63B8.toInt(), 0.9f)
        glow(cx + 0.44f * r, cy - 0.68f * r, 0.75f * r, 0xFFC9348A.toInt(), 0.9f)
        glow(cx + 0.57f * r, cy + 0.14f * r, 0.95f * r, 0xFFEE3A28.toInt(), 0.9f)
        glow(cx - 0.09f * r, cy + 0.50f * r, 0.85f * r, 0xFFF58A0E.toInt(), 0.9f)
        glow(cx - 0.45f * r, cy + 0.75f * r, 0.80f * r, 0xFFF2BA08.toInt(), 0.9f)

        // Frosted rim
        p.shader = RadialGradient(
            cx, cy, r, intArrayOf(0x00000000, 0x00000000, withAlpha(0xFFE6DDF2.toInt(), 0.32f)),
            floatArrayOf(0f, 0.72f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, r, p)
        // Soft highlight, upper left
        p.shader = RadialGradient(
            cx - r * 0.45f, cy - r * 0.5f, r * 0.9f, withAlpha(Color.WHITE, 0.20f), 0x00FFFFFF, Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, r, p)
        // Darker lower right
        p.shader = RadialGradient(
            cx + r * 0.5f, cy + r * 0.5f, r * 1.4f, intArrayOf(0x00000000, 0x00000000, withAlpha(Color.BLACK, 0.28f)),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, r, p)
        // Grain
        p.shader = grainShader
        canvas.drawCircle(cx, cy, r, p)

        canvas.restoreToCount(save)
    }

    private val grainShader: BitmapShader by lazy {
        val n = 128
        val px = IntArray(n * n)
        val rnd = java.util.Random(7)
        for (i in px.indices) {
            val v = if (rnd.nextBoolean()) 255 else 0
            px[i] = (rnd.nextInt(56) shl 24) or (v shl 16) or (v shl 8) or v
        }
        BitmapShader(Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }

    private fun withAlpha(color: Int, alpha: Float): Int =
        Color.argb((alpha.coerceIn(0f, 1f) * 255).roundToInt(), Color.red(color), Color.green(color), Color.blue(color))
}
