package com.novavpn.app.data

import android.graphics.Bitmap
import android.graphics.Color

/**
 * The orb picture (res/drawable-nodpi/orb.webp) is painted in the original lime. For any other accent this turns
 * every pixel's hue to the accent's hue, keeping its brightness, saturation and transparency, so the ribbons,
 * the glowing rim and the bloom all match the accent. Lime itself is returned untouched.
 */
object OrbTint {
    /** Hue of the lime in the picture, in degrees. */
    private const val SOURCE_HUE = 69f

    // Keyed by accent and picture width: the app uses the full picture, the widget a smaller decode of it.
    private val cache = HashMap<Pair<AccentChoice, Int>, Bitmap>()

    fun hueOf(argb: Int): Float {
        val hsv = FloatArray(3)
        Color.colorToHSV(argb, hsv)
        return hsv[0]
    }

    /** The orb in [accent]'s colour. Heavy on first use (about 1M pixels), so call it off the main thread. */
    @Synchronized
    fun tinted(source: Bitmap, accent: AccentChoice): Bitmap {
        if (accent == AccentChoice.Lime) return source
        val key = accent to source.width
        cache[key]?.let { if (!it.isRecycled) return it }

        val src = if (source.config == Bitmap.Config.HARDWARE) source.copy(Bitmap.Config.ARGB_8888, false) else source
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)

        val shift = hueOf(accent.fillDark.toInt()) - SOURCE_HUE
        val hsv = FloatArray(3)
        for (i in px.indices) {
            val p = px[i]
            val a = p ushr 24
            if (a == 0) continue
            Color.colorToHSV(p, hsv)
            // Near-white pixels (the bright rim) have almost no colour to turn; they just pick up a faint tint.
            hsv[0] = ((hsv[0] + shift) % 360f + 360f) % 360f
            px[i] = (a shl 24) or (Color.HSVToColor(hsv) and 0x00FFFFFF)
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        cache[key] = out
        return out
    }
}
