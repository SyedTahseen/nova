package com.novavpn.app.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.novavpn.app.MainViewModel
import com.novavpn.app.data.AppSettings
import com.novavpn.app.data.DnsChoice
import com.novavpn.app.ui.components.LocalNovaToaster
import com.novavpn.app.ui.components.NovaNote
import com.novavpn.app.ui.components.NovaPageHeader
import com.novavpn.app.ui.components.NovaScreen
import com.novavpn.app.ui.components.NovaScrollColumn
import com.novavpn.app.ui.components.SectionLabel
import com.novavpn.app.ui.components.SettingsChoiceRow
import com.novavpn.app.ui.components.SettingsGlyph
import com.novavpn.app.ui.components.SettingsGroup
import com.novavpn.app.ui.components.SettingsInfoRow
import com.novavpn.app.ui.components.SettingsToggleRow

/** Advanced settings: the Network options that shape the tunnel interface (DNS, LAN, IPv6, MTU). */
@Composable
fun AdvancedSettingsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val dns by vm.dns.collectAsStateWithLifecycle()
    val allowLan by vm.allowLan.collectAsStateWithLifecycle()
    val ipv6 by vm.ipv6.collectAsStateWithLifecycle()
    val mtu by vm.mtu.collectAsStateWithLifecycle()
    val netShield by vm.netShield.collectAsStateWithLifecycle()
    val rootMode by vm.rootMode.collectAsStateWithLifecycle()
    val rootLanShare by vm.rootLanShare.collectAsStateWithLifecycle()
    val toaster = LocalNovaToaster.current

    NovaScreen {
        NovaPageHeader("Advanced settings", onBack)
        NovaScrollColumn {

        SectionLabel("Connection")
        SettingsGroup {
            SettingsToggleRow(
                SettingsGlyph.Lock, "Root mode", rootMode,
                { on -> vm.setRootMode(on) { error -> if (error != null) toaster.show(error, long = true) } },
                subtitle = if (rootMode) "Traffic is routed with root, no VPN icon" else "Use root instead of Android's VPN service",
                divider = !rootMode,
            )
            if (rootMode) {
                SettingsToggleRow(
                    SettingsGlyph.Wifi, "Share to hotspot", rootLanShare, { vm.setRootLanShare(it) },
                    subtitle = "Send hotspot and USB-tethered devices through the proxy too",
                    divider = false,
                )
            }
        }

        SectionLabel("Network")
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
            // Root mode always keeps LAN addresses direct, so the switch only applies to the VPN tunnel.
            if (!rootMode) {
                SettingsToggleRow(
                    SettingsGlyph.Router, "Allow LAN access", allowLan, { vm.setAllowLan(it) },
                    subtitle = "Reach your router, printers and cast devices without the VPN",
                )
            }
            SettingsToggleRow(
                SettingsGlyph.Network, "IPv6", ipv6, { vm.setIpv6(it) },
                subtitle = if (ipv6) "Apps can use IPv6 through the VPN" else "Off: apps use IPv4 only, IPv6 is blocked",
            )
            SettingsChoiceRow(
                SettingsGlyph.Sliders, "MTU", AppSettings.MTU_OPTIONS.map { it.toString() }, mtu.toString(),
                { v -> v.toIntOrNull()?.let(vm::setMtu) },
                subtitle = "Lower it if some sites load slowly or stall",
                divider = false,
            )
        }
        NovaNote(
            (if (netShield) "DNS is set by NetShield while it is on. " else "") +
                "Changes apply right away if you are connected.",
        )
        }
    }
}
