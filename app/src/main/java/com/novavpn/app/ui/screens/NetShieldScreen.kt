package com.novavpn.app.ui.screens

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.os.Build
import android.provider.Settings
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.novavpn.app.MainViewModel
import com.novavpn.app.data.PrivateDns
import com.novavpn.app.ui.components.SettingsGlyph
import com.novavpn.app.ui.components.SettingsGroup
import com.novavpn.app.ui.components.SettingsHeading
import com.novavpn.app.ui.components.SettingsLinkRow
import com.novavpn.app.ui.components.SettingsNote
import com.novavpn.app.ui.components.SettingsPageHeader
import com.novavpn.app.ui.components.SettingsToggleRow
import com.novavpn.app.ui.theme.Nova

/**
 * NetShield: sends DNS lookups to AdGuard DNS, which refuses to resolve ad, tracker and malware
 * domains. "Block adult content" switches to AdGuard's family servers. Applies by reconnecting.
 */
@Composable
fun NetShieldScreen(vm: MainViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val netShield by vm.netShield.collectAsStateWithLifecycle()
    val blockAdult by vm.blockAdult.collectAsStateWithLifecycle()
    val privateDns = rememberPrivateDnsActive()
    val on = netShield && !privateDns

    Column(
        Modifier
            .fillMaxSize()
            .background(Nova.Black)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)) {
            SettingsPageHeader("NetShield", onBack)
        }
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {

        SettingsNote(
            "Blocks ads, trackers and malicious websites while you are connected, by sending DNS lookups " +
                "to a filtering resolver (AdGuard DNS). Applies right away if you are connected.",
        )

        if (privateDns) {
            SettingsHeading("NetShield is unavailable")
            SettingsNote(
                "Your device is using a private DNS provider, which overrides the DNS this VPN sets. " +
                    "Turn Private DNS off, or set it to Automatic, to use NetShield.",
            )
            SettingsGroup {
                SettingsLinkRow(
                    SettingsGlyph.Wifi, "Network settings",
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    },
                    divider = false,
                )
            }
        }

        SettingsGroup {
            SettingsToggleRow(
                SettingsGlyph.Shield, "NetShield", on,
                { if (!privateDns) vm.setNetShield(it) },
                divider = on,
            )
            if (on) {
                SettingsToggleRow(
                    SettingsGlyph.Alert, "Block adult content", blockAdult, { vm.setBlockAdult(it) },
                    subtitle = "Also blocks adult websites",
                    divider = false,
                )
            }
        }

        if (on) {
            SettingsNote(
                "NetShield works on domain names, so it can't block ads served from the same domain as the content, " +
                    "and apps that use their own encrypted DNS bypass it. While it is on it replaces the DNS server set in Advanced settings.",
            )
        }
        }
    }
}

/** True while Android's Private DNS is in strict mode (a provider hostname is set). Updates live. */
@Composable
private fun rememberPrivateDnsActive(): Boolean {
    val ctx = LocalContext.current
    var active by remember { mutableStateOf(PrivateDns.isStrictActive(ctx)) }
    DisposableEffect(ctx) {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (Build.VERSION.SDK_INT < 28 || cm == null) return@DisposableEffect onDispose { }
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                active = PrivateDns.isStrict(linkProperties)
            }

            override fun onLost(network: Network) {
                active = PrivateDns.isStrictActive(ctx)
            }
        }
        runCatching { cm.registerDefaultNetworkCallback(cb) }
        onDispose { runCatching { cm.unregisterNetworkCallback(cb) } }
    }
    return active
}
