package com.novavpn.app.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.TrafficStats
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.novavpn.app.MainActivity
import com.novavpn.app.R
import com.novavpn.app.core.ServerLink
import com.novavpn.app.core.XrayConfigBuilder
import com.novavpn.app.core.XrayCore
import com.novavpn.app.data.AppSettings
import com.novavpn.app.data.DebugLog
import com.novavpn.app.data.SplitTunnel
import com.novavpn.app.widget.NovaWidget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.UnknownHostException

class NovaVpnService : VpnService() {

    /** What the user asked to connect to. */
    private class Target(val id: String?, val label: String, val link: String)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tun: ParcelFileDescriptor? = null
    private var connectJob: Job? = null
    private var speedJob: Job? = null

    private var netCallback: ConnectivityManager.NetworkCallback? = null

    /** Pinged when the device's default network changed or came back; wakes the health check and reconnect waits. */
    private val netSignal = Channel<Unit>(Channel.CONFLATED)

    override fun onCreate() {
        super.onCreate()
        DebugLog.attach(applicationContext)
        // Keep the home screen widget in step with the tunnel.
        scope.launch { VpnController.state.collect { NovaWidget.refresh(applicationContext) } }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            VpnController.ACTION_START -> {
                val link = intent.getStringExtra(VpnController.EXTRA_LINK)
                val label = intent.getStringExtra(VpnController.EXTRA_LABEL) ?: "Nova VPN"
                val id = intent.getStringExtra(VpnController.EXTRA_ID)
                if (link == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                DebugLog.i(LOG, "start requested: $label, mode=${if (AppSettings.rootMode(this)) "root" else "vpn"}")
                enterForeground(notification("Connecting…", label))
                watchNetwork()
                val target = Target(id, label, link)
                val previous = connectJob
                connectJob = scope.launch {
                    previous?.cancelAndJoin()
                    runSession(target)
                }
            }

            VpnController.ACTION_STOP -> disconnect()
        }
        return START_NOT_STICKY
    }

    // --- session: connect, watch, reconnect -----------------------------------------------------

    /**
     * Lives as long as the user wants to be connected. The first connection failing ends it with the
     * reason. Once connected, a dropped tunnel is either retried ("Reconnect automatically"), held
     * shut ("Kill switch"), or reported as an error, depending on the settings.
     */
    private suspend fun runSession(t: Target) {
        connectOnce(t, reconnecting = false)?.let { failSession(it); return }

        while (true) {
            var reason = watchTunnel()
            val killSwitch = AppSettings.killSwitch(this)
            DebugLog.w(LOG, "tunnel dropped: $reason (killSwitch=$killSwitch, autoReconnect=${AppSettings.autoReconnect(this)})")

            if (!AppSettings.autoReconnect(this)) {
                if (!killSwitch) { failSession(reason); return }
                blockTraffic(t.label)
                VpnController.update {
                    VpnState(VpnStatus.Blocked, t.id, t.label, warning = "$reason. Traffic is blocked until you reconnect or disconnect.")
                }
                notifyUpdate(notification("Traffic blocked", t.label))
                awaitCancellation()
            }

            // Reconnect, backing off between attempts. With the kill switch on, nothing leaks meanwhile.
            if (killSwitch) blockTraffic(t.label) else XrayCore.stop()
            var attempt = 0
            while (true) {
                VpnController.update {
                    VpnState(VpnStatus.Connecting, t.id, t.label, warning = "$reason – reconnecting…")
                }
                notifyUpdate(notification("Reconnecting…", t.label))
                val pause = RECONNECT_DELAYS_MS[minOf(attempt, RECONNECT_DELAYS_MS.lastIndex)]
                withTimeoutOrNull(pause) { netSignal.receive() } // a network change cuts the wait short
                DebugLog.i(LOG, "reconnect attempt ${attempt + 1}")
                val error = connectOnce(t, reconnecting = true)
                if (error == null) break
                reason = error.lineSequence().first()
                attempt++
                if (attempt < MAX_RECONNECT_ATTEMPTS) continue

                // Out of attempts.
                if (!killSwitch) { failSession(error); return }
                VpnController.update {
                    VpnState(VpnStatus.Blocked, t.id, t.label, warning = "Couldn't reconnect ($reason). Traffic is blocked until the network changes or you disconnect.")
                }
                notifyUpdate(notification("Traffic blocked", t.label))
                netSignal.receive() // wait for the network to change, then try a fresh round
                attempt = 0
            }
        }
    }

