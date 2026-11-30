package com.novavpn.app.ui.screens

import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.novavpn.app.MainViewModel
import com.novavpn.app.data.SplitTunnel
import com.novavpn.app.ui.Press
import com.novavpn.app.ui.components.CheckIcon
import com.novavpn.app.ui.components.ChevronIcon
import com.novavpn.app.ui.components.CloseIcon
import com.novavpn.app.ui.components.NovaChipRow
import com.novavpn.app.ui.components.NovaIconPill
import com.novavpn.app.ui.components.NovaTextField
import com.novavpn.app.ui.components.PlusIcon
import com.novavpn.app.ui.components.SectionHeader
import com.novavpn.app.ui.components.SettingsGlyph
import com.novavpn.app.ui.components.NovaBackButton
import com.novavpn.app.ui.components.SettingsGroup
import com.novavpn.app.ui.components.SettingsHeading
import com.novavpn.app.ui.components.SettingsLinkRow
import com.novavpn.app.ui.components.SettingsToggleRow
import com.novavpn.app.ui.components.chipSurface
import com.novavpn.app.ui.pressable
import androidx.compose.foundation.layout.PaddingValues
import com.novavpn.app.ui.components.NovaPageHeader
import com.novavpn.app.ui.components.NovaScreen
import com.novavpn.app.ui.theme.Nova
import com.novavpn.app.ui.theme.NovaIconSize
import com.novavpn.app.ui.theme.NovaLayout
import com.novavpn.app.ui.theme.NovaSize
import com.novavpn.app.ui.theme.NovaStroke
import com.novavpn.app.ui.theme.NovaShapes
import com.novavpn.app.ui.theme.NovaSpace
import com.novavpn.app.ui.theme.NovaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class AppEntry(val pkg: String, val label: String)

private enum class SplitPage { Main, Apps, Ips }

/**
 * Split tunneling: an on/off switch, an Include / Exclude mode, and for each mode a list of apps and
 * a list of IP addresses. Every change is saved at once; the tunnel is rebuilt once, when the screen
 * is left, if anything changed.
 */
@Composable
fun SplitTunnelScreen(vm: MainViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    var page by rememberSaveable { mutableStateOf(SplitPage.Main) }
    var enabled by remember { mutableStateOf(SplitTunnel.enabled(context)) }
    var including by remember { mutableStateOf(SplitTunnel.including(context)) }
    var excApps by remember { mutableStateOf(SplitTunnel.apps(context, false) - context.packageName) }
    var incApps by remember { mutableStateOf(SplitTunnel.apps(context, true) - context.packageName) }
    var excIps by remember { mutableStateOf(SplitTunnel.ips(context, false)) }
    var incIps by remember { mutableStateOf(SplitTunnel.ips(context, true)) }
    var changed by remember { mutableStateOf(false) }

    val reconnect by rememberUpdatedState { vm.reapplyTunnel() }
    DisposableEffect(Unit) { onDispose { if (changed) reconnect() } }

    BackHandler(enabled = page != SplitPage.Main) { page = SplitPage.Main }

    val word = if (including) "Included" else "Excluded"
    NovaScreen {
        NovaPageHeader(
            when (page) {
                SplitPage.Main -> "Split tunneling"
                SplitPage.Apps -> "$word apps"
                SplitPage.Ips -> "$word IP addresses"
            },
            onBack = { if (page == SplitPage.Main) onBack() else page = SplitPage.Main },
        )

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(start = NovaLayout.ScreenPadding, end = NovaLayout.ScreenPadding, top = NovaLayout.ContentTop),
            verticalArrangement = Arrangement.spacedBy(NovaLayout.BlockGap),
        ) {
            when (page) {
                SplitPage.Main -> MainPage(
                    enabled = enabled,
                    including = including,
                    appNames = (if (including) incApps else excApps),
                    ips = if (including) incIps else excIps,
                    onEnabled = { enabled = it; SplitTunnel.setEnabled(context, it); changed = true },
                    onMode = { inc -> including = inc; SplitTunnel.setIncluding(context, inc); changed = true },
                    onApps = { page = SplitPage.Apps },
                    onIps = { page = SplitPage.Ips },
                )

                SplitPage.Apps -> AppsPage(
                    selected = if (including) incApps else excApps,
                    note = if (including) "Only these apps use the VPN." else "These apps bypass the VPN.",
                    title = "$word apps",
                ) { next ->
                    if (including) incApps = next else excApps = next
                    SplitTunnel.setApps(context, including, next)
                    changed = true
                }

                SplitPage.Ips -> IpsPage(
                    title = "$word IP addresses",
                    ips = if (including) incIps else excIps,
                ) { next ->
                    if (including) incIps = next else excIps = next
                    SplitTunnel.setIps(context, including, next)
                    changed = true
                }
            }
        }
    }
}

