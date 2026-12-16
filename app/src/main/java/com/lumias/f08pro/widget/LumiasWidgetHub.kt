package com.lumias.f08pro.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.lumias.f08pro.LumiasApplication
import com.lumias.f08pro.MainActivity
import com.lumias.f08pro.R
import com.lumias.f08pro.data.DevicePrefs
import com.lumias.f08pro.protocol.FanMode
import com.lumias.f08pro.protocol.FanSnapshot
import com.lumias.f08pro.service.LumiasForegroundService

object LumiasWidgetHub {
    const val ACTION_TOGGLE_POWER = "com.lumias.f08pro.widget.ACTION_TOGGLE_POWER"
    const val ACTION_SPEED_UP = "com.lumias.f08pro.widget.ACTION_SPEED_UP"
    const val ACTION_SPEED_DOWN = "com.lumias.f08pro.widget.ACTION_SPEED_DOWN"
    const val ACTION_TOGGLE_SWING = "com.lumias.f08pro.widget.ACTION_TOGGLE_SWING"
    const val ACTION_TOGGLE_MODE = "com.lumias.f08pro.widget.ACTION_TOGGLE_MODE"
    const val ACTION_TOGGLE_LED = "com.lumias.f08pro.widget.ACTION_TOGGLE_LED"
    const val ACTION_REFRESH = "com.lumias.f08pro.widget.ACTION_REFRESH"

    @Volatile
    var lastSnapshot: FanSnapshot = FanSnapshot()
        private set

    fun updateAll(context: Context, snapshot: FanSnapshot) {
        lastSnapshot = snapshot
        LumiasFullWidgetProvider.pushUpdate(context, snapshot)
        LumiasBarWidgetProvider.pushUpdate(context, snapshot)
        LumiasCompactWidgetProvider.pushUpdate(context, snapshot)
    }

