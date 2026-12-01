package com.novavpn.app.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Debug log shown in Settings → Debug logs. Lines are kept in memory and also appended to a file, so
 * they survive the app being killed (which is exactly when root mode problems happen).
 * Never log server addresses, keys or passwords here: users share this log.
 */
object DebugLog {
    private const val FILE_NAME = "nova_debug.log"
    private const val MAX_LINES = 1500
    private const val MAX_FILE_BYTES = 256 * 1024L

    private val lock = Any()
    private val lines = ArrayDeque<String>()
    private val writer = Executors.newSingleThreadExecutor { r -> Thread(r, "nova-debuglog").apply { isDaemon = true } }
    private val time = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US)

    @Volatile private var file: File? = null

    private val _text = MutableStateFlow("")

    /** The whole log as one string, newest line last. */
    val text: StateFlow<String> = _text.asStateFlow()

    /** Call once with any context (MainActivity and the service do). Loads what earlier runs wrote. */
    fun attach(c: Context) {
        if (file != null) return
        val f = File(c.applicationContext.filesDir, FILE_NAME)
        synchronized(lock) {
            if (file != null) return
            file = f
            val old = runCatching { f.readLines().takeLast(MAX_LINES) }.getOrDefault(emptyList())
            // Lines logged before attach() stay after the ones from earlier runs.
            lines.addAll(0, old)
            while (lines.size > MAX_LINES) lines.removeFirst()
            publish()
        }
    }

    fun i(tag: String, msg: String) = add("I", tag, msg)
    fun w(tag: String, msg: String) = add("W", tag, msg)
    fun e(tag: String, msg: String) = add("E", tag, msg)

    /** Adds [block] as several lines under one heading, for multi-line command output. */
    fun block(tag: String, heading: String, body: String) {
        val trimmed = body.trim().takeIf { it.isNotEmpty() } ?: "(empty)"
        add("I", tag, heading + "\n" + trimmed.lineSequence().joinToString("\n") { "    $it" })
    }

    fun clear(c: Context) {
        synchronized(lock) { lines.clear(); publish() }
        writer.execute { runCatching { File(c.applicationContext.filesDir, FILE_NAME).delete() } }
    }

    private fun add(level: String, tag: String, msg: String) {
        when (level) {
            "E" -> Log.e(tag, msg)
            "W" -> Log.w(tag, msg)
            else -> Log.i(tag, msg)
        }
        val stamp = synchronized(time) { time.format(Date()) }
        val entry = msg.lineSequence().mapIndexed { i, l -> if (i == 0) "$stamp $level/$tag: $l" else l }
            .joinToString("\n")
        synchronized(lock) {
            lines.addLast(entry)
            while (lines.size > MAX_LINES) lines.removeFirst()
            publish()
        }
        val f = file ?: return
        writer.execute {
            runCatching {
                f.appendText(entry + "\n")
                if (f.length() > MAX_FILE_BYTES) {
                    val keep = f.readLines().takeLast(MAX_LINES / 2)
                    f.writeText(keep.joinToString("\n") + "\n")
                }
            }
        }
    }

    private fun publish() {
        _text.value = lines.joinToString("\n")
    }
}
