package com.novavpn.app.core

import android.net.Uri
import org.json.JSONObject
import java.net.URLDecoder

/**
 * A parsed share link. [protocol] is the Xray outbound protocol name:
 * vless | vmess | trojan | shadowsocks | socks | wireguard.
 *
 * Accepted link schemes: vless://, vmess:// (base64-JSON and URI style), trojan://, ss://
 * (SIP002 and legacy), socks:// / socks5://, wireguard:// / wg://.
 * Transports: tcp, ws, grpc, httpupgrade, xhttp, kcp. Security: none / tls / reality.
 */
data class ServerLink(
    val protocol: String,
    val host: String,
    val port: Int,
    /** UUID for VLESS/VMess, password for Trojan/Shadowsocks/SOCKS, private key for WireGuard. */
    val secret: String,
    val network: String = "tcp",
    val security: String = "none",
    val sni: String? = null,
    val fingerprint: String? = null,
    val alpn: String? = null,
    val flow: String? = null,
    val publicKey: String? = null,
    val shortId: String? = null,
    val spiderX: String? = null,
    val path: String? = null,
    val hostHeader: String? = null,
    val serviceName: String? = null,
    /** Legacy flag. Current Xray no longer honours it; a link that only has this is refused with a clear message. */
    val allowInsecure: Boolean = false,
    /** TLS certificate pin(s): SHA-256 hex of the server certificate, comma separated (link parameter `pcs`). */
    val pinnedCertSha256: String? = null,
    /** Names the server certificate must be valid for when it differs from the SNI (link parameter `vcn`). */
    val verifyByName: String? = null,
    /** TLS Encrypted Client Hello config (link parameter `ech`), passed to Xray as `echConfigList`. */
    val ech: String? = null,
    /** XHTTP `extra` settings as a JSON object (padding, xmux, downloadSettings ...). */
    val xhttpExtra: String? = null,
    /** Hysteria2: Salamander obfuscation password; null = no obfuscation. */
    val obfsPassword: String? = null,
    /** Hysteria2: UDP port-hopping range such as "20000-30000". */
    val hopPorts: String? = null,
    /** Display name from the link (#fragment / vmess "ps"). */
    val name: String? = null,
    /** Shadowsocks cipher, or VMess security. */
    val method: String? = null,
    /** SOCKS username. */
    val username: String? = null,
    val alterId: Int = 0,
    val encryption: String = "none",
    val headerType: String? = null,
    val mode: String? = null,
    val seed: String? = null,
    // WireGuard
    val localAddress: String? = null,
    val presharedKey: String? = null,
    val mtu: Int? = null,
    val reserved: String? = null,
) {
    /** True when the server is reached over UDP only, so a TCP probe is meaningless. */
    val isUdpOnly: Boolean get() = protocol == "wireguard" || protocol == "hysteria" || network == "kcp"

    companion object {
        const val SUPPORTED = "vless://, vmess://, trojan://, ss://, hysteria2://, socks5://, wireguard://"

        private val TRANSPORTS = setOf("tcp", "ws", "grpc", "httpupgrade", "xhttp", "kcp")

        fun parse(link: String): ServerLink {
            val raw = link.trim()
            val scheme = raw.substringBefore("://", "").lowercase()
            require(scheme.isNotEmpty() && "://" in raw) { "Link has no protocol (expected $SUPPORTED)" }
            return when (scheme) {
                "vless", "trojan" -> parseUri(raw, scheme)
                "vmess" -> parseVmess(raw)
                "ss" -> parseShadowsocks(raw)
                "socks", "socks5", "socks5h", "socks4" -> parseSocks(raw)
                "hysteria2", "hy2" -> parseHysteria2(raw)
                "wireguard", "wg" -> parseWireGuard(raw)
                else -> error("Unsupported protocol: $scheme (supported: $SUPPORTED)")
            }
        }

        // --- vless:// and trojan:// (and URI-style vmess) --------------------------------------

        private fun parseUri(raw: String, scheme: String): ServerLink {
            val uri = Uri.parse(raw)
            val host = cleanHost(uri.host) ?: error("Link has no host")
            val port = if (uri.port > 0) uri.port else 443
            val secret = uri.userInfo?.takeIf { it.isNotBlank() } ?: error("Link has no id/password")
            fun q(key: String): String? = uri.getQueryParameter(key)?.takeIf { it.isNotBlank() }

            val network = normalizeNetwork(q("type"))
            val security = (q("security") ?: if (scheme == "trojan") "tls" else "none").lowercase()
            if (security == "reality") {
                require(q("pbk") != null) { "Reality link is missing the public key (pbk)" }
            }

            return ServerLink(
                protocol = scheme,
                host = host,
                port = port,
                secret = secret,
                network = network,
                security = security,
                sni = q("sni") ?: q("peer"),
                fingerprint = q("fp"),
                alpn = q("alpn"),
                flow = q("flow"),
                publicKey = q("pbk"),
                shortId = q("sid"),
                spiderX = q("spx"),
                path = q("path"),
                hostHeader = q("host"),
                serviceName = q("serviceName"),
                allowInsecure = q("allowInsecure") == "1" || q("insecure") == "1",
                pinnedCertSha256 = q("pcs") ?: q("pinnedPeerCertSha256"),
                verifyByName = q("vcn") ?: q("verifyPeerCertByName"),
                ech = q("ech"),
                xhttpExtra = cleanExtra(q("extra")),
                name = uri.fragment?.takeIf { it.isNotBlank() },
                method = q("encryption")?.takeIf { scheme == "vmess" },
                encryption = if (scheme == "vless") (q("encryption") ?: "none") else "none",
                headerType = q("headerType"),
                mode = q("mode"),
                seed = q("seed"),
            )
        }

        // --- vmess:// ---------------------------------------------------------------------------

        private fun parseVmess(raw: String): ServerLink {
            val body = raw.substringAfter("://")
            // Newer URI style: vmess://uuid@host:port?...
            if ('@' in body.substringBefore('?').substringBefore('#')) return parseUri(raw, "vmess")

            val json = runCatching {
                JSONObject(LenientBase64.decode(body.substringBefore('#')))
            }.getOrElse { error("Invalid vmess link (cannot decode)") }

            fun s(key: String): String? = json.optString(key, "").takeIf { it.isNotBlank() }

            val host = s("add") ?: error("Link has no host")
            val port = s("port")?.toIntOrNull() ?: 443
            val id = s("id") ?: error("Link has no id")
            val network = normalizeNetwork(s("net"))
            val tls = s("tls")?.lowercase()
            val security = when (tls) { "tls" -> "tls"; "reality" -> "reality"; else -> "none" }
            val netPath = s("path")

            return ServerLink(
                protocol = "vmess",
                host = cleanHost(host) ?: error("Link has no host"),
                port = port,
                secret = id,
                network = network,
                security = security,
                sni = s("sni"),
                fingerprint = s("fp"),
                alpn = s("alpn"),
                path = if (network == "grpc") null else netPath,
                serviceName = if (network == "grpc") netPath else null,
                hostHeader = s("host"),
                allowInsecure = s("allowInsecure") == "1" || json.optBoolean("allowInsecure", false),
                pinnedCertSha256 = s("pcs") ?: s("pinnedPeerCertSha256"),
                verifyByName = s("vcn") ?: s("verifyPeerCertByName"),
                name = s("ps") ?: body.substringAfter('#', "").takeIf { it.isNotBlank() },
                method = s("scy") ?: "auto",
                alterId = s("aid")?.toIntOrNull() ?: 0,
                headerType = s("type"),
                mode = if (network == "grpc") s("type") else null,
            )
        }

        // --- ss:// ------------------------------------------------------------------------------

        private fun parseShadowsocks(raw: String): ServerLink {
            var body = raw.substringAfter("://")
            val name = body.substringAfter('#', "").takeIf { it.isNotBlank() }?.let(::urlDecode)
            body = body.substringBefore('#')
            val query = body.substringAfter('?', "")
            body = body.substringBefore('?')
            require(!query.contains("plugin=")) { "Shadowsocks plugins (obfs, v2ray-plugin) are not supported" }

            val creds: String
            val hostPort: String
            if ('@' in body) {
                val userInfo = body.substringBeforeLast('@')
                hostPort = body.substringAfterLast('@')
                creds = if (':' in userInfo) urlDecode(userInfo) else LenientBase64.decode(userInfo)
            } else {
                val decoded = runCatching { LenientBase64.decode(body) }.getOrElse { error("Invalid ss link (cannot decode)") }
                creds = decoded.substringBeforeLast('@')
                hostPort = decoded.substringAfterLast('@', "")
            }
            require(':' in creds) { "ss link is missing cipher or password" }
            val method = creds.substringBefore(':')
            val password = creds.substringAfter(':')
            val (host, port) = splitHostPort(hostPort, 8388)

            // Extended links (SIP002 + v2rayN style) may carry a transport: ss://...?type=ws&security=tls&path=/x
            val qu = Uri.parse("http://x/?$query")
            fun q(key: String): String? = qu.getQueryParameter(key)?.takeIf { it.isNotBlank() }
            val security = (q("security") ?: "none").lowercase()
            if (security == "reality") require(q("pbk") != null) { "Reality link is missing the public key (pbk)" }

            return ServerLink(
                protocol = "shadowsocks",
                host = host,
                port = port,
                secret = password,
                method = method,
                name = name,
                network = normalizeNetwork(q("type")),
                security = security,
                sni = q("sni") ?: q("peer"),
                fingerprint = q("fp"),
                alpn = q("alpn"),
                publicKey = q("pbk"),
                shortId = q("sid"),
                spiderX = q("spx"),
                path = q("path"),
                hostHeader = q("host"),
                serviceName = q("serviceName"),
                allowInsecure = q("allowInsecure") == "1" || q("insecure") == "1",
                pinnedCertSha256 = q("pcs") ?: q("pinnedPeerCertSha256"),
                verifyByName = q("vcn") ?: q("verifyPeerCertByName"),
                ech = q("ech"),
                xhttpExtra = cleanExtra(q("extra")),
                headerType = q("headerType"),
                mode = q("mode"),
                seed = q("seed"),
            )
        }

        // --- socks:// ---------------------------------------------------------------------------

        private fun parseSocks(raw: String): ServerLink {
            val uri = Uri.parse(raw)
            val host = cleanHost(uri.host) ?: error("Link has no host")
            val port = if (uri.port > 0) uri.port else 1080
            var user: String? = null
            var pass = ""
            uri.userInfo?.takeIf { it.isNotBlank() }?.let { info ->
                val creds = if (':' in info) info else runCatching { LenientBase64.decode(info) }.getOrDefault(info)
                user = creds.substringBefore(':')
                pass = creds.substringAfter(':', "")
            }
            return ServerLink(
                protocol = "socks",
                host = host,
                port = port,
                secret = pass,
                username = user,
                name = uri.fragment?.takeIf { it.isNotBlank() },
            )
        }

        // --- wireguard:// -----------------------------------------------------------------------

        private fun parseWireGuard(raw: String): ServerLink {
            val uri = Uri.parse(raw)
            val host = cleanHost(uri.host) ?: error("Link has no host")
            val port = if (uri.port > 0) uri.port else 51820
            val key = uri.userInfo?.takeIf { it.isNotBlank() } ?: error("Link has no private key")
            fun q(vararg keys: String): String? =
                keys.firstNotNullOfOrNull { uri.getQueryParameter(it)?.takeIf { v -> v.isNotBlank() } }

            val peer = q("publickey", "publicKey", "peer_public_key") ?: error("WireGuard link is missing the peer public key")
            return ServerLink(
                protocol = "wireguard",
                host = host,
                port = port,
                secret = key,
                publicKey = peer,
                presharedKey = q("presharedkey", "psk"),
                localAddress = q("address", "ip"),
                mtu = q("mtu")?.toIntOrNull(),
                reserved = q("reserved"),
                name = uri.fragment?.takeIf { it.isNotBlank() },
            )
        }

        // --- hysteria2:// -----------------------------------------------------------------------

        /** hy2://auth@host:port?sni=&insecure=&pinSHA256=&obfs=salamander&obfs-password=&mport=20000-30000#name */
        private fun parseHysteria2(raw: String): ServerLink {
            var body = raw.substringAfter("://")
            val name = body.substringAfter('#', "").takeIf { it.isNotBlank() }?.let(::urlDecode)
            body = body.substringBefore('#')
            val query = body.substringAfter('?', "")
            body = body.substringBefore('?').trimEnd('/')
            require('@' in body) { "Hysteria2 link has no auth/password" }
            val auth = urlDecode(body.substringBeforeLast('@'))
            val hostPort = body.substringAfterLast('@').trim()
            require(hostPort.isNotEmpty()) { "Link has no host" }

            val host: String
            val portSpec: String
            if (hostPort.startsWith("[")) {
                val end = hostPort.indexOf(']')
                require(end > 0) { "Bad IPv6 address" }
                host = hostPort.substring(1, end)
                portSpec = hostPort.substring(end + 1).removePrefix(":")
            } else {
                val i = hostPort.lastIndexOf(':')
                host = if (i > 0) hostPort.substring(0, i) else hostPort
                portSpec = if (i > 0) hostPort.substring(i + 1) else ""
            }
            // The port part can be a list or a range: 443 | 20000-30000 | 443,20000-30000
            val parts = portSpec.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            val ranges = parts.filter { '-' in it }

            val qu = Uri.parse("http://x/?$query")
            fun q(key: String): String? = qu.getQueryParameter(key)?.takeIf { it.isNotBlank() }

            val hop = (listOfNotNull(q("mport")) + ranges).firstOrNull { Regex("""\d+-\d+""").matches(it.trim()) }?.trim()
            val port = parts.firstNotNullOfOrNull { it.toIntOrNull() }
                ?: ranges.firstOrNull()?.substringBefore('-')?.toIntOrNull()
                ?: 443
            val obfsPassword = if (q("obfs")?.lowercase() == "salamander") (q("obfs-password") ?: "") else null

            return ServerLink(
                protocol = "hysteria",
                host = host,
                port = port,
                secret = auth,
                network = "hysteria",
                security = "tls",
                sni = q("sni") ?: q("peer"),
                alpn = q("alpn"),
                allowInsecure = q("insecure") == "1" || q("insecure") == "true" || q("allowInsecure") == "1",
                pinnedCertSha256 = q("pinSHA256")?.replace(":", "")?.lowercase() ?: q("pcs"),
                obfsPassword = obfsPassword,
                hopPorts = hop,
                name = name,
            )
        }

        // --- helpers ----------------------------------------------------------------------------

        /** The `extra` link parameter: a JSON object, possibly still percent-encoded. */
        private fun cleanExtra(raw: String?): String? {
            val t = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            fun ok(s: String) = runCatching { JSONObject(s) }.isSuccess
            if (ok(t)) return t
            val decoded = urlDecode(t)
            if (ok(decoded)) return decoded
            error("The link's XHTTP extra settings aren't valid JSON")
        }


        private fun normalizeNetwork(t: String?): String {
            val n = when (val v = (t ?: "tcp").lowercase()) {
                "raw" -> "tcp"
                "splithttp" -> "xhttp"
                "mkcp" -> "kcp"
                else -> v
            }
            require(n in TRANSPORTS) { "Unsupported transport: $n" }
            return n
        }

        private fun cleanHost(h: String?): String? =
            h?.trim()?.removePrefix("[")?.removeSuffix("]")?.takeIf { it.isNotBlank() }

        private fun splitHostPort(hp: String, defaultPort: Int): Pair<String, Int> {
            val s = hp.trim()
            require(s.isNotEmpty()) { "Link has no host" }
            if (s.startsWith("[")) {
                val end = s.indexOf(']')
                require(end > 0) { "Bad IPv6 address" }
                val port = s.substring(end + 1).removePrefix(":").toIntOrNull() ?: defaultPort
                return s.substring(1, end) to port
            }
            val i = s.lastIndexOf(':')
            return if (i > 0) s.substring(0, i) to (s.substring(i + 1).toIntOrNull() ?: defaultPort) else s to defaultPort
        }

        private fun urlDecode(s: String) = runCatching { URLDecoder.decode(s, "UTF-8") }.getOrDefault(s)
    }
}
