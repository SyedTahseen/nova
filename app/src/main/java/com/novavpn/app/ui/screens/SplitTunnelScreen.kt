package com.novavpn.app.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.novavpn.app.data.SettingsStore
import com.novavpn.app.data.SplitMode
import com.novavpn.app.ui.Press
import com.novavpn.app.ui.components.CheckIcon
import com.novavpn.app.ui.components.ChevronIcon
import com.novavpn.app.ui.components.NovaChipRow
import com.novavpn.app.ui.components.NovaIconPill
import com.novavpn.app.ui.components.NovaTextField
import com.novavpn.app.ui.components.chipSurface
import com.novavpn.app.ui.pressable
import com.novavpn.app.ui.theme.Nova
import com.novavpn.app.ui.theme.NovaShapes
import com.novavpn.app.ui.theme.NovaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class AppEntry(val pkg: String, val label: String)

private val MODES = listOf(
    SplitMode.Off to "Off",
    SplitMode.Exclude to "Bypass VPN",
    SplitMode.Only to "Only VPN",
)

/** Installed apps that have a launcher icon, A to Z, without Nova itself. */
private fun loadApps(context: Context): List<AppEntry> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(intent, 0)
        .map { AppEntry(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
        .filter { it.pkg != context.packageName }
        .distinctBy { it.pkg }
        .sortedBy { it.label.lowercase() }
}

@Composable
fun SplitTunnelScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val settings by SettingsStore.state.collectAsStateWithLifecycle()
    var apps by remember { mutableStateOf<List<AppEntry>?>(null) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { apps = withContext(Dispatchers.IO) { loadApps(context) } }

    val mode = settings.splitMode
    val q = query.trim().lowercase()
    val shown = apps?.filter { q.isEmpty() || it.label.lowercase().contains(q) || it.pkg.lowercase().contains(q) }

    Column(
        Modifier
            .fillMaxSize()
            .background(Nova.Black)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NovaIconPill(onClick = onBack, label = "Back", width = 64.dp) {
                ChevronIcon(Nova.White, Modifier.size(22.dp), left = true)
            }
            Text(
                "Split tunneling",
                color = Nova.White,
                style = NovaType.ScreenTitle,
                modifier = Modifier.padding(start = 16.dp),
            )
        }

        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    NovaChipRow(
                        options = MODES.map { it.second },
                        selected = MODES.first { it.first == mode }.second,
                        onSelect = { label ->
                            val m = MODES.first { it.second == label }.first
                            SettingsStore.update { it.copy(splitMode = m) }
                        },
                    )
                    Text(
                        when (mode) {
                            SplitMode.Off -> "All apps use the VPN."
                            SplitMode.Exclude -> "Selected apps connect directly, without the VPN. Everything else uses it."
                            SplitMode.Only -> "Only the selected apps use the VPN. Everything else connects directly."
                        },
                        color = Nova.TextMuted,
                        style = NovaType.Caption,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    if (mode == SplitMode.Only && settings.splitApps.isEmpty()) {
                        Text(
                            "Select at least one app, otherwise every app uses the VPN.",
                            color = Nova.Orange,
                            style = NovaType.Caption,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                    Text(
                        "Changes apply to the current connection when you leave this screen.",
                        color = Nova.TextMuted,
                        style = NovaType.Caption,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    if (mode != SplitMode.Off) {
                        NovaTextField(
                            value = query,
                            onChange = { query = it },
                            placeholder = "Search apps",
                            singleLine = true,
                            keyboardType = KeyboardType.Text,
                        )
                    }
                }
            }

            if (mode != SplitMode.Off) {
                when {
                    shown == null -> item {
                        Text("Loading apps…", color = Nova.TextMuted, style = NovaType.Secondary, modifier = Modifier.padding(8.dp))
                    }
                    shown.isEmpty() -> item {
                        Text("No apps found", color = Nova.TextMuted, style = NovaType.Secondary, modifier = Modifier.padding(8.dp))
                    }
                    else -> items(shown, key = { it.pkg }) { app ->
                        val checked = app.pkg in settings.splitApps
                        AppRow(app, checked) {
                            SettingsStore.update {
                                it.copy(splitApps = if (checked) it.splitApps - app.pkg else it.splitApps + app.pkg)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppRow(app: AppEntry, checked: Boolean, onToggle: () -> Unit) {
    val shape = NovaShapes.Pill
    val context = LocalContext.current
    val icon by produceState<ImageBitmap?>(null, app.pkg) {
        value = withContext(Dispatchers.IO) {
            runCatching { context.packageManager.getApplicationIcon(app.pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull()
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .pressable(shape, Press.Pill, onClick = onToggle)
            .chipSurface(shape, selected = checked)
            .padding(start = 14.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(36.dp).clip(NovaShapes.Control).background(Nova.CardRaised)) {
            icon?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize()) }
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(app.label, color = if (checked) Nova.Lime else Nova.White, style = NovaType.BodyStrong, maxLines = 1)
            Text(app.pkg, color = Nova.TextMuted, style = NovaType.Small, maxLines = 1)
        }
        if (checked) CheckIcon(Nova.Lime, Modifier.size(20.dp))
    }
}
