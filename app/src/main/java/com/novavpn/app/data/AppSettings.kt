package com.novavpn.app.data

import android.content.Context

enum class ThemeChoice(val label: String) { System("System"), Light("Light"), Dark("Dark") }

/**
 * Accent colours offered in Settings. Each has the fill used on the dark and the light theme and the
 * (readable) shade used for accent-coloured text and icons on each theme. Values are 0xAARRGGBB.
 */
enum class AccentChoice(
    val label: String,
    val fillDark: Long,
    val fillLight: Long,
    val inkDark: Long,
    val inkLight: Long,
) {
    Lime("Lime", 0xFFE4FF4F, 0xFFD2F03A, 0xFFE4FF4F, 0xFF5F7A00),
    Violet("Violet", 0xFF6A4DFF, 0xFF6A4DFF, 0xFF9B86FF, 0xFF4A2FD6),
    Pink("Pink", 0xFFFF5580, 0xFFFF5580, 0xFFFF7A9C, 0xFFD42B5B),
    Green("Green", 0xFF2EAE6E, 0xFF2EAE6E, 0xFF3FD088, 0xFF1B7F4B),
    Orange("Orange", 0xFFFF9F33, 0xFFFF9F33, 0xFFFF9F33, 0xFFC26A00),
    Blue("Blue", 0xFF3A93FF, 0xFF3A93FF, 0xFF5FA8FF, 0xFF1C6FD6),
    Red("Red", 0xFFFF5A57, 0xFFFF5A57, 0xFFFF7A78, 0xFFD0302E),
    Cyan("Cyan", 0xFF33E0FF, 0xFF33E0FF, 0xFF33E0FF, 0xFF008CA8),
}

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
    private const val KEY_ACCENT = "accent"
    private const val KEY_NETSHIELD = "netshield"
    private const val KEY_BLOCK_ADULT = "block_adult"
    private const val KEY_AUTO_UPDATE_SUBS = "auto_update_subs"
    private const val KEY_NOTIF_ASKED = "notif_asked"
    private const val KEY_ROOT_MODE = "root_mode"
    private const val KEY_ROOT_LAN_SHARE = "root_lan_share"
    private const val KEY_ROOT_GRANTED = "root_granted"
    private const val KEY_ROOT_DIRTY = "root_dirty"
    private const val KEY_VERBOSE_CORE_LOG = "verbose_core_log"

    /** MTU values offered in Settings. */
    val MTU_OPTIONS = listOf(1280, 1400, 1500)
    const val DEFAULT_MTU = 1500

    private fun prefs(c: Context) = Prefs.of(c)

    fun theme(c: Context): ThemeChoice =
        runCatching { ThemeChoice.valueOf(prefs(c).getString(KEY_THEME, "") ?: "") }.getOrDefault(ThemeChoice.System)

    fun setTheme(c: Context, v: ThemeChoice) = prefs(c).edit().putString(KEY_THEME, v.name).apply()

    fun accent(c: Context): AccentChoice =
        runCatching { AccentChoice.valueOf(prefs(c).getString(KEY_ACCENT, "") ?: "") }.getOrDefault(AccentChoice.Lime)

    fun setAccent(c: Context, v: AccentChoice) = prefs(c).edit().putString(KEY_ACCENT, v.name).apply()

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

    /** Root mode: route traffic with root (iptables) instead of Android's VpnService. */
    fun rootMode(c: Context): Boolean = prefs(c).getBoolean(KEY_ROOT_MODE, false)
    fun setRootMode(c: Context, v: Boolean) = prefs(c).edit().putBoolean(KEY_ROOT_MODE, v).apply()

    /** Root mode: also route hotspot / USB-tethered clients through the proxy. */
    fun rootLanShare(c: Context): Boolean = prefs(c).getBoolean(KEY_ROOT_LAN_SHARE, false)
    fun setRootLanShare(c: Context, v: Boolean) = prefs(c).edit().putBoolean(KEY_ROOT_LAN_SHARE, v).apply()

    /** True once a root check succeeded, so opening the app or the widget never has to trigger the root prompt first. */
    fun rootGranted(c: Context): Boolean = prefs(c).getBoolean(KEY_ROOT_GRANTED, false)
    fun setRootGranted(c: Context, v: Boolean) = prefs(c).edit().putBoolean(KEY_ROOT_GRANTED, v).apply()

    /** Debug logs: ask the Xray core for a detailed log (every connection it makes). Off by default. Applies on the next connect. */
    fun verboseCoreLog(c: Context): Boolean = prefs(c).getBoolean(KEY_VERBOSE_CORE_LOG, false)
    fun setVerboseCoreLog(c: Context, v: Boolean) = prefs(c).edit().putBoolean(KEY_VERBOSE_CORE_LOG, v).apply()

    /** True while root mode may have left iptables rules behind (cleared again on disconnect or the next app start). */
    fun rootDirty(c: Context): Boolean = prefs(c).getBoolean(KEY_ROOT_DIRTY, false)
    fun setRootDirty(c: Context, v: Boolean) = prefs(c).edit().putBoolean(KEY_ROOT_DIRTY, v).commit()
}
