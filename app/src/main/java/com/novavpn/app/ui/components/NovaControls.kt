package com.novavpn.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import com.novavpn.app.ui.Press
import com.novavpn.app.ui.pressable
import com.novavpn.app.ui.stateSpec
import com.novavpn.app.ui.theme.Nova
import com.novavpn.app.ui.theme.NovaIconSize
import com.novavpn.app.ui.theme.NovaShapes
import com.novavpn.app.ui.theme.NovaSize
import com.novavpn.app.ui.theme.NovaSpace
import com.novavpn.app.ui.theme.NovaStroke
import com.novavpn.app.ui.theme.NovaType

/**
 * A light haptic tick for choosing something (a switch, a chip, a colour). One feel everywhere:
 * `val tick = rememberTick()` then `tick()` next to the state change.
 */
@Composable
fun rememberTick(): () -> Unit {
    val haptic = LocalHapticFeedback.current
    return { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
}

/** Square tick box for multi-select lists. Purely visual: the row around it handles the tap. Fill and outline fade between states. */
@Composable
fun NovaCheckbox(checked: Boolean, modifier: Modifier = Modifier) {
    val fill by animateColorAsState(if (checked) Nova.Lime else Color.Transparent, stateSpec(), label = "checkFill")
    val outline by animateColorAsState(if (checked) Nova.Lime else Nova.BarOff, stateSpec(), label = "checkOutline")
    Box(
        modifier
            .size(NovaSize.Checkbox)
            .clip(NovaShapes.Check)
            .background(fill)
            .border(NovaStroke.Emphasis, outline, NovaShapes.Check),
        contentAlignment = Alignment.Center,
    ) { if (checked) CheckIcon(Nova.OnLime, Modifier.size(NovaIconSize.Sm)) }
}

/**
 * Pill-shaped search field with a leading magnifier and a close button. Grabs focus when it appears.
 * [onClose] is called by the close button; clearing the text and hiding the field is the caller's job.
 */
@Composable
fun NovaSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { focus.requestFocus() }
    var focused by remember { mutableStateOf(false) }

    Row(
        modifier
            .height(NovaSize.Control)
            .chipSurface(NovaShapes.Pill, focused = focused)
            .padding(start = NovaSpace.L, end = NovaSpace.Xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SearchIcon(Nova.TextMuted, Modifier.size(NovaIconSize.Md))
        Box(Modifier.weight(1f).padding(horizontal = NovaSpace.M), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) Text(placeholder, color = Nova.TextMuted, style = NovaType.Body)
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = NovaType.Body.copy(color = Nova.White),
                cursorBrush = SolidColor(Nova.LimeInk),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus).onFocusChanged { focused = it.isFocused },
            )
        }
        Box(
            Modifier
                .size(NovaSize.Chip)
                .pressable(NovaShapes.Full, Press.Small, label = "Close search", onClick = onClose),
            contentAlignment = Alignment.Center,
        ) { CloseIcon(Nova.White, Modifier.size(NovaIconSize.Md)) }
    }
}
