package com.novavpn.app.data

import android.content.Context
import android.net.VpnService
import java.net.Inet6Address
import java.net.InetAddress

/**
 * Which apps and IP addresses go through the VPN. Saved in the app's preferences and read when the
 * tunnel is built.
 *
 * Two modes, each with its own app list and IP list (so switching modes never loses a list):
 *  - Exclude: the listed apps and IP addresses bypass the VPN, everything else uses it.
 *  - Include: only the listed apps / IP addresses use the VPN. With nothing listed, everything does.
 */
object SplitTunnel {
    private const val KEY_ENABLED = "split_enabled"
    private const val KEY_INCLUDING = "split_including"
    private const val KEY_EXC_APPS = "split_apps"
    private const val KEY_INC_APPS = "split_inc_apps"
    private const val KEY_EXC_IPS = "split_exc_ips"
    private const val KEY_INC_IPS = "split_inc_ips"
    private const val KEY_MIGRATED = "split_v2"
    private const val KEY_OLD_MODE = "split_mode"

    private fun prefs(c: Context) = c.getSharedPreferences("nova", Context.MODE_PRIVATE).also { migrate(it) }

    /** Older versions kept one app list and a mode (All / Only / Except). Carry that over once. */
    private fun migrate(p: android.content.SharedPreferences) {
        if (p.getBoolean(KEY_MIGRATED, false)) return
        val old = p.getString(KEY_OLD_MODE, "") ?: ""
        val e = p.edit()
        e.putBoolean(KEY_ENABLED, old == "Only" || old == "Except")
        e.putBoolean(KEY_INCLUDING, old == "Only")
        if (old == "Only") {
            e.putStringSet(KEY_INC_APPS, p.getStringSet(KEY_EXC_APPS, emptySet())?.toSet() ?: emptySet())
            e.putStringSet(KEY_EXC_APPS, emptySet())
        }
        e.remove(KEY_OLD_MODE).putBoolean(KEY_MIGRATED, true).apply()
    }

    fun enabled(c: Context): Boolean = prefs(c).getBoolean(KEY_ENABLED, false)
    fun setEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean(KEY_ENABLED, v).apply()

    /** True = Include mode, false = Exclude mode. */
    fun including(c: Context): Boolean = prefs(c).getBoolean(KEY_INCLUDING, false)
    fun setIncluding(c: Context, v: Boolean) = prefs(c).edit().putBoolean(KEY_INCLUDING, v).apply()

    fun apps(c: Context, including: Boolean): Set<String> =
        prefs(c).getStringSet(if (including) KEY_INC_APPS else KEY_EXC_APPS, emptySet())?.toSet() ?: emptySet()

    fun setApps(c: Context, including: Boolean, apps: Set<String>) {
        prefs(c).edit().putStringSet(if (including) KEY_INC_APPS else KEY_EXC_APPS, apps.toSet()).apply()
    }

    /** IP addresses / CIDR ranges, in the order the user added them. */
    fun ips(c: Context, including: Boolean): List<String> =
        (prefs(c).getString(if (including) KEY_INC_IPS else KEY_EXC_IPS, "") ?: "").split('\n').filter { it.isNotBlank() }

    fun setIps(c: Context, including: Boolean, ips: List<String>) {
        prefs(c).edit().putString(if (including) KEY_INC_IPS else KEY_EXC_IPS, ips.joinToString("\n")).apply()
    }

    /** The IP rules that apply right now, or empty when split tunneling is off or in the other mode. */
    fun activeIncludeIps(c: Context): List<String> = if (enabled(c) && including(c)) ips(c, true) else emptyList()
    fun activeExcludeIps(c: Context): List<String> = if (enabled(c) && !including(c)) ips(c, false) else emptyList()

    /** Short text for the Settings row. */
    fun summary(c: Context): String {
        if (!enabled(c)) return "Off"
        val inc = including(c)
        val n = apps(c, inc).size + ips(c, inc).size
        return if (n == 0) "Off" else (if (inc) "Include" else "Exclude") + " · $n"
    }

    /**
     * Validates one IPv4 / IPv6 address with an optional prefix (10.0.0.0/8). Returns the cleaned
     * text, or null when it isn't one. A full-length prefix is dropped (1.2.3.4/32 -> 1.2.3.4).
     */
    fun parseIp(text: String): String? {
        val t = text.trim()
        if (t.isEmpty()) return null
        val addr = t.substringBefore('/')
        val v6 = ':' in addr
        val max = if (v6) 128 else 32
        val prefix = if ('/' in t) t.substringAfter('/').toIntOrNull()?.takeIf { it in 0..max } ?: return null else max
        val ok = if (v6) {
            addr.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' || it == ':' || it == '.' } &&
                runCatching { InetAddress.getByName(addr) is Inet6Address }.getOrDefault(false) // a literal, no DNS lookup
        } else {
            IPV4.matches(addr)
        }
        if (!ok) return null
        return if (prefix == max) addr else "$addr/$prefix"
    }

    private val IPV4 = Regex("""^((25[0-5]|2[0-4]\d|1?\d?\d)\.){3}(25[0-5]|2[0-4]\d|1?\d?\d)$""")

    /** Prefix length of an entry saved by [parseIp]. */
    fun prefixLength(ip: String): Int = ip.substringAfter('/', if (':' in ip) "128" else "32").toInt()

    /**
     * Applies the app part of the choice to the tunnel being built. This app is always kept out of the
     * tunnel so Xray's own connection to the server cannot loop back into it. An Include list with no
     * apps (or none installed) falls back to all apps. The IP part is applied in [com.novavpn.app.vpn.TunnelNetwork].
     */
    fun apply(builder: VpnService.Builder, c: Context) {
        val self = c.packageName
        val on = enabled(c)
        val inc = on && including(c)
        val selected = if (on) apps(c, inc) - self else emptySet()
        var allowed = 0
        if (inc) {
            selected.forEach { pkg -> if (runCatching { builder.addAllowedApplication(pkg) }.isSuccess) allowed++ }
        }
        if (allowed > 0) return // an allow list already leaves this app out
        if (on && !inc) {
            selected.forEach { pkg -> runCatching { builder.addDisallowedApplication(pkg) } }
        }
        runCatching { builder.addDisallowedApplication(self) }
    }
}
