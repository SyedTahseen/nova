package com.novavpn.app.vpn

import android.os.ParcelFileDescriptor
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import com.novavpn.app.core.XrayConfigBuilder.RootPorts
import com.novavpn.app.data.DebugLog
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Root mode, TCP side. The iptables rules REDIRECT every app's TCP connection to a port of this relay.
 * For each one the relay
 *  1. asks the kernel where the app really wanted to go (SO_ORIGINAL_DST),
 *  2. opens a SOCKS5 connection to Xray's local SOCKS inbound and asks it to CONNECT there,
 *  3. copies bytes both ways.
 *
 * Why this exists: Xray can only learn the original destination itself with `tproxy: redirect`, and that
 * makes it call setsockopt(IP_TRANSPARENT), which an app process isn't allowed to do. Reading
 * SO_ORIGINAL_DST needs no privileges, so the relay does that part.
 *
 * The relay runs in this app's uid, which the iptables rules never redirect, so its own connections
 * (to Xray) can't loop.
 */
object RedirectRelay {
    private const val TAG = "Relay"
    private const val MAX_LOGGED_FAILURES = 8

    private val loopback: InetAddress = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))

    private val pool = Executors.newCachedThreadPool { r ->
        Thread(r, "nova-relay").apply { isDaemon = true }
    }

    private val lock = Any()
    private var server: ServerSocket? = null
    private var ports: RootPorts? = null
    private val live = ConcurrentHashMap.newKeySet<Socket>()

    private val accepted = AtomicLong()
    private val proxied = AtomicLong()
    private val failed = AtomicLong()
    private val noDestination = AtomicLong()
    private val open = AtomicInteger()
    private val loggedFailures = AtomicInteger()

    /** True while the relay is accepting connections. */
    val isRunning: Boolean
        get() = synchronized(lock) { server?.isClosed == false }

    /** Starts listening on 127.0.0.1:[p].tcp (no-op if it already does for [p]). Returns null, or why it couldn't. */
    fun start(p: RootPorts): String? {
        synchronized(lock) {
            val current = server
            if (current != null && !current.isClosed && ports === p) return null
            stopLocked()
            val s = try {
                ServerSocket().also {
                    it.reuseAddress = true
                    it.bind(InetSocketAddress(loopback, p.tcp), 512)
                }
            } catch (e: Exception) {
                return "Couldn't open the local redirect port ${p.tcp} (${e.message}). Try connecting again."
            }
            server = s
            ports = p
            accepted.set(0); proxied.set(0); failed.set(0); noDestination.set(0); loggedFailures.set(0)
            pool.execute { acceptLoop(s, p) }
        }
        DebugLog.i(TAG, "relay listening on 127.0.0.1:${p.tcp}, forwarding to Xray's SOCKS port ${p.socks}")
        return null
    }

    /** Stops accepting and drops every connection that is still open. */
    fun stop() {
        val wasRunning: Boolean
        synchronized(lock) {
            wasRunning = server != null
            stopLocked()
        }
        if (wasRunning) DebugLog.i(TAG, "relay stopped (${stats()})")
    }

    private fun stopLocked() {
        runCatching { server?.close() }
        server = null
        ports = null
        live.toList().forEach { runCatching { it.close() } }
        live.clear()
    }

    /** One line for the Debug logs screen. */
    fun stats(): String =
        "accepted=${accepted.get()}, proxied=${proxied.get()}, failed=${failed.get()}, " +
            "no-original-destination=${noDestination.get()}, open now=${open.get()}"

    // --- accepting ---------------------------------------------------------------------------

    private fun acceptLoop(s: ServerSocket, p: RootPorts) {
        while (!s.isClosed) {
            val c = try {
                s.accept()
            } catch (e: Exception) {
                if (s.isClosed) break
                // For example "too many open files": don't spin.
                noteFailure("accept failed: ${e.message}")
                try { Thread.sleep(100) } catch (e: InterruptedException) { break }
                continue
            }
            accepted.incrementAndGet()
            pool.execute { handle(c, p) }
        }
    }

    private fun handle(client: Socket, p: RootPorts) {
        var upstream: Socket? = null
        live.add(client)
        try {
            client.tcpNoDelay = true
            val dst = when (val r = OriginalDst.of(client)) {
                is OriginalDst.Result.Found -> r.dst
                is OriginalDst.Result.Failed -> {
                    noDestination.incrementAndGet()
                    noteFailure("can't read the original destination (${r.reason})")
                    return
                }
            }
            // Something connected straight to the relay instead of being redirected here.
            if (dst.isLoopback) {
                noteFailure("refused a connection that wasn't redirected")
                return
            }

            val up = Socket()
            upstream = up
            live.add(up)
            up.tcpNoDelay = true
            up.connect(InetSocketAddress(loopback, p.socks), 3000)
            up.soTimeout = 15_000
            socksConnect(up, p, dst)
            up.soTimeout = 0

            proxied.incrementAndGet()
            open.incrementAndGet()
            try {
                pipe(client, up)
            } finally {
                open.decrementAndGet()
            }
        } catch (e: Exception) {
            failed.incrementAndGet()
            noteFailure("proxying a connection failed: ${e.message}")
        } finally {
            live.remove(client)
            runCatching { client.close() }
            upstream?.let { live.remove(it); runCatching { it.close() } }
        }
    }

    /** Failures are logged a few times (the first ones explain everything), then only counted. */
    private fun noteFailure(msg: String) {
        val n = loggedFailures.incrementAndGet()
        if (n <= MAX_LOGGED_FAILURES) {
            DebugLog.w(TAG, msg + if (n == MAX_LOGGED_FAILURES) " (further failures are only counted)" else "")
        }
    }

    // --- SOCKS5 towards Xray -------------------------------------------------------------------

    private fun socksConnect(s: Socket, p: RootPorts, dst: OriginalDst.Dst) {
        val out = s.getOutputStream()
        val input = s.getInputStream()

        out.write(byteArrayOf(5, 1, 2)) // version 5, one method: username/password
        out.flush()
        val method = readFully(input, 2)
        if (method[0].toInt() != 5 || method[1].toInt() != 2) throw IOException("SOCKS method refused")

        val user = p.user.toByteArray(Charsets.UTF_8)
        val pass = p.pass.toByteArray(Charsets.UTF_8)
        val auth = ByteArray(3 + user.size + pass.size)
        auth[0] = 1
        auth[1] = user.size.toByte()
        System.arraycopy(user, 0, auth, 2, user.size)
        auth[2 + user.size] = pass.size.toByte()
        System.arraycopy(pass, 0, auth, 3 + user.size, pass.size)
        out.write(auth)
        out.flush()
        val authReply = readFully(input, 2)
        if (authReply[1].toInt() != 0) throw IOException("SOCKS login refused")

        val req = ByteArray(10)
        req[0] = 5; req[1] = 1; req[2] = 0; req[3] = 1 // CONNECT, IPv4
        System.arraycopy(dst.ip, 0, req, 4, 4)
        req[8] = (dst.port shr 8).toByte()
        req[9] = dst.port.toByte()
        out.write(req)
        out.flush()

        val head = readFully(input, 4)
        if (head[0].toInt() != 5 || head[1].toInt() != 0) throw IOException("SOCKS connect refused (code ${head[1].toInt()})")
        when (head[3].toInt()) {
            1 -> readFully(input, 4 + 2)
            4 -> readFully(input, 16 + 2)
            3 -> readFully(input, (readFully(input, 1)[0].toInt() and 0xFF) + 2)
            else -> throw IOException("SOCKS reply has an unknown address type")
        }
    }

    private fun readFully(input: InputStream, n: Int): ByteArray {
        val buf = ByteArray(n)
        var off = 0
        while (off < n) {
            val r = input.read(buf, off, n - off)
            if (r < 0) throw IOException("Xray closed the connection")
            off += r
        }
        return buf
    }

    // --- copying ---------------------------------------------------------------------------------

    /** Copies both ways until both sides are done. */
    private fun pipe(a: Socket, b: Socket) {
        val back = pool.submit(Runnable { copy(b, a) })
        copy(a, b)
        runCatching { back.get() }
    }

    private fun copy(from: Socket, to: Socket) {
        val buf = ByteArray(16 * 1024)
        try {
            val input = from.getInputStream()
            val output = to.getOutputStream()
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                output.write(buf, 0, n)
            }
            // This side finished sending: tell the other one, but keep the reverse direction open.
            runCatching { to.shutdownOutput() }
        } catch (e: IOException) {
            // A reset or a closed socket: end both directions.
            runCatching { from.close() }
            runCatching { to.close() }
        }
    }
}

