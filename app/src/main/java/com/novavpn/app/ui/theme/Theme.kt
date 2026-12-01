package com.novavpn.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.novavpn.app.data.AccentChoice

/** One complete set of the app's colours. [Nova] reads from whichever palette is active. */
data class NovaPalette(
    val bg: Color,
    val card: Color,
    val cardRaised: Color,
    val cardBorder: Color,
    val pill: Color,
    val pillBorder: Color,
    val lime: Color,
    /** Content drawn on a [lime] fill: black or white, whichever reads better on the accent. */
    val onLime: Color,
    /** Lime used for text and icons that sit on the normal background (darker on light so it stays readable). */
    val limeInk: Color,
    val text: Color,
    val textMuted: Color,
    val red: Color,
    val orange: Color,
    val green: Color,
    val gray: Color,
    val bannerBase: Color,
    val bannerTint: Color,
    val barTrack: Color,
    val barOff: Color,
    val iconMuted: Color,
    val ocean: Color,
    val land: Color,
    val landBorder: Color,
    val grid: Color,
    /** The thin ring around the orb. */
    val orbRing: Color,
)

private val DarkPalette = NovaPalette(
    bg = Color(0xFF000000),
    card = Color(0xFF141416),
    cardRaised = Color(0xFF1C1C1F),
    cardBorder = Color(0xFF26262A),
    pill = Color(0xFF141416),
    pillBorder = Color(0xFF26262A),
    lime = Color(0xFFE4FF4F),
    onLime = Color(0xFF000000),
    limeInk = Color(0xFFE4FF4F),
    text = Color(0xFFFFFFFF),
    textMuted = Color(0xFF8C8C92),
    red = Color(0xFFFF5A5F),
    orange = Color(0xFFFF8A4C),
    green = Color(0xFF9BE15D),
    gray = Color(0xFF5A5A60),
    bannerBase = Color(0xFF0C0C0D),
    bannerTint = Color(0xFF1A1F00),
    barTrack = Color(0xFF2A2A2E),
    barOff = Color(0xFF414149),
    iconMuted = Color(0xFFB4B4BA),
    ocean = Color(0xFF0A0A0B),
    land = Color(0xFF1D1D20),
    landBorder = Color(0xFF3A3A40),
    grid = Color(0xFF151517),
    orbRing = Color(0xFFFFFFFF),
)

private val LightPalette = NovaPalette(
    bg = Color(0xFFF2F2F5),
    card = Color(0xFFFFFFFF),
    cardRaised = Color(0xFFEDEDF1),
    cardBorder = Color(0xFFDEDEE4),
    pill = Color(0xFFFFFFFF),
    pillBorder = Color(0xFFDEDEE4),
    lime = Color(0xFFD2F03A),
    onLime = Color(0xFF000000),
    limeInk = Color(0xFF5F7A00),
    text = Color(0xFF111113),
    textMuted = Color(0xFF6B6B72),
    red = Color(0xFFE5383B),
    orange = Color(0xFFD9701F),
    green = Color(0xFF4F9A1A),
    gray = Color(0xFFA0A0A8),
    bannerBase = Color(0xFFFFFFFF),
    bannerTint = Color(0xFFEFF6C8),
    barTrack = Color(0xFFDADADF),
    barOff = Color(0xFFC3C3CB),
    iconMuted = Color(0xFF7A7A82),
    ocean = Color(0xFFE8EAEF),
    land = Color(0xFFFFFFFF),
    landBorder = Color(0xFFC9CBD3),
    grid = Color(0xFFDDE0E6),
    orbRing = Color(0xFF2B2B31),
)

/** The base palette with [accent] swapped in for the lime fill and its text shade. */
private fun build(dark: Boolean, accent: AccentChoice): NovaPalette {
    val base = if (dark) DarkPalette else LightPalette
    if (accent == AccentChoice.Lime) return base // the original look, exactly
    val fill = Color(if (dark) accent.fillDark else accent.fillLight)
    val ink = Color(if (dark) accent.inkDark else accent.inkLight)
    val tintBase = if (dark) Color.Black else Color.White
    // Dark: a faint wash of the accent over black. Light: a faint wash over white.
    fun wash(amountDark: Float, amountLight: Float) = lerp(tintBase, fill, if (dark) amountDark else amountLight)
    return base.copy(
        lime = fill,
        onLime = if (fill.luminance() > 0.18f) Color.Black else Color.White,
        limeInk = ink,
        bannerTint = wash(0.11f, 0.26f),
    )
}

/**
 * The app's colours. Every property reads the active palette from Compose state, so anything that
 * reads it while composing or drawing updates by itself when the theme changes.
 *
 * Naming note: [Black] is the screen background and [White] is the main text/icon colour; they flip
 * in the light theme. Use [OnLime] for anything drawn on top of a lime fill (always dark).
 */
