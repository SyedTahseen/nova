package com.novavpn.app.ui.components

import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import com.novavpn.app.ui.Motion
import com.novavpn.app.ui.Press
import com.novavpn.app.ui.menuPageTransition
import com.novavpn.app.ui.pressable
import com.novavpn.app.ui.theme.Nova
import com.novavpn.app.ui.theme.NovaElevation
import com.novavpn.app.ui.theme.NovaIconSize
import com.novavpn.app.ui.theme.NovaMenu
import com.novavpn.app.ui.theme.NovaSize
import com.novavpn.app.ui.theme.NovaShapes
import com.novavpn.app.ui.theme.NovaSpace
import com.novavpn.app.ui.theme.NovaStroke
import com.novavpn.app.ui.theme.NovaType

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
