package com.novavpn.app.vpn

import java.util.concurrent.TimeUnit

/**
 * Runs shell scripts as root through `su` (Magisk, KernelSU, APatch ...). Everything here blocks,
 * so call it from a background thread.
 */
object RootShell {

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

    /** Sends [script] to a root shell and waits for it to finish. */
    fun run(script: String, timeoutSec: Long = 20): Result {
        val process = try {
            ProcessBuilder("su").redirectErrorStream(true).start()
        } catch (e: Exception) {
            return Result(-1, "su not found: ${e.message}")
        }
        return try {
            process.outputStream.bufferedWriter().use {
                it.write(script)
                it.write("\nexit\n")
            }
            if (!process.waitFor(timeoutSec, TimeUnit.SECONDS)) {
                process.destroy()
                Result(-1, "", timedOut = true)
            } else {
                Result(process.exitValue(), process.inputStream.bufferedReader().readText())
            }
        } catch (e: Exception) {
            runCatching { process.destroy() }
            Result(-1, e.message ?: "su failed")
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
