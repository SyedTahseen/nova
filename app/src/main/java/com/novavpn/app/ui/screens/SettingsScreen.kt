package com.novavpn.app.ui.screens

import android.content.Intent
import android.provider.Settings
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.novavpn.app.data.AppSettings
import com.novavpn.app.data.DnsChoice
import com.novavpn.app.data.SplitTunnel
import com.novavpn.app.data.Support
import com.novavpn.app.ui.components.AppearancePicker
import com.novavpn.app.ui.components.SettingsChoiceRow
import com.novavpn.app.ui.components.SettingsGlyph
import com.novavpn.app.ui.components.SettingsGroup
import com.novavpn.app.ui.components.SettingsHeading
import com.novavpn.app.ui.components.SettingsLinkRow
import com.novavpn.app.ui.components.NovaDialog
import com.novavpn.app.ui.components.SettingsToggleRow
import com.novavpn.app.ui.theme.Nova
import com.novavpn.app.ui.theme.NovaType

/**
 * Settings. Appearance, Connection, Network and Split tunneling are real. The remaining sections are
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
    val dns by vm.dns.collectAsStateWithLifecycle()
    val allowLan by vm.allowLan.collectAsStateWithLifecycle()
    val ipv6 by vm.ipv6.collectAsStateWithLifecycle()
    val mtu by vm.mtu.collectAsStateWithLifecycle()
    var killSwitchInfo by rememberSaveable { mutableStateOf(false) }
    var licenses by rememberSaveable { mutableStateOf(false) }

    if (licenses) LicensesDialog { licenses = false }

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
                divider = false,
            )
        }

        SettingsHeading("Network")
        SettingsGroup {
            SettingsChoiceRow(
                SettingsGlyph.Globe, "DNS", DnsChoice.entries.map { it.label }, dns.label,
                { label -> DnsChoice.entries.firstOrNull { it.label == label }?.let(vm::setDns) },
                subtitle = if (dns == DnsChoice.System) "Uses your network's DNS servers" else null,
            )
            SettingsToggleRow(
                SettingsGlyph.Server, "Allow LAN access", allowLan, { vm.setAllowLan(it) },
                subtitle = "Reach your router, printers and cast devices without the VPN",
            )
            SettingsToggleRow(
                SettingsGlyph.Globe, "IPv6", ipv6, { vm.setIpv6(it) },
                subtitle = if (ipv6) "Apps can use IPv6 through the VPN" else "Off: apps use IPv4 only, IPv6 is blocked",
            )
            SettingsChoiceRow(
                SettingsGlyph.Sliders, "MTU", AppSettings.MTU_OPTIONS.map { it.toString() }, mtu.toString(),
                { v -> v.toIntOrNull()?.let(vm::setMtu) },
                subtitle = "Lower it if some sites load slowly or stall",
                divider = false,
            )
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

        SettingsHeading("Support")
        SettingsGroup {
            SettingsLinkRow(
                SettingsGlyph.Text, "Contact support",
                onClick = { Support.contact(context) },
                subtitle = "Questions, help with setup",
            )
            SettingsLinkRow(
                SettingsGlyph.Bolt, "Report an issue",
                onClick = { Support.reportIssue(context, vm.region(vm.selectedId.value)?.link) },
                subtitle = "Sends your app version and connection details",
                divider = false,
            )
        }

        // Footer: version and licenses
        Column(
            Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text("App version: $version", color = Nova.TextMuted, style = NovaType.Secondary)
            Text(
                "Third party licenses",
                color = LinkBlue,
                style = NovaType.Secondary,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { licenses = true }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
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

private val LinkBlue = Color(0xFF5B8DEF)

private class License(val name: String, val license: String, val url: String)

private val LICENSES = listOf(
    License("Xray-core", "MPL-2.0", "https://github.com/XTLS/Xray-core/blob/main/LICENSE"),
    License("AndroidLibXrayLite", "MPL-2.0", "https://github.com/2dust/AndroidLibXrayLite/blob/main/LICENSE"),
    License("Jetpack Compose, AndroidX, CameraX", "Apache-2.0", "https://www.apache.org/licenses/LICENSE-2.0"),
    License("Kotlin, kotlinx.coroutines", "Apache-2.0", "https://www.apache.org/licenses/LICENSE-2.0"),
    License("ML Kit Barcode Scanning", "ML Kit Terms of Service", "https://developers.google.com/ml-kit/terms"),
)

/** Lists the open-source components the app uses; tapping one opens its license text. */
@Composable
private fun LicensesDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    NovaDialog(
        title = "Third party licenses",
        onDismissRequest = onClose,
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LICENSES.forEach { l ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(l.url))) } }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                    ) {
                        Text(l.name, color = Nova.White, style = NovaType.Secondary)
                        Text(l.license, color = LinkBlue, style = NovaType.Secondary)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Close", color = Nova.White) } },
        dismissButton = {},
    )
}
