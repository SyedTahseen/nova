package com.novavpn.app.core

import org.json.JSONArray
import org.json.JSONObject

/**
 * Builds the Xray JSON config: one TUN inbound -> proxy outbound for the selected server.
 * In root mode there is no TUN: a local SOCKS inbound (fed by [com.novavpn.app.vpn.RedirectRelay]) and a
 * DNS inbound take what the iptables rules redirect.
 */
object XrayConfigBuilder {

    /**
     * Local ports of root mode.
     *  - [tcp]: where iptables REDIRECTs TCP to. Not Xray: the in-app RedirectRelay listens here.
     *  - [socks]: Xray's SOCKS inbound (password protected with [user]/[pass]) that the relay forwards to.
     *  - [dns]: Xray's DNS inbound (UDP) that redirected DNS queries go to.
     */
    class RootPorts(val tcp: Int, val socks: Int, val dns: Int, val user: String, val pass: String)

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
    ): String {
        val root = JSONObject()

        val log = JSONObject().put("loglevel", "warning")
        logPath?.let { log.put("error", it) }
        root.put("log", log)

        val dns = JSONObject().put("servers", JSONArray(dnsServers))
        if (!ipv6) dns.put("queryStrategy", "UseIPv4")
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
                    .put(
                        "sniffing",
                        JSONObject()
                            .put("enabled", true)
                            .put("destOverride", JSONArray().put("http").put("tls").put("quic")),
                    ),
            )
        } else {
            // Why SOCKS and not `dokodemo-door` + followRedirect: Xray only recovers the original destination of
            // a REDIRECTed connection when the inbound socket has sockopt.tproxy = "redirect" (and followRedirect
            // turns that on by itself). Xray then calls setsockopt(IP_TRANSPARENT) on the listening socket, which
            // needs CAP_NET_ADMIN. An Android app doesn't have it, so the inbound failed to open ("failed to set
            // IP_TRANSPARENT: operation not permitted") and root mode could never start. RedirectRelay reads the
            // original destination itself (SO_ORIGINAL_DST needs no privileges) and hands the connection to this
            // plain SOCKS inbound, which also keeps sniffing so domains still reach the server by name.
            inbounds.put(
                JSONObject()
                    .put("tag", "redir-in")
                    .put("listen", "127.0.0.1")
                    .put("port", rootPorts.socks)
                    .put("protocol", "socks")
                    .put(
                        "settings",
                        JSONObject()
                            .put("auth", "password")
                            .put("udp", false)
                            .put(
                                "accounts",
                                JSONArray().put(JSONObject().put("user", rootPorts.user).put("pass", rootPorts.pass)),
                            ),
                    )
                    .put(
                        "sniffing",
                        JSONObject()
                            .put("enabled", true)
                            .put("destOverride", JSONArray().put("http").put("tls")),
                    ),
            )
            // DNS queries that iptables redirected here; the "dns" outbound below answers them.
            inbounds.put(
                JSONObject()
                    .put("tag", "dns-in")
                    .put("listen", "127.0.0.1")
                    .put("port", rootPorts.dns)
                    .put("protocol", "dokodemo-door")
                    .put("settings", JSONObject().put("address", "1.1.1.1").put("port", 53).put("network", "udp")),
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
                    .put("inboundTag", JSONArray().put("dns-in"))
                    .put("outboundTag", "dns-out"),
            )
        }
        if (!ipv6) {
            rules.put(JSONObject().put("type", "field").put("ip", JSONArray().put("::/0")).put("outboundTag", "block"))
        }
        root.put("routing", JSONObject().put("domainStrategy", "AsIs").put("rules", rules))

        return root.toString()
    }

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
                val tls = JSONObject()
                    .put("serverName", s.sni ?: s.host)
                    .put("allowInsecure", s.allowInsecure)
                s.fingerprint?.let { tls.put("fingerprint", it) }
                s.alpn?.let { a ->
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
                ss.put("xhttpSettings", x)
            }

            "kcp" -> {
                val k = JSONObject().put("header", JSONObject().put("type", s.headerType ?: "none"))
                s.seed?.let { k.put("seed", it) }
                ss.put("kcpSettings", k)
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
