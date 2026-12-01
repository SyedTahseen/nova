package com.novavpn.app.ui.components

import com.novavpn.app.ui.theme.NovaMenu
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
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

// Building blocks of the Settings screen: grouped rows, switch, icons and the theme picker.

/** Icons used by settings rows. Drawn on a canvas so no icon library is needed. */
enum class SettingsGlyph { Shield, Bolt, Globe, Server, Split, Bell, Text, Data, Info, Lock, Wifi, Doc, Sliders, Chat, Alert, Apps, Network, Router, EyeOff }

@Composable
fun SettingsIcon(glyph: SettingsGlyph, color: Color, modifier: Modifier = Modifier.size(NovaIconSize.Lg)) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val st = Stroke(NovaStroke.Emphasis.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun p(x: Float, y: Float) = Offset(w * x, h * y)
        fun line(a: Offset, b: Offset) = drawLine(color, a, b, st.width, StrokeCap.Round)
        fun path(build: Path.() -> Unit) = drawPath(Path().apply(build), color, style = st)

        when (glyph) {
            SettingsGlyph.Shield -> path {
                moveTo(w * .5f, h * .12f)
                lineTo(w * .82f, h * .24f)
                lineTo(w * .82f, h * .5f)
                cubicTo(w * .82f, h * .72f, w * .65f, h * .86f, w * .5f, h * .92f)
                cubicTo(w * .35f, h * .86f, w * .18f, h * .72f, w * .18f, h * .5f)
                lineTo(w * .18f, h * .24f)
                close()
            }
            SettingsGlyph.Bolt -> path {
                moveTo(w * .56f, h * .08f)
                lineTo(w * .22f, h * .56f)
                lineTo(w * .5f, h * .56f)
                lineTo(w * .44f, h * .92f)
                lineTo(w * .78f, h * .42f)
                lineTo(w * .5f, h * .42f)
                close()
            }
            SettingsGlyph.Globe -> {
                drawCircle(color, w * .4f, p(.5f, .5f), style = st)
                drawOval(color, p(.33f, .1f), Size(w * .34f, h * .8f), style = st)
                line(p(.1f, .5f), p(.9f, .5f))
            }
            SettingsGlyph.Server -> {
                drawRoundRect(color, p(.16f, .16f), Size(w * .68f, h * .26f), CornerRadius(w * .08f), style = st)
                drawRoundRect(color, p(.16f, .58f), Size(w * .68f, h * .26f), CornerRadius(w * .08f), style = st)
                drawCircle(color, w * .03f, p(.3f, .29f), style = Fill)
                drawCircle(color, w * .03f, p(.3f, .71f), style = Fill)
            }
            SettingsGlyph.Split -> {
                path { moveTo(w * .12f, h * .5f); lineTo(w * .42f, h * .5f) }
                path { moveTo(w * .42f, h * .5f); lineTo(w * .6f, h * .26f); lineTo(w * .88f, h * .26f) }
                path { moveTo(w * .42f, h * .5f); lineTo(w * .6f, h * .74f); lineTo(w * .88f, h * .74f) }
            }
            SettingsGlyph.Bell -> {
                path {
                    moveTo(w * .22f, h * .74f)
                    lineTo(w * .78f, h * .74f)
                    moveTo(w * .3f, h * .74f)
                    lineTo(w * .3f, h * .44f)
                    cubicTo(w * .3f, h * .14f, w * .7f, h * .14f, w * .7f, h * .44f)
                    lineTo(w * .7f, h * .74f)
                }
                line(p(.43f, .86f), p(.57f, .86f))
            }
            SettingsGlyph.Text -> {
                path { moveTo(w * .18f, h * .82f); lineTo(w * .5f, h * .18f); lineTo(w * .82f, h * .82f) }
                line(p(.3f, .6f), p(.7f, .6f))
            }
            SettingsGlyph.Data -> {
                drawOval(color, p(.2f, .14f), Size(w * .6f, h * .24f), style = st)
                line(p(.2f, .26f), p(.2f, .74f))
                line(p(.8f, .26f), p(.8f, .74f))
                drawArc(color, 0f, 180f, false, p(.2f, .62f), Size(w * .6f, h * .24f), style = st)
                drawArc(color, 0f, 180f, false, p(.2f, .38f), Size(w * .6f, h * .24f), style = st)
            }
            SettingsGlyph.Info -> {
                drawCircle(color, w * .4f, p(.5f, .5f), style = st)
                line(p(.5f, .46f), p(.5f, .7f))
                drawCircle(color, w * .035f, p(.5f, .3f), style = Fill)
            }
            SettingsGlyph.Lock -> {
                drawRoundRect(color, p(.2f, .44f), Size(w * .6f, h * .42f), CornerRadius(w * .09f), style = st)
                path {
                    moveTo(w * .32f, h * .44f)
                    lineTo(w * .32f, h * .32f)
                    cubicTo(w * .32f, h * .1f, w * .68f, h * .1f, w * .68f, h * .32f)
                    lineTo(w * .68f, h * .44f)
                }
            }
            SettingsGlyph.Wifi -> {
                listOf(.2f, .34f, .48f).forEach { r ->
                    drawArc(
                        color, 225f, 90f, false,
                        p(.5f - r, .78f - r), Size(w * r * 2, h * r * 2), style = st,
                    )
                }
                drawCircle(color, w * .045f, p(.5f, .78f), style = Fill)
            }
            SettingsGlyph.Doc -> {
                drawRoundRect(color, p(.22f, .12f), Size(w * .56f, h * .76f), CornerRadius(w * .08f), style = st)
                line(p(.36f, .38f), p(.64f, .38f))
                line(p(.36f, .54f), p(.64f, .54f))
                line(p(.36f, .7f), p(.52f, .7f))
            }
            SettingsGlyph.Chat -> {
                drawRoundRect(color, p(.12f, .16f), Size(w * .76f, h * .54f), CornerRadius(w * .14f), style = st)
                path { moveTo(w * .32f, h * .7f); lineTo(w * .32f, h * .88f); lineTo(w * .54f, h * .7f) }
                drawCircle(color, w * .035f, p(.33f, .43f), style = Fill)
                drawCircle(color, w * .035f, p(.5f, .43f), style = Fill)
                drawCircle(color, w * .035f, p(.67f, .43f), style = Fill)
            }
            SettingsGlyph.Alert -> {
                path {
                    moveTo(w * .5f, h * .14f)
                    lineTo(w * .9f, h * .82f)
                    lineTo(w * .1f, h * .82f)
                    close()
                }
                line(p(.5f, .42f), p(.5f, .6f))
                drawCircle(color, w * .035f, p(.5f, .71f), style = Fill)
            }
            SettingsGlyph.Apps -> {
                val s = Size(w * .28f, h * .28f)
                val r = CornerRadius(w * .08f)
                drawRoundRect(color, p(.16f, .16f), s, r, style = st)
                drawRoundRect(color, p(.56f, .16f), s, r, style = st)
                drawRoundRect(color, p(.16f, .56f), s, r, style = st)
                drawRoundRect(color, p(.56f, .56f), s, r, style = st)
            }
            SettingsGlyph.Network -> {
                drawCircle(color, w * .1f, p(.5f, .22f), style = st)
                drawCircle(color, w * .1f, p(.22f, .74f), style = st)
                drawCircle(color, w * .1f, p(.78f, .74f), style = st)
                line(p(.46f, .31f), p(.26f, .65f))
                line(p(.54f, .31f), p(.74f, .65f))
                line(p(.33f, .74f), p(.67f, .74f))
            }
            SettingsGlyph.Router -> {
                drawRoundRect(color, p(.14f, .54f), Size(w * .72f, h * .3f), CornerRadius(w * .08f), style = st)
                line(p(.3f, .54f), p(.3f, .28f))
                line(p(.7f, .54f), p(.7f, .28f))
                drawCircle(color, w * .03f, p(.3f, .69f), style = Fill)
                drawCircle(color, w * .03f, p(.45f, .69f), style = Fill)
            }
            SettingsGlyph.EyeOff -> {
                path {
                    moveTo(w * .08f, h * .5f)
                    cubicTo(w * .3f, h * .2f, w * .7f, h * .2f, w * .92f, h * .5f)
                    cubicTo(w * .7f, h * .8f, w * .3f, h * .8f, w * .08f, h * .5f)
                }
                drawCircle(color, w * .11f, p(.5f, .5f), style = st)
                line(p(.2f, .86f), p(.8f, .14f))
            }
            SettingsGlyph.Sliders -> {
                line(p(.14f, .3f), p(.86f, .3f))
                line(p(.14f, .7f), p(.86f, .7f))
                drawCircle(Nova.Card, w * .12f, p(.36f, .3f), style = Fill)
                drawCircle(color, w * .12f, p(.36f, .3f), style = st)
                drawCircle(Nova.Card, w * .12f, p(.64f, .7f), style = Fill)
                drawCircle(color, w * .12f, p(.64f, .7f), style = st)
            }
        }
    }
}