object Nova {
    private var dark by mutableStateOf(true)
    private var accent by mutableStateOf(AccentChoice.Lime)
    private var palette by mutableStateOf(DarkPalette)

    internal fun use(dark: Boolean, accent: AccentChoice) {
        if (this.dark == dark && this.accent == accent) return
        this.dark = dark
        this.accent = accent
        palette = build(dark, accent)
    }

    val isDark: Boolean get() = dark
    val CurrentAccent: AccentChoice get() = accent

    val Black: Color get() = palette.bg
    val Card: Color get() = palette.card
    val CardRaised: Color get() = palette.cardRaised
    val CardBorder: Color get() = palette.cardBorder

    // Pills (region chips, menu pill, map label pill) – one token so they all match.
    val Pill: Color get() = palette.pill
    val PillBorder: Color get() = palette.pillBorder

    val Lime: Color get() = palette.lime
    val LimeInk: Color get() = palette.limeInk
    /** Content on a lime fill. Stays dark in both themes. */
    val OnLime: Color get() = palette.onLime
    /**
     * The "inverse" pair: a solid control in the text colour with content in the background colour
     * (the white chevron button on the Regions banner). Both flip with the theme, so the pair always
     * contrasts. Never draw [OnLime] on [White]: in the light theme that is black on near-black.
     */
    val Inverse: Color get() = palette.text
    val OnInverse: Color get() = palette.bg
    /** Dots on the slide-to-connect knob. */
    val KnobGlyph = Color(0xFFB4B4BA)
    /** Text and icons drawn on top of the orb: white in both themes, because the orb is always dark. */
    val OnOrb = Color.White
    val OrbRing: Color get() = palette.orbRing
    /** Dimming layer behind the QR frame. */
    val Scrim = Color.Black.copy(alpha = NovaAlpha.Scrim)
    /** Translucent accent wash for a selected chip / row. */
    val SelectedFill: Color get() = palette.lime.copy(alpha = NovaAlpha.SelectedFill)
    /** The same wash as an opaque colour, for surfaces that must not show what is behind them (camera preview). */
    val SelectedFillSolid: Color get() = lerp(palette.pill, palette.lime, NovaAlpha.SelectedFill)
    val SelectedBorder: Color get() = palette.lime.copy(alpha = NovaAlpha.SelectedBorder)

    /** Colours of the light / dark theme, for the Appearance preview tiles. */
    fun previewPalette(dark: Boolean): NovaPalette = if (dark) DarkPalette else LightPalette
    val White: Color get() = palette.text
    val TextMuted: Color get() = palette.textMuted
    val Red: Color get() = palette.red
    val Orange: Color get() = palette.orange
    val Green: Color get() = palette.green
    val Gray: Color get() = palette.gray

    // Decorative gradients (banner) and small UI details
    val BannerBase: Color get() = palette.bannerBase
    val BannerTint: Color get() = palette.bannerTint
    val BarTrack: Color get() = palette.barTrack
    val BarOff: Color get() = palette.barOff
    val IconMuted: Color get() = palette.iconMuted

    // Map
    val Ocean: Color get() = palette.ocean
    val Land: Color get() = palette.land
    val LandBorder: Color get() = palette.landBorder
    val Grid: Color get() = palette.grid
}

@Composable
fun NovaTheme(
    dark: Boolean = true,
    accent: AccentChoice = AccentChoice.Lime,
    font: String = NovaFonts.SYSTEM,
    content: @Composable () -> Unit,
) {
    // Set before anything below composes, so the first frame already has the right colours and font.
    Nova.use(dark, accent)
    NovaFonts.use(font)
    MaterialTheme(
        colorScheme = if (dark) {
            darkColorScheme(
                primary = Nova.Lime,
                onPrimary = Nova.OnLime,
                background = Nova.Black,
                onBackground = Nova.White,
                surface = Nova.Card,
                onSurface = Nova.White,
                surfaceVariant = Nova.CardRaised,
                onSurfaceVariant = Nova.TextMuted,
                outline = Nova.CardBorder,
                error = Nova.Red,
                onError = Nova.OnLime,
            )
        } else {
            lightColorScheme(
                primary = Nova.LimeInk,
                onPrimary = Color.White,
                background = Nova.Black,
                onBackground = Nova.White,
                surface = Nova.Card,
                onSurface = Nova.White,
                surfaceVariant = Nova.CardRaised,
                onSurfaceVariant = Nova.TextMuted,
                outline = Nova.CardBorder,
                error = Nova.Red,
                onError = Color.White,
            )
        },
        // Material's text styles and shapes are mapped onto our own, so dialogs, menus and any
        // default Text pick up the same type scale and corners as the rest of the app.
        typography = NovaMaterialTypography,
        shapes = Shapes(
            extraSmall = NovaShapes.Check,
            small = NovaShapes.Control,
            medium = NovaShapes.Pill,
            large = NovaShapes.Card,
            extraLarge = NovaShapes.Card,
        ),
        content = content,
    )
}
