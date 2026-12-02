package com.novavpn.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.novavpn.app.ui.Motion
import com.novavpn.app.ui.collapseExit
import com.novavpn.app.ui.expandEnter
import com.novavpn.app.ui.theme.Nova
import com.novavpn.app.ui.theme.NovaElevation
import com.novavpn.app.ui.theme.NovaLayout
import com.novavpn.app.ui.theme.NovaShapes
import com.novavpn.app.ui.theme.NovaSize
import com.novavpn.app.ui.theme.NovaSpace
import com.novavpn.app.ui.theme.NovaStroke
import com.novavpn.app.ui.theme.NovaType
import com.novavpn.app.ui.toastEnter
import com.novavpn.app.ui.toastExit
import kotlinx.coroutines.delay

// Text that talks to the person: notes, empty states, inline messages, dialog bodies.
// Each of these used to be rebuilt by hand on several screens, with slightly different padding and styles.

/**
 * Small explanatory text under a heading, a group or a field. Pass [color] = Nova.Red for an error and
 * Nova.Orange for a warning; everything else is muted.
 */
@Composable
fun NovaNote(text: String, modifier: Modifier = Modifier, color: Color = Nova.TextMuted) {
    Text(
        text,
        color = color,
        style = NovaType.Caption,
        modifier = modifier.padding(horizontal = NovaLayout.LabelInset),
    )
}

/** "No apps found", "Loading apps…": what a list shows when it has nothing to show. */
@Composable
fun NovaEmptyText(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        color = Nova.TextMuted,
        style = NovaType.Body,
        modifier = modifier
            .fillMaxWidth()
            .padding(NovaLayout.LabelInset),
    )
}

/**
 * A one-line message that opens in place when [message] is not null and closes when it is null
 * (connection error on Home, warning on Connected). The last text stays on screen while it fades out,
 * so it never vanishes mid-animation.
 */
@Composable
fun NovaInlineMessage(message: String?, color: Color, modifier: Modifier = Modifier) {
    var last by remember { mutableStateOf(message) }
    if (message != null) last = message
    AnimatedVisibility(
        visible = message != null,
        modifier = modifier,
        enter = expandEnter(),
        exit = collapseExit(),
    ) {
        Text(
            last.orEmpty(),
            color = color,
            style = NovaType.Caption,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = NovaLayout.LabelInset, vertical = NovaSpace.S),
        )
    }
}

/** Body paragraph of a [NovaDialog]: always [NovaType.Body] in the muted colour. */
@Composable
fun NovaDialogText(text: String, modifier: Modifier = Modifier) {
    Text(text, color = Nova.TextMuted, style = NovaType.Body, modifier = modifier)
}

// --- toasts ----------------------------------------------------------------------------------------

/**
 * The app's one way to say "done" or "that did not work" for a moment ("Link copied", "Server added").
 * Replaces Android's system Toast, which ignores the theme, the corner radius and the motion of the app.
 * Read it with `LocalNovaToaster.current`; [NovaToastHost] (placed once, in NovaApp) draws it.
 */
@Stable
class NovaToaster {
    internal var message by mutableStateOf<String?>(null)
    internal var long by mutableStateOf(false)
    /** Bumped on every [show], so repeating the same text restarts the timer. */
    internal var token by mutableIntStateOf(0)

    /** [long] keeps the message up longer, for text that takes a moment to read. */
    fun show(text: String, long: Boolean = false) {
        message = text
        this.long = long
        token++
    }
}

val LocalNovaToaster = staticCompositionLocalOf { NovaToaster() }

/** Draws the current toast above everything else: a floating pill at the bottom edge, same surface as a menu. */
@Composable
fun NovaToastHost(toaster: NovaToaster, modifier: Modifier = Modifier) {
    val message = toaster.message
    // Keep the last text on screen while the toast fades out, so it never empties mid-animation.
    var last by remember { mutableStateOf(message) }
    if (message != null) last = message

    LaunchedEffect(toaster.token) {
        if (toaster.message == null) return@LaunchedEffect
        delay((if (toaster.long) Motion.ToastLong else Motion.ToastShort).toLong())
        toaster.message = null
    }

    Box(
        modifier.fillMaxSize().navigationBarsPadding().imePadding(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(
            visible = message != null,
            enter = toastEnter(),
            exit = toastExit(),
            modifier = Modifier.padding(horizontal = NovaLayout.ScreenPadding, vertical = NovaSpace.Xxl),
        ) {
            Box(
                Modifier
                    .shadow(NovaElevation.Menu, NovaShapes.Pill)
                    .background(Nova.CardRaised, NovaShapes.Pill)
                    .border(NovaStroke.Hairline, Nova.CardBorder, NovaShapes.Pill)
                    .defaultMinSize(minHeight = NovaSize.Control)
                    .padding(horizontal = NovaSpace.Xl, vertical = NovaSpace.M)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                contentAlignment = Alignment.Center,
            ) {
                Text(last.orEmpty(), color = Nova.White, style = NovaType.Body)
            }
        }
    }
}