/** On/off switch. Purely visual: the row around it handles the tap. */
@Composable
fun NovaSwitch(checked: Boolean) {
    val track by animateColorAsState(if (checked) Nova.Lime else Nova.BarTrack, stateSpec(), label = "switchTrack")
    val knob by animateColorAsState(if (checked) Nova.OnLime else Nova.IconMuted, stateSpec(), label = "switchKnob")
    val inset = (NovaSize.SwitchHeight - NovaSize.SwitchKnob) / 2
    val x by animateDpAsState(
        if (checked) NovaSize.Switch - NovaSize.SwitchKnob - inset else inset,
        stateSpec(), label = "switchX",
    )
    Box(
        Modifier
            .size(width = NovaSize.Switch, height = NovaSize.SwitchHeight)
            .clip(NovaShapes.Full)
            .background(track),
    ) {
        Box(
            Modifier
                .offset(x = x, y = inset)
                .size(NovaSize.SwitchKnob)
                .clip(NovaShapes.Full)
                .background(knob),
        )
    }
}

/** Back arrow without a pill: a 48dp tap target around a plain arrow. */
@Composable
fun NovaBackButton(onClick: () -> Unit) {
    Box(
        Modifier
            .size(NovaSize.Control)
            .pressable(NovaShapes.Full, Press.Small, label = "Back", onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        BackArrowIcon(Nova.White, Modifier.size(NovaIconSize.Lg))
    }
}

/** Title bar of a settings sub page: a Back arrow and the page title. */
@Composable
fun SettingsPageHeader(title: String, onBack: () -> Unit) = NovaPageHeader(title, onBack)

/** Small explanatory text under a heading or group. */
@Composable
fun SettingsNote(text: String) = NovaNote(text)

/** Card that holds a group of settings rows. */
@Composable
fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .chipSurface(NovaShapes.Pill),
        content = content,
    )
}

