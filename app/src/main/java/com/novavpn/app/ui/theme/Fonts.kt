package com.novavpn.app.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.novavpn.app.data.AppSettings

/** One entry of the font picker in Settings. */
data class NovaFontOption(val key: String, val label: String)

/**
 * The app's typeface, switchable at run time so different fonts can be compared on the real screens.
 *
 * Every font file in `res/font` shows up in the picker by itself, named `<family>_<weight>`:
 *
 *     outfit_regular.ttf   outfit_medium.ttf   outfit_semibold.ttf   outfit_bold.ttf     -> "Outfit"
 *     dm_sans_variable.ttf                                                                 -> "Dm Sans" (variable font)
 *
 * Weights: thin, extralight, light, regular, medium, semibold, bold, extrabold, black. A `_variable` file
 * is used for regular, medium, semibold and bold. Lower-case letters, digits and `_` only (Android rule).
 * Missing weights fall back to the nearest one in the family. [NovaType] reads [current], so a change
 * repaints every text in the app.
 *
 * Temporary: once a font is chosen, keep only its files and replace [NovaFont] in Type.kt with it.
 */
object NovaFonts {
    const val SYSTEM = AppSettings.FONT_SYSTEM

    private var family by mutableStateOf<FontFamily>(FontFamily.Default)
    private var key by mutableStateOf(SYSTEM)

    /** The family every [NovaType] style uses. Reads Compose state, so readers update when it changes. */
    val current: FontFamily get() = family
    val currentKey: String get() = key

    private const val VARIABLE = 0
    private val weightNames = mapOf(
        "thin" to 100, "extralight" to 200, "light" to 300, "regular" to 400, "medium" to 500,
        "semibold" to 600, "bold" to 700, "extrabold" to 800, "black" to 900, "variable" to VARIABLE,
    )
    private val variableWeights = listOf(400, 500, 600, 700)
    private val labelOverrides = mapOf("dm sans" to "DM Sans")

    /** family key -> weight -> resource id, found by listing the generated `R.font` class. */
    private val catalog: Map<String, Map<Int, Int>> by lazy {
        val fields = runCatching { Class.forName("com.novavpn.app.R\$font").fields }.getOrNull() ?: return@lazy emptyMap()
        val found = sortedMapOf<String, MutableMap<Int, Int>>()
        for (f in fields) {
            val id = runCatching { f.getInt(null) }.getOrNull() ?: continue
            val cut = f.name.lastIndexOf('_')
            if (cut <= 0) continue
            val weight = weightNames[f.name.substring(cut + 1)] ?: continue
            found.getOrPut(f.name.substring(0, cut)) { mutableMapOf() }[weight] = id
        }
        found
    }

    val options: List<NovaFontOption> by lazy {
        listOf(NovaFontOption(SYSTEM, "System default")) +
            catalog.keys.map { NovaFontOption(it, label(it)) }.sortedBy { it.label }
    }

    fun label(key: String): String {
        if (key == SYSTEM) return "System default"
        val words = key.replace('_', ' ')
        return labelOverrides[words] ?: words.split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
    }

    /** Call before the first text is composed (NovaTheme does). Unknown keys fall back to the system font. */
    internal fun use(newKey: String) {
        if (newKey == key) return
        key = newKey
        family = build(newKey)
    }

    private fun build(key: String): FontFamily {
        val files = catalog[key] ?: return FontFamily.Default
        val variable = files[VARIABLE]
        val fonts = if (variable != null) {
            variableWeights.map { Font(variable, FontWeight(it)) }
        } else {
            files.map { (weight, id) -> Font(id, FontWeight(weight)) }
        }
        return if (fonts.isEmpty()) FontFamily.Default else FontFamily(fonts)
    }
}
