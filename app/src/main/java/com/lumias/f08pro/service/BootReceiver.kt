package com.lumias.f08pro.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.lumias.f08pro.data.DevicePrefs
import com.lumias.f08pro.data.KeepAliveMode

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val cfg = DevicePrefs(context).load()
            val shouldStart = cfg.isConfigured && cfg.keepAlive247 && (
                cfg.keepAliveMode == KeepAliveMode.ALWAYS || cfg.hasActiveAutomation
            )
            if (shouldStart) {
                LumiasForegroundService.start(context)
            }
        }
    }
}
