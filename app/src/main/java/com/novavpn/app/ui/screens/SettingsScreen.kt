package com.novavpn.app.ui.screens

import com.novavpn.app.ui.components.NovaDialogText
import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import com.novavpn.app.ui.theme.NovaSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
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
import com.novavpn.app.MainViewModel
import com.novavpn.app.data.AppSettings
import com.novavpn.app.data.AppNotifications
import com.novavpn.app.data.SplitTunnel
import com.novavpn.app.data.Support
import com.novavpn.app.ui.components.AccentPicker
import com.novavpn.app.ui.components.AppearancePicker
import com.novavpn.app.ui.components.LocalNovaToaster
import com.novavpn.app.ui.components.SettingsChoiceRow
import com.novavpn.app.ui.components.SettingsGlyph
import com.novavpn.app.ui.components.SettingsGroup
import com.novavpn.app.ui.components.SectionLabel
import com.novavpn.app.ui.components.SettingsLinkRow
import com.novavpn.app.ui.components.NovaDialog
import com.novavpn.app.ui.components.SettingsToggleRow
import com.novavpn.app.ui.Press
import com.novavpn.app.ui.pressable
import com.novavpn.app.ui.components.NovaHeader
import com.novavpn.app.ui.components.NovaScreen
import com.novavpn.app.ui.components.NovaScreenTitle
import com.novavpn.app.ui.components.NovaScrollColumn
import com.novavpn.app.ui.components.NovaTextButton
import com.novavpn.app.ui.components.NovaTone
import com.novavpn.app.ui.theme.Nova
import com.novavpn.app.ui.theme.NovaShapes
import com.novavpn.app.ui.theme.NovaSpace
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
    onOpenLogs: () -> Unit,
) {
    val context = LocalContext.current
    val toaster = LocalNovaToaster.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull() ?: "1.0"
    }
    val theme by vm.theme.collectAsStateWithLifecycle()
    val accent by vm.accent.collectAsStateWithLifecycle()
    val autoConnect by vm.autoConnect.collectAsStateWithLifecycle()
    val killSwitch by vm.killSwitch.collectAsStateWithLifecycle()
    val rootMode by vm.rootMode.collectAsStateWithLifecycle()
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

    if (killSwitchInfo) {
        NovaDialog(
            title = "Kill switch is on",
            onDismissRequest = { killSwitchInfo = false },
            text = {
                NovaDialogText(
                    "If the connection drops while Nova is running, all traffic is blocked until it reconnects, so nothing leaks. " +
                        "It can't protect you when the app is stopped or the phone restarts. For that, turn on Always-on VPN " +
                        "and Block connections without VPN for Nova in Android's VPN settings.",
                )
            },
            confirmButton = {
                NovaTextButton("VPN settings", onClick = {
                    killSwitchInfo = false
                    runCatching { context.startActivity(Intent(Settings.ACTION_VPN_SETTINGS)) }
                })
            },
            dismissButton = { NovaTextButton("Got it", onClick = { killSwitchInfo = false }, tone = NovaTone.Neutral) },
        )
    }

    NovaScreen {
        // Title only (Back is the system back gesture).
        NovaHeader { NovaScreenTitle("Settings") }

        NovaScrollColumn {

        SectionLabel("Appearance")
        AppearancePicker(theme) { vm.setTheme(it) }

        SectionLabel("Accent color")
        AccentPicker(accent) { vm.setAccent(it) }

        SectionLabel("Features")
        SettingsGroup {
            SettingsLinkRow(
                SettingsGlyph.Shield, "NetShield",
                onClick = onOpenNetShield,
                value = if (!netShield) "Off" else if (blockAdult) "Ads and adult" else "On",
                subtitle = "Block ads, trackers and malicious sites",
            )
            SettingsLinkRow(
                SettingsGlyph.Split, "Split tunneling",
                onClick = onOpenSplitTunnel,
                value = SplitTunnel.summary(context),
                divider = false,
            )
        }

        SectionLabel("Connection")
        SettingsGroup {
            SettingsToggleRow(
                SettingsGlyph.Terminal, "Root mode", rootMode,
                { on -> vm.setRootMode(on) { error -> if (error != null) toaster.show(error, long = true) } },
                subtitle = if (rootMode) "Traffic is routed with root, no VPN icon" else "Use root instead of Android's VPN service",
            )
            SettingsToggleRow(
                SettingsGlyph.Bolt, "Auto-connect", autoConnect, { vm.setAutoConnect(it) },
                subtitle = "Connect when the app opens",
            )
            SettingsToggleRow(
                SettingsGlyph.Lock, "Kill switch", killSwitch,
                { on -> vm.setKillSwitch(on); if (on && !rootMode) killSwitchInfo = true },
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

        SectionLabel("App settings")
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
                subtitle = "Connection status and alerts",
            )
            SettingsToggleRow(
                SettingsGlyph.Data, "Update subscriptions", autoUpdateSubs, { vm.setAutoUpdateSubs(it) },
                subtitle = "Refresh server lists when the app opens",
            )
            SettingsLinkRow(
                SettingsGlyph.Apps, "Widget",
                onClick = {
                    if (!NovaWidget.requestPin(context)) {
                        toaster.show("Press and hold your home screen, then pick Nova VPN from Widgets", long = true)
                    }
                },
                value = if (widgetCount > 0) "Added" else "Add",
                subtitle = "Connect from your home screen",
            )
            Choice(SettingsGlyph.Text, "Language", listOf("English", "Русский", "فارسی", "中文"), "English", divider = false)
        }

        SectionLabel("Support")
        SettingsGroup {
            SettingsLinkRow(
                SettingsGlyph.Chat, "Contact support",
                onClick = { Support.contact(context) },
            )
            SettingsLinkRow(
                SettingsGlyph.Alert, "Report an issue",
                onClick = { Support.reportIssue(context, vm.region(vm.selectedId.value)?.link) },
            )
            SettingsLinkRow(
                SettingsGlyph.Terminal, "Debug logs",
                onClick = onOpenLogs,
                subtitle = "Connection and root mode details",
                divider = false,
            )
        }

        // Footer: version and licenses
        Column(
            Modifier.fillMaxWidth().padding(top = NovaSpace.L, bottom = NovaSpace.S),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(NovaSpace.Xxs),
        ) {
            Text("App version: $version", color = Nova.TextMuted, style = NovaType.Caption)
            Box(
                Modifier
                    .heightIn(min = NovaSize.Control)
                    .pressable(NovaShapes.Small, Press.None) {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(LICENSES_URL))) }
                    }
                    .padding(horizontal = NovaSpace.M),
                contentAlignment = Alignment.Center,
            ) {
                Text("Third party licenses", color = Nova.LimeInk, style = NovaType.Caption)
            }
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

/** Page that lists the third party licenses. Change this if the page lives somewhere else. */
private const val LICENSES_URL = "https://novavpn.app/licenses"
