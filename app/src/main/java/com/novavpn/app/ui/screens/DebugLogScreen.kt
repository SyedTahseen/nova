package com.novavpn.app.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.novavpn.app.MainViewModel
import com.novavpn.app.core.XrayCore
import com.novavpn.app.data.AppLog
import com.novavpn.app.data.AppSettings
import com.novavpn.app.data.Support
import com.novavpn.app.ui.components.LocalNovaToaster
import com.novavpn.app.ui.components.NovaBackButton
import com.novavpn.app.ui.components.NovaButton
import com.novavpn.app.ui.components.NovaButtonKind
import com.novavpn.app.ui.components.NovaEmptyText
import com.novavpn.app.ui.components.NovaHeader
import com.novavpn.app.ui.components.NovaIconPill
import com.novavpn.app.ui.components.NovaNote
import com.novavpn.app.ui.components.NovaScreen
import com.novavpn.app.ui.components.NovaScreenTitle
import com.novavpn.app.ui.components.SettingsGlyph
import com.novavpn.app.ui.components.SettingsGroup
import com.novavpn.app.ui.components.SettingsToggleRow
import com.novavpn.app.ui.components.ShareIcon
import com.novavpn.app.ui.components.chipSurface
import com.novavpn.app.ui.theme.Nova
import com.novavpn.app.ui.theme.NovaLayout
import com.novavpn.app.ui.theme.NovaShapes
import com.novavpn.app.ui.theme.NovaSpace
import com.novavpn.app.ui.theme.NovaType
import com.novavpn.app.vpn.RootProxy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.withContext

private const val REFRESH_MS = 2000L
private const val EVENTS_HEADER = "--- App events ---"
private const val PREVIOUS_HEADER = "--- Core log, previous connect attempt ---"
private const val CORE_HEADER = "--- Core log, current attempt ---"
private const val ROOT_HEADER = "--- Root helper ---"
private const val ANDROID_HEADER = "--- Android warnings and errors ---"

/** Last lines of a core log file, or a placeholder. */
private fun coreLines(file: java.io.File, empty: String): List<String> = runCatching {
    file.readLines().filter { it.isNotBlank() }.takeLast(100).map { it.take(400) }
}.getOrDefault(emptyList()).ifEmpty { listOf(empty) }

/**
 * Everything the screen shows and shares, oldest first: app events, both core logs, the root helper's logs and
 * Android's warnings for this app. Server hosts, UUIDs and public IP addresses are hidden by [AppLog.sanitize].
 */
private suspend fun readLogs(ctx: Context): List<String> = withContext(Dispatchers.IO) {
    val events = AppLog.tail(ctx).ifEmpty { listOf("No events yet.") }
    val previous = coreLines(XrayCore.previousLogFile(ctx), "No earlier attempt.")
    val core = coreLines(XrayCore.logFile(ctx), "No core output.")
    val root = RootProxy.helperLogs(ctx)
    val system = runCatching {
        val p = ProcessBuilder("logcat", "-d", "-t", "300", "-v", "time", "*:W", "GoLog:I").redirectErrorStream(true).start()
        val text = p.inputStream.bufferedReader().use { it.readText() }
        p.destroy()
        text.trim().ifEmpty { "No warnings." }.lines()
    }.getOrElse { listOf("Couldn't read the system log: ${it.message}") }
    val all = listOf(EVENTS_HEADER) + events +
        "" + PREVIOUS_HEADER + previous +
        "" + CORE_HEADER + core +
        (if (root.isNotEmpty()) listOf("", ROOT_HEADER) + root else emptyList()) +
        "" + ANDROID_HEADER + system
    all.map { AppLog.sanitize(ctx, it) }
}

/** Debug logs: a live, auto-scrolling view of what the app and the core have been doing, with share and clear. */
@Composable
fun DebugLogScreen(vm: MainViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val toaster = LocalNovaToaster.current
    var lines by remember { mutableStateOf<List<String>?>(null) }
    var refresh by remember { mutableStateOf(0) }
    LaunchedEffect(refresh) {
        while (true) { lines = readLogs(ctx); delay(REFRESH_MS) }
    }

    // Stay glued to the newest line, unless the person scrolled up to read.
    val listState = rememberLazyListState()
    var pinned by remember { mutableStateOf(true) }
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.filter { !it }.collect { pinned = !listState.canScrollForward }
    }
    LaunchedEffect(lines) {
        val l = lines ?: return@LaunchedEffect
        if (pinned && l.isNotEmpty()) listState.scrollToItem(l.lastIndex)
    }

    NovaScreen {
        NovaHeader(arrangement = Arrangement.Start) {
            NovaBackButton(onBack)
            NovaScreenTitle("Debug logs", Modifier.weight(1f))
            NovaIconPill(
                onClick = {
                    lines?.let {
                        val link = vm.region(vm.selectedId.value)?.link
                        if (!shareLogs(ctx, Support.diagnostics(ctx, link), it)) toaster.show("Couldn't share logs")
                    }
                },
                label = "Share logs",
            ) { ShareIcon(Nova.White, it) }
        }

        var verbose by remember { mutableStateOf(AppSettings.verboseCoreLog(ctx)) }
        Column(Modifier.padding(horizontal = NovaLayout.ScreenPadding, vertical = NovaLayout.ContentTop)) {
            SettingsGroup {
                SettingsToggleRow(
                    SettingsGlyph.Doc, "Detailed core log", verbose,
                    { verbose = it; AppSettings.setVerboseCoreLog(ctx, it); AppLog.i(ctx, "settings", "detailed core log: $it") },
                    subtitle = "Records every connection the core makes, so it can show site names. Applies on the next connect.",
                    divider = false,
                )
            }
        }

        val shown = lines
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = NovaLayout.ScreenPadding)
                .chipSurface(NovaShapes.Card),
        ) {
            if (shown == null) {
                NovaEmptyText("Loading…")
            } else {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    state = listState,
                    contentPadding = PaddingValues(NovaSpace.L),
                ) {
                    itemsIndexed(shown) { _, line ->
                        Text(line, style = NovaType.Mono, color = lineColor(line))
                    }
                }
            }
        }

        Column(
            Modifier.padding(horizontal = NovaLayout.ScreenPadding).padding(bottom = NovaLayout.ContentBottom),
            verticalArrangement = Arrangement.spacedBy(NovaSpace.S),
        ) {
            NovaNote("Server addresses, IDs and public IPs are hidden. Look through the logs before you share them anyway.")
            NovaButton(
                "Clear logs",
                onClick = { AppLog.clear(ctx); refresh++; toaster.show("Logs cleared") },
                kind = NovaButtonKind.Secondary,
            )
        }
    }
}

/** Section headers and placeholders are muted, errors and failures red, warnings orange, the rest normal text. */
@Composable
private fun lineColor(line: String): Color = when {
    line.startsWith("---") || line.startsWith("No ") -> Nova.TextMuted
    " E/" in line || "failed" in line || "error" in line.lowercase() -> Nova.Red
    " W/" in line || "warning" in line.lowercase() -> Nova.Orange
    else -> Nova.White
}

private fun shareLogs(ctx: Context, info: String, lines: List<String>): Boolean {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, "Nova VPN logs")
        .putExtra(Intent.EXTRA_TEXT, AppLog.sanitize(ctx, info) + "\n\n" + lines.joinToString("\n"))
    return runCatching {
        ctx.startActivity(Intent.createChooser(send, "Share logs").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess
}