    /**
     * Brings the tunnel up. Returns null on success, otherwise the reason it failed. On failure the
     * core is stopped but the tunnel interface is left as it is: the caller either closes it
     * ([failSession]) or keeps it to block traffic.
     */
    private suspend fun connectOnce(t: Target, reconnecting: Boolean): String? {
        if (!reconnecting) {
            VpnController.update { VpnState(VpnStatus.Connecting, t.id, t.label) }
            VpnController.setSpeed(Speed())
        }
        try {
            speedJob?.cancel()
            XrayCore.stop()

            val server = ServerLink.parse(t.link)
            DebugLog.i(LOG, "connecting: ${server.protocol}/${server.network}/${server.security}, mode=${if (AppSettings.rootMode(applicationContext)) "root" else "vpn"}, reconnecting=$reconnecting")
            if (server.host.endsWith("example.com") || "REPLACE" in t.link) {
                error("This is a placeholder server. Add your real server with the + button in Regions.")
            }
            preflight(server)
            DebugLog.i(LOG, "server reachable")

            val logFile = XrayCore.logFile(applicationContext)
            runCatching { logFile.delete() }
            // One snapshot of the Network settings for both the interface and the Xray config.
            val net = TunnelNetwork.load(applicationContext)

            if (AppSettings.rootMode(applicationContext)) {
                // Root mode: Xray listens locally and root iptables rules send the apps' traffic to it
                // (TCP through RedirectRelay, DNS straight to Xray).
                RootProxy.ensureRoot(applicationContext)?.let { error(it) }
                DebugLog.i(LOG, "root access ok")
                if (!reconnecting) RootProxy.logEnvironment()
                // Before touching anything: can this device read where redirected connections were going?
                OriginalDst.selfTest()?.let { error(it) }
                val ports = RootProxy.ports()
                // IPv6 is rejected by the rules in this mode, so Xray should not hand out IPv6 answers.
                val config = XrayConfigBuilder.build(
                    server, logFile.absolutePath, net.xrayDns, net.mtu, ipv6 = false, rootPorts = ports,
                )
                XrayCore.start(applicationContext, config, 0)

                delay(600)
                check(XrayCore.isRunning) { "Xray core failed to start" }
                // The core can report "running" without having opened the inbound. Redirecting traffic to a
                // port nobody serves would cut the internet, so make sure everything is really there first.
                DebugLog.i(LOG, "core running=${XrayCore.isRunning}, waiting for its SOCKS port 127.0.0.1:${ports.socks}")
                check(RootProxy.waitListening(ports.socks)) {
                    "Xray started but isn't listening on its local port ${ports.socks}. See the core log in Debug logs."
                }
                RedirectRelay.start(ports)?.let { error(it) }
                check(RedirectRelay.isRunning) { "The redirect relay isn't running" }

                // The rules go in last: until then nothing points at the proxy.
                RootProxy.apply(applicationContext, ports, net)?.let { error(it) }
                DebugLog.i(LOG, "root rules installed")
                // Switched from VPN mode while connected: the rules are live, so the old interface can go.
                val previous = tun
                tun = null
                runCatching { previous?.close() }
            } else {
                // Switched from root mode while connected: take its rules out.
                RootProxy.clearAsync(applicationContext)
                val config = XrayConfigBuilder.build(server, logFile.absolutePath, net.xrayDns, net.mtu, net.ipv6)

                // Establishing again replaces the previous interface, so a blocking one never has a gap.
                val pfd = newBuilder(t.label, net).establish() ?: error("VPN permission was revoked")
                val previous = tun
                tun = pfd
                runCatching { previous?.close() }

                XrayCore.start(applicationContext, config, pfd.fd)

                delay(600)
                check(XrayCore.isRunning) { "Xray core failed to start" }
            }

            DebugLog.i(LOG, "connected")
            VpnController.update {
                VpnState(
                    VpnStatus.Connected, t.id, t.label, connectedAtMs = System.currentTimeMillis(),
                    warning = if (AppSettings.rootMode(applicationContext)) RootProxy.lastWarning else null,
                )
            }
            notifyUpdate(notification("Connected", t.label))
            startSpeedMonitor()
            verifyTunnel(t.id)
            return null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            val reason = e.message ?: "Connection failed"
            val detail = XrayCore.logTail(applicationContext)
            DebugLog.e(LOG, "connect failed: $reason" + (detail?.let { "\ncore log: $it" } ?: ""))
            XrayCore.stop()
            return if (detail != null && detail !in reason) "$reason\n$detail" else reason
        }
    }

