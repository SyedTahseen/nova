package com.novavpn.app.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/**
 * Corner radius scale. Nested shapes follow the concentric rule: inner radius = outer radius - the gap
 * between them (a 56dp control inside a 72dp row that is 24dp round sits 8dp in, so it is 16dp round).
 */
object NovaRadius {
    val Card = 28.dp      // large containers: empty states, banner, speed cards, dialogs
    val Pill = 24.dp      // rows, chips, pills, buttons, menus
    val Control = 16.dp   // controls nested inside a pill or card, text fields, selectable chips
    val Thumb = 12.dp     // app icons, small tappable regions
    val Check = 8.dp      // checkboxes, speed bars, small links
    val Track = 2.dp      // thin progress bars
}

/** Shapes built from [NovaRadius]. Use these instead of RoundedCornerShape(N.dp) in a screen. */
object NovaShapes {
    val Card = RoundedCornerShape(NovaRadius.Card)
    val Pill = RoundedCornerShape(NovaRadius.Pill)
    val Menu = Pill
    val Control = RoundedCornerShape(NovaRadius.Control)
    val Field = Control
    val Thumb = RoundedCornerShape(NovaRadius.Thumb)
    val Small = RoundedCornerShape(NovaRadius.Check)
    val Check = Small
    val Track = RoundedCornerShape(NovaRadius.Track)
    /** Fully round: dots, switches, back buttons, the slide track. */
    val Full = CircleShape
}