/** Heading above a [SettingsGroup]; same look as the section labels elsewhere in the app. */
@Composable
fun SettingsHeading(text: String) = SectionLabel(text)

@Composable
private fun SettingsRowBase(
    glyph: SettingsGlyph,
    title: String,
    subtitle: String?,
    divider: Boolean,
    onClick: (() -> Unit)?,
    trailing: @Composable () -> Unit,
) {
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.pressable(RectangleShape, Press.None, role = Role.Button, onClick = onClick) else Modifier)
                .heightIn(min = NovaSize.Row) // same height as a server row on Regions
                .padding(horizontal = NovaSpace.L, vertical = NovaSpace.S),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SettingsIcon(glyph, Nova.White)
            Column(Modifier.weight(1f).padding(start = NovaSpace.L, end = NovaSpace.S)) {
                Text(title, color = Nova.White, style = NovaType.Body) // same style as a server name
                if (subtitle != null) {
                    Text(subtitle, color = Nova.TextMuted, style = NovaType.Caption, modifier = Modifier.padding(top = NovaSpace.Xxs))
                }
            }
            trailing()
        }
        if (divider) NovaDivider()
    }
}

/** Row with an on/off switch. */
@Composable
fun SettingsToggleRow(
    glyph: SettingsGlyph,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
    divider: Boolean = true,
) {
    val tick = rememberTick()
    SettingsRowBase(glyph, title, subtitle, divider, onClick = { tick(); onCheckedChange(!checked) }) {
        NovaSwitch(checked)
    }
}

/** Row that shows its current value and a chevron; tapping opens a menu with [options]. */
@Composable
fun SettingsChoiceRow(
    glyph: SettingsGlyph,
    title: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    subtitle: String? = null,
    divider: Boolean = true,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        SettingsRowBase(glyph, title, subtitle, divider, onClick = { open = true }) {
            Text(selected, color = Nova.TextMuted, style = NovaType.Body)
            ChevronIcon(Nova.TextMuted, Modifier.size(NovaIconSize.Md))
        }
        NovaDropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            offset = NovaMenu.OverRow,
        ) {
            options.forEach { o ->
                NovaMenuItem(o, checked = o == selected) { onSelect(o); open = false }
            }
        }
    }
}

/** Row that only shows a chevron (opens a page later). */
@Composable
fun SettingsLinkRow(
    glyph: SettingsGlyph,
    title: String,
    onClick: () -> Unit,
    value: String? = null,
    subtitle: String? = null,
    divider: Boolean = true,
) {
    SettingsRowBase(glyph, title, subtitle, divider, onClick = onClick) {
        if (value != null) Text(value, color = Nova.TextMuted, style = NovaType.Body)
        ChevronIcon(Nova.TextMuted, Modifier.size(NovaIconSize.Md))
    }
}

/** Row with a value on the right and nothing to tap. */
@Composable
fun SettingsInfoRow(glyph: SettingsGlyph, title: String, value: String, divider: Boolean = true) {
    SettingsRowBase(glyph, title, null, divider, onClick = null) {
        Text(value, color = Nova.TextMuted, style = NovaType.Body)
    }
}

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
