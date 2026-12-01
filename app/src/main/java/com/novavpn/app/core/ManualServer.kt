package com.novavpn.app.core

import android.net.Uri
import android.util.Base64
import org.json.JSONObject

/** Values from the "Manual input" form; [toLink] turns them into a normal share link. */
data class ManualServer(
    val protocol: String = "VLESS",
    val name: String = "",
    val host: String = "",
    val port: String = "443",
    /** UUID (VLESS/VMess) or password (Trojan/Shadowsocks/SOCKS). */
    val secret: String = "",
    val network: String = "tcp",
    val security: String = "none",
    val sni: String = "",
    val path: String = "",
    val publicKey: String = "",
    val shortId: String = "",
    val vision: Boolean = false,
    val cipher: String = "aes-256-gcm",
    val username: String = "",
    /** TLS fingerprint written into the link; null = leave it out. */
    val fp: String? = "chrome",
    /**
     * Link parameters the form has no field for (alpn, spx, allowInsecure, ...), kept when an existing
     * server is edited so nothing in it is lost. Form fields always win over these.
     */
    val extra: Map<String, String> = emptyMap(),
) {
    fun toLink(): String {
        val h = host.trim()
        require(h.isNotEmpty()) { "Enter the server address" }
        val p = port.trim().toIntOrNull()
        require(p != null && p in 1..65535) { "Enter a valid port (1–65535)" }
        val s = secret.trim()
        val tag = name.trim()
        val hostPart = if (':' in h && !h.startsWith("[")) "[$h]" else h
        val frag = if (tag.isNotEmpty()) "#" + Uri.encode(tag) else ""

        return when (protocol) {
            "VLESS", "Trojan" -> {
                require(s.isNotEmpty()) { if (protocol == "VLESS") "Enter the user ID (UUID)" else "Enter the password" }
                val q = linkedMapOf("type" to network, "security" to security)
                if (security != "none" && sni.isNotBlank()) q["sni"] = sni.trim()
                if (network == "ws" && sni.isNotBlank()) q["host"] = sni.trim()
                if (path.isNotBlank()) q[if (network == "grpc") "serviceName" else "path"] = path.trim()
                if (security != "none") fp?.let { q["fp"] = it }
                if (security == "reality") {
                    require(publicKey.isNotBlank()) { "Enter the Reality public key" }
                    q["pbk"] = publicKey.trim()
                    if (shortId.isNotBlank()) q["sid"] = shortId.trim()
                }
                if (protocol == "VLESS" && vision && network == "tcp") q["flow"] = VISION
                extra.forEach { (k, v) -> q.putIfAbsent(k, v) }
                val query = q.entries.joinToString("&") { "${it.key}=${Uri.encode(it.value)}" }
                "${protocol.lowercase()}://${Uri.encode(s)}@$hostPart:$p?$query$frag"
            }

            "VMess" -> {
                require(s.isNotEmpty()) { "Enter the user ID (UUID)" }
                val json = JSONObject()
                    .put("v", "2").put("ps", tag).put("add", h).put("port", p.toString())
                    .put("id", s).put("aid", "0").put("scy", "auto").put("net", network).put("type", "none")
                    .put("host", if (network == "ws") sni.trim() else "")
                    .put("path", path.trim())
                    .put("tls", if (security == "tls") "tls" else "")
                    .put("sni", sni.trim())
                    .put("fp", if (security == "tls") fp.orEmpty() else "")
                "vmess://" + Base64.encodeToString(json.toString().toByteArray(), Base64.NO_WRAP)
            }

            "Shadowsocks" -> {
                require(s.isNotEmpty()) { "Enter the password" }
                val cred = Base64.encodeToString(
                    "$cipher:$s".toByteArray(),
                    Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING,
                )
                "ss://$cred@$hostPart:$p$frag"
            }

            "SOCKS" -> {
                val auth = if (username.isNotBlank()) "${Uri.encode(username.trim())}:${Uri.encode(s)}@" else ""
                "socks5://$auth$hostPart:$p$frag"
            }

            else -> error("Unsupported protocol")
        }
    }

    companion object {
        private const val VISION = "xtls-rprx-vision"
        private val NETWORKS = setOf("tcp", "ws", "grpc", "xhttp")

        /**
         * Turns an existing share link back into the form's fields (for editing a server).
         * Returns null when the form cannot hold the link exactly (WireGuard, KCP, plugins, ...): the link is
         * rebuilt from the fields and must parse to the same server, so editing never silently drops a setting.
         */
        fun fromLink(link: String, displayName: String = ""): ManualServer? {
            val p = runCatching { ServerLink.parse(link) }.getOrNull() ?: return null
            val protocol = when (p.protocol) {
                "vless" -> "VLESS"
                "vmess" -> "VMess"
                "trojan" -> "Trojan"
                "shadowsocks" -> "Shadowsocks"
                "socks" -> "SOCKS"
                else -> return null
            }
            val transport = protocol == "VLESS" || protocol == "VMess" || protocol == "Trojan"
            val security = p.security
            if (transport) {
                if (p.network !in NETWORKS) return null
                val allowed = if (protocol == "VMess") setOf("none", "tls") else setOf("none", "tls", "reality")
                if (security !in allowed) return null
            }
            val secured = transport && security != "none"
            val reality = transport && security == "reality"
            val defaults = ManualServer()
            val base = ManualServer(
                protocol = protocol,
                name = displayName,
                host = p.host,
                port = p.port.toString(),
                secret = p.secret,
                network = p.network,
                security = security,
                sni = if (secured) p.sni.orEmpty() else "",
                path = (if (p.network == "grpc") p.serviceName else p.path).orEmpty(),
                publicKey = if (reality) p.publicKey.orEmpty() else "",
                shortId = if (reality) p.shortId.orEmpty() else "",
                vision = protocol == "VLESS" && p.network == "tcp" && p.flow == VISION,
                cipher = if (protocol == "Shadowsocks") p.method ?: defaults.cipher else defaults.cipher,
                username = p.username.orEmpty(),
                fp = if (secured) p.fingerprint else null,
            )
            val result = if (protocol == "VLESS" || protocol == "Trojan") base.copy(extra = extraParams(link, p, base)) else base
            val rebuilt = runCatching { ServerLink.parse(result.toLink()) }.getOrNull() ?: return null
            return if (rebuilt.copy(name = null) == p.copy(name = null)) result else null
        }

        /** Every query parameter of [link] that the form does not write itself. */
        private fun extraParams(link: String, p: ServerLink, base: ManualServer): Map<String, String> {
            val handled = mutableSetOf("type", "security", "path", "serviceName")
            if (base.security != "none") handled += listOf("sni", "fp")
            if (base.security == "reality") handled += listOf("pbk", "sid")
            if (base.vision) handled += "flow"
            if (base.network == "ws" && base.sni.isNotBlank() && p.hostHeader == base.sni) handled += "host"
            val uri = Uri.parse(link.trim())
            val names = runCatching { uri.queryParameterNames }.getOrDefault(emptySet())
            val out = linkedMapOf<String, String>()
            for (k in names) {
                if (k in handled) continue
                uri.getQueryParameter(k)?.takeIf { it.isNotBlank() }?.let { out[k] = it }
            }
            return out
        }
    }
}
