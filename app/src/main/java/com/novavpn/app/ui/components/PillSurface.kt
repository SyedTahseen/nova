package com.novavpn.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import com.novavpn.app.ui.stateSpec
import com.novavpn.app.ui.theme.Nova
import com.novavpn.app.ui.theme.NovaAlpha
import com.novavpn.app.ui.theme.NovaStroke

/**
 * Shared pill surface: Nova.Pill fill + Nova.PillBorder outline.
 * Pass [fillAlpha] < 1 for pills that float over the map (menu pill, map label) to make them slightly translucent.
 * Changing [selected] or [focused] cross-fades the fill and the outline instead of snapping.
 */
fun Modifier.chipSurface(
    shape: Shape,
    selected: Boolean = false,
    fillAlpha: Float = 1f,
    /** Selected fill without transparency, for pills that sit over something that must not show through (the camera). */
    opaque: Boolean = false,
    /** Text-input focus: only the outline turns accent (the fill stays), exactly like [NovaTextField]. */
    focused: Boolean = false,
): Modifier = composed {
    val fill by animateColorAsState(
        if (selected) (if (opaque) Nova.SelectedFillSolid else Nova.SelectedFill) else Nova.Pill.copy(alpha = fillAlpha),
        stateSpec(), label = "chipFill",
    )
    val outline by animateColorAsState(
        if (selected || focused) Nova.SelectedBorder else Nova.PillBorder,
        stateSpec(), label = "chipBorder",
    )
    this
        .clip(shape)
        .background(fill)
        .border(NovaStroke.Hairline, outline, shape)
}

/** Fill opacity for pills that float over the map. */
const val PILL_OVERLAY_ALPHA = NovaAlpha.Overlay
