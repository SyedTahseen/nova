package com.novavpn.app.data

import android.content.Context

enum class ThemeChoice(val label: String) { System("System"), Light("Light"), Dark("Dark") }

/** Which DNS servers apps use while the VPN is on. [System] follows the network the phone is on. */
enum class DnsChoice(
    val label: String,
    val v4: List<String>,
    val v6: List<String>,
) {
    System("System", emptyList(), emptyList()),
    Cloudflare("Cloudflare", listOf("1.1.1.1", "1.0.0.1"), listOf("2606:4700:4700::1111", "2606:4700:4700::1001")),
    Google("Google", listOf("8.8.8.8", "8.8.4.4"), listOf("2001:4860:4860::8888", "2001:4860:4860::8844")),
    Quad9("Quad9", listOf("9.9.9.9", "149.112.112.112"), listOf("2620:fe::fe", "2620:fe::9")),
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
    private const val KEY_DNS = "dns"
    private const val KEY_ALLOW_LAN = "allow_lan"
    private const val KEY_IPV6 = "ipv6"
    private const val KEY_MTU = "mtu"
    private const val KEY_NETSHIELD = "netshield"
    private const val KEY_BLOCK_ADULT = "block_adult"
    private const val KEY_AUTO_UPDATE_SUBS = "auto_update_subs"
    private const val KEY_NOTIF_ASKED = "notif_asked"

    /** MTU values offered in Settings. */
    val MTU_OPTIONS = listOf(1280, 1400, 1500)
    const val DEFAULT_MTU = 1500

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

    /** DNS servers used inside the tunnel. */
    fun dns(c: Context): DnsChoice =
        runCatching { DnsChoice.valueOf(prefs(c).getString(KEY_DNS, "") ?: "") }.getOrDefault(DnsChoice.System)
    fun setDns(c: Context, v: DnsChoice) = prefs(c).edit().putString(KEY_DNS, v.name).apply()

    /** Keep local-network traffic (router, printers, casting, 192.168.x.x ...) out of the tunnel. */
    fun allowLan(c: Context): Boolean = prefs(c).getBoolean(KEY_ALLOW_LAN, true)
    fun setAllowLan(c: Context, v: Boolean) = prefs(c).edit().putBoolean(KEY_ALLOW_LAN, v).apply()

    /** Off: IPv6 is still captured by the tunnel (so it can't leak) but dropped, so apps use IPv4. */
    fun ipv6(c: Context): Boolean = prefs(c).getBoolean(KEY_IPV6, false)
    fun setIpv6(c: Context, v: Boolean) = prefs(c).edit().putBoolean(KEY_IPV6, v).apply()

    fun mtu(c: Context): Int = prefs(c).getInt(KEY_MTU, DEFAULT_MTU).takeIf { it in MTU_OPTIONS } ?: DEFAULT_MTU
    fun setMtu(c: Context, v: Int) = prefs(c).edit().putInt(KEY_MTU, v).apply()

    /** NetShield: DNS lookups go to a filtering resolver (AdGuard DNS) that blocks ads, trackers and malware. */
    fun netShield(c: Context): Boolean = prefs(c).getBoolean(KEY_NETSHIELD, false)
    fun setNetShield(c: Context, v: Boolean) = prefs(c).edit().putBoolean(KEY_NETSHIELD, v).apply()

    /** NetShield, stricter: also blocks adult content (AdGuard "family" servers). */
    fun blockAdult(c: Context): Boolean = prefs(c).getBoolean(KEY_BLOCK_ADULT, false)
    fun setBlockAdult(c: Context, v: Boolean) = prefs(c).edit().putBoolean(KEY_BLOCK_ADULT, v).apply()

    /** DNS servers NetShield uses. IPv6 ones are only included when IPv6 is on. */
    fun netShieldDns(adult: Boolean, ipv6: Boolean): List<String> {
        val v4 = if (adult) listOf("94.140.14.15", "94.140.15.16") else listOf("94.140.14.14", "94.140.15.15")
        val v6 = if (adult) listOf("2a10:50c0::bad1:ff", "2a10:50c0::bad2:ff") else listOf("2a10:50c0::ad1:ff", "2a10:50c0::ad2:ff")
        return if (ipv6) v4 + v6 else v4
    }

    /** Refresh subscriptions that are due when the app starts. */
    fun autoUpdateSubs(c: Context): Boolean = prefs(c).getBoolean(KEY_AUTO_UPDATE_SUBS, true)
    fun setAutoUpdateSubs(c: Context, v: Boolean) = prefs(c).edit().putBoolean(KEY_AUTO_UPDATE_SUBS, v).apply()

    /** True once the notification permission prompt has been shown (Android won't show it again after a refusal). */
    fun notifAsked(c: Context): Boolean = prefs(c).getBoolean(KEY_NOTIF_ASKED, false)
    fun setNotifAsked(c: Context) = prefs(c).edit().putBoolean(KEY_NOTIF_ASKED, true).apply()
}
