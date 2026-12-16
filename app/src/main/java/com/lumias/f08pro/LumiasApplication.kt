package com.lumias.f08pro

import android.app.Application
import com.lumias.f08pro.data.DevicePrefs
import com.lumias.f08pro.network.LumiasFanManager

class LumiasApplication : Application() {
    lateinit var devicePrefs: DevicePrefs
        private set
    lateinit var fanManager: LumiasFanManager
        private set

    override fun onCreate() {
        super.onCreate()
        devicePrefs = DevicePrefs(this)
        fanManager = LumiasFanManager(this, devicePrefs)
    }
}
