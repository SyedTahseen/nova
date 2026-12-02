package com.novavpn.app.core

import android.content.Context
import android.util.Log
import libv2ray.CoreCallbackHandler
import libv2ray.CoreController
import libv2ray.Libv2ray
import com.novavpn.app.data.AppLog
import com.novavpn.app.data.AppSettings
import java.io.File
import java.lang.reflect.InvocationTargetException

/**
 * Thin wrapper around the gomobile-generated Xray bindings (AndroidLibXrayLite, `libv2ray.aar`).
 *
 * This is the ONLY file that touches the native library. If your libv2ray build exposes a slightly
 * different API (older builds use `Libv2ray.newV2RayPoint(...)` / `runLoop()`), adapt it here.
 */
object XrayCore {
    private const val TAG = "XrayCore"

    private var envReady = false
    private var controller: CoreController? = null

    @Synchronized
    private fun ensureEnv(context: Context) {
        if (!envReady) {
            Libv2ray.initCoreEnv(context.filesDir.absolutePath, "")
            envReady = true
        }
    }

    @Synchronized
    fun start(context: Context, configJson: String, tunFd: Int) {
        ensureEnv(context)
        stop()

        val handler = object : CoreCallbackHandler {
            override fun startup(): Long {
                Log.i(TAG, "core started")
                AppLog.i(context, "core", "core started")
                return 0
            }

            override fun shutdown(): Long {
                Log.i(TAG, "core stopped")
                AppLog.i(context, "core", "core stopped")
                return 0
            }

            override fun onEmitStatus(l: Long, s: String?): Long {
                Log.d(TAG, "status: $s")
                return 0
            }
        }

        val c = Libv2ray.newCoreController(handler)
        c.startLoop(configJson, tunFd)
        controller = c
    }

    /** Xray's error log; recreated on every connect (the previous one is kept, see [archiveLog]). */
    fun logFile(context: Context): File = File(context.filesDir, "xray.log")

    /** The log of the connect attempt before the current one, so a failure is still readable after a retry. */
    fun previousLogFile(context: Context): File = File(context.filesDir, "xray.prev.log")

    /** Keeps the last log as xray.prev.log and clears the way for a new one. Call before each connect attempt. */
    fun archiveLog(context: Context) {
        runCatching {
            val cur = logFile(context)
            if (cur.exists() && cur.length() > 0) {
                val prev = previousLogFile(context)
                prev.delete()
                cur.renameTo(prev)
            } else {
                cur.delete()
            }
        }
    }

    /** "info" when Debug logs > Detailed core log is on, otherwise "warning". */
    fun logLevel(context: Context): String = if (AppSettings.verboseCoreLog(context)) "info" else "warning"

    /** Last few lines of Xray's error log, for showing the real reason a connection failed. */
    fun logTail(context: Context, lines: Int = 3): String? = runCatching {
        logFile(context).readLines().filter { it.isNotBlank() }.takeLast(lines)
            .joinToString("\n") { it.substringAfter("] ").take(200) }
            .takeIf { it.isNotBlank() }
    }.getOrNull()

    /** The static `Libv2ray.measureOutboundDelay(config, url)`, looked up by name so an older libv2ray build still compiles. */
    private val outboundDelay by lazy {
        runCatching {
            Class.forName("libv2ray.Libv2ray").getMethod("measureOutboundDelay", String::class.java, String::class.java)
        }.getOrNull()
    }

    /**
     * Real delay of one server, without connecting: the core starts a temporary instance from [probeConfig]
     * (see [XrayConfigBuilder.buildProbe]), sends an HTTPS request to [url] through it and times the answer.
     * Returns ms, -1 if the request failed, or null when this libv2ray build has no measureOutboundDelay.
     * Safe to call from several threads at once; each call is its own core instance.
     */
    fun measureOutboundDelay(context: Context, probeConfig: String, url: String): Long? {
        val m = outboundDelay ?: return null
        return try {
            ensureEnv(context)
            (m.invoke(null, probeConfig, url) as Number).toLong()
        } catch (e: InvocationTargetException) {
            -1L
        } catch (e: Throwable) {
            null
        }
    }

    /**
     * Real round-trip through the running tunnel (HTTP GET of [url]) in ms.
     * Returns -1 if it failed, or null when this libv2ray build has no measureDelay (unknown).
     */
    fun measureDelay(url: String): Long? {
        val c = synchronized(this) { controller } ?: return null
        val m = runCatching { c.javaClass.getMethod("measureDelay", String::class.java) }.getOrNull()
            ?: return null
        return try {
            (m.invoke(c, url) as Number).toLong()
        } catch (e: InvocationTargetException) {
            Log.w(TAG, "measureDelay failed: ${e.targetException?.message}")
            -1L
        } catch (e: Throwable) {
            null
        }
    }

    @Synchronized
    fun stop() {
        runCatching { controller?.stopLoop() }
            .onFailure { Log.w(TAG, "stopLoop failed", it) }
        controller = null
    }

    val isRunning: Boolean
        @Synchronized get() = controller?.isRunning == true
}