    /** Returns the reason once the tunnel stops working. Suspends for as long as it is healthy. */
    private suspend fun watchTunnel(): String {
        var failures = 0
        var sinceProbe = 0L
        while (true) {
            // Check every few seconds, or soon after the device switched networks.
            val networkChanged = withTimeoutOrNull(WATCH_TICK_MS) { netSignal.receive(); true } == true
            if (networkChanged) delay(NETWORK_SETTLE_MS)
            sinceProbe += if (networkChanged) NETWORK_SETTLE_MS else WATCH_TICK_MS

            if (!XrayCore.isRunning) return "Connection lost"

            if (networkChanged || sinceProbe >= PROBE_EVERY_MS) {
                sinceProbe = 0
                // Null = this libv2ray build can't measure; then only "core stopped" counts as a drop.
                val ms = XrayCore.measureDelay(PROBE_URL)
                if (ms != null && ms < 0) {
                    failures++
                    // Right after a network change one failed request is enough; otherwise ask twice.
                    if (networkChanged || failures >= 2) return "Server stopped responding"
                } else {
                    failures = 0
                }
            }
        }
    }

    /** Ends the session with an error the UI shows on the home screen. */
    private suspend fun failSession(reason: String) {
        DebugLog.e(LOG, "session ended: ${reason.lineSequence().first()}")
        speedJob?.cancel()
        RootProxy.clear(applicationContext) // rules first, then the core: never redirect to a dead port
        teardownCore(clearRules = false)
        VpnController.update { VpnState(error = reason) }
        VpnController.setSpeed(Speed())
        stopWatchingNetwork()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun newBuilder(label: String, net: TunnelNetwork.Config = TunnelNetwork.load(applicationContext)): Builder {
        val builder = Builder().setSession(label)
        TunnelNetwork.apply(builder, net)
        // Split tunneling; also keeps Xray's own outbound sockets out of the tunnel.
        SplitTunnel.apply(builder, applicationContext)
        return builder
    }

    /**
     * Kill switch: stops the core but keeps a tunnel interface nothing reads from (in root mode, the redirect rules). Apps still send
     * into it and the packets go nowhere, so nothing reaches the network outside the VPN.
     */
    private fun blockTraffic(label: String) {
        XrayCore.stop()
        // Root mode: the redirect rules stay and point at a closed port, so nothing gets out.
        if (RootProxy.isActive) return
        val previous = tun
        tun = runCatching { newBuilder(label).establish() }.getOrNull()
        runCatching { previous?.close() }
    }

    // --- network changes ------------------------------------------------------------------------

    private fun watchNetwork() {
        if (netCallback != null) return
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            private var last: Network? = null
            private var lost = false

            override fun onAvailable(network: Network) {
                // The first callback just reports the current network; only a switch or a return counts.
                if (lost || (last != null && last != network)) netSignal.trySend(Unit)
                last = network
                lost = false
            }

            override fun onLost(network: Network) {
                if (network == last) lost = true
            }
        }
        // This app is kept out of the tunnel, so this is the real (underlying) network.
        if (runCatching { cm.registerDefaultNetworkCallback(callback) }.isSuccess) netCallback = callback
    }

    private fun stopWatchingNetwork() {
        val callback = netCallback ?: return
        netCallback = null
        runCatching { getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(callback) }
        netSignal.tryReceive()
    }

    /** Fails fast, with a readable reason, when the server can't even be resolved or reached. */
    private fun preflight(s: ServerLink) {
        if (s.isUdpOnly) return
        // Root mode, reconnecting: the rules are still installed and the core is stopped, so a DNS lookup now
        // would be redirected to a port nobody answers on. Xray resolves the server itself once it is up.
        if (RootProxy.isActive && !isIpLiteral(s.host)) {
            DebugLog.i(LOG, "skipping the server lookup: DNS is redirected to the stopped core")
            return
        }
        val addr = try {
            InetAddress.getByName(s.host)
        } catch (e: UnknownHostException) {
            error("Can't resolve ${s.host}. Check the address and your internet connection.")
        }
        try {
            Socket().use { it.connect(InetSocketAddress(addr, s.port), 6000) }
        } catch (e: IOException) {
            error("Can't reach ${s.host}:${s.port} (${e.message ?: "timed out"}). The server may be down or blocked.")
        }
    }

    private fun isIpLiteral(host: String) = ':' in host || host.all { it.isDigit() || it == '.' }

