package com.novavpn.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.novavpn.app.MainViewModel
import com.novavpn.app.data.AppSettings
import com.novavpn.app.data.DnsChoice
import com.novavpn.app.ui.components.SettingsChoiceRow
import com.novavpn.app.ui.components.SettingsGlyph
import com.novavpn.app.ui.components.SettingsGroup
import com.novavpn.app.ui.components.SettingsHeading
import com.novavpn.app.ui.components.SettingsInfoRow
import com.novavpn.app.ui.components.SettingsNote
import com.novavpn.app.ui.components.SettingsPageHeader
import com.novavpn.app.ui.components.SettingsToggleRow
import com.novavpn.app.ui.theme.Nova

/** Advanced settings: the Network options that shape the tunnel interface (DNS, LAN, IPv6, MTU). */
@Composable
fun AdvancedSettingsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val dns by vm.dns.collectAsStateWithLifecycle()
    val allowLan by vm.allowLan.collectAsStateWithLifecycle()
    val ipv6 by vm.ipv6.collectAsStateWithLifecycle()
    val mtu by vm.mtu.collectAsStateWithLifecycle()
    val netShield by vm.netShield.collectAsStateWithLifecycle()

    Column(
        Modifier
            .fillMaxSize()
            .background(Nova.Black)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)) {
            SettingsPageHeader("Advanced settings", onBack)
        }
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {

        SettingsHeading("Network")
        SettingsGroup {
            if (netShield) {
                SettingsInfoRow(SettingsGlyph.Globe, "DNS", "NetShield")
            } else {
                SettingsChoiceRow(
                    SettingsGlyph.Globe, "DNS", DnsChoice.entries.map { it.label }, dns.label,
                    { label -> DnsChoice.entries.firstOrNull { it.label == label }?.let(vm::setDns) },
                    subtitle = if (dns == DnsChoice.System) "Uses your network's DNS servers" else null,
                )
            }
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
        SettingsNote(
            (if (netShield) "DNS is set by NetShield while it is on. " else "") +
                "Changes apply right away if you are connected.",
        )
        }
    }
}