// --- main page ------------------------------------------------------------------------------------

@Composable
private fun MainPage(
    enabled: Boolean,
    including: Boolean,
    appNames: Set<String>,
    ips: List<String>,
    onEnabled: (Boolean) -> Unit,
    onMode: (Boolean) -> Unit,
    onApps: () -> Unit,
    onIps: () -> Unit,
) {
    val context = LocalContext.current
    val word = if (including) "Included" else "Excluded"
    val names = remember(appNames) {
        val pm = context.packageManager
        appNames.map { pkg -> runCatching { pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString() }.getOrDefault(pkg) }
            .sortedBy { it.lowercase() }
    }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = NovaLayout.ContentBottom),
        verticalArrangement = Arrangement.spacedBy(NovaLayout.BlockGap),
    ) {
        Text(
            "Choose which apps and IP addresses use the VPN.",
            color = Nova.TextMuted,
            style = NovaType.Caption,
            modifier = Modifier.padding(horizontal = NovaLayout.LabelInset),
        )
        SettingsGroup {
            SettingsToggleRow(SettingsGlyph.Split, "Split tunneling", enabled, onEnabled, divider = false)
        }

        if (enabled) {
            SettingsHeading("Mode")
            NovaChipRow(listOf("Exclude", "Include"), if (including) "Include" else "Exclude") { onMode(it == "Include") }
            Text(
                if (including) "Only the selected apps and IP addresses use the VPN. With nothing selected, everything does."
                else "The selected apps and IP addresses bypass the VPN. Everything else uses it.",
                color = Nova.TextMuted,
                style = NovaType.Caption,
                modifier = Modifier.padding(horizontal = NovaLayout.LabelInset),
            )

            SettingsGroup {
                SettingsLinkRow(SettingsGlyph.Apps, "$word apps", onClick = onApps, value = formatItems(names))
                SettingsLinkRow(SettingsGlyph.Globe, "$word IP addresses", onClick = onIps, value = formatItems(ips), divider = false)
            }
            Text(
                "Applies when you leave this screen." + if (!including) " Excluding IPv6 addresses needs Android 13 or newer." else "",
                color = Nova.TextMuted,
                style = NovaType.Caption,
                modifier = Modifier.padding(horizontal = NovaLayout.LabelInset),
            )
        }
    }
}

private fun formatItems(items: List<String>): String = when (items.size) {
    0 -> "None"
    1 -> items[0]
    2 -> "${items[0]}, ${items[1]}"
    else -> "${items[0]}, ${items[1]} and ${items.size - 2} more"
}

// --- apps ------------------------------------------------------------------------------------------

