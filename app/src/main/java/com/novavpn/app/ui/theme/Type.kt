package com.novavpn.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** The app's one font family. To use a custom font, put it in res/font and change this line only. */
val NovaFont: FontFamily = FontFamily.Default

private fun style(
    size: Int,
    line: Int,
    weight: FontWeight = FontWeight.Normal,
    tracking: Float = 0f,
    tabular: Boolean = false,
) = TextStyle(
    fontFamily = NovaFont,
    fontSize = size.sp,
    lineHeight = line.sp,
    fontWeight = weight,
    letterSpacing = tracking.sp,
    // Tabular figures: every digit is the same width, so a ticking number never jitters.
    fontFeatureSettings = if (tabular) "tnum" else null,
)

/**
 * Every text style in the app. Use these instead of typing sizes and weights in a screen:
 *
 *     Text("Hello", style = NovaType.Body, color = Nova.White)
 *
 * Colour is deliberately not part of a style; pass it at the call site.
 *
 * Hierarchy (sp): 44 / 40 hero numbers, 28 banner, 24 screen titles, 20 card + dialog titles,
 * 18 section headings, 16 buttons, 15 body (rows, chips, fields, menus), 13 supporting text, 12 meta, 11 labels.
 */
object NovaType {
    val Timer = style(44, 48, FontWeight.Bold, tabular = true)       // connection timer
    val Display = style(40, 44, FontWeight.SemiBold, tabular = true) // big numbers (speed)
    val Headline = style(28, 32, FontWeight.SemiBold)   // promo banner title
    val ScreenTitle = style(24, 30, FontWeight.SemiBold)
    val Status = style(24, 30)                          // "Connected"
    val Title = style(20, 26, FontWeight.SemiBold)      // card and dialog titles
    val Heading = style(18, 24, FontWeight.SemiBold)    // section headings
    val Button = style(16, 20, FontWeight.SemiBold)
    val ButtonBold = style(16, 20, FontWeight.Bold)
    val Lead = style(16, 22)                            // card captions, slide-to-confirm label, units
    val Body = style(15, 20)                            // row titles, chips, fields, menu items, values
    val BodyStrong = style(15, 20, FontWeight.Medium)   // selected / emphasised body
    val MapLabel = style(14, 20)                        // country name on the map pill
    val Caption = style(13, 18)                         // subtitles, notes, hints, messages
    val Small = style(12, 16)                           // meta: ping, package name, field labels
    val Label = style(11, 14, FontWeight.SemiBold, 0.6f) // upper-case menu labels

    // Aliases, kept so every "caption above a card" and "slider label" reads from one style.
    val CardTitle = Lead
    val Slider = Lead
}

/** Material's own text styles (dialogs, menus, default Text) mapped onto [NovaType] so nothing falls back to Material sizes. */
internal val NovaMaterialTypography = Typography(
    displayLarge = NovaType.Timer,
    displayMedium = NovaType.Display,
    displaySmall = NovaType.Headline,
    headlineLarge = NovaType.Headline,
    headlineMedium = NovaType.ScreenTitle,
    headlineSmall = NovaType.Title,
    titleLarge = NovaType.Title,
    titleMedium = NovaType.Heading,
    titleSmall = NovaType.BodyStrong,
    bodyLarge = NovaType.Body,
    bodyMedium = NovaType.Body,
    bodySmall = NovaType.Caption,
    labelLarge = NovaType.Button,
    labelMedium = NovaType.Caption,
    labelSmall = NovaType.Label,
)
