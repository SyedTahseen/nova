package com.novavpn.app

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.app.Application
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import com.novavpn.app.data.AppLog
import com.novavpn.app.data.AppSettings
import com.novavpn.app.data.Prefs

/** Runs once per process: records crashes and why the previous run ended, so Debug logs can explain them. */
class NovaApplication : Application() {

    override fun onCreate() {
        super.onCreate()

        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { AppLog.crash(this, thread, error) }
            previous?.uncaughtException(thread, error)
        }

        val info = runCatching { packageManager.getPackageInfo(packageName, 0) }.getOrNull()
        val version = info?.versionName ?: "?"
        val code = info?.let { PackageInfoCompat.getLongVersionCode(it) } ?: 0L
        AppLog.i(
            this, "app",
            "Nova VPN $version ($code) started. Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), " +
                "${Build.MANUFACTURER} ${Build.MODEL}, ${Build.SUPPORTED_ABIS.firstOrNull() ?: "?"}, " +
                "mode: ${if (AppSettings.rootMode(this)) "root" else "vpn service"}",
        )
        if (Build.VERSION.SDK_INT >= 30) logPreviousExits()
    }

    /** Android remembers why our process died (crash, ANR, low memory, killed ...). Log each reason once. */
    private fun logPreviousExits() = runCatching {
        val prefs = Prefs.of(this)
        val seen = prefs.getLong(KEY_EXIT_SEEN, 0L)
        val exits = getSystemService(ActivityManager::class.java)
            ?.getHistoricalProcessExitReasons(packageName, 0, 5).orEmpty()
            .filter { it.timestamp > seen }
            .sortedBy { it.timestamp }
        exits.forEach { e ->
            val text = "previous process ended: ${reasonName(e.reason)}" +
                (e.description?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: "") +
                ", importance ${e.importance}"
            if (e.reason in BAD_EXITS) AppLog.w(this, "app", text) else AppLog.i(this, "app", text)
        }
        exits.maxOfOrNull { it.timestamp }?.let { prefs.edit().putLong(KEY_EXIT_SEEN, it).apply() }
    }

    private fun reasonName(reason: Int) = when (reason) {
        ApplicationExitInfo.REASON_ANR -> "not responding (ANR)"
        ApplicationExitInfo.REASON_CRASH -> "crash"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "native crash"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "killed for low memory"
        ApplicationExitInfo.REASON_USER_REQUESTED -> "stopped by the user"
        ApplicationExitInfo.REASON_USER_STOPPED -> "force stopped"
        ApplicationExitInfo.REASON_EXIT_SELF -> "exited normally"
        ApplicationExitInfo.REASON_SIGNALED -> "killed by a signal"
        ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "permission changed"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "used too many resources"
        ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "a dependency died"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "failed to start"
        else -> "other ($reason)"
    }

    private companion object {
        const val KEY_EXIT_SEEN = "log_exit_seen"
        val BAD_EXITS = setOf(
            ApplicationExitInfo.REASON_ANR, ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE,
            ApplicationExitInfo.REASON_LOW_MEMORY, ApplicationExitInfo.REASON_SIGNALED,
            ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE, ApplicationExitInfo.REASON_INITIALIZATION_FAILURE,
        )
    }
}
