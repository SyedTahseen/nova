package com.novavpn.app.core

import org.json.JSONArray
import org.json.JSONObject

/**
 * Builds the Xray JSON config: one TUN inbound -> proxy outbound for the selected server.
 * In root mode there is no TUN: a local SOCKS inbound (fed by the tun2socks helper) takes everything
 * root routing pushes into it, and its DNS queries are answered by Xray's own resolver.
 */
object XrayConfigBuilder {

    /** Root mode's local SOCKS inbound: [socks] is its port on loopback, protected with [user] / [pass]. */
    class RootPorts(val socks: Int, val user: String, val pass: String)

    /**
     * [dnsServers], [mtu] and [ipv6] come from the Network settings. With IPv6 off, IPv6 packets still
     * enter the tunnel (so they can't leave on the real network) and are dropped here.
     */
    fun build(
        server: ServerLink,
        logPath: String? = null,
        dnsServers: List<String> = listOf("1.1.1.1", "8.8.8.8"),
        mtu: Int = 1500,
        ipv6: Boolean = true,
        rootPorts: RootPorts? = null,
        /** The server's address as the app resolved it, so Xray never has to resolve it through its own tunnel. */
        serverIp: String? = null,
        /** Xray log level: "warning" normally, "info" when verbose logging is on. */
        logLevel: String = "warning",
    ): String {
        val root = JSONObject()

        val log = JSONObject().put("loglevel", logLevel)
        logPath?.let { log.put("error", it) }
        root.put("log", log)

        val dns = JSONObject().put("servers", JSONArray(dnsServers))
        if (!ipv6) dns.put("queryStrategy", "UseIPv4")
        if (serverIp != null && serverIp != server.host) {
            dns.put("hosts", JSONObject().put(server.host, serverIp))
        }
        root.put("dns", dns)

        val inbounds = JSONArray()
        if (rootPorts == null) {
            inbounds.put(
                JSONObject()
                    .put("tag", "tun-in")
                    .put("protocol", "tun")
                    .put(
                        "settings",
                        JSONObject()
                            .put("name", "xray0")
                            .put("MTU", mtu)
                            .put("userLevel", 0),
                    )
                    .put("sniffing", sniffing()),
            )
        } else {
            // The tun2socks helper hands every connection and UDP packet to this SOCKS inbound. Sniffing keeps
            // domains visible, so they reach the server by name.
            inbounds.put(
                JSONObject()
                    .put("tag", "root-in")
                    .put("listen", "127.0.0.1")
                    .put("port", rootPorts.socks)
                    .put("protocol", "socks")
                    .put(
                        "settings",
                        JSONObject()
                            .put("auth", "password")
                            .put("udp", true)
                            .put("ip", "127.0.0.1")
                            .put(
                                "accounts",
                                JSONArray().put(JSONObject().put("user", rootPorts.user).put("pass", rootPorts.pass)),
                            ),
                    )
                    .put("sniffing", sniffing()),
            )
        }
        root.put("inbounds", inbounds)

        val outbounds = JSONArray()
            .put(proxyOutbound(server))
            .put(JSONObject().put("tag", "direct").put("protocol", "freedom"))
            .put(JSONObject().put("tag", "block").put("protocol", "blackhole"))
        if (rootPorts != null) outbounds.put(JSONObject().put("tag", "dns-out").put("protocol", "dns"))
        root.put("outbounds", outbounds)

        val rules = JSONArray()
        if (rootPorts != null) {
            rules.put(
                JSONObject().put("type", "field")
                    .put("inboundTag", JSONArray().put("root-in"))
                    .put("port", "53")
                    .put("outboundTag", "dns-out"),
            )
        }
        if (!ipv6) {
            rules.put(JSONObject().put("type", "field").put("ip", JSONArray().put("::/0")).put("outboundTag", "block"))
        }
        root.put("routing", JSONObject().put("domainStrategy", "AsIs").put("rules", rules))

        return root.toString()
    }

    /**
     * Minimal config for a one-off latency test ([XrayCore.measureOutboundDelay]): just the proxy outbound,
     * with no inbound, DNS, routing or Mux, the same trimming v2rayNG applies for its "real delay" test.
     */
    fun buildProbe(server: ServerLink): String = JSONObject()
        .put("log", JSONObject().put("loglevel", "warning"))
        .put("inbounds", JSONArray())
        .put("outbounds", JSONArray().put(proxyOutbound(server)))
        .put("routing", JSONObject().put("rules", JSONArray()))
        .toString()

