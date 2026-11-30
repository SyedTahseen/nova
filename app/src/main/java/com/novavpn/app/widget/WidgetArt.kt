package com.novavpn.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.novavpn.app.R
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
    fun render(ctx: Context, widthDp: Int, heightDp: Int, on: Boolean, accent: com.novavpn.app.data.AccentChoice = com.novavpn.app.data.AccentChoice.Lime): Bitmap? = runCatching {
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
        drawOrb(ctx, canvas, RectF(cx - r, cy - r, cx + r, cy + r), on, accent)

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

    private fun drawOrb(ctx: Context, canvas: Canvas, dst: RectF, on: Boolean, accent: com.novavpn.app.data.AccentChoice) {
        // The orb image is 1024 px wide; decode it no bigger than needed.
        val target = dst.width().roundToInt().coerceAtLeast(1)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true; inScaled = false }
        BitmapFactory.decodeResource(ctx.resources, R.drawable.orb, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= target) sample *= 2
        val orb = BitmapFactory.decodeResource(
            ctx.resources, R.drawable.orb,
            BitmapFactory.Options().apply { inSampleSize = sample; inScaled = false },
        ) ?: return
        val shown = com.novavpn.app.data.OrbTint.tinted(orb, accent)   // same bitmap back for lime
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (!on) {
            val grey = ColorMatrix().apply { setSaturation(0f) }
            grey.postConcat(ColorMatrix(floatArrayOf(.55f, 0f, 0f, 0f, 0f, 0f, .55f, 0f, 0f, 0f, 0f, 0f, .55f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)))
            paint.colorFilter = ColorMatrixColorFilter(grey)
        }
        canvas.drawBitmap(shown, null, dst, paint)
        if (shown !== orb) orb.recycle()   // a tinted copy is cached and kept; the original is not
    }

    private fun withAlpha(color: Int, alpha: Float): Int =
        Color.argb((alpha.coerceIn(0f, 1f) * 255).roundToInt(), Color.red(color), Color.green(color), Color.blue(color))
}
