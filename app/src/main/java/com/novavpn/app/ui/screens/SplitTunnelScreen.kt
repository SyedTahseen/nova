package com.novavpn.app.ui.screens

import android.content.Intent
import android.content.pm.PackageManager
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.novavpn.app.data.SplitTunnel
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
import com.novavpn.app.ui.theme.NovaSpace
import com.novavpn.app.ui.theme.NovaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class AppEntry(val pkg: String, val label: String)

/** Choose which apps use the VPN. The choice is saved at once and used the next time the tunnel starts. */
@Composable
fun SplitTunnelScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var mode by remember { mutableStateOf(SplitTunnel.mode(context)) }
    var selected by remember { mutableStateOf(SplitTunnel.apps(context) - context.packageName) }
    var query by remember { mutableStateOf("") }
    var apps by remember { mutableStateOf<List<AppEntry>?>(null) }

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

    val active = mode != SplitTunnel.Mode.All
    val shown = remember(apps, query, selected) {
        val q = query.trim().lowercase()
        // Chosen apps first, so the list shows what is already picked.
        (apps ?: emptyList())
            .filter { q.isEmpty() || it.label.lowercase().contains(q) || it.pkg.lowercase().contains(q) }
            .sortedByDescending { it.pkg in selected }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Nova.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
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

        NovaChipRow(
            options = SplitTunnel.Mode.values().map { it.label },
            selected = mode.label,
        ) { label ->
            mode = SplitTunnel.Mode.values().first { it.label == label }
            SplitTunnel.setMode(context, mode)
        }

        Text(
            when (mode) {
                SplitTunnel.Mode.All -> "Every app uses the VPN."
                SplitTunnel.Mode.Only -> "Only the apps you tick use the VPN. If none are ticked, every app does."
                SplitTunnel.Mode.Except -> "The apps you tick bypass the VPN."
            } + if (active) " Applies the next time you connect." else "",
            color = Nova.TextMuted,
            style = NovaType.Caption,
            modifier = Modifier.padding(horizontal = NovaSpace.Xs),
        )

        if (active) {
            NovaTextField(query, { query = it }, "Search apps", singleLine = true, keyboardType = KeyboardType.Text)
            Text(
                "${selected.size} selected",
                color = Nova.TextMuted,
                style = NovaType.Caption,
                modifier = Modifier.padding(horizontal = NovaSpace.Xs),
            )
        }

        Box(Modifier.weight(1f).fillMaxWidth().alpha(if (active) 1f else 0.4f)) {
            when {
                apps == null -> Text("Loading apps…", color = Nova.TextMuted, style = NovaType.Secondary)
                shown.isEmpty() -> Text("No apps found", color = Nova.TextMuted, style = NovaType.Secondary)
                else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(shown, key = { it.pkg }) { app ->
                        AppRow(app, app.pkg in selected, active) {
                            selected = if (app.pkg in selected) selected - app.pkg else selected + app.pkg
                            SplitTunnel.setApps(context, selected)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppRow(app: AppEntry, checked: Boolean, enabled: Boolean, onToggle: () -> Unit) {
    val context = LocalContext.current
    val icon by produceState<ImageBitmap?>(null, app.pkg) {
        value = withContext(Dispatchers.IO) {
            runCatching { context.packageManager.getApplicationIcon(app.pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull()
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .pressable(NovaShapes.Pill, Press.Card, enabled = enabled, onClick = onToggle)
            .chipSurface(NovaShapes.Pill, selected = checked && enabled)
            .padding(horizontal = NovaSpace.M, vertical = NovaSpace.M),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp))) {
            icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(40.dp)) }
        }
        Column(Modifier.weight(1f).padding(horizontal = NovaSpace.M)) {
            Text(app.label, color = Nova.White, style = NovaType.BodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(app.pkg, color = Nova.TextMuted, style = NovaType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(
            Modifier
                .size(24.dp)
                .clip(RoundedCornerShape(8.dp))
                .then(
                    if (checked) Modifier.background(Nova.Lime)
                    else Modifier.border(1.5.dp, Nova.BarOff, RoundedCornerShape(8.dp)),
                ),
            contentAlignment = Alignment.Center,
        ) { if (checked) CheckIcon(Nova.OnLime, Modifier.size(16.dp)) }
    }
}
