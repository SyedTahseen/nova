package com.novavpn.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import com.novavpn.app.MainActivity
import com.novavpn.app.R
import com.novavpn.app.data.AppLog
import com.novavpn.app.data.AppSettings
import com.novavpn.app.data.Prefs
import com.novavpn.app.data.Region
import com.novavpn.app.data.RegionRepository
import com.novavpn.app.ui.theme.Nova
import com.novavpn.app.vpn.VpnController
import com.novavpn.app.vpn.VpnStatus

/**
 * Home screen widget: shows whether the VPN is on and the selected server, and the power button
 * connects or disconnects without opening the app. Kept in step with the tunnel by [refresh],
 * which the VPN service calls whenever its state changes.
 */
class NovaWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { manager.updateAppWidget(it, build(context, manager, it)) }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context, manager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle,
    ) {
        manager.updateAppWidget(appWidgetId, build(context, manager, appWidgetId))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_TOGGLE) toggle(context.applicationContext)
    }

    companion object {
        const val ACTION_TOGGLE = "com.novavpn.app.widget.TOGGLE"

        private const val DEFAULT_DP = 160

        // The widget is always dark, so it reads the app's dark palette: the same orange the app uses for
        // "in progress" / warnings, and the same text colour, instead of colours of its own.
        private val DARK = Nova.previewPalette(dark = true)
        private val AMBER = DARK.orange.toArgb()
        private val WHITE = DARK.text.toArgb()

        /** Redraws every widget on the home screen. Cheap no-op when there is none. */
        fun refresh(context: Context) {
            val app = context.applicationContext
            runCatching {
                val manager = AppWidgetManager.getInstance(app)
                val ids = manager.getAppWidgetIds(ComponentName(app, NovaWidget::class.java))
                if (ids.isEmpty()) return
                ids.forEach { manager.updateAppWidget(it, build(app, manager, it)) }
            }
        }

        /** How many copies of the widget are on the home screen. */
        fun count(context: Context): Int = runCatching {
            AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, NovaWidget::class.java)).size
        }.getOrDefault(0)

        /**
         * Asks the launcher to pin the widget. Returns false when the launcher can't be asked
         * (the user then has to add it from the widget picker).
         */
        fun requestPin(context: Context): Boolean {
            val manager = AppWidgetManager.getInstance(context)
            return manager.isRequestPinAppWidgetSupported && runCatching {
                manager.requestPinAppWidget(ComponentName(context, NovaWidget::class.java), null, null)
            }.getOrDefault(false)
        }

        /** The server the app would connect to: the saved selection, else the first one. */
        private fun selectedRegion(ctx: Context): Region? {
            val all = runCatching { RegionRepository.load(ctx) + RegionRepository.loadCustom(ctx) }.getOrDefault(emptyList())
            val id = Prefs.of(ctx).getString(Prefs.KEY_SELECTED, null)
            return all.firstOrNull { it.id == id } ?: all.firstOrNull()
        }

        private fun build(ctx: Context, manager: AppWidgetManager, widgetId: Int): RemoteViews {
            val options = manager.getAppWidgetOptions(widgetId)
            val heightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
            val widthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
            val compact = heightDp in 1..64
            val state = VpnController.state.value
            val status = state.status
            val region = selectedRegion(ctx)

            val title = when (status) {
                VpnStatus.Connected -> ctx.getString(R.string.widget_title_on)
                VpnStatus.Connecting, VpnStatus.Disconnecting, VpnStatus.Blocked -> ctx.getString(R.string.widget_title_connecting)
                VpnStatus.Disconnected -> ctx.getString(R.string.widget_title_off)
            }
            val sub = when {
                status == VpnStatus.Connecting && state.warning != null -> ctx.getString(R.string.widget_sub_reconnecting)
                status == VpnStatus.Connecting -> ctx.getString(R.string.widget_sub_connecting)
                status == VpnStatus.Blocked -> ctx.getString(R.string.widget_sub_blocked)
                status == VpnStatus.Disconnecting -> ctx.getString(R.string.widget_sub_disconnecting)
                status == VpnStatus.Connected -> state.regionLabel ?: region?.label ?: ctx.getString(R.string.widget_title_on)
                region == null -> ctx.getString(R.string.widget_sub_choose_server)
                else -> region.label
            }

            val views = RemoteViews(ctx.packageName, R.layout.widget_nova)
            views.setTextViewText(R.id.widget_title, title)
            views.setTextViewText(R.id.widget_sub, sub)
            views.setViewVisibility(R.id.widget_sub, if (compact) View.GONE else View.VISIBLE)
            // The orb and rings are drawn at the widget's real size (160 dp square until the launcher says otherwise).
            WidgetArt.render(
                ctx,
                if (widthDp > 0) widthDp else DEFAULT_DP,
                if (heightDp > 0) heightDp else DEFAULT_DP,
                on = status != VpnStatus.Disconnected,
            )?.let { views.setImageViewBitmap(R.id.widget_art, it) }
            views.setInt(
                R.id.widget_power, "setColorFilter",
                when (status) {
                    VpnStatus.Connected -> AppSettings.accent(ctx).fillDark.toInt() // the app's accent colour
                    VpnStatus.Disconnected -> WHITE
                    else -> AMBER
                },
            )

            views.setOnClickPendingIntent(R.id.widget_root, openApp(ctx, 0))
            // Connecting for the first time needs the system VPN dialog, which only an activity can show.
            val needsApp = status == VpnStatus.Disconnected && (region == null || needsVpnConsent(ctx))
            views.setOnClickPendingIntent(
                R.id.widget_power,
                if (needsApp) openApp(ctx, 1) else PendingIntent.getBroadcast(
                    ctx, 2,
                    Intent(ctx, NovaWidget::class.java).setAction(ACTION_TOGGLE),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            return views
        }

        /** Android's VPN consent is only needed outside root mode. */
        private fun needsVpnConsent(ctx: Context) = !AppSettings.rootMode(ctx) && VpnService.prepare(ctx) != null

        private fun openApp(ctx: Context, req: Int) = PendingIntent.getActivity(
            ctx, req,
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        private fun toggle(ctx: Context) {
            AppLog.i(ctx, "widget", "widget tapped (tunnel is ${VpnController.state.value.status})")
            runCatching {
                if (VpnController.state.value.status != VpnStatus.Disconnected) {
                    VpnController.disconnect(ctx)
                } else {
                    val region = selectedRegion(ctx)
                    if (region == null || needsVpnConsent(ctx)) {
                        ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } else {
                        VpnController.connect(ctx, region)
                    }
                }
            }
            refresh(ctx)
        }
    }
}
