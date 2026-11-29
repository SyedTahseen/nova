package com.novavpn.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.novavpn.app.ui.Press
import com.novavpn.app.ui.components.ChevronIcon
import com.novavpn.app.ui.components.OrbView
import com.novavpn.app.ui.pressable
import com.novavpn.app.ui.theme.Nova
import com.novavpn.app.ui.theme.NovaShapes
import com.novavpn.app.ui.theme.NovaType

// ─────────────────────────────────────────────────────────────────────────────────────────────
// TEMPORARY – glass look test for the location bar on the Connected screen.
// Remove: delete this file and set GLASS_TEST = false in ConnectedScreen.kt (then delete that flag
// and the two `if (GLASS_TEST)` branches there).
//
// The sphere is drawn once, big, centred behind a 2 x 4 grid of copies of the location bar, so each
// bar shows a different part of it. Compose has no "blur what is behind me" modifier, so the blurred
// bars draw their own blurred copy of the sphere (same size, same position, same speed) clipped
// inside the bar, then put their tint on top. Real blur needs Android 12+ (API 31); on older phones
// the blurred variants just show the tint over black.
// ─────────────────────────────────────────────────────────────────────────────────────────────

internal enum class GlassStyle(val title: String, val blur: Dp) {
    Current("Current (opaque)", 0.dp),
    Translucent("Translucent", 0.dp),
    Clear("Clear glass", 0.dp),
    Haze("Haze", 6.dp),
    Frosted("Frosted glass", 18.dp),
    Blur("Blur", 30.dp),
    Matte("Matte glass", 22.dp),
    Satin("Satin glass", 12.dp),
}

/** Dark layer under the main tint; keeps light tints from washing out to grey. */
private fun GlassStyle.underlay(): Color = when (this) {
    GlassStyle.Frosted -> Nova.Card.copy(alpha = 0.20f)
    GlassStyle.Satin -> Nova.Card.copy(alpha = 0.28f)
    else -> Color.Transparent
}

private fun GlassStyle.tint(): Brush = when (this) {
    GlassStyle.Current -> SolidColor(Nova.Card)
    GlassStyle.Translucent -> SolidColor(Nova.Card.copy(alpha = 0.55f))
    GlassStyle.Clear -> SolidColor(Nova.Card.copy(alpha = 0.15f))
    GlassStyle.Haze -> Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.10f), Nova.Card.copy(alpha = 0.35f)))
    GlassStyle.Frosted -> Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.07f)))
    GlassStyle.Blur -> SolidColor(Nova.Card.copy(alpha = 0.30f))
    GlassStyle.Matte -> SolidColor(Color(0xFF2A2A2E).copy(alpha = 0.72f))
    GlassStyle.Satin -> Brush.linearGradient(
        listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.04f), Color.White.copy(alpha = 0.14f)),
    )
}

private fun GlassStyle.outline(): Brush = when (this) {
    GlassStyle.Current -> SolidColor(Nova.CardBorder)
    GlassStyle.Translucent -> SolidColor(Color.White.copy(alpha = 0.12f))
    GlassStyle.Clear -> SolidColor(Color.White.copy(alpha = 0.25f))
    GlassStyle.Haze -> SolidColor(Color.White.copy(alpha = 0.12f))
    GlassStyle.Frosted -> Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.35f), Color.White.copy(alpha = 0.06f)))
    GlassStyle.Blur -> SolidColor(Color.White.copy(alpha = 0.14f))
    GlassStyle.Matte -> SolidColor(Color.White.copy(alpha = 0.08f))
    GlassStyle.Satin -> Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.08f)))
}

private val BAR_H = 74.dp          // same height as the real location bar
private val GAP = 8.dp
private const val ROWS = 4

/** Height of the whole grid; ConnectedScreen needs nothing else from here. */
@Composable
internal fun GlassBarGrid(
    label: String,
    orbSpeed: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val styles = GlassStyle.values()
    val gridH = BAR_H * ROWS + GAP * (ROWS - 1)
    BoxWithConstraints(modifier.fillMaxWidth().height(gridH)) {
        val barW = (maxWidth - GAP) / 2
        val orbSize = maxWidth * 0.84f / 0.76f      // OrbView draws its rim at 76% of its size
        val orbX = (maxWidth - orbSize) / 2
        val orbY = (gridH - orbSize) / 2

        PlacedOrb(Modifier.matchParentSize(), orbSize, orbX, orbY, orbSpeed, blur = 0.dp)

        Column(verticalArrangement = Arrangement.spacedBy(GAP)) {
            for (row in 0 until ROWS) {
                Row(horizontalArrangement = Arrangement.spacedBy(GAP)) {
                    for (col in 0..1) {
                        GlassBar(
                            style = styles[row * 2 + col],
                            label = label,
                            orbSize = orbSize,
                            orbSpeed = orbSpeed,
                            // where the sphere's top-left corner sits inside this bar
                            orbX = orbX - (barW + GAP) * col,
                            orbY = orbY - (BAR_H + GAP) * row,
                            onClick = onClick,
                            modifier = Modifier.width(barW).height(BAR_H),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassBar(
    style: GlassStyle,
    label: String,
    orbSize: Dp,
    orbX: Dp,
    orbY: Dp,
    orbSpeed: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = NovaShapes.Pill
    Box(modifier.pressable(shape, Press.Card, onClick = onClick)) {
        if (style.blur > 0.dp) {
            Box(Modifier.fillMaxSize().background(Nova.Black))
            PlacedOrb(Modifier.fillMaxSize(), orbSize, orbX, orbY, orbSpeed, blur = style.blur)
        }
        Box(Modifier.fillMaxSize().background(style.underlay()))
        Box(Modifier.fillMaxSize().background(style.tint()))
        Box(Modifier.fillMaxSize().border(1.dp, style.outline(), shape))

        Row(
            Modifier.fillMaxSize().padding(start = 18.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(label, color = Nova.White, style = NovaType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    style.title,
                    color = Color.White.copy(alpha = 0.6f),
                    style = NovaType.Small,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val btnShape = NovaShapes.Control
            val opaque = style == GlassStyle.Current
            Box(
                Modifier
                    .size(46.dp)
                    .clip(btnShape)
                    .background(if (opaque) Nova.CardRaised else Color.White.copy(alpha = 0.08f))
                    .border(1.dp, if (opaque) Nova.CardBorder else Color.White.copy(alpha = 0.14f), btnShape),
                contentAlignment = Alignment.Center,
            ) {
                ChevronIcon(Nova.White, Modifier.size(20.dp))
            }
        }
    }
}

/**
 * An OrbView of [size] whose top-left corner is placed at ([x], [y]) inside the parent. It may stick out
 * of the parent on any side (the parent decides whether that is clipped).
 */
@Composable
private fun PlacedOrb(modifier: Modifier, size: Dp, x: Dp, y: Dp, speed: Float, blur: Dp) {
    Layout(
        content = {
            Box(if (blur > 0.dp) Modifier.fillMaxSize().blur(blur) else Modifier.fillMaxSize()) {
                OrbView(Modifier.fillMaxSize(), speed = speed)
            }
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val s = size.roundToPx()
        val placeable = measurables.first().measure(Constraints.fixed(s, s))
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeable.place(x.roundToPx(), y.roundToPx())
        }
    }
}
