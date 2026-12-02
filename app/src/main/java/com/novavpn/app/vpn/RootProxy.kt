package com.novavpn.app.vpn

import android.content.Context
import android.os.Process
import android.util.Log
import com.novavpn.app.core.XrayConfigBuilder.RootPorts
import com.novavpn.app.data.AppLog
import com.novavpn.app.data.AppSettings
import com.novavpn.app.data.SplitTunnel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * Root mode: instead of a VpnService tunnel, Xray runs in this app as a local proxy and root routing
 * pushes the phone's traffic into it, TCP and UDP.
 *
 *  - A bundled helper (`hev-socks5-tunnel`, run as root) creates a tun device and forwards everything it
 *    receives to Xray's local SOCKS inbound.
 *  - iptables `mangle` rules mark outgoing packets, and a policy-routing rule sends marked packets into the
 *    tun. LAN addresses, this app (whose own sockets are Xray's connection to the server) and split-tunnel
 *    exclusions keep their direct connection.
 *  - DNS (port 53) is marked for every uid, because Android's resolver sends it, not the app.
 *  - IPv6 is routed into the tun when the IPv6 setting is on, otherwise rejected so apps use IPv4.
 *  - Optionally, hotspot / USB-tethered clients are routed into the tun as well.
 *
 * Marking rules live in their own chains (NOVA_M_x / NOVA_6_x) and are swapped in by switching between two
 * generations (A / B), so changing settings while connected never opens a gap. A small root watchdog
 * removes everything if this app's process dies, so the internet can't be left pointing at a proxy that is gone.
 *
 * All root work runs on one background thread, in the order it was requested.
 */
object RootProxy {
    private const val TAG = "RootProxy"
    private const val OK = "NOVA_OK"

    private const val HELPER = "libhevsockstun.so" // the tun2socks executable, shipped as a native lib so it gets extracted
    private const val TUN = "utun7788"
    private const val TUN_V4 = "198.18.0.1/15"
    private const val TUN_V6 = "fdfe:dcba:9876::1/64"
    private const val TABLE = 2024
    private const val PRIORITY = 1000
    private const val MARK = 1
    private const val DNS_TETHER_UID = 1052 // netd forwards hotspot clients' DNS under this uid

    // Destinations that always stay direct: this-network, private, loopback, link-local, multicast, broadcast.
    private val LAN_V4 = listOf(
        "0.0.0.0/8", "10.0.0.0/8", "127.0.0.0/8", "169.254.0.0/16",
        "172.16.0.0/12", "192.168.0.0/16", "224.0.0.0/4", "240.0.0.0/4",
    )
    private val LAN_V6 = listOf("::1/128", "fe80::/10", "fc00::/7", "ff00::/8")

    private val dispatcher = Executors.newSingleThreadExecutor { r ->
        Thread(r, "nova-root").apply { isDaemon = true }
    }.asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)

    @Volatile private var ports: RootPorts? = null
    @Volatile private var gen = 'B' // generation that is installed; the next apply uses the other one
    @Volatile private var lanActive = false // hotspot rules are installed
    @Volatile private var verified = false
    private val applying = AtomicInteger(0)

    /** Set by [apply] when it worked but something non-fatal didn't (for example IPv6); shown on the Connected screen. */
    @Volatile
    var lastWarning: String? = null
        private set

    /** True while the routing rules are installed. */
    @Volatile
    var isActive = false
        private set

    // --- root access -----------------------------------------------------------------------

    /** Null when root works, otherwise a message for the user. The first call shows the root manager's prompt. */
    suspend fun ensureRoot(c: Context): String? {
        if (verified) return null
        val ok = withContext(Dispatchers.IO) { RootShell.check() }
        if (!ok) {
            AppLog.w(c, "root", "root access denied or unavailable (su check failed)")
            return "Root access was denied or isn't available. Allow Nova in your root manager " +
                "(Magisk, KernelSU or APatch) and try again."
        }
        verified = true
        AppLog.i(c, "root", "root access granted")
        AppSettings.setRootGranted(c.applicationContext, true)
        return null
    }

    // --- ports -----------------------------------------------------------------------------

    /** Last lines of the root helper's own logs (tun2socks and the cleanup watchdog), for Debug logs. */
    fun helperLogs(c: Context): List<String> {
        val p = Paths(c.applicationContext)
        fun tail(f: File, label: String): List<String> = runCatching {
            f.takeIf { it.exists() }?.readLines()?.filter { it.isNotBlank() }?.takeLast(60)?.map { "$label: ${it.take(300)}" }
        }.getOrNull().orEmpty()
        return tail(p.hevLog, "hev") + tail(p.wdLog, "watch")
    }

    /** The local SOCKS port and login root mode uses. Kept while rules are installed, so a reconnect reuses them. */
    @Synchronized
    fun ports(): RootPorts = ports ?: newPorts().also { ports = it }

    private fun newPorts(): RootPorts {
        // The SOCKS inbound is on loopback, where any app could reach it, so it gets a random login.
        val secret = UUID.randomUUID().toString().replace("-", "")
        return RootPorts(freeTcpPort(), user = secret.take(8), pass = secret.takeLast(24))
    }

    private fun loopback(): InetAddress = InetAddress.getByName("127.0.0.1")
    private fun freeTcpPort(): Int = ServerSocket(0, 1, loopback()).use { it.localPort }

    /** True once something accepts connections on 127.0.0.1:[port]; waits up to [timeoutMs] for Xray to bind it. */
    suspend fun waitListening(port: Int, timeoutMs: Long = 6000): Boolean = withContext(Dispatchers.IO) {
        val deadline = System.currentTimeMillis() + timeoutMs
        var up = false
        while (!up && System.currentTimeMillis() < deadline) {
            up = runCatching { Socket().use { it.connect(InetSocketAddress(loopback(), port), 300) } }.isSuccess
            if (!up) delay(200)
        }
        up
    }

    // --- apply / clear ---------------------------------------------------------------------

    /**
     * Installs the routing for [p]. Xray must already be listening on its SOCKS port.
     * Returns null on success, otherwise the reason (and nothing is left installed).
     */
    suspend fun apply(c: Context, p: RootPorts, net: TunnelNetwork.Config): String? {
        val app = c.applicationContext
        applying.incrementAndGet()
        try {
            return withContext(dispatcher) { applyNow(app, p, net) }
        } finally {
            applying.decrementAndGet()
        }
    }

    private fun clearNeeded(app: Context) =
        isActive || applying.get() > 0 || AppSettings.rootMode(app) || AppSettings.rootDirty(app)

    /** Removes every rule, the tun and the helper in the background. Does nothing if root mode was never used. */
    fun clearAsync(c: Context) {
        val app = c.applicationContext
        if (!clearNeeded(app)) return
        scope.launch { clearNow(app) }
    }

    /**
     * Like [clearAsync], but returns only once everything is gone. Call it BEFORE stopping Xray, so that
     * traffic is never routed to a proxy nobody serves. Queued behind any apply in progress.
     */
    suspend fun clear(c: Context) {
        val app = c.applicationContext
        if (!clearNeeded(app)) return
        withContext(dispatcher) { clearNow(app) }
    }

    private fun applyNow(app: Context, p: RootPorts, net: TunnelNetwork.Config): String? {
        val paths = Paths(app)
        if (!File(paths.helper).exists()) return "This build has no tun2socks helper, so root mode can't run."
        val plan = Plan.build(app, net)

        // Files the root shell reads: the helper's config (holds the SOCKS login, so it never goes into a
        // script) and the cleanup script the watchdog runs when this app dies.
        val config = helperConfig(p, plan, net.mtu)
        val restartHelper = runCatching { paths.cfg.readText() != config }.getOrDefault(true)
        runCatching {
            paths.dir.mkdirs()
            paths.cfg.writeText(config)
            paths.clean.writeText((HEADER + cleanupLines(paths)).joinToString("\n") + "\n")
        }.onFailure { return "Couldn't write root mode files (${it.message})" }

        val next = if (gen == 'A') 'B' else 'A'
        val previous = gen
        val hevPid = paths.hevPid.path
        val s = ArrayList<String>()
        s += HEADER

        // --- tun + helper (left running across reconnects, restarted when its config changed) ---
        if (restartHelper) s += "[ -f '$hevPid' ] && kill \"\$(cat '$hevPid')\" 2>/dev/null; rm -f '$hevPid'; sleep 0.5"
        s += "NH=\"\"; command -v nohup >/dev/null 2>&1 && NH=nohup"
        s += "if ! { [ -f '$hevPid' ] && kill -0 \"\$(cat '$hevPid')\" 2>/dev/null; }; then"
        s += "  [ -e /dev/net/tun ] || { mkdir -p /dev/net; mknod /dev/net/tun c 10 200; chmod 666 /dev/net/tun; }"
        s += "  \$NH '${paths.helper}' '${paths.cfg.path}' >'${paths.hevLog.path}' 2>&1 </dev/null &"
        s += "  echo \$! > '$hevPid'"
        s += "fi"
        s += "i=0; while [ \$i -lt 20 ]; do ip link show $TUN >/dev/null 2>&1 && break; sleep 0.3; i=\$((i+1)); done"
        s += "ip link show $TUN >/dev/null 2>&1 || { echo \"FAIL: tun device did not come up: \$(tail -n 3 '${paths.hevLog.path}' 2>&1)\"; exit 1; }"
        s += "q sh -c 'echo 0 > /proc/sys/net/ipv4/conf/$TUN/rp_filter; echo 0 > /proc/sys/net/ipv4/conf/all/rp_filter'"
        s += "q ip addr add $TUN_V4 dev $TUN"
        s += "must ip link set dev $TUN up"
        s += "must ip route replace default dev $TUN table $TABLE"
        s += "q ip rule del fwmark $MARK table $TABLE priority $PRIORITY"
        s += "must ip rule add fwmark $MARK table $TABLE priority $PRIORITY"
        val v6Tunnel = plan.ipv6 && plan.includeIps.isEmpty()
        if (v6Tunnel) {
            s += "q ip -6 addr add $TUN_V6 dev $TUN" // the helper already gave the tun this address; adding it again just says "exists"
            s += "w ip -6 route replace default dev $TUN table $TABLE"
            s += "q ip -6 rule del fwmark $MARK table $TABLE priority $PRIORITY"
            s += "w ip -6 rule add fwmark $MARK table $TABLE priority $PRIORITY"
        }

        // --- marking rules, in the spare generation, hooked in last ---
        s += dropGeneration(next)
        val mark = listOf("-j MARK --set-xmark $MARK")
        s += pipeline(
            "must", "\$IPT", "mangle", "NOVA_M_$next", plan, LAN_V4,
            plan.excludeIps.filter { ':' !in it }, plan.includeIps, mark, dnsMarks(plan),
        )
        // IPv6: routed into the tun, or rejected so apps fall back to IPv4. A failure here is only a warning,
        // but it matters: IPv6 that is neither would leave the phone on the real network.
        if (plan.includeIps.isEmpty()) {
            s += "if command -v ip6tables >/dev/null 2>&1; then"
            s += if (plan.ipv6) {
                pipeline(
                    "w", "\$IP6", "mangle", "NOVA_6_$next", plan, LAN_V6,
                    plan.excludeIps.filter { ':' in it }, emptyList(), mark, dnsMarks(plan),
                )
            } else {
                pipeline(
                    "w", "\$IP6", "filter", "NOVA_6_$next", plan, LAN_V6, emptyList(), emptyList(),
                    listOf("-j REJECT --reject-with icmp6-adm-prohibited"), emptyList(),
                )
            }
            s += "fi"
        }
        if (plan.lanShare) s += lanShareSetup(plan, v6Tunnel, net.xrayDns.firstOrNull { ':' !in it } ?: "1.1.1.1")
        s += dropGeneration(previous) // the new rules are live; retire the old ones
        s += "q ndc resolver flushdefaultif" // forget DNS answers cached before the proxy was on

        // Read the rules back: if they are not in the kernel right after installing, say so.
        s += "\$IPT -t mangle -S OUTPUT | grep -q NOVA_M_$next || echo \"FAIL: marking rules not present after install\""
        s += watchdog(paths, Process.myPid())
        s += "echo $OK"
        s += "exit 0"

        val result = RootShell.run(s.joinToString("\n"), timeoutSec = 30)
        val failures = result.failures
        val ok = !result.timedOut && OK in result.output && failures.isEmpty()
        if (!ok) {
            Log.w(TAG, "apply failed: ${result.output.take(400)}")
            AppLog.i(app, "root", "routing failed: ${result.output.take(300)}")
            verified = false
            clearNow(app, thorough = true)
            return when {
                result.timedOut -> "Root shell didn't respond. Check that Nova is allowed in your root manager."
                failures.isNotEmpty() ->
                    "Root routing failed (${failures.first().take(160)}). Your kernel may lack tun, iptables mangle or policy routing."
                else -> "Root command failed. Check that Nova is allowed in your root manager." +
                    result.output.trim().takeIf { it.isNotEmpty() }?.let { "\n${it.take(160)}" }.orEmpty()
            }
        }
        lastWarning = result.warnings.takeIf { it.isNotEmpty() }?.let {
            "IPv6 couldn't be set up, so some traffic may bypass the proxy (${it.first().take(80)})"
        }
        gen = next
        ports = p
        lanActive = plan.lanShare
        isActive = true
        AppSettings.setRootDirty(app, true)
        Log.i(TAG, "root routing installed (generation $next)")
        AppLog.i(app, "root", "routing installed (generation $next)")
        return null
    }

    /**
     * Removes everything. When this run knows what it installed, only that is removed, which makes a disconnect
     * quick (every command is a separate process). After a crash or a failed install it removes everything.
     */
    private fun clearNow(app: Context, thorough: Boolean = !isActive) {
        val paths = Paths(app)
        val s = ArrayList<String>()
        s += HEADER
        s += cleanupLines(paths, if (thorough) listOf('A', 'B') else listOf(gen), thorough || lanActive)
        s += "echo $OK"
        s += "exit 0"
        val result = RootShell.run(s.joinToString("\n"))
        if (OK in result.output) {
            AppSettings.setRootDirty(app, false)
        } else {
            Log.w(TAG, "clear did not confirm: ${result.output.take(200)}")
            AppLog.i(app, "root", "cleanup did not confirm: ${result.output.take(200)}")
        }
        isActive = false
        lanActive = false
        ports = null
        lastWarning = null
    }

    // --- what to proxy -----------------------------------------------------------------------

    /** Network, split-tunneling and hotspot settings, turned into uids and address ranges. */
    private class Plan(
        val selfUid: Int,
        val ipv6: Boolean,
        val lanShare: Boolean,
        val excludeUids: List<Int>,
        val includeUids: List<Int>,
        val excludeIps: List<String>,
        val includeIps: List<String>,
    ) {
        companion object {
            fun build(c: Context, net: TunnelNetwork.Config): Plan {
                val on = SplitTunnel.enabled(c)
                val including = on && SplitTunnel.including(c)
                val pm = c.packageManager
                fun uidsOf(inc: Boolean): List<Int> = SplitTunnel.apps(c, inc)
                    .filter { it != c.packageName }
                    .mapNotNull { pkg -> runCatching { pm.getApplicationInfo(pkg, 0).uid }.getOrNull() }
                    .distinct()
                return Plan(
                    selfUid = Process.myUid(),
                    ipv6 = net.ipv6,
                    lanShare = AppSettings.rootLanShare(c),
                    excludeUids = if (on && !including) uidsOf(false) else emptyList(),
                    includeUids = if (including) uidsOf(true) else emptyList(),
                    excludeIps = net.excludeIps,
                    includeIps = net.includeIps.filter { ':' !in it }, // IPv6 isn't routed with "only these addresses"
                )
            }
        }
    }

    /** Where root mode keeps its files: the helper binary and, in the app's private folder, config, pid files and the cleanup script. */
    private class Paths(app: Context) {
        val dir = File(app.filesDir, "root")
        val helper = File(app.applicationInfo.nativeLibraryDir, HELPER).path
        val cfg = File(dir, "hev.yml")
        val hevPid = File(dir, "hev.pid")
        val hevLog = File(dir, "hev.log")
        val clean = File(dir, "clean.sh")
        val wdPid = File(dir, "watch.pid")
        val wdLog = File(dir, "watch.log")
    }

    /** hev-socks5-tunnel's YAML: it creates the tun [TUN] and forwards everything to Xray's SOCKS inbound (TCP + UDP). */
    private fun helperConfig(p: RootPorts, plan: Plan, mtu: Int): String = buildString {
        val v6 = plan.ipv6 && plan.includeIps.isEmpty()
        appendLine("tunnel:")
        appendLine("  name: '$TUN'")
        appendLine("  mtu: $mtu")
        if (plan.lanShare) {
            // Forwarded hotspot packets can exceed the LAN MTU with offloading on.
            appendLine("  offload:")
            appendLine("    jumbo: false")
            if (v6) appendLine("    tso: false")
        }
        appendLine("  ipv4: '${TUN_V4.substringBefore('/')}'")
        if (v6) appendLine("  ipv6: '${TUN_V6.substringBefore('/')}'")
        appendLine("socks5:")
        appendLine("  port: ${p.socks}")
        appendLine("  address: '127.0.0.1'")
        appendLine("  udp: 'udp'")
        appendLine("  username: '${p.user}'")
        appendLine("  password: '${p.pass}'")
    }

    // --- script building -----------------------------------------------------------------------

    /**
     * `q` runs a command quietly, `must` prints "FAIL: <command>" when it fails, `w` prints "WARN: <command>".
     * (Not `r`: the Android shell, mksh, predefines `r` as an alias for `fc`, so a function of that name never runs.)
     */
    private val HEADER = listOf(
        "IPT=\"iptables -w\"",
        "IP6=\"ip6tables -w\"",
        "q() { \"\$@\" >/dev/null 2>&1; }",
        "must() { \"\$@\" || echo \"FAIL: \$*\"; }",
        "w() { \"\$@\" || echo \"WARN: \$*\"; }",
    )

    private fun chains(main: String) = listOf(main, "${main}_A", "${main}_I", "${main}_G")

    /**
     * DNS goes through the tun for every uid: Android's resolver (netd, a system uid) sends the queries, so
     * they can't be matched to an app. It runs before the LAN returns, so a query to the router's resolver is
     * tunneled too. Hotspot clients' DNS (forwarded under a tether uid) stays direct unless they are tunneled.
     * Not with "only these addresses" split tunneling: there DNS is meant to stay direct.
     */
    private fun dnsMarks(plan: Plan): List<String> {
        if (plan.includeIps.isNotEmpty()) return emptyList()
        return buildList {
            if (!plan.lanShare) add("-m owner --uid-owner $DNS_TETHER_UID -j RETURN")
            add("-p udp --dport 53 -j MARK --set-xmark $MARK")
            add("-p tcp --dport 53 -j MARK --set-xmark $MARK")
        }
    }

    /**
     * One table's rule set, as a chain tree hooked into OUTPUT for every uid:
     *
     *   main  : this app, [first] rules, LAN and excluded addresses/apps return; the rest goes on
     *   _A    : (include mode) only the listed apps continue
     *   _I    : (include mode) only the listed addresses continue
     *   _G    : the [terminal] rules
     *
     * The hook is added last, so no packet reaches a half-built chain.
     */
    private fun pipeline(
        run: String, tool: String, table: String, main: String, plan: Plan,
        lan: List<String>, excludeIps: List<String>, includeIps: List<String>,
        terminal: List<String>, first: List<String>,
    ): List<String> {
        val out = ArrayList<String>()
        fun add(chain: String, rule: String) { out += "$run $tool -t $table -A $chain $rule" }
        val a = "${main}_A"
        val i = "${main}_I"
        val g = "${main}_G"

        chains(main).forEach { out += "$run $tool -t $table -N $it" }

        add(main, "-m owner --uid-owner ${plan.selfUid} -j RETURN")
        first.forEach { add(main, it) }
        lan.forEach { add(main, "-d $it -j RETURN") }
        excludeIps.forEach { add(main, "-d $it -j RETURN") }
        plan.excludeUids.forEach { add(main, "-m owner --uid-owner $it -j RETURN") }
        val afterApps = if (includeIps.isNotEmpty()) i else g
        add(main, "-j ${if (plan.includeUids.isNotEmpty()) a else afterApps}")

        plan.includeUids.forEach { add(a, "-m owner --uid-owner $it -j $afterApps") }
        add(a, "-j RETURN")
        includeIps.forEach { add(i, "-d $it -j $g") }
        add(i, "-j RETURN")
        terminal.forEach { add(g, it) }

        out += "$run $tool -t $table -I OUTPUT 1 -j $main"
        return out
    }

    /** Unhooks and deletes one generation's chains. Quiet, so it is safe when they don't exist. */
    private fun dropGeneration(g: Char): List<String> {
        val out = ArrayList<String>()
        for ((tool, table, tag) in listOf(
            Triple("\$IPT", "mangle", "M"),
            Triple("\$IP6", "mangle", "6"),
            Triple("\$IP6", "filter", "6"),
        )) {
            val main = "NOVA_${tag}_$g"
            out += "q $tool -t $table -D OUTPUT -j $main"
            chains(main).forEach { out += "q $tool -t $table -F $it" }
            chains(main).forEach { out += "q $tool -t $table -X $it" }
        }
        return out
    }

    // --- hotspot / USB tethering -----------------------------------------------------------------

    private const val FWD = "NOVA_FWD"     // iptables filter FORWARD chain
    private const val FWD6 = "NOVA_6FWD"   // ip6tables filter FORWARD chain
    private const val PRE6 = "NOVA_6PRE"   // ip6tables mangle PREROUTING chain
    private const val DNS = "NOVA_DNS"     // iptables nat PREROUTING chain
    private val LAN_RULE_PREFS = listOf(5000, 5010, 5020, 5025, 5026, 5027, 5030, 5040, 5050, 6000)

    /**
     * Routes tethered clients through the tun too: forwarded packets are allowed to and from the tun, clients'
     * DNS is pointed at a public resolver so it is forwarded (and tunneled) instead of answered locally, and
     * policy rules send packets from private client ranges into the tun table. Their IPv6 is routed into the
     * tun, or rejected so it can't leak. Replaced as a whole on every apply; failures only warn.
     */
    private fun lanShareSetup(plan: Plan, v6Tunnel: Boolean, dns: String): List<String> {
        val out = ArrayList<String>()
        out += "q sh -c 'echo 1 > /proc/sys/net/ipv4/ip_forward'"
        out += lanShareCleanup()
        out += "w \$IPT -N $FWD"
        out += "w \$IPT -A $FWD -i $TUN -j ACCEPT"
        out += "w \$IPT -A $FWD -o $TUN -j ACCEPT"
        out += "w \$IPT -I FORWARD -j $FWD"
        // Clamp MSS so TLS doesn't fragment inside the tunnel.
        out += "w \$IPT -t mangle -A FORWARD -o $TUN -p tcp --tcp-flags SYN,RST SYN -j TCPMSS --set-mss 1350"
        out += "w \$IPT -t nat -N $DNS"
        listOf("10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16").forEach {
            out += "w \$IPT -t nat -A $DNS ! -i $TUN -d $it -p udp --dport 53 -j DNAT --to $dns"
        }
        out += "w \$IPT -t nat -A PREROUTING -j $DNS"
        // Policy routing: locally generated packets skip these; LAN stays on the main table; client ranges use the tun table.
        out += "q ip rule add iif lo goto 6000 pref 5000"
        out += "q ip rule add iif $TUN lookup main suppress_prefixlength 0 pref 5010"
        out += "q ip rule add iif $TUN goto 6000 pref 5020"
        out += "q ip rule add to 10.0.0.0/8 lookup main pref 5025"
        out += "q ip rule add to 172.16.0.0/12 lookup main pref 5026"
        out += "q ip rule add to 192.168.0.0/16 lookup main pref 5027"
        out += "q ip rule add from 10.0.0.0/8 lookup $TABLE pref 5030"
        out += "q ip rule add from 172.16.0.0/12 lookup $TABLE pref 5040"
        out += "q ip rule add from 192.168.0.0/16 lookup $TABLE pref 5050"
        out += "q ip rule add nop pref 6000"
        // IPv6 clients have a native global address that would otherwise bypass the proxy.
        out += "w \$IP6 -N $FWD6"
        out += "w \$IP6 -I FORWARD -j $FWD6"
        if (v6Tunnel) {
            out += "w \$IP6 -A $FWD6 -i $TUN -j ACCEPT"
            out += "w \$IP6 -A $FWD6 -o $TUN -j ACCEPT"
            out += "w \$IP6 -t mangle -N $PRE6"
            out += "w \$IP6 -t mangle -A $PRE6 ! -i $TUN -p udp --dport 53 -j MARK --set-xmark $MARK"
            out += "w \$IP6 -t mangle -A $PRE6 ! -i $TUN -p tcp --dport 53 -j MARK --set-xmark $MARK"
            LAN_V6.forEach { out += "w \$IP6 -t mangle -A $PRE6 ! -i $TUN -d $it -j RETURN" }
            out += "w \$IP6 -t mangle -A $PRE6 ! -i $TUN -j MARK --set-xmark $MARK"
            out += "w \$IP6 -t mangle -A PREROUTING -j $PRE6"
        }
        // Anything not sent into the tun is rejected rather than leaked out the real interface.
        out += "w \$IP6 -A $FWD6 -j REJECT --reject-with icmp6-no-route"
        return out
    }

    private fun lanShareCleanup(): List<String> {
        val out = ArrayList<String>()
        out += "q \$IPT -D FORWARD -j $FWD"
        out += "q \$IPT -F $FWD"
        out += "q \$IPT -X $FWD"
        out += "q \$IPT -t mangle -D FORWARD -o $TUN -p tcp --tcp-flags SYN,RST SYN -j TCPMSS --set-mss 1350"
        out += "q \$IPT -t nat -D PREROUTING -j $DNS"
        out += "q \$IPT -t nat -F $DNS"
        out += "q \$IPT -t nat -X $DNS"
        out += "q \$IP6 -D FORWARD -j $FWD6"
        out += "q \$IP6 -F $FWD6"
        out += "q \$IP6 -X $FWD6"
        out += "q \$IP6 -t mangle -D PREROUTING -j $PRE6"
        out += "q \$IP6 -t mangle -F $PRE6"
        out += "q \$IP6 -t mangle -X $PRE6"
        LAN_RULE_PREFS.forEach { out += "q ip rule del pref $it" }
        return out
    }

    // --- cleanup and watchdog --------------------------------------------------------------------

    private fun killWatchdog(paths: Paths) = listOf(
        "[ \"\$1\" = wd ] || { [ -f '${paths.wdPid.path}' ] && kill \"\$(cat '${paths.wdPid.path}')\" 2>/dev/null; }",
        "rm -f '${paths.wdPid.path}'",
    )

    /** Everything needed to undo root mode: both generations, hotspot sharing, routing, the tun and its helper. */
    private fun cleanupLines(
        paths: Paths, gens: List<Char> = listOf('A', 'B'), lan: Boolean = true,
    ): List<String> =
        listOf("echo clean-\$(date +%T)-\$1 >> '${paths.wdLog.path}'") +
            gens.flatMap { dropGeneration(it) } + (if (lan) lanShareCleanup() else emptyList()) + listOf(
            "q ip rule del fwmark $MARK table $TABLE priority $PRIORITY",
            "q ip -6 rule del fwmark $MARK table $TABLE priority $PRIORITY",
            "q ip route flush table $TABLE",
            "q ip -6 route flush table $TABLE",
            "q ip link set dev $TUN down",
            "[ -f '${paths.hevPid.path}' ] && kill \"\$(cat '${paths.hevPid.path}')\" 2>/dev/null",
            "rm -f '${paths.hevPid.path}'",
        ) + killWatchdog(paths)

    /** Background root shell that runs the cleanup once this process is gone. Started once. */
    private fun watchdog(paths: Paths, appPid: Int): List<String> = listOf(
        "NH=\"\"; command -v nohup >/dev/null 2>&1 && NH=nohup",
        "if ! { [ -f '${paths.wdPid.path}' ] && kill -0 \"\$(cat '${paths.wdPid.path}')\" 2>/dev/null; }; then",
        "  \$NH sh -c 'echo \$\$ > ${paths.wdPid.path}; echo watch-start-$appPid >> ${paths.wdLog.path}; " +
            "while kill -0 $appPid 2>/dev/null; do sleep 2; done; " +
            "echo app-gone-$appPid >> ${paths.wdLog.path}; sh ${paths.clean.path} wd' >/dev/null 2>&1 </dev/null &",
        "fi",
    )
}