    fun launchPendingIntent(context: Context, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun actionPendingIntent(
        context: Context,
        providerClass: Class<out AppWidgetProvider>,
        action: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, providerClass).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun resolveStatusDotRes(context: Context, state: FanSnapshot): Int {
        val configured = DevicePrefs(context).load().isConfigured
        return when {
            !configured -> R.drawable.widget_dot_red
            state.isConnected -> R.drawable.widget_dot_green
            else -> R.drawable.widget_dot_yellow
        }
    }

    fun handleAction(context: Context, action: String?): Boolean {
        val app = context.applicationContext as? LumiasApplication
        return when (action) {
            ACTION_TOGGLE_POWER -> {
                if (app != null) app.fanManager.togglePower()
                else LumiasForegroundService.start(context, LumiasForegroundService.ACTION_TOGGLE_POWER)
                true
            }
            ACTION_SPEED_UP -> {
                if (app != null) app.fanManager.stepFanLevel(1)
                else LumiasForegroundService.start(context, LumiasForegroundService.ACTION_SPEED_UP)
                true
            }
            ACTION_SPEED_DOWN -> {
                if (app != null) app.fanManager.stepFanLevel(-1)
                else LumiasForegroundService.start(context, LumiasForegroundService.ACTION_SPEED_DOWN)
                true
            }
            ACTION_TOGGLE_SWING -> {
                if (app != null) app.fanManager.toggleHorizontalSwing()
                else LumiasForegroundService.start(context, LumiasForegroundService.ACTION_TOGGLE_SWING)
                true
            }
            ACTION_TOGGLE_MODE -> {
                if (app != null) app.fanManager.toggleMode()
                else LumiasForegroundService.start(context, LumiasForegroundService.ACTION_TOGGLE_MODE)
                true
            }
            ACTION_TOGGLE_LED -> {
                if (app != null) app.fanManager.toggleIndicatorLight()
                else LumiasForegroundService.start(context, LumiasForegroundService.ACTION_TOGGLE_LED)
                true
            }
            ACTION_REFRESH -> {
                if (app != null) app.fanManager.requestPollNow()
                else LumiasForegroundService.start(context, LumiasForegroundService.ACTION_REFRESH)
                true
            }
            else -> false
        }
    }
}

class LumiasFullWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        if (LumiasWidgetHub.handleAction(context, intent.action)) return
        super.onReceive(context, intent)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        pushUpdate(context, LumiasWidgetHub.lastSnapshot, appWidgetIds)
    }

    companion object {
        fun pushUpdate(context: Context, state: FanSnapshot, idsOverride: IntArray? = null) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = idsOverride ?: mgr.getAppWidgetIds(
                ComponentName(context, LumiasFullWidgetProvider::class.java)
            )
            if (ids.isEmpty()) return

            val cfg = DevicePrefs(context).load()
            val subtitle = buildString {
                append(if (state.power) "Đang bật" else "Đang tắt")
                if (state.currentTempC != null) {
                    append(" · %.1f°C".format(java.util.Locale.US, state.currentTempC))
                    state.currentHumidityPct?.let { h ->
                        append(" %.0f%%".format(java.util.Locale.US, h))
                    }
                } else {
                    append(" · ${state.connectionMode.label}")
                }
            }

            // Concise single-line automation note (shown only when active to keep 4x2 widget super clean)
            val autoParts = mutableListOf<String>()
            if (state.timerRemainingSec > 0) {
                autoParts += "Tắt ${state.formatTimerRemaining()}"
            }
            if (state.timerOnRemainingSec > 0) {
                autoParts += "Bật ${state.formatTimerOnRemaining()}"
            }
            val activeRules = cfg.activeScheduleRules
            if (activeRules.isNotEmpty()) {
                val first = activeRules.first()
                autoParts += "${first.formatTime()} ${first.summaryText()}"
            }
            if (state.cycleActive) {
                autoParts += state.formatCycleRemaining()
            }
            if (cfg.tempAutoEnabled) {
                autoParts += "Tự chỉnh nhiệt độ"
            }
            val automationSummary = autoParts.joinToString("  •  ")

            val dotRes = LumiasWidgetHub.resolveStatusDotRes(context, state)
            for (id in ids) {
                val views = RemoteViews(context.packageName, R.layout.widget_lumias_full)
                views.setImageViewResource(R.id.widget_status_dot, dotRes)
                views.setTextViewText(R.id.widget_title, state.deviceName)
                views.setTextViewText(R.id.widget_subtitle, subtitle)
                if (automationSummary.isNotBlank()) {
                    views.setViewVisibility(R.id.widget_automation_info, View.VISIBLE)
                    views.setTextViewText(R.id.widget_automation_info, automationSummary)
                } else {
                    views.setViewVisibility(R.id.widget_automation_info, View.GONE)
                }
                views.setTextViewText(R.id.btn_power, if (state.power) "Đang bật" else "Bật")
                views.setInt(
                    R.id.btn_power,
                    "setBackgroundResource",
                    if (state.power) R.drawable.widget_glass_pill_active else R.drawable.widget_glass_pill
                )
                views.setTextViewText(R.id.txt_level, "Cấp ${state.fanLevel}")
                views.setInt(
                    R.id.btn_swing,
                    "setBackgroundResource",
                    if (state.horizontalSwing) R.drawable.widget_glass_pill_active else R.drawable.widget_glass_pill
                )
                views.setTextViewText(R.id.btn_mode, state.mode.shortLabel)
                views.setInt(
                    R.id.btn_mode,
                    "setBackgroundResource",
                    if (state.mode == FanMode.SLEEP) R.drawable.widget_glass_pill_active else R.drawable.widget_glass_pill
                )
                views.setTextViewText(R.id.btn_led, if (state.indicatorLight) "LED bật" else "LED tắt")
                views.setInt(
                    R.id.btn_led,
                    "setBackgroundResource",
                    if (state.indicatorLight) R.drawable.widget_glass_pill_active else R.drawable.widget_glass_pill
                )

                views.setOnClickPendingIntent(R.id.widget_root, LumiasWidgetHub.launchPendingIntent(context, 4200))
                views.setOnClickPendingIntent(
                    R.id.btn_power,
                    LumiasWidgetHub.actionPendingIntent(context, LumiasFullWidgetProvider::class.java, LumiasWidgetHub.ACTION_TOGGLE_POWER, 4201)
                )
                views.setOnClickPendingIntent(
                    R.id.btn_speed_down,
                    LumiasWidgetHub.actionPendingIntent(context, LumiasFullWidgetProvider::class.java, LumiasWidgetHub.ACTION_SPEED_DOWN, 4202)
                )
                views.setOnClickPendingIntent(
                    R.id.btn_speed_up,
                    LumiasWidgetHub.actionPendingIntent(context, LumiasFullWidgetProvider::class.java, LumiasWidgetHub.ACTION_SPEED_UP, 4203)
                )
                views.setOnClickPendingIntent(
                    R.id.btn_swing,
                    LumiasWidgetHub.actionPendingIntent(context, LumiasFullWidgetProvider::class.java, LumiasWidgetHub.ACTION_TOGGLE_SWING, 4204)
                )
                views.setOnClickPendingIntent(
                    R.id.btn_mode,
                    LumiasWidgetHub.actionPendingIntent(context, LumiasFullWidgetProvider::class.java, LumiasWidgetHub.ACTION_TOGGLE_MODE, 4205)
                )
                views.setOnClickPendingIntent(
                    R.id.btn_led,
                    LumiasWidgetHub.actionPendingIntent(context, LumiasFullWidgetProvider::class.java, LumiasWidgetHub.ACTION_TOGGLE_LED, 4206)
                )
                mgr.updateAppWidget(id, views)
            }
        }
    }
}

class LumiasBarWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        if (LumiasWidgetHub.handleAction(context, intent.action)) return
        super.onReceive(context, intent)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        pushUpdate(context, LumiasWidgetHub.lastSnapshot, appWidgetIds)
    }

    companion object {
        fun pushUpdate(context: Context, state: FanSnapshot, idsOverride: IntArray? = null) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = idsOverride ?: mgr.getAppWidgetIds(
                ComponentName(context, LumiasBarWidgetProvider::class.java)
            )
            if (ids.isEmpty()) return

            val dotRes = LumiasWidgetHub.resolveStatusDotRes(context, state)
            for (id in ids) {
                val views = RemoteViews(context.packageName, R.layout.widget_lumias_bar)
                views.setImageViewResource(R.id.widget_status_dot, dotRes)
                views.setTextViewText(R.id.widget_title, state.deviceName)
                views.setTextViewText(
                    R.id.widget_subtitle,
                    if (state.power) "Cấp ${state.fanLevel} · ${state.mode.shortLabel}" else "Đang tắt"
                )
                views.setTextViewText(R.id.btn_power, if (state.power) "Tắt" else "Bật")
                views.setInt(
                    R.id.btn_power,
                    "setBackgroundResource",
                    if (state.power) R.drawable.widget_glass_pill_active else R.drawable.widget_glass_pill
                )
                views.setInt(
                    R.id.btn_swing,
                    "setBackgroundResource",
                    if (state.horizontalSwing) R.drawable.widget_glass_pill_active else R.drawable.widget_glass_pill
                )

                views.setOnClickPendingIntent(R.id.widget_root, LumiasWidgetHub.launchPendingIntent(context, 4100))
                views.setOnClickPendingIntent(
                    R.id.btn_power,
                    LumiasWidgetHub.actionPendingIntent(context, LumiasBarWidgetProvider::class.java, LumiasWidgetHub.ACTION_TOGGLE_POWER, 4101)
                )
                views.setOnClickPendingIntent(
                    R.id.btn_speed_down,
                    LumiasWidgetHub.actionPendingIntent(context, LumiasBarWidgetProvider::class.java, LumiasWidgetHub.ACTION_SPEED_DOWN, 4102)
                )
                views.setOnClickPendingIntent(
                    R.id.btn_speed_up,
                    LumiasWidgetHub.actionPendingIntent(context, LumiasBarWidgetProvider::class.java, LumiasWidgetHub.ACTION_SPEED_UP, 4103)
                )
                views.setOnClickPendingIntent(
                    R.id.btn_swing,
                    LumiasWidgetHub.actionPendingIntent(context, LumiasBarWidgetProvider::class.java, LumiasWidgetHub.ACTION_TOGGLE_SWING, 4104)
                )
                mgr.updateAppWidget(id, views)
            }
        }
    }
}

class LumiasCompactWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        if (LumiasWidgetHub.handleAction(context, intent.action)) return
        super.onReceive(context, intent)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        pushUpdate(context, LumiasWidgetHub.lastSnapshot, appWidgetIds)
    }

    companion object {
        fun pushUpdate(context: Context, state: FanSnapshot, idsOverride: IntArray? = null) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = idsOverride ?: mgr.getAppWidgetIds(
                ComponentName(context, LumiasCompactWidgetProvider::class.java)
            )
            if (ids.isEmpty()) return

            val dotRes = LumiasWidgetHub.resolveStatusDotRes(context, state)
            for (id in ids) {
                val views = RemoteViews(context.packageName, R.layout.widget_lumias_compact)
                views.setImageViewResource(R.id.widget_status_dot, dotRes)
                views.setTextViewText(R.id.widget_title, state.deviceName)
                views.setTextViewText(
                    R.id.txt_level,
                    if (state.power) "Cấp ${state.fanLevel}" else "Tắt"
                )
                views.setTextViewText(R.id.btn_power, if (state.power) "Tắt" else "Bật")
                views.setInt(
                    R.id.btn_power,
                    "setBackgroundResource",
                    if (state.power) R.drawable.widget_glass_pill_active else R.drawable.widget_glass_pill
                )

                views.setOnClickPendingIntent(R.id.widget_root, LumiasWidgetHub.launchPendingIntent(context, 2200))
                views.setOnClickPendingIntent(
                    R.id.btn_power,
                    LumiasWidgetHub.actionPendingIntent(context, LumiasCompactWidgetProvider::class.java, LumiasWidgetHub.ACTION_TOGGLE_POWER, 2201)
                )
                views.setOnClickPendingIntent(
                    R.id.btn_speed_down,
                    LumiasWidgetHub.actionPendingIntent(context, LumiasCompactWidgetProvider::class.java, LumiasWidgetHub.ACTION_SPEED_DOWN, 2202)
                )
                views.setOnClickPendingIntent(
                    R.id.btn_speed_up,
                    LumiasWidgetHub.actionPendingIntent(context, LumiasCompactWidgetProvider::class.java, LumiasWidgetHub.ACTION_SPEED_UP, 2203)
                )
                mgr.updateAppWidget(id, views)
            }
        }
    }
}
