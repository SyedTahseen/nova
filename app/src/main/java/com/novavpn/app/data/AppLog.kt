package com.novavpn.app.data

import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The app's own event log, shown on Settings > Debug logs and included when it is shared.
 *
 * One line per event: `MM-dd HH:mm:ss.SSS L/tag: message` with L = I (info), W (warning) or E (error).
 * Lines are written straight to a small file that trims itself, so they survive a crash or a killed process.
 *
 * Privacy: server hosts and their addresses are registered with [mask] when a connection starts, and every
 * line is passed through [sanitize], which hides them together with UUIDs and public IPv4 addresses.
 * Still, never put links, keys or passwords in a message.
 */
object AppLog {
    private const val MAX_BYTES = 512 * 1024
    private const val FILE = "nova.log"
    private const val KEY_MASKS = "log_masks"
    private const val MAX_MASKS = 24
    private const val MAX_LINE = 600
    private const val STACK_FRAMES = 12

    private val fmt = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)

    private val UUID_RE = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
    private val IPV4_RE = Regex("(?<![\\d.])(?:\\d{1,3}\\.){3}\\d{1,3}(?![\\d.])")

    /** Public resolvers the user can pick in Settings: useful when debugging DNS, and not private. */
    private val KEEP_IPS: Set<String> = (
        DnsChoice.entries.flatMap { it.v4 } +
            AppSettings.netShieldDns(adult = false, ipv6 = false) +
            AppSettings.netShieldDns(adult = true, ipv6 = false)
        ).toSet()

    @Volatile private var masks: List<String>? = null

    // --- writing ---------------------------------------------------------------------------

    fun i(ctx: Context, tag: String, msg: String) = write(ctx, 'I', tag, msg)
    fun w(ctx: Context, tag: String, msg: String) = write(ctx, 'W', tag, msg)

    /** An error, with the top of the exception's stack trace on the lines that follow. */
    fun e(ctx: Context, tag: String, msg: String, t: Throwable? = null) {
        write(ctx, 'E', tag, msg)
        if (t != null) stackLines(t).forEach { write(ctx, 'E', tag, it) }
    }

    /** Called from the uncaught-exception handler of [com.novavpn.app.NovaApplication]. */
    fun crash(ctx: Context, thread: Thread, t: Throwable) {
        write(ctx, 'E', "crash", "uncaught ${t.javaClass.name} on thread \"${thread.name}\": ${t.message}")
        stackLines(t).forEach { write(ctx, 'E', "crash", it) }
    }

    private fun stackLines(t: Throwable): List<String> {
        val out = ArrayList<String>()
        var cur: Throwable? = t
        var depth = 0
        while (cur != null && depth < 4) {
            if (depth > 0) out += "caused by ${cur.javaClass.name}: ${cur.message}"
            out += cur.stackTrace.take(STACK_FRAMES).map { "  at $it" }
            cur = cur.cause?.takeIf { it !== cur }
            depth++
        }
        return out
    }

    @Synchronized
    private fun write(ctx: Context, level: Char, tag: String, msg: String) {
        runCatching {
            val app = ctx.applicationContext
            val f = File(app.filesDir, FILE)
            if (f.length() > MAX_BYTES) {
                val keep = f.readText().takeLast(MAX_BYTES / 2)
                f.writeText(keep.substringAfter('\n', keep))
            }
            val clean = sanitize(app, msg.replace('\n', ' ').take(MAX_LINE))
            f.appendText("${fmt.format(Date())} $level/$tag: $clean\n")
        }
        when (level) {
            'E' -> Log.e("Nova/$tag", msg.take(MAX_LINE))
            'W' -> Log.w("Nova/$tag", msg.take(MAX_LINE))
        }
    }

    // --- reading ---------------------------------------------------------------------------

    @Synchronized
    fun tail(ctx: Context, lines: Int = 500): List<String> = runCatching {
        File(ctx.applicationContext.filesDir, FILE).takeIf { it.exists() }?.readLines()?.takeLast(lines).orEmpty()
    }.getOrDefault(emptyList())

    @Synchronized
    fun clear(ctx: Context) {
        runCatching { File(ctx.applicationContext.filesDir, FILE).delete() }
    }

    // --- privacy ---------------------------------------------------------------------------

    /** Remembers a server host or address so it is hidden in every line, now and after a restart. */
    @Synchronized
    fun mask(ctx: Context, vararg secrets: String?) {
        val app = ctx.applicationContext
        val current = loadMasks(app)
        val fresh = secrets.mapNotNull { it?.trim()?.takeIf { s -> s.length >= 3 } }.filter { it !in current }
        if (fresh.isEmpty()) return
        val all = (current + fresh).distinct().takeLast(MAX_MASKS)
        masks = all.sortedByDescending { it.length }
        runCatching { Prefs.of(app).edit().putStringSet(KEY_MASKS, all.toSet()).apply() }
    }

    private fun loadMasks(app: Context): List<String> = masks ?: runCatching {
        Prefs.of(app).getStringSet(KEY_MASKS, emptySet()).orEmpty().sortedByDescending { it.length }
    }.getOrDefault(emptyList()).also { masks = it }

    /** Hides server hosts, UUIDs and public IPv4 addresses. Safe to call on any text before showing or sharing it. */
    fun sanitize(ctx: Context, text: String): String {
        var out = text
        loadMasks(ctx.applicationContext).forEach { out = out.replace(it, "<server>", ignoreCase = true) }
        out = UUID_RE.replace(out, "<id>")
        return IPV4_RE.replace(out) { m -> if (isPrivateOrKnown(m.value)) m.value else "<ip>" }
    }

    private fun isPrivateOrKnown(ip: String): Boolean {
        if (ip in KEEP_IPS) return true
        val p = ip.split('.').map { it.toIntOrNull() ?: return false }
        if (p.size != 4 || p.any { it !in 0..255 }) return true // not an address (a version number, say)
        return p[0] == 10 || p[0] == 127 || p[0] == 0 ||
            (p[0] == 192 && p[1] == 168) || (p[0] == 169 && p[1] == 254) ||
            (p[0] == 172 && p[1] in 16..31) || (p[0] == 100 && p[1] in 64..127)
    }
}
