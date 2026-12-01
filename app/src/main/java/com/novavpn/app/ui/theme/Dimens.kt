package com.novavpn.app.ui.theme

import androidx.compose.ui.unit.DpOffset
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
    val IconPillWidth = 52.dp  // every icon pill (menu, search, add, more) is this wide ...
    val IconPillIcon = 22.dp   // ... with this icon size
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
    val ThemePreview = 104.dp  // phone preview tile in Appearance
    val SpeedBars = 56.dp      // the five speed meters on the Connected screen
    val SpeedBarHatch = 6.dp   // distance between the diagonal hatch lines behind a speed bar
    val Progress = 4.dp        // thin usage bar (subscription traffic)
    val HintChevronWidth = 14.dp   // the three "swipe this way" chevrons on a slide control
    val HintChevronHeight = 20.dp
    val KnobGlyphWidth = 22.dp     // dot grid on the slide knob
    val KnobGlyphHeight = 16.dp
    val ScannerFrame = 300.dp  // QR frame: at most this wide (or 70% of the screen)
    val ScannerFrameLift = 24.dp  // the QR frame sits this far above the screen's centre
    val ScannerCorner = 34.dp  // length of each lime corner bracket
    /** The orb that peeks into the Regions banner. It is artwork: sized and placed to the design, not to the grid. */
    val BannerOrb = 338.dp
    val BannerOrbOffsetX = 166.dp
    val BannerOrbOffsetY = (-4).dp
}

/** Map drawing sizes (dp, converted to px at draw time). */
object NovaMapSize {
    val Dot = 3.dp           // an unselected server
    val Marker = 4.5.dp      // the selected server
    val MarkerHalo = 9.dp
    val PulseStart = 6.dp    // the expanding ring starts here ...
    val PulseTravel = 22.dp  // ... and grows by this much
    val PulseStroke = 1.5.dp
    val LabelGap = 22.dp
    val GridStep = 30.dp
    /** The country pill above the marker is deliberately more compact than a regular 48dp pill. */
    val LabelBadge = 30.dp         // accent circle with the signal icon
    val LabelPadStart = 5.dp       // badge sits this far from the pill's left edge
    val LabelPadEnd = 14.dp
    val LabelPadVertical = 5.dp    // pill height = badge + 2 x this = 40dp
    val LabelTextGap = 10.dp       // badge to country name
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
    val Hint = 1.6.dp      // the lighter strokes of the slide-hint chevrons
    val Bracket = 4.dp     // the lime corner brackets of the QR frame
}

/** Shadow / glow sizes. Flat surfaces stay flat; only things that float get a shadow. */
object NovaElevation {
    val None = 0.dp       // Material surfaces that must not get a tonal tint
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
    const val MapDot = 0.7f           // an unselected server on the map
    const val MapFade = 0.85f         // map edge fading into the background
    const val MapPulse = 0.5f         // strongest point of the expanding marker ring
    const val MapHalo = 0.25f         // soft glow behind the selected marker
    const val Disabled = 0.4f         // a control that cannot be used right now (slide toggle)
    const val HintDim = 0.22f         // a slide-hint chevron at its faintest ...
    const val HintRange = 0.6f        // ... and how much brighter it gets as the pulse passes
}

/** Popup menu sizes (three-dot, +, per-server menus). Colours/corners: Nova.CardRaised, Nova.CardBorder, NovaShapes.Menu. */
object NovaMenu {
    val Width = 240.dp          // menus with several pages (three-dot) use this so the card does not resize sideways
    val MinWidth = 140.dp       // smallest a content-sized menu gets
    val ScreenMargin = NovaSpace.S
    val Shadow = NovaElevation.Menu
    /** Where a menu opens relative to its trigger. Menus never invent their own offsets. */
    val Below = DpOffset(0.dp, NovaSpace.Xs + NovaSpace.Xxs)           // under a pill or button (default)
    val OverRow = DpOffset(0.dp, -NovaSpace.S)                          // a choice row: the menu covers the row's value
    val AtPress = DpOffset(NovaSpace.L, 0.dp)                           // long-press on a list row
}
