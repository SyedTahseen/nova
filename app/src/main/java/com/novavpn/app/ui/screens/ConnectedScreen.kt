package com.novavpn.app.ui.screens

import com.novavpn.app.ui.theme.NovaShapes
import com.novavpn.app.ui.theme.NovaType
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.runtime.mutableStateOf
import com.novavpn.app.ui.Motion
import com.novavpn.app.ui.Press
import com.novavpn.app.ui.pressable
import com.novavpn.app.ui.statusTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novavpn.app.ui.components.ChevronIcon
import com.novavpn.app.ui.components.OrbView
import com.novavpn.app.ui.components.PILL_OVERLAY_ALPHA
import com.novavpn.app.ui.components.chipSurface
import com.novavpn.app.ui.components.SlideDirection
import com.novavpn.app.ui.components.SlideToggle
import com.novavpn.app.ui.components.ShootingStars
import androidx.compose.ui.draw.clipToBounds
import com.novavpn.app.ui.theme.Nova
import com.novavpn.app.ui.theme.NovaAlpha
import com.novavpn.app.ui.theme.NovaElevation
import com.novavpn.app.ui.theme.NovaIconSize
import com.novavpn.app.ui.theme.NovaLayout
import com.novavpn.app.ui.theme.NovaRadius
import com.novavpn.app.ui.theme.NovaSpace
import com.novavpn.app.ui.theme.NovaStroke
import com.novavpn.app.ui.collapseExit
import com.novavpn.app.ui.expandEnter
import com.novavpn.app.ui.components.NovaRowButton
import com.novavpn.app.vpn.Speed
import com.novavpn.app.vpn.VpnState
import com.novavpn.app.vpn.VpnStatus
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun ConnectedScreen(
    vpn: VpnState,
    speed: Speed,
    onOpenRegions: () -> Unit,
    onDisconnect: () -> Unit,
) {
    var elapsedSec by remember { mutableLongStateOf(0L) }
    LaunchedEffect(vpn.status, vpn.connectedAtMs) {
        if (vpn.status == VpnStatus.Connected) {
            while (true) {
                elapsedSec = ((System.currentTimeMillis() - vpn.connectedAtMs) / 1000).coerceAtLeast(0)
                delay(500)
            }
        } else if (vpn.status == VpnStatus.Connecting) {
            elapsedSec = 0
        }
    }

    val statusText = when (vpn.status) {
        VpnStatus.Connected -> "Connected"
        VpnStatus.Connecting -> "Connecting…"
        VpnStatus.Disconnecting -> "Disconnecting…"
        VpnStatus.Disconnected -> "Disconnected"
        VpnStatus.Blocked -> "Traffic blocked"
    }
    val live = vpn.status == VpnStatus.Connected

    Box(
        Modifier
            .fillMaxSize()
            .background(Nova.Black),
    ) {
        ShootingStars(Modifier.fillMaxSize())

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = NovaLayout.ScreenPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Orb + status + timer. Takes all spare height; the orb's bottom edge rests on the location card.
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                val rimDiameter = minOf(maxWidth * 0.76f, (maxHeight - NovaSpace.S) * 0.92f)
                val orbSize = rimDiameter / 0.76f          // OrbView draws its rim at 76% of its size
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .offset(y = orbSize * 0.12f)       // rim bottom = box bottom
                        .requiredSize(orbSize),
                    contentAlignment = Alignment.Center,
                ) {
                    OrbView(Modifier.fillMaxSize(), speed = if (live) 1f else 2.5f)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        val statusColor by animateColorAsState(
                            if (live) Nova.OnOrb else Nova.OnOrb.copy(alpha = NovaAlpha.Overlay),   // text sits on the planet, so always white
                            tween(Motion.Long, easing = Motion.Standard), label = "statusColor",
                        )
                        AnimatedContent(
                            targetState = statusText,
                            transitionSpec = { statusTransition() },
                            label = "statusText",
                        ) { text ->
                            Text(text, color = statusColor, style = NovaType.Status)
                        }
                        Spacer(Modifier.height(NovaSpace.S))
                        Text(
                            formatElapsed(elapsedSec),
                            color = Nova.OnOrb,
                            style = NovaType.Timer,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                // Shooting stars that fly in front of the planet (the others pass behind it)
                ShootingStars(Modifier.fillMaxSize().clipToBounds(), front = true)
            }

            // Location card: same shape, padding and button as a server row (RegionRow), 72dp tall
            val cardShape = NovaShapes.Pill
            Row(
                Modifier
                    .fillMaxWidth()
                    .pressable(cardShape, Press.Card, onClick = onOpenRegions)
                    .chipSurface(cardShape, fillAlpha = PILL_OVERLAY_ALPHA)
                    .padding(start = NovaSpace.Xxl, end = NovaSpace.S, top = NovaSpace.S, bottom = NovaSpace.S),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    vpn.regionLabel ?: "",
                    color = Nova.White,
                    style = NovaType.Body,
                    modifier = Modifier.weight(1f),
                )
                NovaRowButton { ChevronIcon(Nova.White, Modifier.size(NovaIconSize.Lg)) }
            }

            var lastWarning by remember { mutableStateOf(vpn.warning) }
            if (vpn.warning != null) lastWarning = vpn.warning
            AnimatedVisibility(
                visible = vpn.warning != null,
                enter = expandEnter(),
                exit = collapseExit(),
            ) {
                Text(
                    lastWarning.orEmpty(),
                    color = Nova.Orange,
                    style = NovaType.Caption,
                    modifier = Modifier.fillMaxWidth().padding(top = NovaSpace.S, start = NovaLayout.LabelInset, end = NovaLayout.LabelInset),
                )
            }

            Spacer(Modifier.height(NovaSpace.S))

            // Speed cards
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(NovaSpace.S)) {
                SpeedCard("Download", speed.downMbps, DOWN_REF, Modifier.weight(1f))
                SpeedCard("Upload", speed.upMbps, UP_REF, Modifier.weight(1f))
            }

            Spacer(Modifier.height(NovaSpace.L))

            SlideToggle(
                label = "Disconnect",
                labelColor = Nova.Red,
                direction = SlideDirection.Left,
                onComplete = onDisconnect,
                enabled = vpn.status == VpnStatus.Connected || vpn.status == VpnStatus.Connecting || vpn.status == VpnStatus.Blocked,
            )
            Spacer(Modifier.height(NovaSpace.L))
        }
    }
}

