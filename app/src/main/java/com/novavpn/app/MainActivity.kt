package com.novavpn.app

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.novavpn.app.data.AppLog
import com.novavpn.app.data.AppSettings
import com.novavpn.app.data.Region
import com.novavpn.app.data.ThemeChoice
import com.novavpn.app.ui.NovaApp
import com.novavpn.app.ui.theme.NovaTheme
import com.novavpn.app.vpn.VpnController
import com.novavpn.app.vpn.VpnStatus

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()
    private var pendingRegion: Region? = null

    private val vpnConsent = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            AppLog.i(this, "app", "VPN permission granted")
            pendingRegion?.let { VpnController.connect(this, it) }
        } else {
            AppLog.w(this, "app", "VPN permission was declined")
        }
        pendingRegion = null
    }

    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        // VPN works either way; the status notification is just hidden if denied.
        AppLog.i(this, "app", "notification permission ${if (granted) "granted" else "denied"}")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Right colours from the first frame; the Compose side keeps them in sync when the theme changes.
        val systemDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        applySystemBars(when (AppSettings.theme(this)) {
            ThemeChoice.System -> systemDark
            ThemeChoice.Light -> false
            ThemeChoice.Dark -> true
        })
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            AppSettings.setNotifAsked(this) // Settings then opens the system page instead of asking again
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        // Connect on a cold start only, and only once the VPN permission has been granted before,
        // so opening the app never throws a system dialog at the user.
        if (savedInstanceState == null &&
            vm.autoConnect.value &&
            VpnController.state.value.status == VpnStatus.Disconnected &&
            // Root mode needs no VPN consent, but only auto-connects once root was granted, so no prompt appears at launch.
            (if (AppSettings.rootMode(this)) AppSettings.rootGranted(this) else VpnService.prepare(this) == null)
        ) {
            vm.region(vm.selectedId.value)?.let {
                AppLog.i(this, "app", "auto-connect on app start")
                vm.markRecent(it.id); connect(it)
            }
        }

        setContent {
            val choice by vm.theme.collectAsStateWithLifecycle()
            val accent by vm.accent.collectAsStateWithLifecycle()
            val dark = when (choice) {
                ThemeChoice.System -> isSystemInDarkTheme()
                ThemeChoice.Light -> false
                ThemeChoice.Dark -> true
            }
            DisposableEffect(dark) {
                applySystemBars(dark)
                onDispose { }
            }
            NovaTheme(dark = dark, accent = accent) {
                NovaApp(
                    vm = vm,
                    onConnect = ::connect,
                    onDisconnect = { VpnController.disconnect(this) },
                )
            }
        }
    }

    /** Status/navigation bar icons and the window background follow the theme. */
    private fun applySystemBars(dark: Boolean) {
        val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
        window.setBackgroundDrawable(ColorDrawable(if (dark) 0xFF000000.toInt() else 0xFFF2F2F5.toInt()))
    }

    private fun connect(region: Region) {
        // Root mode doesn't use the VPN service, so there is no system consent dialog.
        val consent = if (AppSettings.rootMode(this)) null else VpnService.prepare(this)
        if (consent != null) {
            pendingRegion = region
            vpnConsent.launch(consent)
        } else {
            VpnController.connect(this, region)
        }
    }
}
