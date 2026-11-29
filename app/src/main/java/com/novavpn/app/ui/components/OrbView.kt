package com.novavpn.app.ui.components

import android.graphics.BitmapFactory
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.novavpn.app.R
import com.novavpn.app.ui.theme.Nova
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.floor
import kotlin.math.roundToInt

// The orb is a loop of 24 frames (res/drawable-nodpi/orb_f00..orb_f23). Frame 0 is the design exactly; the ribbons flow
// inside a rim that stays still, and the loop closes (frame 24 = frame 0).
private val FRAME_IDS = intArrayOf(
    R.drawable.orb_f00,
    R.drawable.orb_f01,
    R.drawable.orb_f02,
    R.drawable.orb_f03,
    R.drawable.orb_f04,
    R.drawable.orb_f05,
    R.drawable.orb_f06,
    R.drawable.orb_f07,
    R.drawable.orb_f08,
    R.drawable.orb_f09,
    R.drawable.orb_f10,
    R.drawable.orb_f11,
    R.drawable.orb_f12,
    R.drawable.orb_f13,
    R.drawable.orb_f14,
    R.drawable.orb_f15,
    R.drawable.orb_f16,
    R.drawable.orb_f17,
    R.drawable.orb_f18,
    R.drawable.orb_f19,
    R.drawable.orb_f20,
    R.drawable.orb_f21,
    R.drawable.orb_f22,
    R.drawable.orb_f23
)

// The sphere fills this share of each frame; the rest is a clear margin so the soft edge is never cut off.
private const val SPHERE_FRAC = 0.94f
private const val LOOP_MS = 14000f

/** Decoded once, shared by every OrbView. */
private object OrbFrames {
    @Volatile private var cache: List<ImageBitmap>? = null

    suspend fun load(context: android.content.Context): List<ImageBitmap> {
        cache?.let { return it }
        val list = withContext(Dispatchers.Default) {
            FRAME_IDS.map { BitmapFactory.decodeResource(context.resources, it).asImageBitmap() }
        }
        cache = list
        return list
    }
}

/**
 * The glowing lime orb from the design. The ribbons inside the sphere really flow (a looping sequence of frames,
 * cross-faded between neighbours so the motion is smooth at any refresh rate), while the bright rim stays put and a
 * soft bloom is drawn around it.
 *
 * The sphere is drawn at 76% of the view's size, leaving room for the bloom.
 * [speed] > 1 makes it flow faster (used while connecting).
 */
@Composable
fun OrbView(modifier: Modifier = Modifier, speed: Float = 1f) {
    val context = LocalContext.current.applicationContext
    val frames by produceState<List<ImageBitmap>?>(null) { value = OrbFrames.load(context) }

    val infinite = rememberInfiniteTransition(label = "orb")
    val t by infinite.animateFloat(
        initialValue = 0f,
        targetValue = FRAME_IDS.size.toFloat(),
        animationSpec = infiniteRepeatable(tween((LOOP_MS / speed).toInt(), easing = LinearEasing)),
        label = "t",
    )

    Canvas(modifier) {
        val c = center
        val r = size.minDimension / 2f * 0.76f      // sphere radius on screen

        // Bloom around the rim
        drawCircle(
            brush = Brush.radialGradient(
                0.0f to Nova.Lime.copy(alpha = 0.50f),     // hidden behind the sphere
                0.757f to Nova.Lime.copy(alpha = 0.50f),   // the rim (r) is 1 / 1.32 of the radius
                0.84f to Nova.Lime.copy(alpha = 0.22f),
                0.92f to Nova.Lime.copy(alpha = 0.07f),
                1.0f to Color.Transparent,
                center = c,
                radius = r * 1.32f,
            ),
            radius = r * 1.32f,
            center = c,
        )

        val list = frames ?: return@Canvas
        val n = list.size
        val i = floor(t).toInt().coerceIn(0, n - 1)
        val f = t - i
        val side = (r * 2f / SPHERE_FRAC).roundToInt()
        val offset = IntOffset((c.x - side / 2f).roundToInt(), (c.y - side / 2f).roundToInt())
        val dst = IntSize(side, side)

        drawImage(list[i], dstOffset = offset, dstSize = dst, filterQuality = FilterQuality.Medium)
        if (f > 0.003f) {
            drawImage(list[(i + 1) % n], dstOffset = offset, dstSize = dst, alpha = f, filterQuality = FilterQuality.Medium)
        }
    }
}
