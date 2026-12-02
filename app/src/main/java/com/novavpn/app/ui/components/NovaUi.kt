package com.novavpn.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import com.novavpn.app.ui.Press
import com.novavpn.app.ui.pressable
import com.novavpn.app.ui.stateSpec
import com.novavpn.app.ui.theme.Nova
import com.novavpn.app.ui.theme.NovaAlpha
import com.novavpn.app.ui.theme.NovaElevation
import com.novavpn.app.ui.theme.NovaLayout
import com.novavpn.app.ui.theme.NovaShapes
import com.novavpn.app.ui.theme.NovaSize
import com.novavpn.app.ui.theme.NovaSpace
import com.novavpn.app.ui.theme.NovaStroke
import com.novavpn.app.ui.theme.NovaType

// Shared building blocks. New screens should use these instead of rebuilding them, so every screen
// looks and behaves the same. Colours come from Nova, text from NovaType, corners from NovaShapes.

// --- screen scaffold -------------------------------------------------------------------------

/**
 * The frame every full screen sits in: app background, system-bar insets, and a column for the content.
 * Pass [ime] on screens with a text field at the bottom; [navigationBars] = false when a scrolling list
 * draws under the navigation bar itself.
 */
@Composable
fun NovaScreen(
    modifier: Modifier = Modifier,
    navigationBars: Boolean = true,
    ime: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxSize()
            .background(Nova.Black)
            .statusBarsPadding()
            .then(if (navigationBars) Modifier.navigationBarsPadding() else Modifier)
            .then(if (ime) Modifier.imePadding() else Modifier),
        content = content,
    )
}

/** The title row at the top of a screen. Every screen uses it, so titles and buttons sit in the same place. */
@Composable
fun NovaHeader(
    modifier: Modifier = Modifier,
    arrangement: Arrangement.Horizontal = Arrangement.spacedBy(NovaSpace.S),
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(
                start = NovaLayout.ScreenPadding,
                end = NovaLayout.ScreenPadding,
                top = NovaLayout.HeaderTop,
                bottom = NovaLayout.HeaderBottom,
            )
            .heightIn(min = NovaSize.Control),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = arrangement,
        content = content,
    )
}

/** Large screen title. */
@Composable
fun NovaScreenTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        color = Nova.White,
        style = NovaType.ScreenTitle,
        modifier = modifier.padding(start = NovaLayout.LabelInset),
    )
}

/** Title bar of a page opened from another one: Back arrow (when [onBack] is given) and the title. */
@Composable
fun NovaPageHeader(title: String, onBack: (() -> Unit)? = null) {
    NovaHeader(arrangement = Arrangement.Start) {
        if (onBack != null) NovaBackButton(onBack)
        NovaScreenTitle(title, Modifier.weight(1f))
    }
}

/** Scrolling body of a screen, below its header. Same edges, same gap between blocks on every screen. */
@Composable
fun ColumnScope.NovaScrollColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .weight(1f)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(
                start = NovaLayout.ScreenPadding,
                end = NovaLayout.ScreenPadding,
                top = NovaLayout.ContentTop,
                bottom = NovaLayout.ContentBottom,
            ),
        verticalArrangement = Arrangement.spacedBy(NovaLayout.BlockGap),
        content = content,
    )
}

/** Hairline between rows. */
@Composable
fun NovaDivider(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(NovaStroke.Hairline)
            .background(Nova.CardBorder),
    )
}

// --- buttons and cards -----------------------------------------------------------------------

enum class NovaButtonKind { Primary, Secondary, Destructive }

