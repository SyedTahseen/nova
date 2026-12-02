package com.novavpn.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.Role
import com.novavpn.app.data.AccentChoice
import com.novavpn.app.data.ThemeChoice
import com.novavpn.app.ui.stateSpec
import com.novavpn.app.ui.Press
import com.novavpn.app.ui.pressable
import com.novavpn.app.ui.theme.Nova
import com.novavpn.app.ui.theme.NovaIconSize
import com.novavpn.app.ui.theme.NovaShapes
import com.novavpn.app.ui.theme.NovaSize
import com.novavpn.app.ui.theme.NovaStroke
import com.novavpn.app.ui.theme.NovaSpace
import com.novavpn.app.ui.theme.NovaType

// --- accent picker ----------------------------------------------------------------------------

/** One row of colour dots; the selected one gets a ring around it. */
@Composable
fun AccentPicker(selected: AccentChoice, onSelect: (AccentChoice) -> Unit) {
    val tick = rememberTick()
    Row(
        Modifier
            .fillMaxWidth()
            .chipSurface(NovaShapes.Pill)
            .heightIn(min = NovaSize.Row) // same as a settings row
            .padding(horizontal = NovaSpace.S, vertical = NovaSpace.S),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AccentChoice.entries.forEach { a ->
            val sel = a == selected
            val ring by animateColorAsState(if (sel) Nova.White else Color.Transparent, stateSpec(), label = "accentRing")
            Box(
                Modifier
                    .weight(1f)
                    .height(NovaSize.Chip)
                    .pressable(NovaShapes.Full, Press.Small, label = a.label, role = Role.RadioButton, onClick = { if (!sel) tick(); onSelect(a) }),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(NovaIconSize.Lg + NovaSpace.M)
                        .border(NovaStroke.Emphasis, ring, NovaShapes.Full),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(if (sel) NovaIconSize.Lg else NovaIconSize.Lg + NovaSpace.Xs)
                            .clip(NovaShapes.Full)
                            .background(Color(if (Nova.isDark) a.fillDark else a.fillLight)),
                    )
                }
            }
        }
    }
}

// --- appearance picker ------------------------------------------------------------------------

/** Three phone previews (System / Light / Dark); the selected one gets a lime outline and a check. */
@Composable
fun AppearancePicker(selected: ThemeChoice, onSelect: (ThemeChoice) -> Unit) {
    val tick = rememberTick()
    Row(
        Modifier
            .fillMaxWidth()
            .chipSurface(NovaShapes.Pill)
            .padding(NovaSpace.M),
        horizontalArrangement = Arrangement.spacedBy(NovaSpace.S),
    ) {
        ThemeChoice.values().forEach { c ->
            val sel = c == selected
            Column(
                Modifier
                    .weight(1f)
                    .pressable(NovaShapes.Control, Press.Small, role = Role.RadioButton, onClick = { if (!sel) tick(); onSelect(c) }),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val outline by animateColorAsState(if (sel) Nova.Lime else Color.Transparent, stateSpec(), label = "themeOutline")
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(NovaSize.ThemePreview)
                        .clip(NovaShapes.Control)
                        .border(NovaStroke.Emphasis, outline, NovaShapes.Control),
                ) {
                    ThemePreview(c)
                    if (sel) {
                        Box(
                            Modifier
                                .align(Alignment.BottomStart)
                                .padding(NovaSpace.S)
                                .size(NovaIconSize.Lg)
                                .clip(NovaShapes.Full)
                                .background(Nova.Lime),
                            contentAlignment = Alignment.Center,
                        ) { CheckIcon(Nova.OnLime, Modifier.size(NovaIconSize.Sm)) }
                    }
                }
                Text(
                    c.label,
                    color = if (sel) Nova.White else Nova.TextMuted,
                    style = NovaType.Body,
                    modifier = Modifier.padding(top = NovaSpace.S, bottom = NovaSpace.Xxs),
                )
            }
        }
    }
}


@Composable
private fun ThemePreview(choice: ThemeChoice) {
    // The tiles are drawn from the two real palettes, so they can never drift from the actual themes.
    val light = Nova.previewPalette(dark = false)
    val dark = Nova.previewPalette(dark = true)
    Canvas(Modifier.fillMaxWidth().height(NovaSize.ThemePreview)) {
        fun drawMock(bg: Color, bar: Color, notch: Color, clipLeft: Float, clipRight: Float) {
            // Everything is drawn full-size and cut to the [clipLeft, clipRight] fraction of the width.
            clipRect(size.width * clipLeft, 0f, size.width * clipRight, size.height) {
                drawRect(bg)
                drawRoundRect(notch, Offset(size.width * .36f, size.height * .1f), Size(size.width * .28f, size.height * .07f), CornerRadius(size.height))
                drawRoundRect(bar, Offset(size.width * .2f, size.height * .3f), Size(size.width * .6f, size.height * .1f), CornerRadius(size.height))
                drawRoundRect(bar, Offset(size.width * .2f, size.height * .46f), Size(size.width * .36f, size.height * .06f), CornerRadius(size.height))
                drawRoundRect(bar, Offset(size.width * .2f, size.height * .62f), Size(size.width * .6f, size.height * .3f), CornerRadius(size.height * .1f))
            }
        }
        fun drawLight(l: Float, r: Float) = drawMock(light.bg, light.barTrack, light.text, l, r)
        fun drawDark(l: Float, r: Float) = drawMock(dark.cardRaised, dark.barOff, dark.bg, l, r)
        when (choice) {
            ThemeChoice.Light -> drawLight(0f, 1f)
            ThemeChoice.Dark -> drawDark(0f, 1f)
            ThemeChoice.System -> {
                drawLight(0f, .5f)
                drawDark(.5f, 1f)
            }
        }
    }
}
