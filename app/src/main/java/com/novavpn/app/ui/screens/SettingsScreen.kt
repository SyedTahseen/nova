package com.novavpn.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.novavpn.app.data.SplitTunnel
import com.novavpn.app.ui.components.AppearancePicker
import com.novavpn.app.ui.components.ChevronIcon
import com.novavpn.app.ui.components.NovaIconPill
import com.novavpn.app.ui.components.SettingsChoiceRow
import com.novavpn.app.ui.components.SettingsGlyph
import com.novavpn.app.ui.components.SettingsGroup
import com.novavpn.app.ui.components.SettingsHeading
import com.novavpn.app.ui.components.SettingsInfoRow
import com.novavpn.app.ui.components.SettingsLinkRow
import com.novavpn.app.ui.components.SettingsToggleRow
import com.novavpn.app.ui.components.ThemeChoice
import com.novavpn.app.ui.theme.Nova
import com.novavpn.app.ui.theme.NovaType

/**
 * Settings. Split tunneling is real; every other option is a placeholder for now: the values are
 * remembered while the screen is open but not yet wired to the VPN service. Each one gets connected
 * later, one by one.
 */
@Composable
fun SettingsScreen(onBack: () -> Unit, onOpenSplitTunnel: () -> Unit) {
    val context = LocalContext.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull() ?: "1.0"
    }
    var theme by rememberSaveable { mutableStateOf(ThemeChoice.System.name) }

    Column(
        Modifier
            .fillMaxSize()
            .background(Nova.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Header: back pill + title
        Row(verticalAlignment = Alignment.CenterVertically) {
            NovaIconPill(onClick = onBack, label = "Back", width = 64.dp) {
                ChevronIcon(Nova.White, Modifier.size(22.dp), left = true)
            }
            Text(
                "Settings",
                color = Nova.White,
                style = NovaType.ScreenTitle,
                modifier = Modifier.padding(start = 16.dp),
            )
        }

        SettingsHeading("Appearance")
        AppearancePicker(ThemeChoice.valueOf(theme)) { theme = it.name }

        SettingsHeading("Connection")
        SettingsGroup {
            Toggle(SettingsGlyph.Bolt, "Auto-connect", false, "Connect when the app opens")
            Toggle(SettingsGlyph.Bolt, "Connect on boot", false, "Start the VPN when the phone starts")
            Choice(SettingsGlyph.Wifi, "Auto-connect on", listOf("Off", "Mobile data", "Untrusted Wi-Fi", "Any network"), "Off")
            Toggle(SettingsGlyph.Shield, "Kill switch", false, "Block traffic if the VPN drops")
            Toggle(SettingsGlyph.Wifi, "Reconnect automatically", true)
            Toggle(SettingsGlyph.Server, "Fastest server fallback", false, "Switch server if the current one stops working")
            Choice(SettingsGlyph.Lock, "Protocol", listOf("Auto", "VLESS", "VMess", "Trojan", "Shadowsocks"), "Auto")
            Choice(SettingsGlyph.Sliders, "Connection timeout", listOf("5 s", "10 s", "20 s", "30 s"), "10 s", divider = false)
        }

        SettingsHeading("Network")
        SettingsGroup {
            Choice(SettingsGlyph.Globe, "DNS", listOf("System", "Cloudflare", "Google", "Quad9"), "System")
            Choice(SettingsGlyph.Lock, "Secure DNS", listOf("Off", "DNS over HTTPS", "DNS over TLS"), "Off")
            Toggle(SettingsGlyph.Globe, "Fake DNS", false, "Faster domain routing")
            Toggle(SettingsGlyph.Server, "Allow LAN access", true)
            Toggle(SettingsGlyph.Globe, "IPv6", false)
            Choice(SettingsGlyph.Sliders, "MTU", listOf("1280", "1400", "1500"), "1500", divider = false)
        }

        SettingsHeading("Xray")
        SettingsGroup {
            Toggle(SettingsGlyph.Split, "TLS fragment", false, "Helps get past DPI blocking")
            Toggle(SettingsGlyph.Server, "Mux", false, "Share one connection for many requests")
            Toggle(SettingsGlyph.Sliders, "Sniffing", true, "Detect the domain of each connection")
            Soon(SettingsGlyph.Server, "Local proxy port", value = "10808")
            Choice(SettingsGlyph.Doc, "Log level", listOf("None", "Error", "Warning", "Info", "Debug"), "Warning", divider = false)
        }

        SettingsHeading("Routing")
        SettingsGroup {
            Toggle(SettingsGlyph.Wifi, "Bypass local network", true)
            Toggle(SettingsGlyph.Globe, "Bypass my country", false, "Local sites connect directly")
            Toggle(SettingsGlyph.Shield, "Block ads and trackers", false)
            Soon(SettingsGlyph.Sliders, "Custom rules", divider = false)
        }

        SettingsHeading("Apps")
        SettingsGroup {
            SettingsLinkRow(
                SettingsGlyph.Split, "Split tunneling",
                onClick = onOpenSplitTunnel,
                value = SplitTunnel.summary(context),
                divider = false,
            )
        }

        SettingsHeading("Privacy and security")
        SettingsGroup {
            Toggle(SettingsGlyph.Lock, "App lock", false, "Ask for fingerprint or PIN to open Nova")
            Toggle(SettingsGlyph.Shield, "Hide from recent apps", false, "Also blocks screenshots")
            Toggle(SettingsGlyph.Globe, "Leak protection", true, "Stop DNS and IPv6 leaks", divider = false)
        }

        SettingsHeading("Subscriptions")
        SettingsGroup {
            Toggle(SettingsGlyph.Data, "Update on launch", true)
            Choice(SettingsGlyph.Data, "Update interval", listOf("6 hours", "12 hours", "24 hours", "Manual"), "24 hours")
            Toggle(SettingsGlyph.Server, "Remove dead servers", false, "Delete servers that no longer respond", divider = false)
        }

        SettingsHeading("Notifications and shortcuts")
        SettingsGroup {
            Toggle(SettingsGlyph.Bell, "Notifications", true)
            Toggle(SettingsGlyph.Sliders, "Live speed in notification", true)
            Soon(SettingsGlyph.Bolt, "Quick Settings tile", "Connect from the notification shade")
            Soon(SettingsGlyph.Doc, "Home screen widget", divider = false)
        }

        SettingsHeading("Data")
        SettingsGroup {
            Soon(SettingsGlyph.Data, "Traffic stats", "Daily and monthly usage")
            Soon(SettingsGlyph.Doc, "Export servers", "Save a backup file")
            Soon(SettingsGlyph.Doc, "Import servers", "Restore from a backup file")
            Soon(SettingsGlyph.Sliders, "Reset settings", divider = false)
        }

        SettingsHeading("Diagnostics")
        SettingsGroup {
            Soon(SettingsGlyph.Doc, "View logs", "Read and share the Xray log")
            Soon(SettingsGlyph.Globe, "Check my IP", "Test for leaks", divider = false)
        }

        SettingsHeading("App settings")
        SettingsGroup {
            Choice(SettingsGlyph.Text, "Language", listOf("English", "Русский", "فارسی", "中文"), "English", divider = false)
        }

        SettingsHeading("About")
        SettingsGroup {
            SettingsInfoRow(SettingsGlyph.Info, "Nova VPN", "Version $version")
            Soon(SettingsGlyph.Server, "Xray core", value = "Version")
            Soon(SettingsGlyph.Doc, "Open-source licenses")
            Soon(SettingsGlyph.Doc, "Privacy policy")
            Soon(SettingsGlyph.Info, "Check for updates", divider = false)
        }
    }
}

// --- placeholder rows: remember their value while the screen is open, do nothing else yet ---------

@Composable
private fun Toggle(
    glyph: SettingsGlyph,
    title: String,
    default: Boolean,
    subtitle: String? = null,
    divider: Boolean = true,
) {
    var on by rememberSaveable { mutableStateOf(default) }
    SettingsToggleRow(glyph, title, on, { on = it }, subtitle = subtitle, divider = divider)
}

@Composable
private fun Choice(
    glyph: SettingsGlyph,
    title: String,
    options: List<String>,
    default: String,
    divider: Boolean = true,
) {
    var value by rememberSaveable { mutableStateOf(default) }
    SettingsChoiceRow(glyph, title, options, value, { value = it }, divider = divider)
}

/** A row for a feature that is not built yet; tapping it says so. */
@Composable
private fun Soon(
    glyph: SettingsGlyph,
    title: String,
    subtitle: String? = null,
    value: String? = null,
    divider: Boolean = true,
) {
    val context = LocalContext.current
    SettingsLinkRow(
        glyph, title,
        onClick = { Toast.makeText(context, "$title is coming soon", Toast.LENGTH_SHORT).show() },
        value = value,
        subtitle = subtitle,
        divider = divider,
    )
}
