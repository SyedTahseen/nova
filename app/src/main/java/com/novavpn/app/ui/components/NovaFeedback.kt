package com.novavpn.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.novavpn.app.ui.collapseExit
import com.novavpn.app.ui.expandEnter
import com.novavpn.app.ui.theme.Nova
import com.novavpn.app.ui.theme.NovaLayout
import com.novavpn.app.ui.theme.NovaSpace
import com.novavpn.app.ui.theme.NovaType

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
