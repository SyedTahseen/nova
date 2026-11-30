package com.novavpn.app.data

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat

/** Whether Nova may show its connection notification, and the way to the system page that controls it. */
object AppNotifications {
    fun enabled(c: Context): Boolean = NotificationManagerCompat.from(c).areNotificationsEnabled()

    fun openSettings(c: Context) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { c.startActivity(intent) }
    }
}
