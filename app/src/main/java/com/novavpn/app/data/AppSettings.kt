package com.novavpn.app.data

import android.content.Context

enum class ThemeChoice(val label: String) { System("System"), Light("Light"), Dark("Dark") }

/**
 * Which kind of server the app works with. "Auto" uses every server; any other value hides servers
 * that speak a different protocol (Home, Regions and connecting only see the matching ones).
 */
enum class ProtocolPref(val label: String) {
    Auto("Auto"),
    Vless("VLESS"),
    Vmess("VMess"),
    Trojan("Trojan"),
    Shadowsocks("Shadowsocks"),
    Socks("SOCKS"),
    WireGuard("WireGuard"),
    ;

    /** True when [region] should be visible under this preference. */
    fun accepts(region: Region): Boolean = this == Auto || region.protocolName == label

    companion object {
        fun fromLabel(label: String): ProtocolPref = values().firstOrNull { it.label == label } ?: Auto
    }
}

/**
 * User settings, saved in the app's preferences. The UI reads them through [com.novavpn.app.MainViewModel];
 * the VPN service reads the ones it needs straight from here when it connects.
 */
object AppSettings {
    private const val KEY_THEME = "theme"
    private const val KEY_AUTO_CONNECT = "auto_connect"
    private const val KEY_KILL_SWITCH = "kill_switch"
    private const val KEY_AUTO_RECONNECT = "auto_reconnect"
    private const val KEY_PROTOCOL = "protocol_pref"

    private fun prefs(c: Context) = c.getSharedPreferences("nova", Context.MODE_PRIVATE)

    fun theme(c: Context): ThemeChoice =
        runCatching { ThemeChoice.valueOf(prefs(c).getString(KEY_THEME, "") ?: "") }.getOrDefault(ThemeChoice.System)

    fun setTheme(c: Context, v: ThemeChoice) = prefs(c).edit().putString(KEY_THEME, v.name).apply()

    /** Connect to the selected server when the app is opened. */
    fun autoConnect(c: Context): Boolean = prefs(c).getBoolean(KEY_AUTO_CONNECT, false)
    fun setAutoConnect(c: Context, v: Boolean) = prefs(c).edit().putBoolean(KEY_AUTO_CONNECT, v).apply()

    /** Keep blocking traffic when the tunnel drops, instead of letting it out unprotected. */
    fun killSwitch(c: Context): Boolean = prefs(c).getBoolean(KEY_KILL_SWITCH, false)
    fun setKillSwitch(c: Context, v: Boolean) = prefs(c).edit().putBoolean(KEY_KILL_SWITCH, v).apply()

    /** Re-establish the tunnel by itself when it drops or the network changes. */
    fun autoReconnect(c: Context): Boolean = prefs(c).getBoolean(KEY_AUTO_RECONNECT, true)
    fun setAutoReconnect(c: Context, v: Boolean) = prefs(c).edit().putBoolean(KEY_AUTO_RECONNECT, v).apply()

    fun protocol(c: Context): ProtocolPref =
        runCatching { ProtocolPref.valueOf(prefs(c).getString(KEY_PROTOCOL, "") ?: "") }.getOrDefault(ProtocolPref.Auto)

    fun setProtocol(c: Context, v: ProtocolPref) = prefs(c).edit().putString(KEY_PROTOCOL, v.name).apply()
}
