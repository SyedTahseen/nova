package com.novavpn.app.vpn

import android.content.Context
import android.net.ConnectivityManager
import android.net.IpPrefix
import android.net.Network
import android.net.NetworkCapabilities
import android.net.VpnService
import android.os.Build
import com.novavpn.app.data.AppSettings
import com.novavpn.app.data.DnsChoice
import com.novavpn.app.data.SplitTunnel
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress

/**
 * Applies the Network settings (DNS, MTU, IPv6, LAN access) to the tunnel interface and tells the
 * Xray config which of them it needs. Read fresh on every connect.
 */
object TunnelNetwork {

    /** A snapshot of the settings, so the interface and the Xray config are built from the same values. */
    class Config(
        val mtu: Int,
        val ipv6: Boolean,
        val allowLan: Boolean,
        /** DNS servers apps in the tunnel will ask. */
        val dns: List<InetAddress>,
        /** Split tunneling, Include mode: only these addresses are routed into the tunnel. */
        val includeIps: List<String> = emptyList(),
        /** Split tunneling, Exclude mode: these addresses bypass the tunnel. */
        val excludeIps: List<String> = emptyList(),
    ) {
        /**
         * DNS for Xray's own lookups. These travel through the proxy, so only servers reachable from
         * the internet qualify (not the router's 192.168.x.x address).
         */
        val xrayDns: List<String>
            get() = dns.filter { isPublic(it) }.map { it.hostAddress!! }
                .ifEmpty { fixed(DnsChoice.Cloudflare, ipv6).map { it.hostAddress!! } }
    }

    fun load(c: Context): Config {
        val ipv6 = AppSettings.ipv6(c)
        val lan = AppSettings.allowLan(c)
        val choice = AppSettings.dns(c)
        val dns = when {
            // NetShield wins over the DNS choice: its filtering only works if it is the one resolver used.
            AppSettings.netShield(c) ->
                AppSettings.netShieldDns(AppSettings.blockAdult(c), ipv6).map { InetAddress.getByName(it) }
            choice == DnsChoice.System -> systemDns(c, ipv6, lan)
            else -> fixed(choice, ipv6)
        }
        return Config(
            AppSettings.mtu(c), ipv6, lan, dns.ifEmpty { fixed(DnsChoice.Cloudflare, ipv6) },
            includeIps = SplitTunnel.activeIncludeIps(c), excludeIps = SplitTunnel.activeExcludeIps(c),
        )
    }

    fun apply(builder: VpnService.Builder, cfg: Config) {
        builder.setMtu(cfg.mtu)
        builder.addAddress("10.10.14.1", 30)
        // IPv6 is always captured: with it off the traffic is dropped inside Xray rather than
        // escaping the tunnel on the real network.
        builder.addAddress("fd00:10:14::1", 126)

        if (cfg.includeIps.isNotEmpty()) {
            // Split tunneling (Include): only the listed addresses enter the tunnel.
            var added = 0
            cfg.includeIps.forEach { ip ->
                if (runCatching { builder.addRoute(ip.substringBefore('/'), SplitTunnel.prefixLength(ip)) }.isSuccess) added++
            }
            if (added == 0) { builder.addRoute("0.0.0.0", 0); builder.addRoute("::", 0) }
        } else {
            val userV4 = cfg.excludeIps.filter { ':' !in it }
            val userV6 = cfg.excludeIps.filter { ':' in it }
            val v4Excluded = (if (cfg.allowLan) V4_LAN else emptyList()) + userV4.map { it.substringBefore('/') to SplitTunnel.prefixLength(it) }
            v4RoutesWithout(v4Excluded).forEach { (addr, prefix) -> builder.addRoute(addr, prefix) }
            // With LAN allowed only global IPv6 is routed, which leaves fe80::/10 and fc00::/7 on the LAN.
            if (cfg.allowLan) builder.addRoute("2000::", 3) else builder.addRoute("::", 0)
            // Excluding IPv6 ranges needs Android 13+; IPv4 ranges work everywhere.
            if (Build.VERSION.SDK_INT >= 33) {
                userV6.forEach { ip ->
                    runCatching {
                        builder.excludeRoute(IpPrefix(InetAddress.getByName(ip.substringBefore('/')), SplitTunnel.prefixLength(ip)))
                    }
                }
            }
        }
        cfg.dns.forEach { runCatching { builder.addDnsServer(it) } }
    }

    // --- DNS ----------------------------------------------------------------------------------

