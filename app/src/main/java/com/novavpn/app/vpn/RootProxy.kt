package com.novavpn.app.vpn

import android.content.Context
import android.os.Process
import android.util.Log
import com.novavpn.app.core.XrayConfigBuilder.RootPorts
import com.novavpn.app.data.AppSettings
import com.novavpn.app.data.DebugLog
import com.novavpn.app.data.SplitTunnel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.ServerSocket
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * Root mode: instead of a VpnService tunnel, Xray runs in this app as a local proxy and root
 * iptables rules push the other apps' traffic into it.
 *
 *  - TCP of every app is redirected (nat REDIRECT) to [RedirectRelay], which reads the original
 *    destination (SO_ORIGINAL_DST) and forwards the connection to Xray's local SOCKS inbound. (Xray can't
 *    do the redirect part itself: that needs IP_TRANSPARENT, i.e. CAP_NET_ADMIN, which an app doesn't have.)
 *  - DNS (UDP 53) is redirected to an inbound that Xray answers itself, through the proxy.
 *  - Other UDP (QUIC, calls, games) can't be redirected without TPROXY, which needs Xray to run as
 *    root, so it is rejected instead of leaking. Browsers fall back from QUIC to TCP by themselves.
 *  - IPv6 is rejected so apps use IPv4.
 *  - Only normal apps (uid >= 10000) are touched. System and root processes and this app (whose
 *    own sockets are Xray's connection to the server) keep their direct connection.
 *
 * Rules live in their own chains (NOVA_N_x / NOVA_F_x / NOVA_6_x) and are swapped in by switching
 * between two generations (A / B), so changing settings while connected never opens a gap.
 * A small root watchdog removes the rules if this app's process dies, so the internet can't be
 * left pointing at a proxy that is gone.
 *
 * All root work runs on one background thread, in the order it was requested.
 */
object RootProxy {
    private const val TAG = "RootProxy"

    /** Owner match for "a normal app": system, root and daemon uids (below 10000) are never touched. */
    private const val APP_UIDS = "10000-2147483647"
    private const val CLEAN_PATH = "/data/local/tmp/nova_root_clear.sh"
    private const val PID_PATH = "/data/local/tmp/nova_root_watch.pid"
    private const val OK = "NOVA_OK"
    private const val WD_LOG = "/data/local/tmp/nova_root_watch.log"

    private val LAN_V4 = listOf("10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16", "169.254.0.0/16", "224.0.0.0/4")
    private val LAN_V6 = listOf("fe80::/10", "fc00::/7", "ff00::/8")

    private val dispatcher = Executors.newSingleThreadExecutor { r ->
        Thread(r, "nova-root").apply { isDaemon = true }
    }.asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)

    @Volatile private var ports: RootPorts? = null
    @Volatile private var gen = 'B' // generation that is installed; the next apply uses the other one
    @Volatile private var verified = false
    private val applying = AtomicInteger(0)

    /** Set by [apply] when it worked but something non-fatal didn't (for example IPv6 couldn't be blocked); shown on the Connected screen. */
    @Volatile
    var lastWarning: String? = null
        private set

    /** True while redirect rules are installed. */
    @Volatile
    var isActive = false
        private set

    // --- root access -----------------------------------------------------------------------

    /** Null when root works, otherwise a message for the user. The first call shows the root manager's prompt. */
    suspend fun ensureRoot(c: Context): String? {
        if (verified) return null
        val ok = withContext(Dispatchers.IO) { RootShell.check() }
        if (!ok) {
            return "Root access was denied or isn't available. Allow Nova in your root manager " +
                "(Magisk, KernelSU or APatch) and try again."
        }
        verified = true
        AppSettings.setRootGranted(c.applicationContext, true)
        return null
    }

    // --- ports -----------------------------------------------------------------------------

    /** The local ports root mode uses. Kept for as long as rules are installed, so a reconnect reuses them. */
    @Synchronized
    fun ports(): RootPorts = ports ?: newPorts().also { ports = it }

    private fun newPorts(): RootPorts {
        val relay = freeTcpPort()
        var socks = freeTcpPort()
        while (socks == relay) socks = freeTcpPort()
        // The SOCKS inbound is on loopback, where any app could reach it, so it gets a random login.
        val secret = UUID.randomUUID().toString().replace("-", "")
        return RootPorts(relay, socks, freeUdpPort(), user = secret.take(8), pass = secret.takeLast(24))
    }

    private fun loopback(): InetAddress = InetAddress.getByName("127.0.0.1")
    private fun freeTcpPort(): Int = ServerSocket(0, 1, loopback()).use { it.localPort }
    private fun freeUdpPort(): Int = DatagramSocket(0, loopback()).use { it.localPort }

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
     * Installs the redirect rules for [p]. Xray must already be listening on those ports.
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

    /** Removes every rule (and the watchdog) in the background. Does nothing if root mode was never used. */
    fun clearAsync(c: Context) {
        val app = c.applicationContext
        if (!clearNeeded(app)) return
        scope.launch { clearNow(app) }
    }

    /**
     * Like [clearAsync], but returns only once the rules are gone. Call it BEFORE stopping Xray, so that
     * traffic is never redirected to a port nobody listens on. Queued behind any apply in progress.
     */
    suspend fun clear(c: Context) {
        val app = c.applicationContext
        if (!clearNeeded(app)) return
        withContext(dispatcher) { clearNow(app) }
    }

    /** True while the redirect rules are really in the kernel's nat table (they can be removed behind our back). */
    suspend fun installed(): Boolean = withContext(dispatcher) {
        if (!this@RootProxy.isActive) return@withContext false
        val r = RootShell.run("iptables -w -t nat -S OUTPUT | grep -c NOVA_N_$gen", timeoutSec = 10)
        val count = r.output.trim().lineSequence().lastOrNull()?.trim()?.toIntOrNull() ?: 0
        DebugLog.i(TAG, "check: $count Nova nat rule(s) in kernel (exit=${r.exitCode}${if (r.timedOut) ", timed out" else ""})")
        count > 0
    }

    /** What root sees right now (rules, watchdog log, processes), as text for the Debug logs screen. */
    suspend fun snapshot(): String = withContext(dispatcher) {
        val script = listOf(
            "echo '-- id'; id",
            "echo '-- nat OUTPUT'; iptables -w -t nat -S OUTPUT 2>&1",
            "echo '-- filter OUTPUT'; iptables -w -t filter -S OUTPUT 2>&1",
            "echo '-- Nova nat chains'; iptables -w -t nat -S 2>&1 | grep NOVA",
            "echo '-- ip6 filter OUTPUT'; ip6tables -w -t filter -S OUTPUT 2>&1",
            "echo '-- watchdog log'; cat $WD_LOG 2>&1",
            "echo '-- watchdog pid / cleanup script'; cat $PID_PATH 2>&1; ls -l $CLEAN_PATH 2>&1",
            "echo '-- processes'; ps -A 2>&1 | grep -i -E 'nova|sleep'",
        ).joinToString("\n")
        val r = RootShell.run(script, 20)
        val relay = "-- relay\nrunning=${RedirectRelay.isRunning}, ${RedirectRelay.stats()}\n"
        relay + if (r.timedOut) "Root shell timed out (is Nova allowed in your root manager?)\n${r.output}" else r.output
    }

    /**
     * Writes what this device offers (kernel, SELinux, iptables, the kernel options root mode needs) into the
     * debug log, so a failure on one phone can be told apart from a failure on another. Never fails the connection.
     */
    suspend fun logEnvironment() = withContext(dispatcher) {
        val script = listOf(
            "echo '-- shell context'; id -Z 2>&1",
            "echo '-- kernel'; uname -r -m 2>&1",
            "echo '-- selinux'; getenforce 2>&1",
            "echo '-- iptables'; iptables -V 2>&1",
            "echo '-- kernel options'; zcat /proc/config.gz 2>&1 | grep -E 'NETFILTER_XT_MATCH_OWNER|TARGET_REDIRECT|CONFIG_NF_NAT|CONFIG_NF_CONNTRACK=|IP_NF_NAT|TARGET_REJECT|INET_DIAG_DESTROY' | grep -v '^#' || echo '(/proc/config.gz not available)'",
            "echo '-- left over from before'; iptables -w -t nat -S 2>&1 | grep -c NOVA",
        ).joinToString("\n")
        val r = RootShell.run(script, 15)
        DebugLog.block(TAG, "root environment${if (r.timedOut) " (timed out)" else ""}", r.output)
    }

    private fun applyNow(app: Context, p: RootPorts, net: TunnelNetwork.Config): String? {
        val plan = Plan.build(app, p, net)
        val next = if (gen == 'A') 'B' else 'A'
        val previous = gen

        val s = ArrayList<String>()
        s += HEADER
        s += "command -v iptables >/dev/null 2>&1 || { echo \"FAIL: iptables not found\"; exit 1; }"
        s += dropGeneration(next)

        // IPv4: nat redirects TCP and DNS, filter rejects the UDP that can't be redirected.
        s += pipeline(
            "must", "\$IPT", "nat", "NOVA_N_$next", plan, LAN_V4, "127.0.0.0/8",
            plan.excludeIps, plan.includeIps,
            listOf(
                "-p tcp -j REDIRECT --to-ports ${p.tcp}",
                "-p udp --dport 53 -j REDIRECT --to-ports ${p.dns}",
            ),
        )
        s += pipeline(
            "must", "\$IPT", "filter", "NOVA_F_$next", plan, LAN_V4, "127.0.0.0/8",
            plan.excludeIps, plan.includeIps,
            listOf("-p udp -j REJECT --reject-with icmp-port-unreachable"),
        )
        // DNS. An app doesn't send its own DNS queries: Android's resolver (netd) does, under a system uid
        // below 10000 that the app rules above never match. Without this, DNS bypasses the proxy and can be
        // poisoned by the local network. So DNS is redirected for every uid except this app (Xray's own
        // lookups). It must come before the LAN return rules, or a query to the router's resolver is skipped.
        // Not with "only these addresses" split tunneling: there DNS is meant to stay direct.
        if (plan.includeIps.isEmpty()) s += dnsRedirect(next, plan.selfUid, p.dns)
        // IPv6: rejected so apps fall back to IPv4. A failure here is only a warning, but it matters:
        // IPv6 that isn't rejected would leave the phone on the real network.
        if (plan.includeIps.isEmpty()) {
            s += "if command -v ip6tables >/dev/null 2>&1; then"
            s += pipeline(
                "w", "\$IP6", "filter", "NOVA_6_$next", plan, if (plan.allowLan) LAN_V6 else emptyList(), "::1/128",
                emptyList(), emptyList(),
                listOf(
                    "-p tcp -j REJECT --reject-with tcp-reset",
                    "-p udp -j REJECT --reject-with icmp6-port-unreachable",
                ),
            )
            s += "fi"
        }
        s += dropGeneration(previous) // the new rules are live; retire the old ones
        // Rules only catch new connections. Drop the ones apps already had (and cached DNS answers) so
        // they reconnect through the proxy instead of carrying on directly.
        s += listOf(
            "q conntrack -F",
            "q ss -t -K state established",
            "q ndc resolver flushdefaultif",
        )
        // Read the rules back: if they are not in the kernel right after installing, say so.
        s += "\$IPT -t nat -S OUTPUT | grep -q NOVA_N_$next || echo \"FAIL: nat rules not present after install\""
        s += writeCleanupScript()
        s += watchdog(Process.myPid())
        s += "echo $OK"
        s += "exit 0"

        val result = RootShell.run(s.joinToString("\n"))
        DebugLog.block(
            TAG, "apply: generation $next, exit=${result.exitCode}${if (result.timedOut) ", TIMED OUT" else ""}, " +
                "tcp port ${p.tcp}, dns port ${p.dns}, ${s.size} commands",
            result.output,
        )
        val failures = result.failures
        val ok = !result.timedOut && OK in result.output && failures.isEmpty()
        if (!ok) {
            verified = false
            clearNow(app)
            return when {
                result.timedOut -> "Root shell didn't respond. Check that Nova is allowed in your root manager."
                failures.isNotEmpty() ->
                    "Root rules failed (${failures.first().take(120)}). Your kernel may not support iptables owner match or REDIRECT."
                else -> "Root command failed. Check that Nova is allowed in your root manager." +
                    result.output.trim().takeIf { it.isNotEmpty() }?.let { "\n${it.take(160)}" }.orEmpty()
            }
        }
        lastWarning = result.warnings.takeIf { it.isNotEmpty() }?.let {
            "IPv6 couldn't be blocked, so some traffic may bypass the proxy (${it.first().take(80)})"
        }
        gen = next
        ports = p
        isActive = true
        AppSettings.setRootDirty(app, true)
        Log.i(TAG, "rules installed (generation $next)")
        return null
    }

    private fun clearNow(app: Context) {
        val s = ArrayList<String>()
        s += HEADER
        s += cleanupLines()
        s += "echo $OK"
        s += "exit 0"
        val result = RootShell.run(s.joinToString("\n"))
        DebugLog.i(TAG, "clear: ${if (OK in result.output) "done" else "NOT confirmed"} (exit=${result.exitCode})")
        if (OK in result.output) {
            AppSettings.setRootDirty(app, false)
        } else {
            Log.w(TAG, "clear did not confirm: ${result.output.take(200)}")
        }
        // The rules are gone (or removal failed and nothing here can improve that): stop the relay too.
        RedirectRelay.stop()
        isActive = false
        ports = null
        lastWarning = null
    }

    // --- what to proxy -----------------------------------------------------------------------

    /** Network and split-tunneling settings, turned into uids and IPv4 ranges. */
    private class Plan(
        val selfUid: Int,
        val allowLan: Boolean,
        val excludeUids: List<Int>,
        val includeUids: List<Int>,
        val excludeIps: List<String>,
        val includeIps: List<String>,
    ) {
        companion object {
            fun build(c: Context, p: RootPorts, net: TunnelNetwork.Config): Plan {
                val on = SplitTunnel.enabled(c)
                val including = on && SplitTunnel.including(c)
                val pm = c.packageManager
                fun uidsOf(inc: Boolean): List<Int> = SplitTunnel.apps(c, inc)
                    .filter { it != c.packageName }
                    .mapNotNull { pkg -> runCatching { pm.getApplicationInfo(pkg, 0).uid }.getOrNull() }
                    .distinct()
                return Plan(
                    selfUid = Process.myUid(),
                    allowLan = net.allowLan,
                    excludeUids = if (on && !including) uidsOf(false) else emptyList(),
                    includeUids = if (including) uidsOf(true) else emptyList(),
                    // IPv6 ranges can't apply: IPv6 is rejected in root mode.
                    excludeIps = net.excludeIps.filter { ':' !in it },
                    includeIps = net.includeIps.filter { ':' !in it },
                )
            }
        }
    }

    // --- script building -----------------------------------------------------------------------

    /** `q` runs a command quietly, `must` prints "FAIL: <command>" when it fails, `w` prints "WARN: <command>". */
    private val HEADER = listOf(
        "IPT=\"iptables -w\"",
        "IP6=\"ip6tables -w\"",
        "q() { \"\$@\" >/dev/null 2>&1; }",
        "must() { \"\$@\" || echo \"FAIL: \$*\"; }",
        "w() { \"\$@\" || echo \"WARN: \$*\"; }",
    )

    private fun chains(main: String) = listOf(main, "${main}_A", "${main}_I", "${main}_G")

    /**
     * One table's rule set, as a chain tree hooked into OUTPUT for normal apps:
     *
     *   main  : this app, loopback, LAN and excluded addresses/apps return; the rest goes on
     *   _A    : (include mode) only the listed apps continue
     *   _I    : (include mode) only the listed addresses continue
     *   _G    : the [terminal] rules
     *
     * The hook is added last, so no packet reaches a half-built chain.
     */
    private fun pipeline(
        run: String, tool: String, table: String, main: String, plan: Plan,
        lan: List<String>, loop: String,
        excludeIps: List<String>, includeIps: List<String>,
        terminal: List<String>,
    ): List<String> {
        val out = ArrayList<String>()
        fun add(chain: String, rule: String) { out += "$run $tool -t $table -A $chain $rule" }
        val a = "${main}_A"
        val i = "${main}_I"
        val g = "${main}_G"

        chains(main).forEach { out += "$run $tool -t $table -N $it" }

        add(main, "-m owner --uid-owner ${plan.selfUid} -j RETURN")
        add(main, "-d $loop -j RETURN")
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

        out += "$run $tool -t $table -I OUTPUT 1 -m owner --uid-owner $APP_UIDS -j $main"
        return out
    }

    /** nat chain that sends every uid's DNS (UDP 53) to Xray's DNS inbound, except this app's own. */
    private fun dnsRedirect(gen: Char, selfUid: Int, dnsPort: Int): List<String> {
        val chain = "NOVA_D_$gen"
        return listOf(
            "must \$IPT -t nat -N $chain",
            "must \$IPT -t nat -A $chain -m owner --uid-owner $selfUid -j RETURN",
            "must \$IPT -t nat -A $chain -d 127.0.0.0/8 -j RETURN",
            "must \$IPT -t nat -A $chain -p udp --dport 53 -j REDIRECT --to-ports $dnsPort",
            "must \$IPT -t nat -I OUTPUT 1 -j $chain",
        )
    }

    /** Unhooks and deletes one generation's chains. Quiet, so it is safe when they don't exist. */
    private fun dropGeneration(g: Char): List<String> {
        val out = ArrayList<String>()
        val dns = "NOVA_D_$g"
        out += "q \$IPT -t nat -D OUTPUT -j $dns"
        out += "q \$IPT -t nat -F $dns"
        out += "q \$IPT -t nat -X $dns"
        for ((tool, table, tag) in listOf(
            Triple("\$IPT", "nat", "N"),
            Triple("\$IPT", "filter", "F"),
            Triple("\$IP6", "filter", "6"),
        )) {
            val main = "NOVA_${tag}_$g"
            out += "q $tool -t $table -D OUTPUT -m owner --uid-owner $APP_UIDS -j $main"
            chains(main).forEach { out += "q $tool -t $table -F $it" }
            chains(main).forEach { out += "q $tool -t $table -X $it" }
        }
        return out
    }

    private fun killWatchdog() = listOf(
        "[ \"\$1\" = wd ] || { [ -f $PID_PATH ] && kill \"\$(cat $PID_PATH)\" 2>/dev/null; }",
        "rm -f $PID_PATH",
    )

    /** Everything needed to undo root mode, both generations. */
    private fun cleanupLines() =
        listOf("echo clean-\$(date +%T)-\$1 >> $WD_LOG") + dropGeneration('A') + dropGeneration('B') + killWatchdog()

    /** A copy of the cleanup on disk, which the watchdog runs when the app dies. */
    private fun writeCleanupScript(): List<String> =
        listOf("cat > $CLEAN_PATH <<'NOVA_EOF'") + HEADER + cleanupLines() + listOf("NOVA_EOF")

    /** Background root shell that removes the rules once this process is gone. Started once. */
    private fun watchdog(appPid: Int): List<String> = listOf(
        "NH=\"\"; command -v nohup >/dev/null 2>&1 && NH=nohup",
        "if ! { [ -f $PID_PATH ] && kill -0 \"\$(cat $PID_PATH)\" 2>/dev/null; }; then",
        "  \$NH sh -c 'echo \$\$ > $PID_PATH; echo watch-start-$appPid >> $WD_LOG; while kill -0 $appPid 2>/dev/null; do sleep 2; done; echo app-gone-$appPid >> $WD_LOG; sh $CLEAN_PATH wd'" +
            " >/dev/null 2>&1 </dev/null &",
        "fi",
    )
}
