package com.novavpn.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Dp
import com.novavpn.app.ui.theme.NovaIconSize
import com.novavpn.app.ui.theme.NovaSize
import com.novavpn.app.ui.theme.NovaStroke

/** Single chevron. [left] mirrors it. */
@Composable
fun ChevronIcon(
    color: Color,
    modifier: Modifier = Modifier.size(NovaIconSize.Md),
    left: Boolean = false,
    strokeWidth: Dp = NovaStroke.Emphasis,
) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.36f, h * 0.24f)
            lineTo(w * 0.66f, h * 0.5f)
            lineTo(w * 0.36f, h * 0.76f)
        }
        scale(if (left) -1f else 1f, 1f) {
            drawPath(
                path,
                color,
                style = Stroke(strokeWidth.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
}

/** Three chevrons in a row with individual alphas – the "swipe this way" hint. */
@Composable
fun TripleChevron(color: Color, alphas: List<Float>, left: Boolean) {
    Row {
        repeat(3) { i ->
            ChevronIcon(
                color = color.copy(alpha = alphas[i]),
                modifier = Modifier.size(NovaSize.HintChevronWidth, NovaSize.HintChevronHeight),
                left = left,
                strokeWidth = NovaStroke.Hint,
            )
        }
    }
}

@Composable
fun CheckIcon(color: Color, modifier: Modifier = Modifier.size(NovaIconSize.Md)) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.22f, h * 0.52f)
            lineTo(w * 0.42f, h * 0.72f)
            lineTo(w * 0.78f, h * 0.30f)
        }
        drawPath(
            path,
            color,
            style = Stroke(NovaStroke.Emphasis.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/** The "(•)" broadcast glyph used for pings and the map marker. */
@Composable
fun SignalIcon(color: Color, modifier: Modifier = Modifier.size(NovaIconSize.Md)) {
    Canvas(modifier) {
        val c = center
        val w = size.width
        drawCircle(color, radius = w * 0.11f, center = c)
        val stroke = Stroke(w * 0.085f, cap = StrokeCap.Round)
        for (r in listOf(w * 0.27f, w * 0.44f)) {
            val tl = Offset(c.x - r, c.y - r)
            val sz = Size(r * 2, r * 2)
            drawArc(color, -42f, 84f, false, tl, sz, style = stroke)
            drawArc(color, 138f, 84f, false, tl, sz, style = stroke)
        }
    }
}

/** 3x2 dot grid shown on the slider knob. */
@Composable
fun DotsGridIcon(color: Color, modifier: Modifier = Modifier.size(NovaSize.KnobGlyphWidth, NovaSize.KnobGlyphHeight)) {
    Canvas(modifier) {
        val r = size.height * 0.085f
        for (row in 0..1) {
            for (col in 0..2) {
                drawCircle(
                    color,
                    radius = r,
                    center = Offset(
                        size.width * (0.17f + col * 0.33f),
                        size.height * (0.3f + row * 0.4f),
                    ),
                )
            }
        }
    }
}

/** Three horizontal bars – the menu / settings glyph. */
@Composable
fun HamburgerIcon(color: Color, modifier: Modifier = Modifier.size(NovaIconSize.Lg)) {
    Canvas(modifier) {
        val stroke = NovaStroke.Emphasis.toPx()
        val x0 = size.width * 0.12f
        val x1 = size.width * 0.88f
        for (f in listOf(0.26f, 0.5f, 0.74f)) {
            val y = size.height * f
            drawLine(color, Offset(x0, y), Offset(x1, y), strokeWidth = stroke, cap = StrokeCap.Round)
        }
    }
}

/** Magnifying glass. */
@Composable
fun SearchIcon(color: Color, modifier: Modifier = Modifier.size(NovaIconSize.Lg)) {
    Canvas(modifier) {
        val w = size.width
        val stroke = Stroke(NovaStroke.Emphasis.toPx(), cap = StrokeCap.Round)
        drawCircle(color, radius = w * 0.28f, center = Offset(w * 0.45f, w * 0.45f), style = stroke)
        drawLine(
            color,
            Offset(w * 0.66f, w * 0.66f),
            Offset(w * 0.84f, w * 0.84f),
            strokeWidth = NovaStroke.Emphasis.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

/** Plus sign. */
@Composable
fun PlusIcon(color: Color, modifier: Modifier = Modifier.size(NovaIconSize.Lg)) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val sw = NovaStroke.Emphasis.toPx()
        drawLine(color, Offset(w * 0.2f, h * 0.5f), Offset(w * 0.8f, h * 0.5f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.5f, h * 0.2f), Offset(w * 0.5f, h * 0.8f), sw, StrokeCap.Round)
    }
}

/** Three vertical dots – the overflow menu glyph. */
@Composable
fun MoreIcon(color: Color, modifier: Modifier = Modifier.size(NovaIconSize.Lg)) {
    Canvas(modifier) {
        val r = size.width * 0.075f
        for (f in listOf(0.24f, 0.5f, 0.76f)) {
            drawCircle(color, radius = r, center = Offset(size.width * 0.5f, size.height * f))
        }
    }
}

/** X – closes the search field. */
@Composable
fun CloseIcon(color: Color, modifier: Modifier = Modifier.size(NovaIconSize.Lg)) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val sw = NovaStroke.Emphasis.toPx()
        drawLine(color, Offset(w * 0.26f, h * 0.26f), Offset(w * 0.74f, h * 0.74f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.74f, h * 0.26f), Offset(w * 0.26f, h * 0.74f), sw, StrokeCap.Round)
    }
}

/** Lightning bolt – the flash button. [filled] when the torch is on. */
@Composable
fun FlashIcon(color: Color, filled: Boolean = false, modifier: Modifier = Modifier.size(NovaIconSize.Lg)) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.58f, h * 0.08f)
            lineTo(w * 0.24f, h * 0.56f)
            lineTo(w * 0.48f, h * 0.56f)
            lineTo(w * 0.40f, h * 0.92f)
            lineTo(w * 0.76f, h * 0.42f)
            lineTo(w * 0.52f, h * 0.42f)
            close()
        }
        if (filled) drawPath(path, color)
        else drawPath(path, color, style = Stroke(NovaStroke.Emphasis.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Picture frame with a mountain and sun – the album button. */
@Composable
fun AlbumIcon(color: Color, modifier: Modifier = Modifier.size(NovaIconSize.Lg)) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val sw = NovaStroke.Emphasis.toPx()
        drawRoundRect(
            color,
            topLeft = Offset(w * 0.1f, h * 0.18f),
            size = Size(w * 0.8f, h * 0.64f),
            cornerRadius = CornerRadius(w * 0.12f),
            style = Stroke(sw, join = StrokeJoin.Round),
        )
        drawCircle(color, radius = w * 0.07f, center = Offset(w * 0.36f, h * 0.4f))
        val hills = Path().apply {
            moveTo(w * 0.12f, h * 0.76f)
            lineTo(w * 0.42f, h * 0.52f)
            lineTo(w * 0.62f, h * 0.68f)
            lineTo(w * 0.72f, h * 0.6f)
            lineTo(w * 0.88f, h * 0.74f)
        }
        drawPath(hills, color, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Left arrow (shaft and head) for Back buttons. */
@Composable
fun BackArrowIcon(color: Color, modifier: Modifier = Modifier.size(NovaIconSize.Lg), strokeWidth: Dp = NovaStroke.Emphasis) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.84f, h * 0.5f)
            lineTo(w * 0.16f, h * 0.5f)
            moveTo(w * 0.44f, h * 0.2f)
            lineTo(w * 0.16f, h * 0.5f)
            lineTo(w * 0.44f, h * 0.8f)
        }
        drawPath(path, color, style = Stroke(strokeWidth.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Share: a square tray with an arrow leaving it upwards. */
@Composable
fun ShareIcon(color: Color, modifier: Modifier = Modifier.size(NovaIconSize.Lg)) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val st = Stroke(NovaStroke.Emphasis.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawPath(
            Path().apply {
                moveTo(w * 0.5f, h * 0.64f); lineTo(w * 0.5f, h * 0.12f)
                moveTo(w * 0.3f, h * 0.32f); lineTo(w * 0.5f, h * 0.12f); lineTo(w * 0.7f, h * 0.32f)
            },
            color, style = st,
        )
        drawPath(
            Path().apply {
                moveTo(w * 0.3f, h * 0.44f); lineTo(w * 0.2f, h * 0.44f)
                lineTo(w * 0.2f, h * 0.88f); lineTo(w * 0.8f, h * 0.88f)
                lineTo(w * 0.8f, h * 0.44f); lineTo(w * 0.7f, h * 0.44f)
            },
            color, style = st,
        )
    }
}