    /**
     * The tunnel being up doesn't mean the server works (wrong UUID, Reality keys, SNI ...).
     * Push one real request through it and warn on the Connected screen if it fails.
     */
    private fun verifyTunnel(id: String?) {
        scope.launch {
            if (AppSettings.rootMode(applicationContext)) {
                delay(3000)
                if (!RootProxy.installed()) {
                    DebugLog.e(LOG, "root rules are NOT in the kernel 3 s after install")
                    VpnController.update {
                        if (it.status == VpnStatus.Connected && it.regionId == id) {
                            it.copy(warning = "Root rules are not in the kernel: something removed them after install. See /data/local/tmp/nova_root_watch.log")
                        } else it
                    }
                    return@launch
                }
                DebugLog.i(LOG, "relay: ${RedirectRelay.stats()}")
            }
            delay(800)
            val ms = XrayCore.measureDelay(PROBE_URL) ?: return@launch
            if (ms < 0) {
                val detail = XrayCore.logTail(applicationContext)
                DebugLog.w(LOG, "probe through the tunnel failed" + (detail?.let { "\ncore log: $it" } ?: ""))
                VpnController.update {
                    if (it.status == VpnStatus.Connected && it.regionId == id) {
                        it.copy(warning = "Server isn't responding – check the link settings." + (detail?.let { d -> "\n$d" } ?: ""))
                    } else it
                }
            }
        }
    }

    private fun disconnect() {
        DebugLog.i(LOG, "disconnect requested")
        VpnController.update { it.copy(status = VpnStatus.Disconnecting, warning = null) }
        connectJob?.cancel()
        speedJob?.cancel()
        stopWatchingNetwork()
        scope.launch {
            RootProxy.clear(applicationContext) // rules first, then the core: never redirect to a dead port
            teardownCore(clearRules = false)
            VpnController.update { VpnState() }
            VpnController.setSpeed(Speed())
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun teardownCore(clearRules: Boolean = true) {
        XrayCore.stop()
        runCatching { tun?.close() }
        tun = null
        if (clearRules) RootProxy.clearAsync(applicationContext) // no-op unless root mode was used
    }

    /** Samples this app's own socket counters: Xray's outbound traffic is our uid's traffic. */
    private fun startSpeedMonitor() {
        speedJob?.cancel()
        speedJob = scope.launch {
            val uid = Process.myUid()
            var lastRx = TrafficStats.getUidRxBytes(uid)
            var lastTx = TrafficStats.getUidTxBytes(uid)
            var last = SystemClock.elapsedRealtime()
            var down = 0f
            var up = 0f
            while (isActive) {
                delay(1000)
                val now = SystemClock.elapsedRealtime()
                val rx = TrafficStats.getUidRxBytes(uid)
                val tx = TrafficStats.getUidTxBytes(uid)
                val dt = (now - last) / 1000f
                if (dt > 0f && rx >= 0 && tx >= 0) {
                    val d = (rx - lastRx).coerceAtLeast(0) * 8f / 1_000_000f / dt
                    val u = (tx - lastTx).coerceAtLeast(0) * 8f / 1_000_000f / dt
                    down = down * 0.4f + d * 0.6f
                    up = up * 0.4f + u * 0.6f
                    VpnController.setSpeed(Speed(down, up))
                }
                lastRx = rx
                lastTx = tx
                last = now
            }
        }
    }

    override fun onRevoke() {
        disconnect()
    }

    override fun onDestroy() {
        stopWatchingNetwork()
        scope.cancel()
        teardownCore()
        VpnController.update { VpnState() }
        VpnController.setSpeed(Speed())
        NovaWidget.refresh(applicationContext) // the collector above is already cancelled
        super.onDestroy()
    }

    // --- notification ----------------------------------------------------------------------

    private fun ensureChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.notif_channel),
                    NotificationManager.IMPORTANCE_LOW,
                ),
            )
        }
    }

    private fun notification(title: String, text: String): Notification {
        ensureChannel()
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this, 1,
            Intent(this, NovaVpnService::class.java).setAction(VpnController.ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_vpn)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .addAction(0, getString(R.string.notif_disconnect), stop)
            .build()
    }

    private fun enterForeground(n: Notification) {
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, NOTIF_ID, n, type)
    }

    private fun notifyUpdate(n: Notification) {
        getSystemService(NotificationManager::class.java).notify(NOTIF_ID, n)
    }

    private companion object {
        const val LOG = "NovaService"
        const val CHANNEL_ID = "vpn_status"
        const val NOTIF_ID = 1
        const val PROBE_URL = "https://www.gstatic.com/generate_204"
        const val WATCH_TICK_MS = 10_000L
        const val PROBE_EVERY_MS = 60_000L
        const val NETWORK_SETTLE_MS = 1_500L
        const val MAX_RECONNECT_ATTEMPTS = 6
        val RECONNECT_DELAYS_MS = longArrayOf(1_000, 2_000, 4_000, 8_000, 15_000, 30_000)
    }
}
