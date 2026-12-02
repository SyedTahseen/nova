package com.novavpn.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.novavpn.app.ui.Motion
import com.novavpn.app.ui.stateSpec
import com.novavpn.app.ui.Press
import com.novavpn.app.ui.menuPageTransition
import com.novavpn.app.ui.pressable
import com.novavpn.app.ui.theme.Nova
import com.novavpn.app.ui.theme.NovaAlpha
import com.novavpn.app.ui.theme.NovaElevation
import com.novavpn.app.ui.theme.NovaIconSize
import com.novavpn.app.ui.theme.NovaLayout
import com.novavpn.app.ui.theme.NovaMenu
import com.novavpn.app.ui.theme.NovaSize
import com.novavpn.app.ui.theme.NovaShapes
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

// --- dropdown menus -------------------------------------------------------------------------

/** Where the menu goes and which corner it grows from (the corner nearest its trigger). */
private class MenuPositionProvider(
    private val offset: IntOffset,
    private val margin: Int,
    private val onResolved: (TransformOrigin, IntSize) -> Unit,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val w = popupContentSize.width
        val h = popupContentSize.height

        // Left edge on the trigger's left edge; if that runs off screen, right edge on its right edge.
        val leftX = anchorBounds.left + offset.x
        val alignRight = leftX + w > windowSize.width - margin
        val rawX = if (alignRight) anchorBounds.right - w - offset.x else leftX
        val x = rawX.coerceIn(margin, maxOf(margin, windowSize.width - w - margin))

        // Below the trigger; if there is no room, above it.
        val below = anchorBounds.bottom + offset.y
        val above = anchorBounds.top - offset.y - h
        val fitsBelow = below + h <= windowSize.height - margin
        val y = when {
            fitsBelow -> below
            above >= margin -> above
            else -> maxOf(margin, windowSize.height - h - margin)
        }

        onResolved(
            TransformOrigin(if (alignRight) 1f else 0f, if (fitsBelow || above < margin) 0f else 1f),
            anchorBounds.size,
        )
        return IntOffset(x, y)
    }
}

/**
 * The app's popup menu (three-dot, + and per-server menus). Same card surface as the rest of the app:
 * Nova.CardRaised fill, 1dp Nova.CardBorder outline, Card-style rounded corners, no tonal tint.
 *
 * Motion ("menu morph"): the surface grows out of its trigger, starting at the trigger's size and
 * anchored at the corner nearest to it, while the rows fade in a moment later. Closing is quicker and
 * only fades with a tiny scale-down. Material's DropdownMenu is not used because it cannot do this.
 */
@Composable
fun NovaDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = NovaMenu.Below,
    /**
     * null = the menu is as wide as its widest row (short menus like Copy / Delete stay compact).
     * Menus whose content changes between pages (the three-dot menu) pass a fixed width so the card
     * does not resize sideways while switching pages.
     */
    fixedWidth: Dp? = null,
    content: @Composable () -> Unit,
) {
    val state = remember { MutableTransitionState(false) }
    state.targetState = expanded

    var origin by remember { mutableStateOf(TransformOrigin(1f, 0f)) }
    var anchorSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current

    // Stay in the tree until the close animation has finished.
    if (state.currentState || state.targetState) {
        val provider = remember(offset, density) {
            MenuPositionProvider(
                offset = with(density) { IntOffset(offset.x.roundToPx(), offset.y.roundToPx()) },
                margin = with(density) { NovaMenu.ScreenMargin.roundToPx() },
            ) { o, size ->
                if (o != origin) origin = o
                if (size != anchorSize) anchorSize = size
            }
        }

        Popup(
            popupPositionProvider = provider,
            onDismissRequest = onDismissRequest,
            properties = PopupProperties(focusable = true),
        ) {
            val transition = rememberTransition(state, label = "menuMorph")
            val open by transition.animateFloat(
                transitionSpec = { tween(if (targetState) Motion.MenuOpen else Motion.MenuClose, easing = Motion.Smooth) },
                label = "menuOpen",
            ) { if (it) 1f else 0f }
            val closing = !transition.targetState

            Surface(
                modifier = modifier
                    .defaultMinSize(minWidth = NovaMenu.MinWidth)
                    .graphicsLayer {
                        val p = open
                        if (closing) {
                            val sc = Motion.MenuCloseScale + (1f - Motion.MenuCloseScale) * p
                            scaleX = sc
                            scaleY = sc
                            alpha = p
                        } else {
                            // Start from the trigger's size (never smaller than a quarter of the menu).
                            val fromX = if (size.width > 0f) (anchorSize.width / size.width).coerceIn(Motion.MenuMinStart, 1f) else 0.9f
                            val fromY = if (size.height > 0f) (anchorSize.height / size.height).coerceIn(Motion.MenuMinStart, 1f) else 0.9f
                            scaleX = fromX + (1f - fromX) * p
                            scaleY = fromY + (1f - fromY) * p
                            alpha = (p * 3f).coerceAtMost(1f)
                        }
                        transformOrigin = origin
                    },
                shape = NovaShapes.Menu,
                color = Nova.CardRaised,
                tonalElevation = NovaElevation.None,
                shadowElevation = NovaMenu.Shadow,
                border = BorderStroke(NovaStroke.Hairline, Nova.CardBorder),
            ) {
                // Rows fade in slightly after the surface has started growing.
                Column(
                    Modifier
                        .graphicsLayer {
                            alpha = if (closing) open else ((open - 0.3f) / 0.5f).coerceIn(0f, 1f)
                        }
                        // Rows fill the width, so the width must be set or the menu would stretch across the screen.
                        .then(if (fixedWidth != null) Modifier.width(fixedWidth) else Modifier.width(IntrinsicSize.Max))
                        .verticalScroll(rememberScrollState())
                        // Inner padding so the rounded corners never clip the first / last row.
                        .padding(vertical = NovaSpace.S),
                ) { content() }
            }
        }
    }
}