    /** Domain sniffing shared by both inbounds, so rules and the server see names rather than bare IPs. */
    private fun sniffing() = JSONObject()
        .put("enabled", true)
        .put("destOverride", JSONArray().put("http").put("tls").put("quic"))

    private fun proxyOutbound(s: ServerLink): JSONObject {
        val out = JSONObject().put("tag", "proxy").put("protocol", s.protocol)

        when (s.protocol) {
            "vless" -> {
                val user = JSONObject()
                    .put("id", s.secret)
                    .put("encryption", s.encryption)
                    .put("level", 0)
                // Flow (XTLS Vision) is only valid on raw TCP.
                if (s.network == "tcp") s.flow?.let { user.put("flow", it) }
                out.put("settings", JSONObject().put("vnext", vnext(s, user)))
            }

            "vmess" -> {
                val user = JSONObject()
                    .put("id", s.secret)
                    .put("alterId", s.alterId)
                    .put("security", s.method ?: "auto")
                    .put("level", 0)
                out.put("settings", JSONObject().put("vnext", vnext(s, user)))
            }

            "trojan" -> {
                out.put("settings", JSONObject().put("servers", JSONArray().put(server(s).put("password", s.secret))))
            }

            "shadowsocks" -> {
                out.put(
                    "settings",
                    JSONObject().put(
                        "servers",
                        JSONArray().put(server(s).put("method", s.method ?: "aes-256-gcm").put("password", s.secret)),
                    ),
                )
            }

            "socks" -> {
                val srv = server(s)
                s.username?.let { srv.put("users", JSONArray().put(JSONObject().put("user", it).put("pass", s.secret))) }
                out.put("settings", JSONObject().put("servers", JSONArray().put(srv)))
            }

            "hysteria" -> {
                // Hysteria2: the proxy protocol is trivial; auth, obfuscation and port hopping live in the transport.
                out.put("settings", JSONObject().put("version", 2).put("address", s.host).put("port", s.port))
            }

            "wireguard" -> {
                val peer = JSONObject()
                    .put("publicKey", s.publicKey ?: "")
                    .put("endpoint", if (':' in s.host) "[${s.host}]:${s.port}" else "${s.host}:${s.port}")
                    .put("allowedIPs", JSONArray().put("0.0.0.0/0").put("::/0"))
                s.presharedKey?.let { peer.put("preSharedKey", it) }
                val settings = JSONObject()
                    .put("secretKey", s.secret)
                    .put(
                        "address",
                        JSONArray().also { arr ->
                            (s.localAddress ?: "10.0.0.2/32").split(',').map { it.trim() }.filter { it.isNotEmpty() }
                                .forEach { arr.put(if ('/' in it) it else if (':' in it) "$it/128" else "$it/32") }
                        },
                    )
                    .put("peers", JSONArray().put(peer))
                    .put("mtu", s.mtu ?: 1280)
                s.reserved?.let { r ->
                    val nums = r.split(',').mapNotNull { it.trim().toIntOrNull() }
                    if (nums.size == 3) settings.put("reserved", JSONArray(nums))
                }
                out.put("settings", settings)
                return out
            }

            else -> error("Unsupported protocol: ${s.protocol}")
        }

        // Plain SOCKS / Shadowsocks over raw TCP need no stream settings.
        val plain = (s.protocol == "socks" || s.protocol == "shadowsocks") && s.network == "tcp" && s.security == "none"
        if (!plain) out.put("streamSettings", streamSettings(s))
        return out
    }

    private fun csv(v: String) = JSONArray().also { a -> v.split(',').map { it.trim() }.filter { it.isNotEmpty() }.forEach(a::put) }

    private fun server(s: ServerLink) = JSONObject()
        .put("address", s.host)
        .put("port", s.port)
        .put("level", 0)

    private fun vnext(s: ServerLink, user: JSONObject) = JSONArray().put(
        JSONObject()
            .put("address", s.host)
            .put("port", s.port)
            .put("users", JSONArray().put(user)),
    )