/**
 * SO_ORIGINAL_DST: where a REDIRECTed connection was really going. Java has no getsockopt for it, but the
 * kernel writes a 16 byte `sockaddr_in`, which is exactly the size of a 64-bit `struct timeval`, so
 * [Os.getsockoptTimeval] returns the raw bytes. (On a 32-bit process `timeval` is 8 bytes and the kernel
 * refuses with EINVAL; [selfTest] reports that before any rule is installed.)
 */
internal object OriginalDst {
    private const val SO_ORIGINAL_DST = 80

    class Dst(val ip: ByteArray, val port: Int) {
        val isLoopback: Boolean get() = ip[0].toInt() == 127
    }

    sealed class Result {
        class Found(val dst: Dst) : Result()
        class Failed(val reason: String) : Result()
    }

    fun of(socket: Socket): Result {
        val pfd = try {
            ParcelFileDescriptor.fromSocket(socket)
        } catch (e: Exception) {
            return Result.Failed("socket closed: ${e.message}")
        }
        return try {
            val tv = Os.getsockoptTimeval(pfd.fileDescriptor, OsConstants.IPPROTO_IP, SO_ORIGINAL_DST)
            decode(tv.tv_sec, tv.tv_usec)
        } catch (e: ErrnoException) {
            Result.Failed("getsockopt ${OsConstants.errnoName(e.errno) ?: e.errno}")
        } catch (e: Throwable) {
            Result.Failed("${e.javaClass.simpleName}: ${e.message}")
        } finally {
            runCatching { pfd.close() }
        }
    }

