package com.novavpn.app.ui.screens

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.novavpn.app.MainViewModel
import com.novavpn.app.data.AppSettings
import com.novavpn.app.data.AppNotifications
import com.novavpn.app.data.SplitTunnel
import com.novavpn.app.data.Support
import com.novavpn.app.ui.components.AccentPicker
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
import com.novavpn.app.widget.NovaWidget

/**
 * Settings. Everything here is real except Language, which is a placeholder for now: its value is
 * remembered while the screen is open but not yet used. Network options (DNS, LAN, IPv6, MTU) live
 * on the Advanced settings page.
 */
@Composable
fun SettingsScreen(
    vm: MainViewModel,
    onOpenSplitTunnel: () -> Unit,
    onOpenAdvanced: () -> Unit,
    onOpenNetShield: () -> Unit,
) {
    val context = LocalContext.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull() ?: "1.0"
    }
    val theme by vm.theme.collectAsStateWithLifecycle()
    val accent by vm.accent.collectAsStateWithLifecycle()
    val autoConnect by vm.autoConnect.collectAsStateWithLifecycle()
    val killSwitch by vm.killSwitch.collectAsStateWithLifecycle()
    val autoReconnect by vm.autoReconnect.collectAsStateWithLifecycle()
    val netShield by vm.netShield.collectAsStateWithLifecycle()
    val blockAdult by vm.blockAdult.collectAsStateWithLifecycle()
    val autoUpdateSubs by vm.autoUpdateSubs.collectAsStateWithLifecycle()

    // Notifications and the widget are controlled outside the app, so re-read them when we come back.
    var notifOn by remember { mutableStateOf(AppNotifications.enabled(context)) }
    var widgetCount by remember { mutableStateOf(NovaWidget.count(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notifOn = AppNotifications.enabled(context)
                widgetCount = NovaWidget.count(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notifOn = AppNotifications.enabled(context)
    }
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

    // Same rhythm as the Regions screen: a fixed title row (12 above, 4 below), then a list that starts
    // 8 below it, 10 between blocks, 16 at the sides and 24 at the bottom.
    Column(
        Modifier
            .fillMaxSize()
            .background(Nova.Black)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Header: title only (Back is the system back gesture). As tall as the pill row on other screens.
        Box(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text("Settings", color = Nova.White, style = NovaType.ScreenTitle)
        }

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {

        SettingsHeading("Appearance")
        AppearancePicker(theme) { vm.setTheme(it) }

        SettingsHeading("Accent color")
        AccentPicker(accent) { vm.setAccent(it) }

        SettingsHeading("Features")
        SettingsGroup {
            SettingsLinkRow(
                SettingsGlyph.Shield, "NetShield",
                onClick = onOpenNetShield,
                value = if (!netShield) "Off" else if (blockAdult) "Ads and adult" else "On",
                subtitle = "Block ads, trackers and malware",
            )
            SettingsLinkRow(
                SettingsGlyph.Split, "Split tunneling",
                onClick = onOpenSplitTunnel,
                value = SplitTunnel.summary(context),
                divider = false,
            )
        }

        SettingsHeading("Connection")
        SettingsGroup {
            SettingsToggleRow(
                SettingsGlyph.Bolt, "Auto-connect", autoConnect, { vm.setAutoConnect(it) },
                subtitle = "Connect when the app opens",
            )
            SettingsToggleRow(
                SettingsGlyph.Lock, "Kill switch", killSwitch,
                { on -> vm.setKillSwitch(on); if (on) killSwitchInfo = true },
                subtitle = "Block traffic if the VPN drops",
            )
            SettingsToggleRow(
                SettingsGlyph.Wifi, "Reconnect automatically", autoReconnect, { vm.setAutoReconnect(it) },
                subtitle = "Retry when the connection drops or the network changes",
            )
            SettingsLinkRow(
                SettingsGlyph.Sliders, "Advanced settings",
                onClick = onOpenAdvanced,
                subtitle = "DNS, LAN access, IPv6 and MTU",
                divider = false,
            )
        }

        SettingsHeading("App settings")
        SettingsGroup {
            SettingsLinkRow(
                SettingsGlyph.Bell, "Notifications",
                onClick = {
                    if (!notifOn && Build.VERSION.SDK_INT >= 33 && !AppSettings.notifAsked(context)) {
                        AppSettings.setNotifAsked(context)
                        notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        AppNotifications.openSettings(context)
                    }
                },
                value = if (notifOn) "On" else "Off",
                subtitle = "Connection status and a Disconnect button",
            )
            SettingsToggleRow(
                SettingsGlyph.Data, "Update subscriptions on launch", autoUpdateSubs, { vm.setAutoUpdateSubs(it) },
                subtitle = "Refresh subscriptions when they are due as the app starts",
            )
            SettingsLinkRow(
                SettingsGlyph.Apps, "Widget",
                onClick = {
                    if (!NovaWidget.requestPin(context)) {
                        Toast.makeText(
                            context,
                            "Press and hold your home screen, then pick Nova VPN from Widgets",
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                },
                value = if (widgetCount > 0) "Added" else "Add",
                subtitle = "Connect from your home screen",
            )
            Choice(SettingsGlyph.Text, "Language", listOf("English", "Русский", "فارسی", "中文"), "English", divider = false)
        }

        SettingsHeading("Support")
        SettingsGroup {
            SettingsLinkRow(
                SettingsGlyph.Chat, "Contact support",
                onClick = { Support.contact(context) },
            )
            SettingsLinkRow(
                SettingsGlyph.Alert, "Report an issue",
                onClick = { Support.reportIssue(context, vm.region(vm.selectedId.value)?.link) },
                divider = false,
            )
        }

        // Footer: version and licenses
        Column(
            Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text("App version: $version", color = Nova.TextMuted, style = NovaType.Caption)
            Text(
                "Third party licenses",
                color = Nova.LimeInk,
                style = NovaType.Caption,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { licenses = true }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
        }
    }
}

// --- placeholder row: remembers its value while the screen is open, does nothing else yet ----------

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
                        Text(l.name, color = Nova.White, style = NovaType.BodyStrong)
                        Text(l.license, color = Nova.LimeInk, style = NovaType.Caption)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Close", color = Nova.White) } },
        dismissButton = {},
    )
}
