package com.novavpn.app.ui.screens

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.novavpn.app.MainViewModel
import com.novavpn.app.data.ProtocolPref
import com.novavpn.app.data.SplitTunnel
import com.novavpn.app.ui.components.AppearancePicker
import com.novavpn.app.ui.components.SettingsChoiceRow
import com.novavpn.app.ui.components.SettingsGlyph
import com.novavpn.app.ui.components.SettingsGroup
import com.novavpn.app.ui.components.SettingsHeading
import com.novavpn.app.ui.components.SettingsInfoRow
import com.novavpn.app.ui.components.SettingsLinkRow
import com.novavpn.app.ui.components.NovaDialog
import com.novavpn.app.ui.components.SettingsToggleRow
import com.novavpn.app.ui.theme.Nova
import com.novavpn.app.ui.theme.NovaType

/**
 * Settings. Appearance, Connection and Split tunneling are real. The remaining sections are
 * placeholders for now: their values are remembered while the screen is open but not yet wired
 * to the VPN service. Each one gets connected later, one by one.
 */
@Composable
fun SettingsScreen(vm: MainViewModel, onOpenSplitTunnel: () -> Unit) {
    val context = LocalContext.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull() ?: "1.0"
    }
    val theme by vm.theme.collectAsStateWithLifecycle()
    val autoConnect by vm.autoConnect.collectAsStateWithLifecycle()
    val killSwitch by vm.killSwitch.collectAsStateWithLifecycle()
    val autoReconnect by vm.autoReconnect.collectAsStateWithLifecycle()
    val protocol by vm.protocol.collectAsStateWithLifecycle()
    var killSwitchInfo by rememberSaveable { mutableStateOf(false) }

    if (killSwitchInfo) {
        NovaDialog(
            title = "Kill switch is on",
            onDismissRequest = { killSwitchInfo = false },
            text = {
                Text(
                    "If the connection drops while Nova is running, all traffic is blocked until it reconnects, so nothing leaks. " +
                        "It can't protect you when the app is stopped or the phone restarts. For that, turn on Always-on VPN " +
                        "and Block connections without VPN for Nova in Android's VPN settings.",
                    color = Nova.TextMuted,
                    style = NovaType.Secondary,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    killSwitchInfo = false
                    runCatching { context.startActivity(Intent(Settings.ACTION_VPN_SETTINGS)) }
                }) { Text("VPN settings", color = Nova.LimeInk) }
            },
            dismissButton = { TextButton(onClick = { killSwitchInfo = false }) { Text("Got it", color = Nova.White) } },
        )
    }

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
        // Header: title only (Back is the system back gesture)
        Text(
            "Settings",
            color = Nova.White,
            style = NovaType.ScreenTitle,
            modifier = Modifier.padding(start = 4.dp),
        )

        SettingsHeading("Appearance")
        AppearancePicker(theme) { vm.setTheme(it) }

        SettingsHeading("Connection")
        SettingsGroup {
            SettingsToggleRow(
                SettingsGlyph.Bolt, "Auto-connect", autoConnect, { vm.setAutoConnect(it) },
                subtitle = "Connect when the app opens",
            )
            SettingsToggleRow(
                SettingsGlyph.Shield, "Kill switch", killSwitch,
                { on -> vm.setKillSwitch(on); if (on) killSwitchInfo = true },
                subtitle = "Block traffic if the VPN drops",
            )
            SettingsToggleRow(
                SettingsGlyph.Wifi, "Reconnect automatically", autoReconnect, { vm.setAutoReconnect(it) },
                subtitle = "Retry when the connection drops or the network changes",
            )
            SettingsChoiceRow(
                SettingsGlyph.Lock, "Protocol",
                options = ProtocolPref.values().map { it.label },
                selected = protocol.label,
                onSelect = { vm.setProtocol(ProtocolPref.fromLabel(it)) },
                subtitle = if (protocol == ProtocolPref.Auto) "Use every server" else "Only ${protocol.label} servers are shown",
                divider = false,
            )
        }

        SettingsHeading("Network")
        SettingsGroup {
            Choice(SettingsGlyph.Globe, "DNS", listOf("System", "Cloudflare", "Google", "Quad9"), "System")
            Toggle(SettingsGlyph.Server, "Allow LAN access", true)
            Toggle(SettingsGlyph.Globe, "IPv6", false)
            Choice(SettingsGlyph.Sliders, "MTU", listOf("1280", "1400", "1500"), "1500", divider = false)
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

        SettingsHeading("App settings")
        SettingsGroup {
            Toggle(SettingsGlyph.Bell, "Notifications", true)
            Toggle(SettingsGlyph.Data, "Update subscriptions on launch", true)
            Choice(SettingsGlyph.Text, "Language", listOf("English", "Русский", "فارسی", "中文"), "English", divider = false)
        }

        SettingsHeading("About")
        SettingsGroup {
            SettingsInfoRow(SettingsGlyph.Info, "Nova VPN", "Version $version")
            Soon(SettingsGlyph.Doc, "Privacy policy", divider = false)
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
