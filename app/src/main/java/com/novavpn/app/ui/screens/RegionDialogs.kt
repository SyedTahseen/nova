package com.novavpn.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import com.novavpn.app.core.ManualServer
import com.novavpn.app.data.Region
import com.novavpn.app.ui.components.NovaChipRow
import com.novavpn.app.ui.components.NovaDialog
import com.novavpn.app.ui.components.NovaDialogText
import com.novavpn.app.ui.components.NovaFieldLabel
import com.novavpn.app.ui.components.NovaNote
import com.novavpn.app.ui.components.NovaTextButton
import com.novavpn.app.ui.components.NovaTextField
import com.novavpn.app.ui.components.NovaTone
import com.novavpn.app.ui.theme.Nova
import com.novavpn.app.ui.theme.NovaSpace

@Composable
internal fun SubscriptionDialog(
    url: String,
    busy: Boolean,
    error: String?,
    onUrlChange: (String) -> Unit,
    onPaste: () -> String,
    onSubmit: (name: String, url: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    NovaDialog(
        onDismissRequest = onDismiss,
        title = "Add subscription",
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(NovaSpace.M)) {
                NovaDialogText("Paste the subscription URL from your provider. Its servers are added as a group and can be updated later.")
                NovaTextField(url, onUrlChange, "https://…", singleLine = false, keyboardType = KeyboardType.Uri)
                NovaTextField(name, { name = it }, "Name (optional)", singleLine = true, keyboardType = KeyboardType.Text)
                NovaTextButton("Paste from clipboard", onClick = { onUrlChange(onPaste()) }, enabled = !busy)
                if (busy) NovaNote("Downloading…")
                error?.let { NovaNote(it, color = Nova.Red) }
            }
        },
        confirmButton = {
            val ok = url.isNotBlank() && !busy
            NovaTextButton("Add", onClick = { onSubmit(name, url) }, enabled = ok)
        },
        dismissButton = { NovaTextButton("Cancel", onClick = onDismiss, tone = NovaTone.Neutral, enabled = !busy) },
    )
}