/** Full-width button. Primary = accent fill, Secondary = card surface, Destructive = red on a faint red wash. */
@Composable
fun NovaButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: NovaButtonKind = NovaButtonKind.Primary,
    enabled: Boolean = true,
) {
    val fill by animateColorAsState(
        when {
            !enabled -> Nova.CardRaised
            kind == NovaButtonKind.Primary -> Nova.Lime
            kind == NovaButtonKind.Secondary -> Nova.Card
            else -> Nova.Red.copy(alpha = NovaAlpha.SelectedFill)
        },
        stateSpec(), label = "buttonFill",
    )
    val content by animateColorAsState(
        when {
            !enabled -> Nova.Gray
            kind == NovaButtonKind.Primary -> Nova.OnLime
            kind == NovaButtonKind.Secondary -> Nova.White
            else -> Nova.Red
        },
        stateSpec(), label = "buttonContent",
    )
    Box(
        modifier
            .fillMaxWidth()
            .height(NovaSize.RowControl)
            .pressable(NovaShapes.Pill, Press.Pill, enabled = enabled, onClick = onClick)
            .background(fill)
            .then(
                if (kind == NovaButtonKind.Secondary) Modifier.border(NovaStroke.Hairline, Nova.CardBorder, NovaShapes.Pill)
                else Modifier,
            ),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = content, style = NovaType.Button) }
}

/** Full-width accent button. */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) =
    NovaButton(text, onClick, modifier, NovaButtonKind.Primary, enabled)

enum class NovaTone { Accent, Neutral, Danger }

/** Text-only button for dialogs and inline actions. Same press feedback as every other button. */
@Composable
fun NovaTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tone: NovaTone = NovaTone.Accent,
    enabled: Boolean = true,
) {
    val color = when {
        !enabled -> Nova.Gray
        tone == NovaTone.Accent -> Nova.LimeInk
        tone == NovaTone.Neutral -> Nova.White
        else -> Nova.Red
    }
    Box(
        modifier
            .heightIn(min = NovaSize.Control)
            .pressable(NovaShapes.Pill, Press.Pill, enabled = enabled, onClick = onClick)
            .padding(horizontal = NovaSpace.L),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = color, style = NovaType.Button) }
}

/** Large rounded container. [overlay] makes it slightly see-through (over the map or the orb). */
@Composable
fun NovaCard(
    modifier: Modifier = Modifier,
    overlay: Boolean = false,
    padding: Dp = NovaSpace.Xl,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .chipSurface(NovaShapes.Card, fillAlpha = if (overlay) PILL_OVERLAY_ALPHA else 1f)
            .padding(padding),
        content = content,
    )
}

/** Card with a title, a short explanation and one action. */
@Composable
fun EmptyStateCard(
    title: String,
    message: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    overlay: Boolean = false,
) {
    NovaCard(modifier, overlay) {
        Text(title, color = Nova.White, style = NovaType.Title)
        Text(
            message,
            color = Nova.TextMuted,
            style = NovaType.Body,
            modifier = Modifier.padding(top = NovaSpace.S, bottom = NovaSpace.L),
        )
        PrimaryButton(actionLabel, onAction)
    }
}

/** Rounded pill with a single icon (search, add, more, menu). [overlay] = slightly see-through, for pills over the map. */
@Composable
fun NovaIconPill(
    onClick: () -> Unit,
    label: String,
    overlay: Boolean = false,
    /** Receives the size every pill icon must use (NovaSize.IconPillIcon): `{ SearchIcon(Nova.White, it) }`. */
    icon: @Composable (Modifier) -> Unit,
) {
    Box(
        Modifier
            .size(width = NovaSize.IconPillWidth, height = NovaSize.Control)
            .pressable(NovaShapes.Pill, Press.Pill, label = label, onClick = onClick)
            .chipSurface(NovaShapes.Pill, fillAlpha = if (overlay) PILL_OVERLAY_ALPHA else 1f),
        contentAlignment = Alignment.Center,
    ) {
        icon(Modifier.size(NovaSize.IconPillIcon))
    }
}

/**
 * The square button at the end of a list row (check mark, signal, chevron). [selected] = the row it sits in is
 * filled with the accent, so the button turns transparent with an accent-coloured outline.
 */
