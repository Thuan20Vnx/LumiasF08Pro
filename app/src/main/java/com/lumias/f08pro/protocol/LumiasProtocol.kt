package com.lumias.f08pro.protocol

import org.json.JSONArray
import org.json.JSONObject

/**
 * Verified MIoT Spec V2 mapping for Lumias F08 Pro
 * Model: nwt.fan.zlhw
 * URN:   urn:miot-spec-v2:device:fan:0000A005:nwt-zlhw:1:0000D062
 */
object LumiasProtocol {
    const val MODEL = "nwt.fan.zlhw"
    const val MIN_LEVEL = 1
    const val MAX_LEVEL = 7

    // Service 2: Fan
    const val SIID_FAN = 2
    const val PIID_POWER = 1            // bool (read, write, notify)
    const val PIID_FAULT = 2            // uint8 (read, notify) 0 = No Faults
    const val PIID_MODE = 3             // uint8 (read, write, notify) 0 = Basic, 1 = Sleep
    const val PIID_FAN_LEVEL = 4        // uint8 (read, write, notify) 1..7
    const val PIID_HORIZONTAL_SWING = 5 // bool (read, write, notify)
    const val AIID_TOGGLE = 1           // action toggle

    // Service 3: Indicator Light
    const val SIID_INDICATOR_LIGHT = 3
    const val PIID_LED_ON = 1           // bool (read, write, notify)

    val ALL_POLL_SPECS: List<Pair<Int, Int>> = listOf(
        SIID_FAN to PIID_POWER,
        SIID_FAN to PIID_MODE,
        SIID_FAN to PIID_FAN_LEVEL,
        SIID_FAN to PIID_HORIZONTAL_SWING,
        SIID_FAN to PIID_FAULT,
        SIID_INDICATOR_LIGHT to PIID_LED_ON
    )

    fun buildGetPropertiesParams(did: String): JSONArray {
        val arr = JSONArray()
        for ((siid, piid) in ALL_POLL_SPECS) {
            arr.put(
                JSONObject().apply {
                    put("did", did)
                    put("siid", siid)
                    put("piid", piid)
                }
            )
        }
        return arr
    }

    fun buildSetPropertyParams(did: String, siid: Int, piid: Int, value: Any): JSONArray {
        return JSONArray().put(
            JSONObject().apply {
                put("did", did)
                put("siid", siid)
                put("piid", piid)
                put("value", value)
            }
        )
    }

    fun applyPropertyResults(current: FanSnapshot, results: JSONArray): FanSnapshot {
        var power = current.power
        var level = current.fanLevel
        var mode = current.mode
        var swing = current.horizontalSwing
        var led = current.indicatorLight
        var fault = current.fault

        for (i in 0 until results.length()) {
            val item = results.optJSONObject(i) ?: continue
            if (item.optInt("code", -1) != 0) continue
            val siid = item.optInt("siid", -1)
            val piid = item.optInt("piid", -1)
            if (!item.has("value") || item.isNull("value")) continue

            when (siid to piid) {
                SIID_FAN to PIID_POWER -> {
                    power = item.optBoolean("value", power)
                }
                SIID_FAN to PIID_MODE -> {
                    mode = FanMode.fromCode(item.optInt("value", mode.code))
                }
                SIID_FAN to PIID_FAN_LEVEL -> {
                    level = item.optInt("value", level).coerceIn(MIN_LEVEL, MAX_LEVEL)
                }
                SIID_FAN to PIID_HORIZONTAL_SWING -> {
                    swing = item.optBoolean("value", swing)
                }
                SIID_FAN to PIID_FAULT -> {
                    fault = item.optInt("value", fault)
                }
                SIID_INDICATOR_LIGHT to PIID_LED_ON -> {
                    led = item.optBoolean("value", led)
                }
            }
        }

        return current.copy(
            power = power,
            fanLevel = level,
            mode = mode,
            horizontalSwing = swing,
            indicatorLight = led,
            fault = fault,
            lastUpdatedMs = System.currentTimeMillis(),
            lastError = null
        )
    }
}

enum class FanMode(val code: Int, val label: String, val shortLabel: String) {
    BASIC(0, "Gió thường", "Thường"),
    SLEEP(1, "Gió ngủ", "Ngủ");

    companion object {
        fun fromCode(code: Int): FanMode = entries.firstOrNull { it.code == code } ?: BASIC
    }
}

enum class ConnectionMode(val label: String) {
    DISCONNECTED("Chưa kết nối"),
    CONNECTING("Đang kết nối…"),
    LAN("Wi-Fi LAN"),
    CLOUD("Xiaomi Cloud")
}

data class FanSnapshot(
    val power: Boolean = false,
    val fanLevel: Int = 3,
    val mode: FanMode = FanMode.BASIC,
    val horizontalSwing: Boolean = false,
    val indicatorLight: Boolean = true,
    val fault: Int = 0,
    val connectionMode: ConnectionMode = ConnectionMode.DISCONNECTED,
    val deviceName: String = "Lumias F08 Pro",
    val deviceIp: String = "",
    val timerRemainingSec: Int = 0,
    val timerOnRemainingSec: Int = 0,
    val cycleActive: Boolean = false,
    val cycleIsOnPhase: Boolean = true,
    val cycleRemainingSec: Int = 0,
    val currentTempC: Double? = null,
    val currentHumidityPct: Double? = null,
    val sensorBatteryPct: Int? = null,
    val tempSourceLabel: String = "",
    val lastUpdatedMs: Long = 0L,
    val lastError: String? = null
) {
    val isConnected: Boolean
        get() = connectionMode == ConnectionMode.LAN || connectionMode == ConnectionMode.CLOUD

    fun formatTimerRemaining(): String = formatSec(timerRemainingSec)

    fun formatTimerOnRemaining(): String = formatSec(timerOnRemainingSec)

    private fun formatSec(totalSec: Int): String {
        if (totalSec <= 0) return "Tắt"
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
    }

    fun formatCycleRemaining(): String {
        if (!cycleActive) return "Tắt"
        val m = cycleRemainingSec / 60
        val s = cycleRemainingSec % 60
        val phase = if (cycleIsOnPhase) "Chạy" else "Nghỉ"
        return "$phase · %02d:%02d".format(m, s)
    }
}