@Composable
private fun ColumnScope.AppsPage(selected: Set<String>, note: String, title: String, onChange: (Set<String>) -> Unit) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var apps by remember { mutableStateOf<List<AppEntry>?>(null) }
    var showSystem by rememberSaveable { mutableStateOf(false) }
    var system by remember { mutableStateOf<List<AppEntry>?>(null) }

    // Apps with internet access but no launcher icon (system services, background apps); loaded on demand.
    LaunchedEffect(showSystem) {
        if (showSystem && system == null) {
            system = withContext(Dispatchers.IO) {
                val pm = context.packageManager
                pm.getInstalledApplications(0)
                    .filter { info ->
                        info.packageName != context.packageName &&
                            pm.getLaunchIntentForPackage(info.packageName) == null &&
                            pm.checkPermission(android.Manifest.permission.INTERNET, info.packageName) == PackageManager.PERMISSION_GRANTED
                    }
                    .map { AppEntry(it.packageName, runCatching { it.loadLabel(pm).toString() }.getOrDefault(it.packageName)) }
                    .sortedBy { it.label.lowercase() }
            }
        }
    }

    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(launcher, PackageManager.MATCH_ALL)
                .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
                .distinctBy { it.first }
                .filter { it.first != context.packageName }
                .map { AppEntry(it.first, it.second) }
                .sortedBy { it.label.lowercase() }
        }
    }

    val q = query.trim().lowercase()
    fun AppEntry.matches() = q.isEmpty() || label.lowercase().contains(q) || pkg.lowercase().contains(q)
    val list = apps
    // Picked apps that aren't in the launcher list (uninstalled, or without a launcher icon) still show, so they can be removed.
    val chosen = remember(list, system, showSystem, selected, q) {
        val known = list.orEmpty() + (if (showSystem) system.orEmpty() else emptyList())
        val pm = context.packageManager
        val missing = selected.filter { pkg -> known.none { it.pkg == pkg } }.map { pkg ->
            AppEntry(pkg, runCatching { pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString() }.getOrDefault(pkg))
        }
        (known.filter { it.pkg in selected } + missing).filter { it.matches() }.sortedBy { it.label.lowercase() }
    }
    val others = remember(list, selected, q) { list.orEmpty().filter { it.pkg !in selected && it.matches() } }
    val systemOthers = remember(system, showSystem, selected, q) {
        if (showSystem) system.orEmpty().filter { it.pkg !in selected && it.matches() } else emptyList()
    }

    NovaTextField(query, { query = it }, "Search apps", singleLine = true, keyboardType = KeyboardType.Text)
    SettingsGroup {
        SettingsToggleRow(SettingsGlyph.Server, "Show system apps", showSystem, { showSystem = it }, divider = false)
    }
    Box(Modifier.weight(1f).fillMaxWidth()) {
        if (list == null) {
            Text("Loading apps…", color = Nova.TextMuted, style = NovaType.Body)
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(NovaLayout.BlockGap),
                contentPadding = PaddingValues(bottom = NovaLayout.ContentBottom),
            ) {
                item(key = "h_selected") {
                    Column {
                        SectionHeader(title, selected.size)
                        Text(note, color = Nova.TextMuted, style = NovaType.Caption, modifier = Modifier.padding(horizontal = NovaLayout.LabelInset))
                    }
                }
                items(chosen, key = { "s_" + it.pkg }) { app ->
                    AppRow(app, true) { onChange(selected - app.pkg) }
                }
                item(key = "h_others") { SectionHeader("All other apps", others.size) }
                if (others.isEmpty()) {
                    item(key = "none") {
                        Text("No apps found", color = Nova.TextMuted, style = NovaType.Body, modifier = Modifier.padding(NovaLayout.LabelInset))
                    }
                }
                items(others, key = { "o_" + it.pkg }) { app ->
                    AppRow(app, false) { onChange(selected + app.pkg) }
                }
                if (showSystem) {
                    item(key = "h_system") { SectionHeader("System apps", if (system == null) null else systemOthers.size) }
                    if (system == null) {
                        item(key = "system_loading") {
                            Text("Loading system apps…", color = Nova.TextMuted, style = NovaType.Body, modifier = Modifier.padding(NovaLayout.LabelInset))
                        }
                    }
                    items(systemOthers, key = { "y_" + it.pkg }) { app ->
                        AppRow(app, false) { onChange(selected + app.pkg) }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppRow(app: AppEntry, checked: Boolean, onToggle: () -> Unit) {
    val context = LocalContext.current
    val icon by produceState<ImageBitmap?>(null, app.pkg) {
        value = withContext(Dispatchers.IO) {
            runCatching { context.packageManager.getApplicationIcon(app.pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull()
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .pressable(NovaShapes.Pill, Press.Card, onClick = onToggle)
            .chipSurface(NovaShapes.Pill, selected = checked)
            .heightIn(min = NovaSize.Row)
            .padding(horizontal = NovaSpace.L, vertical = NovaSpace.S),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(NovaSize.AppIcon).clip(NovaShapes.Thumb)) {
            icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(NovaSize.AppIcon)) }
        }
        Column(Modifier.weight(1f).padding(horizontal = NovaSpace.M)) {
            Text(app.label, color = Nova.White, style = NovaType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(app.pkg, color = Nova.TextMuted, style = NovaType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(
            Modifier
                .size(NovaSize.Checkbox)
                .clip(NovaShapes.Check)
                .then(
                    if (checked) Modifier.background(Nova.Lime)
                    else Modifier.border(NovaStroke.Emphasis, Nova.BarOff, NovaShapes.Check),
                ),
            contentAlignment = Alignment.Center,
        ) { if (checked) CheckIcon(Nova.OnLime, Modifier.size(NovaIconSize.Sm)) }
    }
}

// --- IP addresses ----------------------------------------------------------------------------------

@Composable
private fun ColumnScope.IpsPage(title: String, ips: List<String>, onChange: (List<String>) -> Unit) {
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    val valid = SplitTunnel.parseIp(text) != null
    val add: () -> Unit = {
        val ip = SplitTunnel.parseIp(text)
        if (ip == null) error = true
        else {
            if (ip !in ips) onChange(ips + ip)
            text = ""
            error = false
        }
    }

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(NovaSpace.S)) {
        NovaTextField(
            text, { text = it; error = false }, "192.0.2.0 or 10.0.0.0/8",
            singleLine = true, keyboardType = KeyboardType.Uri,
            modifier = Modifier.weight(1f), isError = error, onDone = add,
        )
        NovaIconPill(onClick = { if (valid) add() else if (text.isNotEmpty()) error = true }, label = "Add") {
            PlusIcon(if (valid) Nova.White else Nova.IconMuted)
        }
    }
    Text(
        if (error) "Not a valid IPv4 or IPv6 address." else "Enter an IPv4 or IPv6 address, optionally with a prefix like 10.0.0.0/8.",
        color = if (error) Nova.Red else Nova.TextMuted,
        style = NovaType.Caption,
        modifier = Modifier.padding(horizontal = NovaLayout.LabelInset),
    )

    LazyColumn(
        Modifier.weight(1f).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(NovaLayout.BlockGap),
        contentPadding = PaddingValues(bottom = NovaLayout.ContentBottom),
    ) {
        item(key = "h") { SectionHeader(title, ips.size) }
        if (ips.isEmpty()) {
            item(key = "none") {
                Text("No IP addresses added", color = Nova.TextMuted, style = NovaType.Body, modifier = Modifier.padding(NovaLayout.LabelInset))
            }
        }
        items(ips, key = { it }) { ip ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .pressable(NovaShapes.Pill, Press.Card, label = "Remove $ip", onClick = { onChange(ips - ip) })
                    .chipSurface(NovaShapes.Pill)
                    .heightIn(min = NovaSize.Row)
                    .padding(horizontal = NovaSpace.L, vertical = NovaSpace.S),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(ip, color = Nova.White, style = NovaType.Body, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                CloseIcon(Nova.IconMuted, Modifier.size(NovaIconSize.Md))
            }
        }
    }
}