    private fun fixed(choice: DnsChoice, ipv6: Boolean): List<InetAddress> =
        (choice.v4 + if (ipv6) choice.v6 else emptyList()).map { InetAddress.getByName(it) }

    /**
     * The DNS servers of the network the phone is really on (this app is kept out of the tunnel, so
     * that is what Android reports). Servers that can't be reached from inside the tunnel are left out.
     */
    private fun systemDns(c: Context, ipv6: Boolean, allowLan: Boolean): List<InetAddress> {
        val cm = c.getSystemService(ConnectivityManager::class.java) ?: return emptyList()
        fun real(n: Network): Boolean {
            val caps = cm.getNetworkCapabilities(n) ?: return false
            return !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
        val net = runCatching { cm.activeNetwork }.getOrNull()?.takeIf(::real)
            ?: runCatching { cm.allNetworks.firstOrNull(::real) }.getOrNull()
            ?: return emptyList()
        val servers = runCatching { cm.getLinkProperties(net)?.dnsServers }.getOrNull() ?: return emptyList()
        return servers.filter { a ->
            when {
                a.isAnyLocalAddress || a.isLoopbackAddress || a.isLinkLocalAddress || a.isMulticastAddress -> false
                a is Inet6Address && !ipv6 -> false
                isLan(a) -> allowLan // only reachable when LAN traffic bypasses the tunnel
                else -> !isCgnat(a)
            }
        }.take(4)
    }

    private fun isLan(a: InetAddress): Boolean = when (a) {
        is Inet4Address -> a.isSiteLocalAddress
        is Inet6Address -> (a.address[0].toInt() and 0xFE) == 0xFC // fc00::/7
        else -> false
    }

    private fun isCgnat(a: InetAddress): Boolean =
        a is Inet4Address && a.address[0].toInt() and 0xFF == 100 && (a.address[1].toInt() and 0xC0) == 64

    private fun isPublic(a: InetAddress) =
        !(a.isAnyLocalAddress || a.isLoopbackAddress || a.isLinkLocalAddress || a.isMulticastAddress || isLan(a) || isCgnat(a))

    // --- routes -------------------------------------------------------------------------------

    /** IPv4 address ranges that stay on the local network: private, link-local and multicast. */
    private val V4_LAN = listOf(
        "10.0.0.0" to 8,
        "172.16.0.0" to 12,
        "192.168.0.0" to 16,
        "169.254.0.0" to 16,
        "224.0.0.0" to 4,
    )

    /** 0.0.0.0/0 minus [excluded], as the list of CIDR blocks VpnService needs (it has no "exclude" before Android 13). */
    private fun v4RoutesWithout(excluded: List<Pair<String, Int>>): List<Pair<String, Int>> {
        val ranges = excluded
            .mapNotNull { (ip, prefix) ->
                runCatching {
                    val size = 1L shl (32 - prefix)
                    val start = toLong(ip) and (size - 1).inv() and 0xFFFFFFFFL
                    start to start + size - 1
                }.getOrNull()
            }
            .sortedBy { it.first }
        // Merge overlapping or touching ranges so the walk below never goes backwards.
        val gaps = ArrayList<Pair<Long, Long>>()
        for (r in ranges) {
            val last = gaps.lastOrNull()
            if (last != null && r.first <= last.second + 1) gaps[gaps.lastIndex] = last.first to maxOf(last.second, r.second)
            else gaps += r
        }
        val out = ArrayList<Pair<String, Int>>()
        var cursor = 0L
        for ((start, end) in gaps) {
            if (start > cursor) rangeToCidrs(cursor, start - 1, out)
            cursor = end + 1
        }
        if (cursor <= 0xFFFFFFFFL) rangeToCidrs(cursor, 0xFFFFFFFFL, out)
        if (out.isEmpty()) out += "0.0.0.0" to 0 // everything excluded: keep a route rather than none
        return out
    }

    private fun rangeToCidrs(from: Long, to: Long, out: MutableList<Pair<String, Int>>) {
        var lo = from
        while (lo <= to) {
            var size = if (lo == 0L) 1L shl 32 else lo and -lo // biggest block that starts at lo
            while (size > to - lo + 1) size = size shr 1
            out += toIp(lo) to (32 - java.lang.Long.numberOfTrailingZeros(size))
            lo += size
        }
    }

    private fun toLong(ip: String): Long = ip.split('.').fold(0L) { acc, p -> (acc shl 8) or p.toLong() }

    private fun toIp(v: Long): String = "${v shr 24 and 255}.${v shr 16 and 255}.${v shr 8 and 255}.${v and 255}"
}
