package com.novavpn.app.data

import android.content.Context
import android.content.SharedPreferences

/** The app's single SharedPreferences file. Every setting, list and view state lives in it. */
internal object Prefs {
    private const val NAME = "nova"

    fun of(c: Context): SharedPreferences = c.getSharedPreferences(NAME, Context.MODE_PRIVATE)
}

/** The enum entry called [name], or [default] when nothing is saved yet or the saved name no longer exists. */
internal inline fun <reified E : Enum<E>> enumOrDefault(name: String?, default: E): E =
    enumValues<E>().firstOrNull { it.name == name } ?: default
