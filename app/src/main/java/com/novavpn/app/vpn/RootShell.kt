package com.novavpn.app.vpn

import android.util.Log
import java.util.concurrent.TimeUnit

/**
 * Runs shell scripts as root through `su` (Magisk, KernelSU, APatch ...). Everything here blocks,
 * so call it from a background thread.
 */
object RootShell {

    private const val TAG = "RootShell"

    class Result(
        val exitCode: Int,
        val output: String,
        val timedOut: Boolean = false,
    ) {
        /** Lines the script printed as `FAIL: <command>` when a command it ran failed. */
        val failures: List<String>
            get() = output.lineSequence()
                .filter { it.startsWith("FAIL:") }
                .map { it.removePrefix("FAIL:").trim() }
                .toList()

        /** Lines the script printed as `WARN: <command>`: something that failed but doesn't stop the connection. */
        val warnings: List<String>
            get() = output.lineSequence()
                .filter { it.startsWith("WARN:") }
                .map { it.removePrefix("WARN:").trim() }
                .toList()
    }

    /**
     * Sends [script] to a root shell and waits for it to finish. Output is read on its own thread, so a
     * chatty script can't block on a full pipe, and a timeout still returns what was printed so far.
     */
    fun run(script: String, timeoutSec: Long = 20): Result {
        val process = try {
            ProcessBuilder("su").redirectErrorStream(true).start()
        } catch (e: Exception) {
            Log.w(TAG, "su unavailable", e)
            return Result(-1, "su not found: ${e.message}")
        }
        val output = StringBuffer()
        val reader = Thread {
            runCatching {
                process.inputStream.bufferedReader().use { r ->
                    val buf = CharArray(4096)
                    while (true) {
                        val n = r.read(buf)
                        if (n < 0) break
                        output.append(buf, 0, n)
                    }
                }
            }
        }.apply { isDaemon = true; name = "nova-su-out"; start() }
        return try {
            process.outputStream.bufferedWriter().use {
                it.write(script)
                it.write("\nexit\n")
            }
            if (!process.waitFor(timeoutSec, TimeUnit.SECONDS)) {
                process.destroy()
                reader.join(500)
                Result(-1, output.toString(), timedOut = true)
            } else {
                reader.join(3000)
                Result(process.exitValue(), output.toString())
            }
        } catch (e: Exception) {
            Log.w(TAG, "root script failed", e)
            runCatching { process.destroy() }
            reader.join(500)
            Result(-1, (output.toString() + "\n" + (e.message ?: "su failed")).trim())
        }
    }

    /**
     * True when this app can run commands as root. The first call makes the root manager show its
     * permission prompt, so the wait is long.
     */
    fun check(): Boolean {
        val r = run("id", timeoutSec = 30)
        return r.exitCode == 0 && "uid=0" in r.output
    }
}
