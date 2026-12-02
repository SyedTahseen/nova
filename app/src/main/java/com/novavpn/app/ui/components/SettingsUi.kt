package com.novavpn.app.ui.components

import com.novavpn.app.ui.theme.NovaMenu
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.Role
import com.novavpn.app.ui.stateSpec
import com.novavpn.app.ui.Press
import com.novavpn.app.ui.pressable
import com.novavpn.app.ui.theme.Nova
import com.novavpn.app.ui.theme.NovaIconSize
import com.novavpn.app.ui.theme.NovaShapes
import com.novavpn.app.ui.theme.NovaSize
import com.novavpn.app.ui.theme.NovaSpace
import com.novavpn.app.ui.theme.NovaType

// Building blocks of the Settings screen: grouped rows and the switch. Icons are in SettingsIcons.kt, the pickers in SettingsPickers.kt.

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
    val tick = rememberTick()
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
                NovaMenuItem(o, checked = o == selected) { if (o != selected) tick(); onSelect(o); open = false }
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
