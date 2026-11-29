package com.novavpn.app.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.novavpn.app.core.XrayCore
import com.novavpn.app.data.SettingsStore
import com.novavpn.app.data.SplitMode
import com.novavpn.app.ui.Press
import com.novavpn.app.ui.components.ChevronIcon
import com.novavpn.app.ui.components.NovaIconPill
import com.novavpn.app.ui.components.NovaSwitch
import com.novavpn.app.ui.components.SectionLabel
import com.novavpn.app.ui.pressable
import com.novavpn.app.ui.theme.Nova
import com.novavpn.app.ui.theme.NovaShapes
import com.novavpn.app.ui.theme.NovaType
import com.novavpn.app.vpn.VpnController

/** Where "Contact support" sends mail. Change this to your real support address. */
private const val SUPPORT_EMAIL = "support@novavpn.app"

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenSplitTunnel: () -> Unit,
    /** A setting that only takes effect on a new tunnel changed; the caller reconnects if a tunnel is up. */
    onReconnect: () -> Unit,
) {
    val context = LocalContext.current
    val settings by SettingsStore.state.collectAsStateWithLifecycle()
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull() ?: "1.0"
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

        SectionLabel("Protection")
        SettingsRow(
            title = "NetShield",
            subtitle = "Block ads, trackers and analytics",
            onClick = {
                SettingsStore.update { it.copy(netShield = !it.netShield) }
                onReconnect()
            },
        ) { NovaSwitch(settings.netShield) }
        SettingsRow(
            title = "Kill switch",
            subtitle = "If the VPN drops, block all traffic until you reconnect",
            onClick = { SettingsStore.update { it.copy(killSwitch = !it.killSwitch) } },
        ) { NovaSwitch(settings.killSwitch) }
        SettingsRow(
            title = "Always-on VPN",
            subtitle = "Android system setting: also blocks traffic when Nova is closed",
            onClick = { openSystemVpnSettings(context) },
        ) { ChevronIcon(Nova.TextMuted, Modifier.size(20.dp)) }

        SectionLabel("Apps")
        SettingsRow(
            title = "Split tunneling",
            subtitle = splitSummary(settings.splitMode, settings.splitApps.size),
            onClick = onOpenSplitTunnel,
        ) { ChevronIcon(Nova.TextMuted, Modifier.size(20.dp)) }

        SectionLabel("Support")
        SettingsRow(
            title = "Contact support",
            subtitle = SUPPORT_EMAIL,
            onClick = { contactSupport(context, version) },
        ) { ChevronIcon(Nova.TextMuted, Modifier.size(20.dp)) }
        SettingsRow(
            title = "Share diagnostics",
            subtitle = "App, device and connection log. No server links.",
            onClick = { shareDiagnostics(context, version) },
        ) { ChevronIcon(Nova.TextMuted, Modifier.size(20.dp)) }

        SectionLabel("About")
        SettingsRow("Nova VPN", "Version $version", onClick = null)
    }
}

private fun splitSummary(mode: SplitMode, count: Int): String = when {
    mode == SplitMode.Off -> "Off"
    count == 0 -> if (mode == SplitMode.Exclude) "Bypass VPN: no apps selected" else "Only VPN: no apps selected"
    mode == SplitMode.Exclude -> "$count ${if (count == 1) "app bypasses" else "apps bypass"} the VPN"
    else -> "Only $count ${if (count == 1) "app uses" else "apps use"} the VPN"
}

@Composable
private fun SettingsRow(
    title: String,
    subtitle: String,
    onClick: (() -> Unit)?,
    trailing: (@Composable () -> Unit)? = null,
) {
    val shape = NovaShapes.Pill
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.pressable(shape, Press.Pill, onClick = onClick) else Modifier.clip(shape))
            .background(Nova.Card)
            .border(1.dp, Nova.CardBorder, shape)
            .padding(start = 20.dp, end = 14.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = Nova.White, style = NovaType.BodyStrong)
            Text(subtitle, color = Nova.TextMuted, style = NovaType.Caption, modifier = Modifier.padding(top = 2.dp))
        }
        trailing?.invoke()
    }
}

// --- actions ---------------------------------------------------------------------------------

private fun deviceInfo(version: String?): String =
    "Nova VPN ${version ?: "?"}\nAndroid ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n${Build.MANUFACTURER} ${Build.MODEL}"

private fun contactSupport(context: Context, version: String?) {
    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
        .putExtra(Intent.EXTRA_EMAIL, arrayOf(SUPPORT_EMAIL))
        .putExtra(Intent.EXTRA_SUBJECT, "Nova VPN support")
        .putExtra(Intent.EXTRA_TEXT, "\n\n---\n${deviceInfo(version)}")
    launch(context, intent, "No email app found")
}

private fun shareDiagnostics(context: Context, version: String?) {
    val vpn = VpnController.state.value
    val s = SettingsStore.state.value
    val text = buildString {
        appendLine(deviceInfo(version))
        appendLine()
        appendLine("Status: ${vpn.status}")
        vpn.error?.let { appendLine("Last error: $it") }
        vpn.warning?.let { appendLine("Warning: $it") }
        appendLine("NetShield: ${s.netShield}, kill switch: ${s.killSwitch}, split tunneling: ${s.splitMode} (${s.splitApps.size} apps)")
        appendLine()
        appendLine("Core log:")
        append(XrayCore.logTail(context, 30) ?: "(empty)")
    }
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, "Nova VPN diagnostics")
        .putExtra(Intent.EXTRA_TEXT, text)
    launch(context, Intent.createChooser(send, "Share diagnostics"), "Nothing to share with")
}

private fun openSystemVpnSettings(context: Context) {
    launch(context, Intent(Settings.ACTION_VPN_SETTINGS), "Can't open system VPN settings")
}

private fun launch(context: Context, intent: Intent, failMessage: String) {
    try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, failMessage, Toast.LENGTH_SHORT).show()
    }
}
