package com.novavpn.app.data

import android.content.Context
import android.net.VpnService

/** Which apps go through the VPN. Saved in the app's preferences and read when the tunnel is built. */
object SplitTunnel {
    enum class Mode(val label: String) {
        All("All apps"),
        Only("Only selected"),
        Except("All except selected"),
    }

    private const val KEY_MODE = "split_mode"
    private const val KEY_APPS = "split_apps"

    private fun prefs(c: Context) = c.getSharedPreferences("nova", Context.MODE_PRIVATE)

    fun mode(c: Context): Mode =
        runCatching { Mode.valueOf(prefs(c).getString(KEY_MODE, "") ?: "") }.getOrDefault(Mode.All)

    fun setMode(c: Context, mode: Mode) {
        prefs(c).edit().putString(KEY_MODE, mode.name).apply()
    }

    fun apps(c: Context): Set<String> = prefs(c).getStringSet(KEY_APPS, emptySet())?.toSet() ?: emptySet()

    fun setApps(c: Context, apps: Set<String>) {
        prefs(c).edit().putStringSet(KEY_APPS, apps.toSet()).apply()
    }

    /** Short text for the Settings row. */
    fun summary(c: Context): String {
        val n = apps(c).size
        return when (mode(c)) {
            Mode.All -> Mode.All.label
            Mode.Only -> if (n == 0) Mode.All.label else "$n app" + if (n == 1) "" else "s"
            Mode.Except -> if (n == 0) Mode.All.label else "All but $n"
        }
    }

    /**
     * Applies the choice to the tunnel being built. This app is always kept out of the tunnel so Xray's
     * own connection to the server cannot loop back into it. An "only selected" list that ends up
     * empty falls back to all apps.
     */
    fun apply(builder: VpnService.Builder, c: Context) {
        val self = c.packageName
        val selected = apps(c) - self
        var allowed = 0
        if (mode(c) == Mode.Only) {
            selected.forEach { pkg -> if (runCatching { builder.addAllowedApplication(pkg) }.isSuccess) allowed++ }
        }
        if (allowed > 0) return // an allow list already leaves this app out
        if (mode(c) == Mode.Except) {
            selected.forEach { pkg -> runCatching { builder.addDisallowedApplication(pkg) } }
        }
        runCatching { builder.addDisallowedApplication(self) }
    }
}
