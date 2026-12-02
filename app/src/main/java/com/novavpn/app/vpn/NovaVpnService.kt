package com.novavpn.app.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.novavpn.app.MainActivity
import com.novavpn.app.R
import com.novavpn.app.core.ServerLink
import com.novavpn.app.core.XrayConfigBuilder
import com.novavpn.app.core.XrayCore
import com.novavpn.app.data.AppLog
import com.novavpn.app.data.AppSettings
import com.novavpn.app.data.Prefs
import com.novavpn.app.data.SplitTunnel
import com.novavpn.app.widget.NovaWidget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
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

    /** Server host -> address the app resolved, handed to Xray so it doesn't resolve the server through its own tunnel. */
    private val resolvedHosts = HashMap<String, String>()

    private var netCallback: ConnectivityManager.NetworkCallback? = null

    /** Pinged when the device's default network changed or came back; wakes the health check and reconnect waits. */
    private val netSignal = Channel<Unit>(Channel.CONFLATED)

    override fun onCreate() {
        super.onCreate()
        // Keep the home screen widget in step with the tunnel.
        scope.launch { VpnController.state.collect { NovaWidget.refresh(applicationContext) } }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            VpnController.ACTION_START -> {
                val link = intent.getStringExtra(VpnController.EXTRA_LINK)
                val label = intent.getStringExtra(VpnController.EXTRA_LABEL) ?: "Nova VPN"
                val id = intent.getStringExtra(VpnController.EXTRA_ID)
                if (link != null) rememberTarget(id, label, link)
                begin(id, label, link)
            }

            VpnController.ACTION_STOP -> disconnect()

            // Started by the system, not by the app: Always-on VPN (after boot, or after the process died).
            null, VpnService.SERVICE_INTERFACE -> {
                val prefs = Prefs.of(this)
                val link = prefs.getString(KEY_LAST_LINK, null)
                AppLog.i(this, "service", "started by the system (Always-on VPN or a restart)")
                if (link == null) {
                    AppLog.w(this, "service", "system start ignored: no server has been connected to yet")
                    stopSelf()
                    return START_NOT_STICKY
                }
                begin(prefs.getString(KEY_LAST_ID, null), prefs.getString(KEY_LAST_LABEL, null) ?: "Nova VPN", link)
            }
        }
        return START_NOT_STICKY
    }

    /** Enters the foreground and starts (or switches) the session for [link]. */
    private fun begin(id: String?, label: String, link: String?) {
        // startForegroundService() obliges us to call startForeground() quickly, even if we then quit.
        enterForeground(notification("Connecting…", label))
        if (link == null) {
            AppLog.w(this, "service", "start without a server link, stopping")
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        AppLog.i(this, "service", "start requested for \"$label\" (${if (AppSettings.rootMode(this)) "root" else "vpn service"} mode)")
        logSettings()
        watchNetwork()
        val target = Target(id, label, link)
        val previous = connectJob
        connectJob = scope.launch {
            previous?.cancelAndJoin()
            runSession(target)
        }
    }

    /** What Always-on VPN reconnects to: the server the user connected to last. */
    private fun rememberTarget(id: String?, label: String, link: String) {
        Prefs.of(this).edit()
            .putString(KEY_LAST_LINK, link).putString(KEY_LAST_LABEL, label)
            .apply { if (id == null) remove(KEY_LAST_ID) else putString(KEY_LAST_ID, id) }
            .apply()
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
            AppLog.i(this, "health", "tunnel dropped: ${reason.lineSequence().first()}")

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
                AppLog.i(this, "reconnect", "attempt ${attempt + 1}: waiting up to ${pause / 1000}s (${reason.lineSequence().first()})")
                withTimeoutOrNull(pause) { netSignal.receive() } // a network change cuts the wait short
                val error = connectOnce(t, reconnecting = true)
                if (error == null) {
                    AppLog.i(this, "reconnect", "back online after ${attempt + 1} attempt(s)")
                    break
                }
                reason = error.lineSequence().first()
                AppLog.w(this, "reconnect", "attempt ${attempt + 1} failed: $reason")
                attempt++
                if (attempt < MAX_RECONNECT_ATTEMPTS) continue

                // Out of attempts.
                AppLog.w(this, "reconnect", "gave up after $MAX_RECONNECT_ATTEMPTS attempts" + if (killSwitch) "; kill switch is holding traffic" else "")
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
            AppLog.mask(this, server.host)
            AppLog.i(this, "connect", "server: ${server.protocol}/${server.network}/${server.security}, port ${server.port}" + if (server.isUdpOnly) ", UDP only" else "")
            if (server.host == "example.com" || server.host.endsWith(".example.com") || "REPLACE" in t.link) {
                error("This is a placeholder server. Add your real server with the + button in Regions.")
            }
            preflight(server)

            // Keep the last attempt's core log (xray.prev.log) so a failure is still readable after a retry.
            XrayCore.archiveLog(applicationContext)
            val logFile = XrayCore.logFile(applicationContext)
            // One snapshot of the Network settings for both the interface and the Xray config.
            val net = TunnelNetwork.load(applicationContext)

            if (AppSettings.rootMode(applicationContext)) {
                // Root mode: Xray listens locally on a SOCKS port, and root routing sends the phone's traffic
                // to it through a tun2socks helper.
                AppLog.i(this, "connect", "root mode: checking access")
                RootProxy.ensureRoot(applicationContext)?.let { error(it) }
                val ports = RootProxy.ports()
                val config = XrayConfigBuilder.build(
                    server, logFile.absolutePath, net.xrayDns, net.mtu, net.ipv6, rootPorts = ports,
                    serverIp = resolvedHosts[server.host], logLevel = XrayCore.logLevel(applicationContext),
                )
                XrayCore.start(applicationContext, config, 0)
                awaitCoreRunning()
                // The core can report "running" without having opened the inbound. Routing traffic to a
                // port nobody serves would cut the internet, so make sure it is really there first.
                AppLog.i(this, "connect", "core up, waiting for its local port")
                check(RootProxy.waitListening(ports.socks)) {
                    "Xray started but isn't listening on its local port ${ports.socks}."
                }

                // The routing goes in last: until then nothing points at the proxy.
                RootProxy.apply(applicationContext, ports, net)?.let { error(it) }
                // Switched from VPN mode while connected: the rules are live, so the old interface can go.
                val previous = tun
                tun = null
                runCatching { previous?.close() }
            } else {
                // Switched from root mode while connected: take its rules out.
                RootProxy.clearAsync(applicationContext)
                val config = XrayConfigBuilder.build(
                    server, logFile.absolutePath, net.xrayDns, net.mtu, net.ipv6, serverIp = resolvedHosts[server.host], logLevel = XrayCore.logLevel(applicationContext),
                )

                // Establishing again replaces the previous interface, so a blocking one never has a gap.
                val pfd = newBuilder(t.label, net).establish() ?: run {
                    AppLog.w(this, "service", "VPN interface was refused: permission revoked")
                    error("VPN permission was revoked")
                }
                AppLog.i(this, "service", "VPN interface established (mtu ${net.mtu}, ipv6 ${net.ipv6})")
                val previous = tun
                tun = pfd
                runCatching { previous?.close() }

                XrayCore.start(applicationContext, config, pfd.fd)
                awaitCoreRunning()
            }

            AppLog.i(this, "service", "connected to \"${t.label}\"" + if (reconnecting) " (reconnected)" else "")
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
            Log.w(TAG, "connect failed", e)
            AppLog.e(this, "service", "connect failed: ${e.javaClass.simpleName}: ${e.message}", e)
            val reason = e.message ?: "Connection failed"
            val detail = XrayCore.logTail(applicationContext)
            if (detail != null) AppLog.e(this, "core", "core said: $detail")
            XrayCore.stop()
            return if (detail != null && detail !in reason) "$reason\n$detail" else reason
        }
    }

    /** Gives the core a moment to come up, then fails the connect if it didn't. */
    private suspend fun awaitCoreRunning() {
        delay(CORE_START_WAIT_MS)
        check(XrayCore.isRunning) { "Xray core failed to start" }
    }

    /** Returns the reason once the tunnel stops working. Suspends for as long as it is healthy. */
    private suspend fun watchTunnel(): String {
        var failures = 0
        var sinceProbe = 0L
        while (true) {
            // Check every few seconds, or soon after the device switched networks.
            val networkChanged = withTimeoutOrNull(WATCH_TICK_MS) { netSignal.receive(); true } == true
            if (networkChanged) {
                AppLog.i(this, "health", "network changed, checking the tunnel")
                delay(NETWORK_SETTLE_MS)
            }
            sinceProbe += if (networkChanged) NETWORK_SETTLE_MS else WATCH_TICK_MS

            if (!XrayCore.isRunning) {
                AppLog.w(this, "health", "core is no longer running")
                return "Connection lost"
            }

            if (networkChanged || sinceProbe >= PROBE_EVERY_MS) {
                sinceProbe = 0
                // Null = this libv2ray build can't measure; then only "core stopped" counts as a drop.
                val ms = XrayCore.measureDelay(PROBE_URL)
                if (ms != null && ms < 0) {
                    failures++
                    AppLog.w(this, "health", "probe failed ($failures)" + if (networkChanged) " right after a network change" else "")
                    // Right after a network change one failed request is enough; otherwise ask twice.
                    if (networkChanged || failures >= 2) {
                        AppLog.w(this, "health", "server stopped responding")
                        return "Server stopped responding"
                    }
                } else {
                    if (failures > 0) AppLog.i(this, "health", "probe ok again")
                    failures = 0
                }
            }
        }
    }

    /** Ends the session with an error the UI shows on the home screen. */
    private suspend fun failSession(reason: String) {
        AppLog.i(this, "service", "session ended: ${reason.lineSequence().first()}")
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
        // The settings button of Android's VPN screen (and the key icon's dialog) opens the app.
        builder.setConfigureIntent(
            PendingIntent.getActivity(
                this, 0, Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            ),
        )
        TunnelNetwork.apply(builder, net)
        // Split tunneling; also keeps Xray's own outbound sockets out of the tunnel.
        SplitTunnel.apply(builder, applicationContext)
        return builder
    }

    /**
     * Kill switch: stops the core but keeps a tunnel interface nothing reads from (in root mode, the routing rules). Apps still send
     * into it and the packets go nowhere, so nothing reaches the network outside the VPN.
     */
    private fun blockTraffic(label: String) {
        AppLog.w(this, "service", "kill switch: blocking all traffic")
        XrayCore.stop()
        // Root mode: the routing stays and its tun leads to a closed port, so nothing gets out.
        if (RootProxy.isActive) return
        val previous = tun
        tun = runCatching { newBuilder(label).establish() }
            .onFailure {
                Log.w(TAG, "could not open the blocking tunnel", it)
                AppLog.e(this, "service", "kill switch: could not open the blocking tunnel", it)
            }
            .getOrNull()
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
                AppLog.i(applicationContext, "net", "network available (${describe(cm, network)})")
                // The first callback just reports the current network; only a switch or a return counts.
                if (lost || (last != null && last != network)) netSignal.trySend(Unit)
                last = network
                lost = false
            }

            override fun onLost(network: Network) {
                AppLog.w(applicationContext, "net", "network lost")
                if (network == last) lost = true
            }
        }
        // This app is kept out of the tunnel, so this is the real (underlying) network.
        if (runCatching { cm.registerDefaultNetworkCallback(callback) }.isSuccess) netCallback = callback
    }

    /** "wifi, validated" and the like, for the network log lines. */
    private fun describe(cm: ConnectivityManager, n: Network): String {
        val caps = cm.getNetworkCapabilities(n) ?: return "unknown"
        val type = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "vpn"
            else -> "other"
        }
        val internet = if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) "internet ok" else "no verified internet"
        return "$type, $internet"
    }

    /** The settings that shape a connection, written once per start so a log can be read without asking the user. */
    private fun logSettings() {
        val c = applicationContext
        AppLog.i(
            c, "settings",
            "killSwitch=${AppSettings.killSwitch(c)}, autoReconnect=${AppSettings.autoReconnect(c)}, root=${AppSettings.rootMode(c)}, " +
                "dns=${AppSettings.dns(c)}, mtu=${AppSettings.mtu(c)}, ipv6=${AppSettings.ipv6(c)}, lan=${AppSettings.allowLan(c)}, " +
                "netShield=${AppSettings.netShield(c)}, split=${SplitTunnel.summary(c)}, verboseCore=${AppSettings.verboseCoreLog(c)}",
        )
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
        if (RootProxy.isActive && !isIpLiteral(s.host)) return
        val started = SystemClock.elapsedRealtime()
        val addr = try {
            InetAddress.getByName(s.host)
        } catch (e: UnknownHostException) {
            AppLog.w(this, "net", "server name did not resolve")
            error("Can't resolve ${s.host}. Check the address and your internet connection.")
        }
        if (!isIpLiteral(s.host)) addr.hostAddress?.let { resolvedHosts[s.host] = it }
        AppLog.mask(this, addr.hostAddress)
        AppLog.i(this, "net", "server resolved in ${SystemClock.elapsedRealtime() - started} ms")
        val reachStart = SystemClock.elapsedRealtime()
        try {
            Socket().use { it.connect(InetSocketAddress(addr, s.port), 6000) }
            AppLog.i(this, "net", "server reachable in ${SystemClock.elapsedRealtime() - reachStart} ms")
        } catch (e: IOException) {
            AppLog.w(this, "net", "server not reachable: ${e.javaClass.simpleName}")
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
            delay(800)
            val ms = XrayCore.measureDelay(PROBE_URL) ?: return@launch
            AppLog.i(applicationContext, "health", if (ms >= 0) "tunnel check ok ($ms ms)" else "tunnel check failed: the server did not answer a test request")
            if (ms < 0) {
                val detail = XrayCore.logTail(applicationContext)
                if (detail != null) AppLog.w(applicationContext, "core", "core said: $detail")
                VpnController.update {
                    if (it.status == VpnStatus.Connected && it.regionId == id) {
                        it.copy(warning = "Server isn't responding – check the link settings." + (detail?.let { d -> "\n$d" } ?: ""))
                    } else it
                }
            }
        }
    }

    private fun disconnect() {
        AppLog.i(this, "service", "disconnect")
        VpnController.update { it.copy(status = VpnStatus.Disconnecting, warning = null) }
        val job = connectJob
        job?.cancel()
        speedJob?.cancel()
        stopWatchingNetwork()
        scope.launch {
            // Let a connect attempt that is mid-way finish unwinding, so it can't start the core after the teardown below.
            job?.join()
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
        AppLog.w(this, "service", "VPN permission revoked by the system or another VPN app")
        disconnect()
    }

    override fun onDestroy() {
        AppLog.i(this, "service", "service destroyed")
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
        const val TAG = "NovaVpnService"
        const val KEY_LAST_ID = "last_target_id"
        const val KEY_LAST_LABEL = "last_target_label"
        const val KEY_LAST_LINK = "last_target_link"
        const val CHANNEL_ID = "vpn_status"
        const val NOTIF_ID = 1
        const val PROBE_URL = "https://www.gstatic.com/generate_204"
        const val WATCH_TICK_MS = 10_000L
        const val PROBE_EVERY_MS = 60_000L
        const val NETWORK_SETTLE_MS = 1_500L
        const val CORE_START_WAIT_MS = 600L
        const val MAX_RECONNECT_ATTEMPTS = 6
        val RECONNECT_DELAYS_MS = longArrayOf(1_000, 2_000, 4_000, 8_000, 15_000, 30_000)
    }
}