    /** The two longs hold, in little-endian order: family(2) port(2, network order) address(4) padding(8). */
    private fun decode(lo: Long, hi: Long): Result {
        val family = (lo and 0xFFFF).toInt()
        if (family != OsConstants.AF_INET) return Result.Failed("not IPv4 (family $family)")
        val port = (((lo shr 16) and 0xFF).toInt() shl 8) or ((lo shr 24) and 0xFF).toInt()
        val ip = ByteArray(4) { i -> ((lo shr (32 + 8 * i)) and 0xFF).toByte() }
        if (port == 0) return Result.Failed("port 0 (layout mismatch, hi=$hi)")
        return Result.Found(Dst(ip, port))
    }

    /**
     * Checks on a plain loopback connection that this device can read SO_ORIGINAL_DST. Returns null when it
     * can (or when the check can't tell), otherwise a message for the user. Everything is logged.
     */
    fun selfTest(): String? {
        val lo = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
        return try {
            ServerSocket(0, 1, lo).use { srv ->
                Socket().use { client ->
                    client.connect(InetSocketAddress(lo, srv.localPort), 2000)
                    srv.accept().use { accepted ->
                        // Not redirected, so a working lookup returns the connection's own address.
                        when (val r = of(accepted)) {
                            is Result.Found -> {
                                val ok = r.dst.isLoopback && r.dst.port == srv.localPort
                                DebugLog.i(
                                    "Relay",
                                    "original-destination self-test: " + if (ok) "ok (decoded correctly)" else "decoded an unexpected value (port ${r.dst.port})",
                                )
                                if (ok) null else "This device returns an unexpected original-destination format; root mode can't redirect TCP here."
                            }
                            is Result.Failed -> {
                                DebugLog.w("Relay", "original-destination self-test: ${r.reason}")
                                when {
                                    "EINVAL" in r.reason ->
                                        "This build can't read where redirected connections were going (32-bit process). Install the arm64-v8a build to use root mode."
                                    "ENOPROTOOPT" in r.reason ->
                                        "The kernel has no connection tracking (nf_conntrack), which iptables REDIRECT needs. Root mode can't work on this kernel."
                                    else -> null // ENOENT: loopback isn't tracked, so this check can't tell. Carry on.
                                }
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            DebugLog.w("Relay", "original-destination self-test couldn't run: ${e.message}")
            null
        }
    }
}
