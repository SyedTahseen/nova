package com.novavpn.app.data

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import com.novavpn.app.core.ServerLink
import com.novavpn.app.core.XrayCore
import com.novavpn.app.vpn.VpnController

/** Where users reach you. Change [EMAIL] to your real support address. */
object Support {
    const val EMAIL = "support@novavpn.app"

    /** Opens the mail app with a blank message to support. */
    fun contact(c: Context) = compose(c, "Nova VPN support", "")

    /** Opens the mail app with a draft that already holds the details needed to debug the problem. */
    fun reportIssue(c: Context, selectedLink: String?) = compose(
        c,
        "Nova VPN issue report",
        "\n\nWhat happened:\n\n\nWhat I expected:\n\n\n" +
            "--- Details (you can edit or delete these) ---\n" + diagnostics(c, selectedLink),
    )

    /** App, device, connection and network settings. Never includes the server address or any key. */
    private fun diagnostics(c: Context, link: String?): String {
        val version = runCatching { c.packageManager.getPackageInfo(c.packageName, 0).versionName }.getOrNull() ?: "?"
        val st = VpnController.state.value
        val server = link?.let {
            runCatching { ServerLink.parse(it) }.getOrNull()
                ?.let { s -> "${s.protocol} / ${s.network} / ${s.security}" }
        } ?: "none"
        val log = XrayCore.logTail(c, 5)
        return buildString {
            appendLine("App: Nova VPN $version")
            appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("VPN status: ${st.status}")
            appendLine("Server type: $server")
            st.error?.let { appendLine("Last error: $it") }
            st.warning?.let { appendLine("Warning: $it") }
            appendLine(
                "Settings: dns=${AppSettings.dns(c)}, lan=${AppSettings.allowLan(c)}, ipv6=${AppSettings.ipv6(c)}, " +
                    "mtu=${AppSettings.mtu(c)}, netShield=${AppSettings.netShield(c)}, killSwitch=${AppSettings.killSwitch(c)}, autoReconnect=${AppSettings.autoReconnect(c)}, " +
                    "split=${SplitTunnel.summary(c)}",
            )
            if (log != null) appendLine("Core log:\n$log")
        }
    }

    private fun compose(c: Context, subject: String, body: String) {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
            putExtra(Intent.EXTRA_EMAIL, arrayOf(EMAIL))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { c.startActivity(intent) }.isFailure) {
            // No mail app: put the address on the clipboard so the user can write from anywhere.
            runCatching {
                c.getSystemService(ClipboardManager::class.java)
                    ?.setPrimaryClip(ClipData.newPlainText("Support email", EMAIL))
            }
            Toast.makeText(c, "No email app found. Address copied: $EMAIL", Toast.LENGTH_LONG).show()
        }
    }
}