@Composable
internal fun ManualDialog(
    onDismiss: () -> Unit,
    onPaste: () -> String,
    onAddLink: (link: String, name: String) -> String?,
    title: String = "Manual input",
    confirmLabel: String = "Add",
    /** The server being edited: the form opens filled in with its values. Null = adding a new server. */
    initial: Region? = null,
) {
    // Editing: the form shows the server's fields. A link the form cannot hold exactly is edited as a link only.
    val initialFields = remember(initial?.id) { initial?.let { ManualServer.fromLink(it.link, it.city) } }
    val editing = initial != null
    val hasFields = !editing || initialFields != null
    var tab by rememberSaveable { mutableStateOf(if (initialFields != null) "Fields" else "Link") }
    var link by rememberSaveable { mutableStateOf(initial?.link.orEmpty()) }
    var linkName by rememberSaveable { mutableStateOf(initial?.city.orEmpty()) }
    var f by remember { mutableStateOf(initialFields ?: ManualServer()) }
    var error by remember { mutableStateOf<String?>(null) }

    // Editing keeps both tabs in step: what was typed in one shows up in the other where it can.
    fun switchTab(t: String) {
        if (t == tab) return
        if (editing) {
            if (t == "Fields") {
                val parsed = ManualServer.fromLink(link, linkName)
                if (parsed == null) { error = "The form can't show this link. Keep editing it as a link."; return }
                f = parsed
            } else {
                try { link = f.toLink(); linkName = f.name } catch (e: IllegalArgumentException) {
                    error = e.message ?: "Check the fields"; return
                }
            }
        }
        tab = t
        error = null
    }

    val protocols = listOf("VLESS", "VMess", "Trojan", "Shadowsocks", "SOCKS")
    val transportProtocol = f.protocol == "VLESS" || f.protocol == "VMess" || f.protocol == "Trojan"
    val securities = if (f.protocol == "VMess") listOf("none", "tls") else listOf("none", "tls", "reality")

    NovaDialog(
        onDismissRequest = onDismiss,
        title = title,
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(NovaSpace.M)) {
                if (hasFields) NovaChipRow(listOf("Link", "Fields"), tab) { switchTab(it) }

                if (tab == "Link") {
                    NovaDialogText(
                        if (editing && !hasFields) "This link has settings the form can't show, so it is edited as a link."
                        else "Paste a vless, vmess, trojan, ss, hysteria2, socks or wireguard link.",
                    )
                    NovaTextField(link, { link = it; error = null }, "vless://, vmess://, trojan://, ss://…", false, KeyboardType.Uri)
                    NovaTextField(linkName, { linkName = it }, "Name (optional)", true, KeyboardType.Text)
                    NovaTextButton("Paste from clipboard", onClick = { link = onPaste(); error = null })
                } else {
                    NovaChipRow(protocols, f.protocol) { p ->
                        f = f.copy(
                            protocol = p,
                            network = "tcp",
                            security = if (p == "Trojan") "tls" else "none",
                            port = if (p == "SOCKS") "1080" else if (p == "Shadowsocks") "8388" else "443",
                            fp = f.fp ?: "chrome",
                            extra = emptyMap(), // belonged to the old protocol
                        )
                        error = null
                    }
                    NovaTextField(f.name, { f = f.copy(name = it) }, "Name, e.g. Germany", true, KeyboardType.Text)
                    NovaTextField(f.host, { f = f.copy(host = it); error = null }, "Address", true, KeyboardType.Uri)
                    NovaTextField(f.port, { f = f.copy(port = it); error = null }, "Port", true, KeyboardType.Number)

                    val secretHint = when (f.protocol) {
                        "VLESS", "VMess" -> "User ID (UUID)"
                        else -> "Password"
                    }
                    NovaTextField(f.secret, { f = f.copy(secret = it); error = null }, secretHint, true, KeyboardType.Text)

                    when {
                        f.protocol == "Shadowsocks" -> {
                            NovaFieldLabel("Cipher")
                            NovaChipRow(
                                listOf("aes-256-gcm", "aes-128-gcm", "chacha20-ietf-poly1305"),
                                f.cipher,
                            ) { f = f.copy(cipher = it) }
                        }

                        f.protocol == "SOCKS" -> {
                            NovaTextField(f.username, { f = f.copy(username = it) }, "Username (optional)", true, KeyboardType.Text)
                        }

                        transportProtocol -> {
                            NovaFieldLabel("Transport")
                            NovaChipRow(listOf("tcp", "ws", "grpc", "xhttp"), f.network) { f = f.copy(network = it) }
                            NovaFieldLabel("Security")
                            NovaChipRow(securities, f.security) { f = f.copy(security = it, fp = f.fp ?: "chrome"); error = null }
                            if (f.security != "none") {
                                NovaTextField(f.sni, { f = f.copy(sni = it) }, "SNI / host", true, KeyboardType.Uri)
                            }
                            if (f.network != "tcp") {
                                NovaTextField(
                                    f.path,
                                    { f = f.copy(path = it) },
                                    if (f.network == "grpc") "Service name" else "Path, e.g. /ws",
                                    true,
                                    KeyboardType.Uri,
                                )
                            }
                            if (f.security == "reality") {
                                NovaTextField(f.publicKey, { f = f.copy(publicKey = it); error = null }, "Reality public key", true, KeyboardType.Text)
                                NovaTextField(f.shortId, { f = f.copy(shortId = it) }, "Short ID (optional)", true, KeyboardType.Text)
                            }
                            if (f.protocol == "VLESS" && f.network == "tcp" && f.security != "none") {
                                NovaFieldLabel("Flow")
                                NovaChipRow(listOf("none", "xtls-rprx-vision"), if (f.vision) "xtls-rprx-vision" else "none") {
                                    f = f.copy(vision = it != "none")
                                }
                            }
                        }
                    }
                }
                error?.let { NovaNote(it, color = Nova.Red) }
            }
        },
        confirmButton = {
            NovaTextButton(confirmLabel, onClick = {
                error = if (tab == "Link") {
                    onAddLink(link, linkName)
                } else {
                    try {
                        onAddLink(f.toLink(), f.name)
                    } catch (e: IllegalArgumentException) {
                        e.message ?: "Check the fields"
                    }
                }
            })
        },
        dismissButton = { NovaTextButton("Cancel", onClick = onDismiss, tone = NovaTone.Neutral) },
    )
}