@Composable
fun NovaRowButton(selected: Boolean = false, content: @Composable BoxScope.() -> Unit) {
    Box(
        Modifier
            .size(NovaSize.RowControl)
            .clip(NovaShapes.Control)
            .background(if (selected) Color.Transparent else Nova.CardRaised)
            .border(
                NovaStroke.Hairline,
                if (selected) Nova.OnLime.copy(alpha = NovaAlpha.OnAccentBorder) else Nova.CardBorder,
                NovaShapes.Control,
            ),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/** Heading for a group of rows, with an optional item count. */
@Composable
fun SectionHeader(title: String, count: Int? = null) {
    Row(
        Modifier.fillMaxWidth().padding(
            top = NovaLayout.SectionTop, bottom = NovaSpace.Xs,
            start = NovaLayout.LabelInset, end = NovaLayout.LabelInset,
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            color = Nova.White,
            style = NovaType.Heading,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (count != null) {
            Text("$count", color = Nova.TextMuted, style = NovaType.Body, modifier = Modifier.padding(start = NovaSpace.S))
        }
    }
}

/** Small muted label above a block of rows (Settings: "Connection", "About"). */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        color = Nova.TextMuted,
        style = NovaType.Caption,
        modifier = modifier.padding(start = NovaLayout.LabelInset, top = NovaLayout.SectionTop, bottom = NovaSpace.Xs),
    )
}

// --- forms and dialogs ----------------------------------------------------------------------

/** Row of selectable chips (single choice). */
@Composable
fun NovaChipRow(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    val tick = rememberTick()
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(NovaSpace.S)) {
        options.forEach { o ->
            val sel = o == selected
            Box(
                Modifier
                    .height(NovaSize.Chip)
                    .pressable(NovaShapes.Control, Press.Small, onClick = { if (!sel) tick(); onSelect(o) })
                    .chipSurface(NovaShapes.Control, sel)
                    .padding(horizontal = NovaSpace.L),
                contentAlignment = Alignment.Center,
            ) {
                val textColor by animateColorAsState(if (sel) Nova.LimeInk else Nova.White, stateSpec(), label = "chipText")
                Text(o, color = textColor, style = NovaType.Body)
            }
        }
    }
}

/** Small muted caption above a form control. */
@Composable
fun NovaFieldLabel(text: String) {
    Text(text, color = Nova.TextMuted, style = NovaType.Small, modifier = Modifier.padding(top = NovaSpace.Xxs))
}

/** Text field with a placeholder, in the app's card style. */
@Composable
fun NovaTextField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    singleLine: Boolean,
    keyboardType: KeyboardType,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    /** Called when the keyboard's Done key is pressed; also turns that key into "Done". */
    onDone: (() -> Unit)? = null,
    /** [NovaShapes.Field] inside dialogs and forms; [NovaShapes.Pill] when it sits beside or above pills and settings groups. */
    shape: Shape = NovaShapes.Field,
) {
    // The outline says what the field is doing: red = error, accent = being edited, plain = at rest.
    var focused by remember { mutableStateOf(false) }
    val outline by animateColorAsState(
        when {
            isError -> Nova.Red
            focused -> Nova.SelectedBorder
            else -> Nova.CardBorder
        },
        stateSpec(), label = "fieldBorder",
    )
    Box(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Nova.Card)
            .border(NovaStroke.Hairline, outline, shape)
            .defaultMinSize(minHeight = NovaSize.Control)
            .padding(horizontal = NovaSpace.L, vertical = NovaSpace.M),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) Text(placeholder, color = Nova.TextMuted, style = NovaType.Body)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = singleLine,
            maxLines = if (singleLine) 1 else 4,
            textStyle = NovaType.Body.copy(color = Nova.White),
            cursorBrush = SolidColor(Nova.LimeInk),
            keyboardOptions = KeyboardOptions(
                keyboardType = keyboardType,
                imeAction = if (onDone != null) ImeAction.Done else ImeAction.Default,
            ),
            keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
            modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
        )
    }
}

/** Dialog in the app's colours. Buttons are [NovaTextButton]s; body text defaults to [NovaType.Body] in muted colour. */
@Composable
fun NovaDialog(
    title: String,
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit,
    text: @Composable () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        modifier = Modifier.border(NovaStroke.Hairline, Nova.CardBorder, NovaShapes.Card),
        shape = NovaShapes.Card,
        containerColor = Nova.CardRaised,
        tonalElevation = NovaElevation.None,
        titleContentColor = Nova.White,
        textContentColor = Nova.TextMuted,
        title = { Text(title, color = Nova.White, style = NovaType.Title) },
        text = { ProvideTextStyle(NovaType.Body.copy(color = Nova.TextMuted)) { text() } },
        confirmButton = confirmButton,
        dismissButton = dismissButton,
    )
}