/** Speed (Mb/s) that fills a bar when nothing faster has been seen recently; the scale grows if traffic exceeds it. */
private const val DOWN_REF = 15f
private const val UP_REF = 8f

private const val BAR_COUNT = 5
private val SPEED_BARS_HEIGHT = 56.dp
private const val BAR_MIN_FILL = 0.35f   // an idle bar still shows a short rounded stub, like the design

@Composable
private fun SpeedCard(title: String, mbps: Float, refMbps: Float, modifier: Modifier) {
    Column(
        modifier
            .chipSurface(NovaShapes.Card, fillAlpha = PILL_OVERLAY_ALPHA)
            .padding(start = NovaSpace.M, end = NovaSpace.M, top = NovaSpace.M, bottom = NovaSpace.L),
    ) {
        Text(title, color = Nova.TextMuted, style = NovaType.Lead, modifier = Modifier.padding(start = NovaSpace.Xxs))
        Spacer(Modifier.height(NovaSpace.Xxxl))

        SpeedBars(rememberSpeedHistory(mbps), refMbps)

        Spacer(Modifier.height(NovaSpace.Xxl))
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(start = NovaSpace.Xxs)) {
            Text(
                formatSpeed(mbps),
                color = Nova.White,
                style = NovaType.Display,
            )
            Text(
                " mb/s",
                color = Nova.TextMuted,
                style = NovaType.Lead,
                modifier = Modifier.padding(bottom = NovaSpace.S),
            )
        }
    }
}

/** The last [BAR_COUNT] one-second samples of this card's own speed, oldest on the left, newest on the right. */
@Composable
private fun rememberSpeedHistory(mbps: Float): List<Float> {
    val latest by rememberUpdatedState(mbps)
    val history = remember { mutableStateListOf<Float>().apply { repeat(BAR_COUNT) { add(0f) } } }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            history.removeAt(0)
            history.add(latest)
        }
    }
    return history
}

/**
 * Five columns. Each column is ONE meter: a hatched track (the empty part) with a rounded bar rising from the
 * bottom (the filled part). The faster the sample, the taller the bar and the less hatch stays visible.
 * The newest sample (right-most column) is lit.
 */
@Composable
private fun SpeedBars(samples: List<Float>, refMbps: Float) {
    val scale = maxOf(refMbps, samples.maxOrNull() ?: 0f)
    Row(
        Modifier.fillMaxWidth().height(SPEED_BARS_HEIGHT),
        horizontalArrangement = Arrangement.spacedBy(NovaSpace.Xs),
    ) {
        for (i in 0 until BAR_COUNT) {
            val lit = i == BAR_COUNT - 1
            val target = BAR_MIN_FILL + (1f - BAR_MIN_FILL) * (samples.getOrElse(i) { 0f } / scale).coerceIn(0f, 1f)
            val fill by animateFloatAsState(target, tween(Motion.Medium, easing = Motion.Standard), label = "barFill$i")
            Box(Modifier.weight(1f).fillMaxSize()) {
                // hatched track over the whole column; the bar covers its lower part
                Canvas(Modifier.fillMaxSize()) {
                    val r = NovaRadius.Check.toPx()
                    val clip = Path().apply {
                        addRoundRect(
                            androidx.compose.ui.geometry.RoundRect(
                                0f, 0f, size.width, size.height,
                                androidx.compose.ui.geometry.CornerRadius(r, r),
                            ),
                        )
                    }
                    clipPath(clip) {
                        var x = -size.height
                        while (x < size.width) {
                            drawLine(
                                Nova.BarTrack,
                                Offset(x, size.height),
                                Offset(x + size.height, 0f),
                                strokeWidth = NovaStroke.Hairline.toPx(),
                            )
                            x += (NovaSpace.Xs + NovaSpace.Xxs).toPx()
                        }
                    }
                }
                // filled part
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .fillMaxHeight(fill)
                        .then(
                            if (lit) Modifier.shadow(
                                NovaElevation.Glow, NovaShapes.Small,
                                ambientColor = Nova.Lime, spotColor = Nova.Lime,
                            ) else Modifier,
                        )
                        .clip(NovaShapes.Small)
                        .background(if (lit) Nova.Lime else Nova.BarOff),
                )
            }
        }
    }
}

private fun formatSpeed(v: Float): String =
    if (v < 10f) String.format(Locale.US, "%.1f", v) else v.toInt().toString()

private fun formatElapsed(totalSec: Long): String {
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
}
