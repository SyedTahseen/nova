package com.novavpn.app.ui.screens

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
 * Settings. Every option here is a placeholder for now: the values are remembered while the screen
 * is open but not yet wired to the VPN service. Each one gets connected later, one by one.
 */
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull() ?: "1.0"
    }

    var theme by rememberSaveable { mutableStateOf(ThemeChoice.System.name) }

    // Connection
    var autoConnect by rememberSaveable { mutableStateOf(false) }
    var reconnect by rememberSaveable { mutableStateOf(true) }
    var killSwitch by rememberSaveable { mutableStateOf(false) }
    var protocol by rememberSaveable { mutableStateOf("Auto") }

    // Network
    var dns by rememberSaveable { mutableStateOf("System") }
    var allowLan by rememberSaveable { mutableStateOf(true) }
    var ipv6 by rememberSaveable { mutableStateOf(false) }
    var mtu by rememberSaveable { mutableStateOf("1500") }

    // Apps
    var perAppMode by rememberSaveable { mutableStateOf("All apps") }

    // App
    var notifications by rememberSaveable { mutableStateOf(true) }
    var language by rememberSaveable { mutableStateOf("English") }
    var autoUpdateSubs by rememberSaveable { mutableStateOf(true) }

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
            SettingsToggleRow(SettingsGlyph.Bolt, "Auto-connect", autoConnect, { autoConnect = it }, subtitle = "Connect when the app opens")
            SettingsToggleRow(SettingsGlyph.Shield, "Kill switch", killSwitch, { killSwitch = it }, subtitle = "Block traffic if the VPN drops")
            SettingsToggleRow(SettingsGlyph.Wifi, "Reconnect automatically", reconnect, { reconnect = it })
            SettingsChoiceRow(
                SettingsGlyph.Lock, "Protocol",
                listOf("Auto", "VLESS", "VMess", "Trojan", "Shadowsocks"), protocol, { protocol = it },
                divider = false,
            )
        }

        SettingsHeading("Network")
        SettingsGroup {
            SettingsChoiceRow(SettingsGlyph.Globe, "DNS", listOf("System", "Cloudflare", "Google", "Quad9"), dns, { dns = it })
            SettingsToggleRow(SettingsGlyph.Server, "Allow LAN access", allowLan, { allowLan = it })
            SettingsToggleRow(SettingsGlyph.Globe, "IPv6", ipv6, { ipv6 = it })
            SettingsChoiceRow(SettingsGlyph.Sliders, "MTU", listOf("1280", "1400", "1500"), mtu, { mtu = it }, divider = false)
        }

        SettingsHeading("Apps")
        SettingsGroup {
            SettingsChoiceRow(
                SettingsGlyph.Split, "Split tunneling",
                listOf("All apps", "Only selected", "All except selected"), perAppMode, { perAppMode = it },
                divider = false,
            )
        }

        SettingsHeading("App settings")
        SettingsGroup {
            SettingsToggleRow(SettingsGlyph.Bell, "Notifications", notifications, { notifications = it })
            SettingsToggleRow(SettingsGlyph.Data, "Update subscriptions on launch", autoUpdateSubs, { autoUpdateSubs = it })
            SettingsChoiceRow(
                SettingsGlyph.Text, "Language",
                listOf("English", "Русский", "فارسی", "中文"), language, { language = it },
                divider = false,
            )
        }

        SettingsHeading("About")
        SettingsGroup {
            SettingsInfoRow(SettingsGlyph.Info, "Nova VPN", "Version $version")
            SettingsLinkRow(SettingsGlyph.Doc, "Privacy policy", onClick = {}, divider = false)
        }
    }
}
