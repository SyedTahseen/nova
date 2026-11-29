package com.novavpn.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Which apps go through the tunnel. */
enum class SplitMode {
    /** Every app uses the VPN. */
    Off,
    /** The selected apps bypass the VPN; everything else uses it. */
    Exclude,
    /** Only the selected apps use the VPN; everything else bypasses it. */
    Only,
}

data class AppSettings(
    /** Block ads, trackers and analytics domains inside the tunnel. */
    val netShield: Boolean = false,
    /** If the tunnel drops unexpectedly, keep blocking all traffic instead of falling back to the open network. */
    val killSwitch: Boolean = false,
    val splitMode: SplitMode = SplitMode.Off,
    val splitApps: Set<String> = emptySet(),
)

/** App settings, persisted in SharedPreferences. Shared by the UI and [com.novavpn.app.vpn.NovaVpnService] (same process). */
object SettingsStore {
    private const val PREFS = "nova_settings"
    private const val K_NETSHIELD = "netshield"
    private const val K_KILLSWITCH = "killswitch"
    private const val K_SPLIT_MODE = "split_mode"
    private const val K_SPLIT_APPS = "split_apps"

    private var appContext: Context? = null
    private val _state = MutableStateFlow(AppSettings())
    val state: StateFlow<AppSettings> = _state.asStateFlow()

    /** Safe to call repeatedly; the first call loads the saved values. */
    @Synchronized
    fun init(context: Context) {
        if (appContext != null) return
        val ctx = context.applicationContext
        appContext = ctx
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _state.value = AppSettings(
            netShield = p.getBoolean(K_NETSHIELD, false),
            killSwitch = p.getBoolean(K_KILLSWITCH, false),
            splitMode = runCatching { SplitMode.valueOf(p.getString(K_SPLIT_MODE, "") ?: "") }.getOrDefault(SplitMode.Off),
            splitApps = p.getStringSet(K_SPLIT_APPS, emptySet())?.toSet() ?: emptySet(),
        )
    }

    fun update(block: (AppSettings) -> AppSettings) {
        _state.update(block)
        val s = _state.value
        appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()
            ?.putBoolean(K_NETSHIELD, s.netShield)
            ?.putBoolean(K_KILLSWITCH, s.killSwitch)
            ?.putString(K_SPLIT_MODE, s.splitMode.name)
            ?.putStringSet(K_SPLIT_APPS, HashSet(s.splitApps))
            ?.apply()
    }
}
