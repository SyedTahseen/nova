package com.novavpn.app.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.novavpn.app.core.XrayCore
import com.novavpn.app.data.AppSettings
import com.novavpn.app.data.DebugLog
import com.novavpn.app.ui.components.LocalNovaToaster
import com.novavpn.app.ui.components.NovaButton
import com.novavpn.app.ui.components.NovaButtonKind
import com.novavpn.app.ui.components.NovaNote
import com.novavpn.app.ui.components.NovaPageHeader
import com.novavpn.app.ui.components.NovaScreen
import com.novavpn.app.ui.theme.Nova
import com.novavpn.app.ui.theme.NovaLayout
import com.novavpn.app.ui.theme.NovaShapes
import com.novavpn.app.ui.theme.NovaSpace
import com.novavpn.app.ui.theme.NovaStroke
import com.novavpn.app.ui.theme.NovaType
import com.novavpn.app.vpn.RootProxy
import com.novavpn.app.vpn.VpnController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Settings → Debug logs: what the connection code did, plus a snapshot of the root rules on demand. */
@Composable
fun DebugLogsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val toaster = LocalNovaToaster.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val log by DebugLog.text.collectAsStateWithLifecycle()
    val scroll = rememberScrollState()
    var busy by remember { mutableStateOf(false) }

    // Keep the newest line in view.
    LaunchedEffect(log) { scroll.scrollTo(Int.MAX_VALUE) }

    NovaScreen {
        NovaPageHeader("Debug logs", onBack)

        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = NovaLayout.ScreenPadding, vertical = NovaLayout.ContentTop)
                .clip(NovaShapes.Card)
                .background(Nova.Card)
                .border(NovaStroke.Hairline, Nova.CardBorder, NovaShapes.Card),
        ) {
            SelectionContainer {
                Column(Modifier.verticalScroll(scroll).padding(NovaSpace.M)) {
                    Text(
                        text = log.ifEmpty { "No log yet. Connect, then come back here." },
                        color = if (log.isEmpty()) Nova.TextMuted else Nova.White,
                        style = NovaType.Small,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                    )
                }
            }
        }

        Column(
            Modifier.padding(horizontal = NovaLayout.ScreenPadding, vertical = NovaSpace.S),
            verticalArrangement = Arrangement.spacedBy(NovaSpace.S),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(NovaSpace.S)) {
                NovaButton(
                    "Copy", {
                        clipboard.setText(AnnotatedString(log.takeLast(MAX_SHARE_CHARS)))
                        toaster.show("Log copied")
                    },
                    Modifier.weight(1f), NovaButtonKind.Secondary, enabled = log.isNotEmpty(),
                )
                NovaButton(
                    "Share", { share(context, log) },
                    Modifier.weight(1f), NovaButtonKind.Secondary, enabled = log.isNotEmpty(),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(NovaSpace.S)) {
                NovaButton(
                    if (busy) "Collecting…" else "Snapshot",
                    {
                        if (!busy) {
                            busy = true
                            scope.launch {
                                try { snapshot(context) } finally { busy = false }
                            }
                        }
                    },
                    Modifier.weight(1f), NovaButtonKind.Primary, enabled = !busy,
                )
                NovaButton(
                    "Clear", { DebugLog.clear(context) },
                    Modifier.weight(1f), NovaButtonKind.Destructive, enabled = log.isNotEmpty(),
                )
            }
            NovaNote("Snapshot adds the core log and, in root mode, the iptables rules as root sees them. Server addresses and keys are never logged.")
        }
    }
}

private const val MAX_SHARE_CHARS = 100_000

private fun share(c: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Nova VPN debug log")
        putExtra(Intent.EXTRA_TEXT, text.takeLast(MAX_SHARE_CHARS))
    }
    runCatching {
        c.startActivity(Intent.createChooser(send, "Share log").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Writes the current state into the log: status, the core's own log and (root mode) what root sees. */
private suspend fun snapshot(c: Context) {
    val st = VpnController.state.value
    DebugLog.i(
        "Snapshot",
        "status=${st.status}, rootMode=${AppSettings.rootMode(c)}, killSwitch=${AppSettings.killSwitch(c)}, " +
            "autoReconnect=${AppSettings.autoReconnect(c)}, ipv6=${AppSettings.ipv6(c)}" +
            (st.error?.let { ", error=${it.lineSequence().first()}" } ?: "") +
            (st.warning?.let { ", warning=${it.lineSequence().first()}" } ?: ""),
    )
    val core = withContext(Dispatchers.IO) {
        runCatching { XrayCore.logFile(c).takeIf { it.exists() }?.readText()?.takeLast(3000) }.getOrNull()
    }
    DebugLog.block("Snapshot", "Xray core log (xray.log)", core ?: "")
    if (AppSettings.rootMode(c)) {
        DebugLog.block("Snapshot", "root view", RootProxy.snapshot())
    }
}