/**
 * Pages of one popup menu. Switching [page] slides/fades the content and animates the menu's size
 * instead of jumping. [order] decides the direction: moving to a later page = forward.
 */
@Composable
fun <T> NovaMenuPages(page: T, order: (T) -> Int, content: @Composable (T) -> Unit) {
    AnimatedContent(
        targetState = page,
        transitionSpec = { menuPageTransition(forward = order(targetState) > order(initialState)) },
        label = "menuPage",
    ) { p -> Column { content(p) } }
}

private val MenuItemPadding = PaddingValues(horizontal = NovaSpace.Xl, vertical = NovaSpace.M)

/**
 * The one row every popup-menu item is built from: the app's own press feedback (spring + ripple, like every
 * other tappable) instead of Material's ripple-only DropdownMenuItem. Optional [leading] / [trailing] icons.
 */
@Composable
private fun NovaMenuRow(
    onClick: () -> Unit,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    text: @Composable () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .pressable(NovaShapes.Control, Press.Card, onClick = onClick)
            .heightIn(min = NovaSize.Control)
            .padding(MenuItemPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(NovaSpace.M))
        }
        Box(Modifier.weight(1f)) { text() }
        if (trailing != null) {
            Spacer(Modifier.width(NovaSpace.M))
            trailing()
        }
    }
}

/** Thin divider between groups of menu rows. */
@Composable
fun NovaMenuDivider() {
    NovaDivider(Modifier.padding(vertical = NovaSpace.Xs))
}

/** Menu row; shows a lime check mark when [checked]. */
@Composable
fun NovaMenuItem(text: String, checked: Boolean = false, color: Color = Nova.White, onClick: () -> Unit) {
    NovaMenuRow(
        onClick = onClick,
        trailing = if (checked) {
            { CheckIcon(Nova.LimeInk, Modifier.size(NovaIconSize.Md)) }
        } else null,
    ) {
        Text(
            text,
            color = if (checked) Nova.LimeInk else color,
            style = if (checked) NovaType.BodyStrong else NovaType.Body,
        )
    }
}

/** Menu row that opens a sub page; shows a chevron on the right. */
@Composable
fun NovaSubMenuItem(text: String, color: Color = Nova.White, onClick: () -> Unit) {
    NovaMenuRow(
        onClick = onClick,
        trailing = { ChevronIcon(Nova.TextMuted, Modifier.size(NovaIconSize.Md)) },
    ) { Text(text, color = color, style = NovaType.Body) }
}

/** First row of a sub page: tap to go back to the main menu. */
@Composable
fun NovaMenuBack(title: String, onClick: () -> Unit) {
    NovaMenuRow(
        onClick = onClick,
        leading = { ChevronIcon(Nova.TextMuted, Modifier.size(NovaIconSize.Md), left = true) },
    ) { Text(title, color = Nova.TextMuted, style = NovaType.BodyStrong) }
    NovaMenuDivider()
}

/** Small upper-case label between groups of menu rows. */
@Composable
fun NovaMenuLabel(text: String) {
    Text(
        text.uppercase(),
        color = Nova.TextMuted,
        style = NovaType.Label,
        modifier = Modifier.padding(start = NovaSpace.Xl, end = NovaSpace.Xl, top = NovaSpace.S, bottom = NovaSpace.Xxs),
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