    private fun streamSettings(s: ServerLink): JSONObject {
        val ss = JSONObject().put("network", s.network).put("security", s.security)

        when (s.security) {
            "tls" -> {
                // Xray removed allowInsecure. Without a pin, a link that asked for it can't be honoured.
                if (s.allowInsecure && s.pinnedCertSha256 == null) {
                    error(
                        "This server skips certificate checks (allowInsecure), which current Xray no longer supports. " +
                            "Use a link with a certificate fingerprint (pcs=...) or a valid certificate.",
                    )
                }
                val tls = JSONObject().put("serverName", s.sni ?: s.host)
                s.pinnedCertSha256?.let { tls.put("pinnedPeerCertSha256", csv(it)) }
                s.verifyByName?.let { tls.put("verifyPeerCertByName", csv(it)) }
                // uTLS fingerprints don't apply to Hysteria2's QUIC.
                if (s.protocol != "hysteria") tls.put("fingerprint", s.fingerprint ?: "chrome")
                s.ech?.let { tls.put("echConfigList", it) }
                (s.alpn ?: if (s.protocol == "hysteria") "h3" else null)?.let { a ->
                    tls.put("alpn", JSONArray().also { arr -> a.split(',').forEach { arr.put(it.trim()) } })
                }
                ss.put("tlsSettings", tls)
            }

            "reality" -> {
                val reality = JSONObject()
                    .put("serverName", s.sni ?: s.host)
                    .put("fingerprint", s.fingerprint ?: "chrome")
                    .put("publicKey", s.publicKey ?: "")
                    .put("shortId", s.shortId ?: "")
                    .put("spiderX", s.spiderX ?: "")
                ss.put("realitySettings", reality)
            }
        }

        when (s.network) {
            "ws" -> {
                val ws = JSONObject().put("path", s.path ?: "/")
                (s.hostHeader ?: s.sni)?.let { ws.put("headers", JSONObject().put("Host", it)) }
                ss.put("wsSettings", ws)
            }

            "grpc" -> ss.put(
                "grpcSettings",
                JSONObject()
                    .put("serviceName", s.serviceName ?: "")
                    .put("multiMode", s.mode == "multi"),
            )

            "xhttp" -> {
                val x = JSONObject().put("path", s.path ?: "/")
                (s.hostHeader ?: s.sni)?.let { x.put("host", it) }
                s.mode?.let { x.put("mode", it) }
                s.xhttpExtra?.let { x.put("extra", JSONObject(it)) }
                ss.put("xhttpSettings", x)
            }

            "hysteria" -> {
                ss.put("hysteriaSettings", JSONObject().put("version", 2).put("auth", s.secret))
                val fm = JSONObject()
                s.obfsPassword?.let {
                    fm.put("udp", JSONArray().put(JSONObject().put("type", "salamander").put("settings", JSONObject().put("password", it))))
                }
                s.hopPorts?.let {
                    fm.put("quicParams", JSONObject().put("udpHop", JSONObject().put("ports", it).put("interval", "30")))
                }
                if (fm.length() > 0) ss.put("finalmask", fm)
            }

            "kcp" -> {
                // Xray 26 moved mKCP's packet header and seed out of kcpSettings into finalmask; leaving them
                // in makes the whole config fail to load.
                ss.put("kcpSettings", JSONObject())
                val masks = JSONArray()
                s.seed?.let {
                    masks.put(JSONObject().put("type", "mkcp-aes128gcm").put("settings", JSONObject().put("password", it)))
                }
                when (val h = s.headerType?.lowercase()) {
                    null, "", "none" -> {}
                    "srtp", "utp", "dtls", "wireguard" -> masks.put(JSONObject().put("type", "header-$h"))
                    "wechat-video", "wechat" -> masks.put(JSONObject().put("type", "header-wechat"))
                    "dns" -> masks.put(
                        JSONObject().put("type", "header-dns")
                            .put("settings", JSONObject().put("domain", s.hostHeader ?: "www.baidu.com")),
                    )
                    else -> error("Unsupported mKCP header: $h")
                }
                if (masks.length() > 0) ss.put("finalmask", JSONObject().put("udp", masks))
            }

            "tcp" -> if (s.headerType == "http") {
                val req = JSONObject()
                    .put("path", JSONArray().put(s.path ?: "/"))
                s.hostHeader?.let { req.put("headers", JSONObject().put("Host", JSONArray().put(it))) }
                ss.put(
                    "tcpSettings",
                    JSONObject().put("header", JSONObject().put("type", "http").put("request", req)),
                )
            }

            "httpupgrade" -> {
                val hu = JSONObject().put("path", s.path ?: "/")
                (s.hostHeader ?: s.sni)?.let { hu.put("host", it) }
                ss.put("httpupgradeSettings", hu)
            }
        }

        return ss
    }
}
