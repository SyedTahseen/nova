package com.novavpn.app.ui.screens

import com.novavpn.app.ui.theme.NovaShapes
import com.novavpn.app.ui.theme.NovaType
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.novavpn.app.data.Region
import com.novavpn.app.ui.components.NovaDropdownMenu
import com.novavpn.app.ui.components.NovaMenuItem
import com.novavpn.app.ui.stateSpec
import com.novavpn.app.ui.Press
import com.novavpn.app.ui.pressable
import com.novavpn.app.ui.components.CheckIcon
import com.novavpn.app.ui.components.ChevronIcon
import com.novavpn.app.ui.components.OrbView
import com.novavpn.app.ui.components.SignalIcon
import com.novavpn.app.ui.components.NovaRowButton
import com.novavpn.app.ui.theme.Nova
import com.novavpn.app.ui.theme.NovaAlpha
import com.novavpn.app.ui.theme.NovaIconSize
import com.novavpn.app.ui.theme.NovaSize
import com.novavpn.app.ui.theme.NovaSpace
import com.novavpn.app.ui.theme.NovaStroke
import com.novavpn.app.ui.theme.NovaMenu

@Composable
internal fun Banner(regions: List<Region>, onClick: () -> Unit) {
    val shape = NovaShapes.Card
    Box(
        Modifier
            .fillMaxWidth()
            .height(NovaSize.Banner)
            .pressable(shape, Press.Card, onClick = onClick)
            .background(
                Brush.horizontalGradient(
                    0f to Nova.BannerBase,
                    1f to Nova.BannerTint,
                ),
            )
            .border(NovaStroke.Hairline, Nova.CardBorder, shape),
    ) {
        // Orb peeking in from the right edge (artwork geometry: sphere radius is about 128dp, centred on the card's right edge)
        OrbView(
            rings = false,
            modifier = Modifier
                .requiredSize(NovaSize.BannerOrb)
                .align(Alignment.CenterEnd)
                .offset(x = NovaSize.BannerOrbOffsetX, y = NovaSize.BannerOrbOffsetY),
        )

        Text(
            "Need more\nregions?",
            color = Nova.White,
            style = NovaType.Headline,
            modifier = Modifier.align(Alignment.TopStart).padding(start = NovaSpace.L, top = NovaSpace.L),
        )

        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(NovaSpace.L)
                .size(NovaSize.RowControl)
                .clip(NovaShapes.Control)
                .background(Nova.Inverse),
            contentAlignment = Alignment.Center,
        ) {
            ChevronIcon(Nova.OnInverse, Modifier.size(NovaIconSize.Lg))
        }

        Row(
            Modifier.align(Alignment.BottomStart).padding(start = NovaSpace.L, bottom = NovaSpace.L),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val flags = regions.take(2).map { it.code }
            val step = NovaSize.FlagStack * 0.8f   // each flag overlaps the previous one a little
            Box(Modifier.width(step * 2 + NovaSize.FlagStack).height(NovaSize.FlagStack)) {
                flags.forEachIndexed { i, code ->
                    FlagBadge(
                        code, NovaSize.FlagStack,
                        Modifier.offset(x = step * i).border(NovaStroke.Emphasis, Nova.BannerBase, NovaShapes.Full),
                    )
                }
                Box(
                    Modifier
                        .offset(x = step * flags.size)
                        .size(NovaSize.FlagStack)
                        .clip(NovaShapes.Full)
                        .background(Nova.Inverse)
                        .border(NovaStroke.Emphasis, Nova.BannerBase, NovaShapes.Full),
                    contentAlignment = Alignment.Center,
                ) { Text("+", color = Nova.OnInverse, style = NovaType.ButtonBold) }
            }
            Text(
                "Europe, USA, Canada",
                color = Nova.TextMuted,
                style = NovaType.Body,
                modifier = Modifier.padding(start = NovaSpace.Xl),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun RegionRow(
    region: Region,
    selected: Boolean,
    pingMs: Int?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onCopy: (() -> Unit)? = null,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    val shape = NovaShapes.Pill
    val bg by animateColorAsState(if (selected) Nova.Lime else Nova.Card, stateSpec(), label = "rowBg")
    val rowBorder by animateColorAsState(if (selected) Nova.Lime else Nova.CardBorder, stateSpec(), label = "rowBorder")
    val nameColor by animateColorAsState(
        if (selected) Nova.OnLime else Nova.White, stateSpec(), label = "rowName",
    )
    var menuOpen by remember { mutableStateOf(false) }
    val hasMenu = onCopy != null || onEdit != null || onDelete != null

    Box(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .pressable(
                    shape, Press.Card,
                    role = null,
                    onLongClick = if (hasMenu) ({ menuOpen = true }) else null,
                    onLongClickLabel = if (hasMenu) "Server options" else null,
                    onClick = onClick,
                )
                .background(bg)
                .border(NovaStroke.Hairline, rowBorder, shape)
                .padding(start = NovaSpace.L, end = NovaSpace.S, top = NovaSpace.S, bottom = NovaSpace.S),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FlagBadge(region.code, modifier = Modifier.padding(end = NovaSpace.M))
            Text(
                region.label,
                color = nameColor,
                style = NovaType.Body,
                modifier = Modifier.weight(1f),
            )
            if (pingMs != null) {
                Text(
                    "$pingMs ms",
                    color = if (selected) Nova.OnLime.copy(alpha = NovaAlpha.OnAccentMuted) else Nova.TextMuted,
                    style = NovaType.Small,
                    modifier = Modifier.padding(end = NovaSpace.M),
                )
            }
            NovaRowButton(selected) {
                if (selected) {
                    CheckIcon(Nova.OnLime, Modifier.size(NovaIconSize.Lg))
                } else {
                    SignalIcon(pingColor(pingMs), Modifier.size(NovaIconSize.Md))
                }
            }
        }

        if (hasMenu) {
            NovaDropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
                offset = NovaMenu.AtPress,
            ) {
                onCopy?.let { NovaMenuItem("Copy link") { menuOpen = false; it() } }
                onEdit?.let { NovaMenuItem("Edit") { menuOpen = false; it() } }
                onDelete?.let { NovaMenuItem("Delete", color = Nova.Red) { menuOpen = false; it() } }
            }
        }
    }
}

internal fun pingColor(ms: Int?): Color = when {
    ms == null -> Nova.Gray
    ms < 120 -> Nova.Green
    ms < 250 -> Nova.Orange
    else -> Nova.Red
}
