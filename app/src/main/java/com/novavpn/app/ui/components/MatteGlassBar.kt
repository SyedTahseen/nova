package com.novavpn.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.novavpn.app.ui.Press
import com.novavpn.app.ui.pressable
import com.novavpn.app.ui.theme.Nova
import com.novavpn.app.ui.theme.NovaShapes
import com.novavpn.app.ui.theme.NovaType
import kotlin.math.roundToInt

/**
 * Matte-glass pill (the country bar on the Connected screen): a strongly blurred copy of the orb, clipped inside
 * the bar, under a flat grey tint. Compose cannot blur "what is behind", so the bar draws its own copy of the orb at
 * exactly the place the real orb is ([orbTopLeft] / [orbSizePx], both in root coordinates) and blurs that.
 * The blur needs Android 12+ (API 31); on older phones the bar is just the tint over black.
 */
@Composable
fun MatteGlassBar(
    label: String,
    orbTopLeft: Offset,
    orbSizePx: Int,
    orbSpeed: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = NovaShapes.Pill
    var barPos by remember { mutableStateOf(Offset.Zero) }
    Box(
        modifier
            .height(74.dp)                                   // same height as a server row (RegionRow)
            .onGloballyPositioned { barPos = it.positionInRoot() }
            .pressable(shape, Press.Card, onClick = onClick),
    ) {
        if (orbSizePx > 0) {
            Box(Modifier.fillMaxSize().background(Nova.Black))
            Layout(
                content = {
                    Box(Modifier.fillMaxSize().blur(MATTE_BLUR)) { OrbView(Modifier.fillMaxSize(), speed = orbSpeed) }
                },
                modifier = Modifier.fillMaxSize(),
            ) { measurables, constraints ->
                val placeable = measurables.first().measure(Constraints.fixed(orbSizePx, orbSizePx))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    placeable.place(
                        (orbTopLeft.x - barPos.x).roundToInt(),
                        (orbTopLeft.y - barPos.y).roundToInt(),
                    )
                }
            }
        }
        Box(Modifier.fillMaxSize().background(MatteGlassTint))
        Box(Modifier.fillMaxSize().border(1.dp, MatteGlassBorder, shape))

        Row(
            Modifier.fillMaxSize().padding(start = 26.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, color = Nova.White, style = NovaType.Body, modifier = Modifier.weight(1f))
            val btnShape = NovaShapes.Control
            Box(
                Modifier
                    .size(54.dp)
                    .clip(btnShape)
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), btnShape),
                contentAlignment = Alignment.Center,
            ) {
                ChevronIcon(Nova.White, Modifier.size(22.dp))
            }
        }
    }
}

private val MATTE_BLUR = 22.dp
/** Shared by the country bar and the speed cards so they match. */
val MatteGlassTint = Color(0xFF2A2A2E).copy(alpha = 0.72f)
val MatteGlassBorder = Color.White.copy(alpha = 0.08f)
