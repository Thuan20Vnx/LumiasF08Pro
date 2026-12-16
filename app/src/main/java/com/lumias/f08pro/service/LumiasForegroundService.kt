package com.lumias.f08pro.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.lumias.f08pro.LumiasApplication
import com.lumias.f08pro.MainActivity
import com.lumias.f08pro.R
import com.lumias.f08pro.protocol.FanSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class LumiasForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var collectorJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        val app = application as LumiasApplication
        val notification = buildNotification(app.fanManager.snapshot.value)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        app.fanManager.ensurePollingStarted()
        collectorJob = serviceScope.launch {
            app.fanManager.snapshot.collectLatest { snap ->
                val nm = getSystemService(NotificationManager::class.java)
                nm.notify(NOTIFICATION_ID, buildNotification(snap))
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as LumiasApplication
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_POWER -> app.fanManager.togglePower()
            ACTION_SPEED_UP -> app.fanManager.stepFanLevel(1)
            ACTION_SPEED_DOWN -> app.fanManager.stepFanLevel(-1)
            ACTION_TOGGLE_SWING -> app.fanManager.toggleHorizontalSwing()
            ACTION_TOGGLE_MODE -> app.fanManager.toggleMode()
            ACTION_TOGGLE_LED -> app.fanManager.toggleIndicatorLight()
            ACTION_REFRESH -> app.fanManager.requestPollNow()
            else -> app.fanManager.ensurePollingStarted()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        collectorJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Kết nối quạt Lumias F08 Pro",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Giữ kết nối 24/7, hẹn giờ tắt và cập nhật Widget màn hình chính"
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(snap: FanSnapshot): Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val statusText = buildString {
            append(if (snap.power) "Đang bật · Cấp ${snap.fanLevel}" else "Đang tắt")
            if (snap.power) {
                append(" · ${snap.mode.shortLabel}")
                if (snap.horizontalSwing) append(" · Đảo gió")
            }
            if (snap.timerRemainingSec > 0) {
                append(" · Tắt sau ${snap.formatTimerRemaining()}")
            }
            if (snap.timerOnRemainingSec > 0) {
                append(" · Bật sau ${snap.formatTimerOnRemaining()}")
            }
            if (snap.cycleActive) {
                append(" · ${snap.formatCycleRemaining()}")
            }
            append(" · ${snap.connectionMode.label}")
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(snap.deviceName)
            .setContentText(statusText)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(pending)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "lumias_f08pro_keepalive"
        private const val NOTIFICATION_ID = 8081

        const val ACTION_START = "com.lumias.f08pro.service.START"
        const val ACTION_STOP = "com.lumias.f08pro.service.STOP"
        const val ACTION_TOGGLE_POWER = "com.lumias.f08pro.service.TOGGLE_POWER"
        const val ACTION_SPEED_UP = "com.lumias.f08pro.service.SPEED_UP"
        const val ACTION_SPEED_DOWN = "com.lumias.f08pro.service.SPEED_DOWN"
        const val ACTION_TOGGLE_SWING = "com.lumias.f08pro.service.TOGGLE_SWING"
        const val ACTION_TOGGLE_MODE = "com.lumias.f08pro.service.TOGGLE_MODE"
        const val ACTION_TOGGLE_LED = "com.lumias.f08pro.service.TOGGLE_LED"
        const val ACTION_REFRESH = "com.lumias.f08pro.service.REFRESH"

        fun start(context: Context, action: String = ACTION_START) {
            val intent = Intent(context, LumiasForegroundService::class.java).apply {
                this.action = action
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, LumiasForegroundService::class.java))
        }
    }
}
