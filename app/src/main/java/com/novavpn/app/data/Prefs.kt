package com.novavpn.app.data

import android.content.Context
import android.content.SharedPreferences

/** The one SharedPreferences file every setting and saved list lives in. */
object Prefs {
    private const val NAME = "nova"

    /** Id of the server picked on the Home screen; the widget reads it too. */
    const val KEY_SELECTED = "selected_region"

    fun of(c: Context): SharedPreferences = c.getSharedPreferences(NAME, Context.MODE_PRIVATE)
}
