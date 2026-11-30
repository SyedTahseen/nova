package com.novavpn.app.ui.theme

import androidx.compose.ui.unit.dp

/** Spacing scale (4dp grid). Paddings, gaps and offsets come from here, never from a bare number. */
object NovaSpace {
    val Xxs = 2.dp
    val Xs = 4.dp
    val S = 8.dp
    val M = 12.dp
    val L = 16.dp     // screen edge padding
    val Xl = 20.dp    // card inner padding
    val Xxl = 24.dp
    val Xxxl = 32.dp
}

/** How screens are laid out. Every screen uses these, so the title, the first row and the bottom edge line up everywhere. */
object NovaLayout {
    val ScreenPadding = NovaSpace.L      // left / right edge of every screen
    val HeaderTop = NovaSpace.M          // above the title row
    val HeaderBottom = NovaSpace.Xs      // below the title row
    val ContentTop = NovaSpace.S         // between the title row and the first block
    val ContentBottom = NovaSpace.Xxl    // below the last block
    val BlockGap = NovaSpace.M           // between rows / cards in a list
    val SectionTop = NovaSpace.L         // extra space above a section heading
    val LabelInset = NovaSpace.Xs        // headings, notes and titles sit this far inside the card edge
}

/** Component sizes. */
object NovaSize {
    val Control = 48.dp        // pills, icon buttons, minimum touch target
    val Chip = 40.dp           // selectable chips
    val Row = 72.dp            // list rows and settings rows (56dp control + 8dp above and below)
    val RowControl = 56.dp     // the square button at the end of a row, primary buttons
    val IconPillWidth = 56.dp
    val Switch = 52.dp         // switch width (height is 32)
    val SwitchHeight = 32.dp
    val SwitchKnob = 24.dp
    val Slide = 64.dp          // slide-to-confirm track height
    val SlideKnobWidth = 76.dp
    val SlideKnobHeight = 56.dp
    val Flag = 32.dp
    val FlagStack = 28.dp
    val AppIcon = 40.dp
    val Checkbox = 24.dp
    val Banner = 216.dp
}

/** Icon sizes. Row and menu icons use Md; icons inside pills and buttons use Lg. */
object NovaIconSize {
    val Sm = 16.dp
    val Md = 20.dp
    val Lg = 24.dp
}

/** Line widths. */
object NovaStroke {
    val Hairline = 1.dp    // borders and dividers
    val Emphasis = 2.dp    // selected outlines, icon strokes
}

/** Shadow / glow sizes. Flat surfaces stay flat; only things that float get a shadow. */
object NovaElevation {
    val Menu = 12.dp
    val Knob = 6.dp
    val Glow = 14.dp
}

/** Opacity values for tinted and translucent surfaces. */
object NovaAlpha {
    const val Overlay = 0.9f          // cards and pills floating over the map or the orb
    const val SelectedFill = 0.10f    // accent wash on a selected chip / row
    const val SelectedBorder = 0.85f  // accent outline on a selected chip
    const val OnAccentMuted = 0.7f    // secondary text on an accent fill
    const val OnAccentBorder = 0.85f  // outline on an accent fill
    const val Scrim = 0.6f            // dimming behind the QR frame
}

/** Popup menu sizes (three-dot, +, per-server menus). Colours/corners: Nova.CardRaised, Nova.CardBorder, NovaShapes.Menu. */
object NovaMenu {
    val Width = 240.dp          // menus with several pages (three-dot) use this so the card does not resize sideways
    val MinWidth = 140.dp       // smallest a content-sized menu gets
    val ScreenMargin = NovaSpace.S
    val Shadow = NovaElevation.Menu
}
