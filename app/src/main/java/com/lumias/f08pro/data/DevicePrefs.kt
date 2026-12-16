package com.lumias.f08pro.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

enum class WindControlStyle(val code: String, val label: String) {
    SWIPE("swipe", "Vuốt ngang"),
    VERTICAL("vertical", "Vuốt dọc"),
    SLIDER("slider", "Thanh trượt"),
    DIAL("dial", "Vòng xoay");

    companion object {
        fun fromCode(code: String?): WindControlStyle =
            entries.firstOrNull { it.code == code } ?: SWIPE
    }
}

enum class KeepAliveMode(val code: String, val label: String) {
    ALWAYS("always", "Luôn bật"),
    MINIMAL("minimal", "Tối thiểu");

    companion object {
        fun fromCode(code: String?): KeepAliveMode =
            entries.firstOrNull { it.code == code } ?: ALWAYS
    }
}

enum class AppThemeMode(val code: String, val label: String) {
    LIGHT("light", "Sáng"),
    DARK("dark", "Tối"),
    SYSTEM("system", "Hệ thống");

    companion object {
        fun fromCode(code: String?): AppThemeMode =
            entries.firstOrNull { it.code == code } ?: LIGHT
    }
}

enum class BackgroundPreset(val code: String, val label: String) {
    PURE_WHITE("white", "Thuần trắng"),
    ICE_GLASS("ice", "Kính xanh"),
    SOFT_MINT("mint", "Bạc hà"),
    WARM_SAND("sand", "Kem ấm"),
    LIQUID_GLASS("liquid", "Liquid Glass");

    companion object {
        fun fromCode(code: String?): BackgroundPreset =
            entries.firstOrNull { it.code == code } ?: PURE_WHITE
    }
}

enum class QingpingSyncMode(val code: String, val label: String) {
    AUTO("auto", "Tự động"),
    LIVE("live", "Luôn đọc"),
    INTERVAL("interval", "Xen kẽ");

    companion object {
        fun fromCode(code: String?): QingpingSyncMode =
            entries.firstOrNull { it.code == code } ?: AUTO
    }
}

enum class TempComfortSensitivity(val code: String, val label: String, val levelBias: Double) {
    GENTLE("gentle", "Gió dịu", -1.5),
    BALANCED("balanced", "Cân bằng", 0.0),
    STRONG("strong", "Gió mạnh", 1.0);

    companion object {
        fun fromCode(code: String?): TempComfortSensitivity =
            entries.firstOrNull { it.code == code } ?: BALANCED
    }
}

/**
 * Custom temperature range rule:
 * - Interval is [minTempC, maxTempC) in °C.
 * - minTempC == OPEN_MIN (0) means "< maxTempC"
 * - maxTempC == OPEN_MAX (99) means ">= minTempC"
 * - fanLevel: 0 = Tắt quạt, 1..7 = Cấp gió 1..7
 */
data class TempRangeRule(
    val id: String,
    val minTempC: Int,
    val maxTempC: Int,
    val fanLevel: Int
) {
    val isLowerOpen: Boolean get() = minTempC <= OPEN_MIN
    val isUpperOpen: Boolean get() = maxTempC >= OPEN_MAX

    fun formatRange(): String = when {
        isLowerOpen && isUpperOpen -> "Mọi nhiệt độ"
        isLowerOpen -> "Dưới ${maxTempC}°C"
        isUpperOpen -> "Từ ${minTempC}°C trở lên"
        else -> "${minTempC}°C – ${maxTempC}°C"
    }

    fun formatAction(): String = if (fanLevel <= 0) "Tắt quạt" else "Cấp $fanLevel"

    fun matches(tempC: Double): Boolean {
        val loOk = isLowerOpen || tempC >= minTempC.toDouble()
        val hiOk = isUpperOpen || tempC < maxTempC.toDouble()
        return loOk && hiOk
    }

    fun overlaps(other: TempRangeRule): Boolean =
        minTempC < other.maxTempC && other.minTempC < maxTempC

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("minTempC", minTempC)
        put("maxTempC", maxTempC)
        put("fanLevel", fanLevel.coerceIn(0, 7))
    }

    companion object {
        const val OPEN_MIN = 0
        const val OPEN_MAX = 99

        fun defaultRanges(): List<TempRangeRule> = listOf(
            TempRangeRule(id = "band_1", minTempC = OPEN_MIN, maxTempC = 25, fanLevel = 1),
            TempRangeRule(id = "band_2", minTempC = 25, maxTempC = 28, fanLevel = 2),
            TempRangeRule(id = "band_3", minTempC = 28, maxTempC = 30, fanLevel = 3),
            TempRangeRule(id = "band_4", minTempC = 30, maxTempC = 32, fanLevel = 5),
            TempRangeRule(id = "band_5", minTempC = 32, maxTempC = OPEN_MAX, fanLevel = 7)
        )

        fun fromJson(obj: JSONObject): TempRangeRule? {
            val id = obj.optString("id").trim()
            if (id.isBlank()) return null
            val min = obj.optInt("minTempC", OPEN_MIN)
            val max = obj.optInt("maxTempC", OPEN_MAX)
            if (min >= max) return null
            val lvl = obj.optInt("fanLevel", 1).coerceIn(0, 7)
            return TempRangeRule(id = id, minTempC = min, maxTempC = max, fanLevel = lvl)
        }
    }
}

/**
 * Learned user preference observation in Smart Auto mode.
 */
data class SmartTempSample(
    val effectiveTempC: Double,
    val rawTempC: Double,
    val level: Int,
    val isNight: Boolean,
    val timestampMs: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("effectiveTempC", effectiveTempC)
        put("rawTempC", rawTempC)
        put("level", level.coerceIn(1, 7))
        put("isNight", isNight)
        put("timestampMs", timestampMs)
    }

    companion object {
        fun fromJson(obj: JSONObject): SmartTempSample? {
            if (!obj.has("effectiveTempC") || !obj.has("level")) return null
            val eff = obj.optDouble("effectiveTempC", Double.NaN)
            if (eff.isNaN()) return null
            val raw = obj.optDouble("rawTempC", eff)
            val lvl = obj.optInt("level", 1).coerceIn(1, 7)
            val night = obj.optBoolean("isNight", false)
            val ts = obj.optLong("timestampMs", 0L)
            return SmartTempSample(
                effectiveTempC = eff,
                rawTempC = if (raw.isNaN()) eff else raw,
                level = lvl,
                isNight = night,
                timestampMs = ts
            )
        }
    }
}

data class FanProfile(
    val did: String,
    val tokenHex: String,
    val localIp: String,
    val deviceName: String = "Lumias F08 Pro",
    val model: String = "nwt.fan.zlhw",
    val server: String = "sg"
) {
    val hasLanConfig: Boolean
        get() = localIp.isNotBlank() && tokenHex.length == 32 && did.isNotBlank()

    fun toJson(): JSONObject = JSONObject().apply {
        put("did", did)
        put("tokenHex", tokenHex)
        put("localIp", localIp)
        put("deviceName", deviceName)
        put("model", model)
        put("server", server)
    }

    companion object {
        fun fromJson(obj: JSONObject): FanProfile? {
            val did = obj.optString("did").trim()
            if (did.isBlank()) return null
            return FanProfile(
                did = did,
                tokenHex = obj.optString("tokenHex").trim().lowercase(),
                localIp = obj.optString("localIp").trim(),
                deviceName = obj.optString("deviceName", "Lumias F08 Pro").trim().ifBlank { "Lumias F08 Pro" },
                model = obj.optString("model", "nwt.fan.zlhw").trim().ifBlank { "nwt.fan.zlhw" },
                server = obj.optString("server", "sg").trim().lowercase().ifBlank { "sg" }
            )
        }
    }
}

/**
 * Rich per-minute schedule rule:
 * - powerAction: 0 = giữ nguyên, 1 = bật quạt, 2 = tắt quạt
 * - fanLevel: 0 = giữ nguyên, 1..7 = đổi cấp gió
 * - swingAction: 0 = giữ nguyên, 1 = bật đảo gió, 2 = tắt đảo gió
 * - modeAction: 0 = giữ nguyên, 1 = gió thường, 2 = gió ngủ
 * - tempAutoAction: 0 = giữ nguyên, 1 = bật theo nhiệt độ, 2 = tắt theo nhiệt độ
 */
data class FanScheduleRule(
    val id: String,
    val enabled: Boolean = true,
    val hour: Int = 1,
    val minute: Int = 30,
    val repeatDaily: Boolean = false,
    val powerAction: Int = 0,
    val fanLevel: Int = 0,
    val swingAction: Int = 0,
    val modeAction: Int = 0,
    val tempAutoAction: Int = 0
) {
    fun formatTime(): String = "%02d:%02d".format(hour.coerceIn(0, 23), minute.coerceIn(0, 59))

    fun summaryText(): String {
        val parts = mutableListOf<String>()
        when (powerAction) {
            1 -> parts += "Bật quạt"
            2 -> parts += "Tắt quạt"
        }
        if (fanLevel in 1..7) parts += "Cấp $fanLevel"
        when (swingAction) {
            1 -> parts += "Bật đảo gió"
            2 -> parts += "Tắt đảo gió"
        }
        when (modeAction) {
            1 -> parts += "Gió thường"
            2 -> parts += "Gió ngủ"
        }
        when (tempAutoAction) {
            1 -> parts += "Bật theo nhiệt độ"
            2 -> parts += "Tắt theo nhiệt độ"
        }
        return if (parts.isEmpty()) "Không đổi trạng thái" else parts.joinToString(" · ")
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("enabled", enabled)
        put("hour", hour)
        put("minute", minute)
        put("repeatDaily", repeatDaily)
        put("powerAction", powerAction)
        put("fanLevel", fanLevel)
        put("swingAction", swingAction)
        put("modeAction", modeAction)
        put("tempAutoAction", tempAutoAction)
    }

    companion object {
        fun fromJson(obj: JSONObject): FanScheduleRule? {
            val id = obj.optString("id").trim()
            if (id.isBlank()) return null
            return FanScheduleRule(
                id = id,
                enabled = obj.optBoolean("enabled", true),
                hour = obj.optInt("hour", 1).coerceIn(0, 23),
                minute = obj.optInt("minute", 30).coerceIn(0, 59),
                repeatDaily = obj.optBoolean("repeatDaily", false),
                powerAction = obj.optInt("powerAction", 0).coerceIn(0, 2),
                fanLevel = obj.optInt("fanLevel", 0).coerceIn(0, 7),
                swingAction = obj.optInt("swingAction", 0).coerceIn(0, 2),
                modeAction = obj.optInt("modeAction", 0).coerceIn(0, 2),
                tempAutoAction = obj.optInt("tempAutoAction", 0).coerceIn(0, 2)
            )
        }
    }
}

data class SavedDeviceConfig(
    val did: String = "",
    val tokenHex: String = "",
    val localIp: String = "",
    val deviceName: String = "Lumias F08 Pro",
    val model: String = "nwt.fan.zlhw",
    val server: String = "sg", // Default: Vietnam / Southeast Asia (sg)
    val fans: List<FanProfile> = emptyList(),
    val userId: String = "",
    val ssecurity: String = "",
    val serviceToken: String = "",
    val cloudEnabled: Boolean = false, // Default: LAN-only for home use; opt-in for remote 4G/5G
    val keepAlive247: Boolean = true,
    val keepAliveMode: KeepAliveMode = KeepAliveMode.ALWAYS,
    val themeMode: AppThemeMode = AppThemeMode.LIGHT,
    val backgroundPreset: BackgroundPreset = BackgroundPreset.PURE_WHITE,
    val timerEndEpochMs: Long = 0L,
    val timerOnEndEpochMs: Long = 0L,
    val windControlStyle: WindControlStyle = WindControlStyle.SWIPE,
    // Legacy single clock schedule kept synced for backward compat
    val clockScheduleEnabled: Boolean = false,
    val clockScheduleHour: Int = 1,
    val clockScheduleMinute: Int = 30,
    val clockScheduleTurnOn: Boolean = false,
    // Rich multi-rule schedule list (per hour/minute: power, fan level, swing, mode)
    val scheduleRules: List<FanScheduleRule> = emptyList(),
    // Repeating On/Off session cycle (e.g. 10m ON, 5m OFF)
    val cycleEnabled: Boolean = false,
    val cycleOnMinutes: Int = 10,
    val cycleOffMinutes: Int = 5,
    // Auto wind speed by temperature (Qingping BLE / local weather)
    val tempAutoEnabled: Boolean = false,
    val tempSmartCurve: Boolean = true, // true = Tự động thông minh (học thói quen), false = Tùy chỉnh khoảng nhiệt độ
    val tempMinC: Int = 24,
    val tempMaxC: Int = 34,
    val tempAutoOffBelowMin: Boolean = false,
    val tempAutoOffThresholdC: Int = DEFAULT_AUTO_OFF_THRESHOLD_C,
    val tempRangeRules: List<TempRangeRule> = TempRangeRule.defaultRanges(),
    val tempComfortSensitivity: TempComfortSensitivity = TempComfortSensitivity.BALANCED,
    val smartTempSamples: List<SmartTempSample> = emptyList(),
    val tempCityName: String = "TP. Hồ Chí Minh",
    val tempLat: Double = 10.8231,
    val tempLon: Double = 106.6297,
    val tempUseGps: Boolean = true,
    // Paired Qingping Bluetooth Alarm Clock (CGD1 / CGG1) for live room temp & humidity
    val qingpingMac: String = "",
    val qingpingName: String = "",
    val qingpingSyncMode: QingpingSyncMode = QingpingSyncMode.AUTO,
    val qingpingIntervalMinutes: Int = 5,
    // In-App OTA Update source (GitHub "owner/repo" or custom update.json URL)
    val otaUpdateSource: String = DEFAULT_OTA_SOURCE,
    val otaAutoCheck: Boolean = true
) {
    companion object {
        const val DEFAULT_OTA_SOURCE = "Thuan20Vnx/LumiasF08Pro"
        const val DEFAULT_AUTO_OFF_THRESHOLD_C = 24
    }
    val hasLanConfig: Boolean
        get() = localIp.isNotBlank() && tokenHex.length == 32 && did.isNotBlank()

    val hasCloudCredentials: Boolean
        get() = did.isNotBlank() && userId.isNotBlank() && ssecurity.isNotBlank() && serviceToken.isNotBlank()

    val hasCloudConfig: Boolean
        get() = cloudEnabled && hasCloudCredentials

    val isConfigured: Boolean
        get() = hasLanConfig || hasCloudConfig

    val activeScheduleRules: List<FanScheduleRule>
        get() = scheduleRules.filter { it.enabled }

    val hasActiveAutomation: Boolean
        get() = timerEndEpochMs > 0L ||
            timerOnEndEpochMs > 0L ||
            activeScheduleRules.isNotEmpty() ||
            cycleEnabled ||
            tempAutoEnabled
}

class DevicePrefs(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("lumias_f08pro_prefs", Context.MODE_PRIVATE)

    fun load(): SavedDeviceConfig {
        val did = prefs.getString(KEY_DID, "").orEmpty()
        val token = prefs.getString(KEY_TOKEN, "").orEmpty()
        val ip = prefs.getString(KEY_LOCAL_IP, "").orEmpty()
        val name = prefs.getString(KEY_NAME, "Lumias F08 Pro").orEmpty().ifBlank { "Lumias F08 Pro" }
        val model = prefs.getString(KEY_MODEL, "nwt.fan.zlhw").orEmpty().ifBlank { "nwt.fan.zlhw" }
        val server = prefs.getString(KEY_SERVER, "sg").orEmpty().ifBlank { "sg" }

        // Parse multi-fan list; migrate single fan seamlessly if needed
        val parsedFans = parseFans(prefs.getString(KEY_FANS_JSON, null))
        val fans = if (parsedFans.isEmpty() && did.isNotBlank()) {
            listOf(FanProfile(did = did, tokenHex = token, localIp = ip, deviceName = name, model = model, server = server))
        } else {
            parsedFans
        }

        // Parse rich schedule rules; migrate legacy single clock schedule if present
        val legacyClockEnabled = prefs.getBoolean(KEY_CLOCK_ENABLED, false)
        val legacyClockHour = prefs.getInt(KEY_CLOCK_HOUR, 1).coerceIn(0, 23)
        val legacyClockMin = prefs.getInt(KEY_CLOCK_MIN, 30).coerceIn(0, 59)
        val legacyClockTurnOn = prefs.getBoolean(KEY_CLOCK_TURN_ON, false)

        val rawRulesJson = prefs.getString(KEY_SCHEDULE_RULES_JSON, null)
        val scheduleRules = if (rawRulesJson != null) {
            parseRules(rawRulesJson)
        } else if (legacyClockEnabled) {
            listOf(
                FanScheduleRule(
                    id = "legacy_clock",
                    enabled = true,
                    hour = legacyClockHour,
                    minute = legacyClockMin,
                    repeatDaily = false,
                    powerAction = if (legacyClockTurnOn) 1 else 2
                )
            )
        } else {
            emptyList()
        }

        val rawTempRangesJson = prefs.getString(KEY_TEMP_RANGE_RULES_JSON, null)
        val tempRangeRules = if (rawTempRangesJson != null) {
            parseTempRanges(rawTempRangesJson).ifEmpty { TempRangeRule.defaultRanges() }
        } else {
            TempRangeRule.defaultRanges()
        }
        val smartTempSamples = parseSmartTempSamples(prefs.getString(KEY_SMART_TEMP_SAMPLES_JSON, null))

        return SavedDeviceConfig(
            did = did,
            tokenHex = token,
            localIp = ip,
            deviceName = name,
            model = model,
            server = server,
            fans = fans,
            userId = prefs.getString(KEY_USER_ID, "").orEmpty(),
            ssecurity = prefs.getString(KEY_SSECURITY, "").orEmpty(),
            serviceToken = prefs.getString(KEY_SERVICE_TOKEN, "").orEmpty(),
            cloudEnabled = prefs.getBoolean(KEY_CLOUD_ENABLED, false),
            keepAlive247 = prefs.getBoolean(KEY_KEEP_ALIVE, true),
            keepAliveMode = KeepAliveMode.fromCode(prefs.getString(KEY_KEEP_ALIVE_MODE, "always")),
            themeMode = AppThemeMode.fromCode(prefs.getString(KEY_THEME_MODE, "light")),
            backgroundPreset = BackgroundPreset.fromCode(prefs.getString(KEY_BG_PRESET, "white")),
            timerEndEpochMs = prefs.getLong(KEY_TIMER_END, 0L),
            timerOnEndEpochMs = prefs.getLong(KEY_TIMER_ON_END, 0L),
            windControlStyle = WindControlStyle.fromCode(prefs.getString(KEY_WIND_STYLE, "swipe")),
            clockScheduleEnabled = legacyClockEnabled,
            clockScheduleHour = legacyClockHour,
            clockScheduleMinute = legacyClockMin,
            clockScheduleTurnOn = legacyClockTurnOn,
            scheduleRules = scheduleRules,
            cycleEnabled = prefs.getBoolean(KEY_CYCLE_ENABLED, false),
            cycleOnMinutes = prefs.getInt(KEY_CYCLE_ON_MIN, 10).coerceIn(1, 120),
            cycleOffMinutes = prefs.getInt(KEY_CYCLE_OFF_MIN, 5).coerceIn(1, 120),
            tempAutoEnabled = prefs.getBoolean(KEY_TEMP_AUTO_ENABLED, false),
            tempSmartCurve = prefs.getBoolean(KEY_TEMP_SMART_CURVE, true),
            tempMinC = prefs.getInt(KEY_TEMP_MIN_C, 24).coerceIn(16, 35),
            tempMaxC = prefs.getInt(KEY_TEMP_MAX_C, 34).coerceIn(22, 45),
            tempAutoOffBelowMin = prefs.getBoolean(KEY_TEMP_AUTO_OFF, false),
            tempAutoOffThresholdC = prefs.getInt(
                KEY_TEMP_AUTO_OFF_THRESHOLD_C,
                SavedDeviceConfig.DEFAULT_AUTO_OFF_THRESHOLD_C
            ).coerceIn(16, 30),
            tempRangeRules = tempRangeRules,
            tempComfortSensitivity = TempComfortSensitivity.fromCode(
                prefs.getString(KEY_TEMP_COMFORT_SENSITIVITY, "balanced")
            ),
            smartTempSamples = smartTempSamples,
            tempCityName = prefs.getString(KEY_TEMP_CITY, "TP. Hồ Chí Minh").orEmpty().ifBlank { "TP. Hồ Chí Minh" },
            tempLat = prefs.getString(KEY_TEMP_LAT, "10.8231")?.toDoubleOrNull() ?: 10.8231,
            tempLon = prefs.getString(KEY_TEMP_LON, "106.6297")?.toDoubleOrNull() ?: 106.6297,
            tempUseGps = prefs.getBoolean(KEY_TEMP_USE_GPS, true),
            qingpingMac = prefs.getString(KEY_QINGPING_MAC, "").orEmpty(),
            qingpingName = prefs.getString(KEY_QINGPING_NAME, "").orEmpty(),
            qingpingSyncMode = QingpingSyncMode.fromCode(prefs.getString(KEY_QINGPING_SYNC_MODE, "auto")),
            qingpingIntervalMinutes = prefs.getInt(KEY_QINGPING_INTERVAL_MIN, 5).coerceIn(1, 240),
            otaUpdateSource = prefs.getString(KEY_OTA_SOURCE, SavedDeviceConfig.DEFAULT_OTA_SOURCE)
                .orEmpty()
                .ifBlank { SavedDeviceConfig.DEFAULT_OTA_SOURCE },
            otaAutoCheck = prefs.getBoolean(KEY_OTA_AUTO_CHECK, true)
        )
    }

    fun save(config: SavedDeviceConfig) {
        val fansArr = JSONArray().apply {
            config.fans.forEach { put(it.toJson()) }
        }
        val rulesArr = JSONArray().apply {
            config.scheduleRules.forEach { put(it.toJson()) }
        }
        val tempRangesArr = JSONArray().apply {
            config.tempRangeRules.forEach { put(it.toJson()) }
        }
        val smartSamplesArr = JSONArray().apply {
            config.smartTempSamples.forEach { put(it.toJson()) }
        }
        prefs.edit()
            .putString(KEY_DID, config.did.trim())
            .putString(KEY_TOKEN, config.tokenHex.trim().lowercase())
            .putString(KEY_LOCAL_IP, config.localIp.trim())
            .putString(KEY_NAME, config.deviceName.trim().ifBlank { "Lumias F08 Pro" })
            .putString(KEY_MODEL, config.model.trim().ifBlank { "nwt.fan.zlhw" })
            .putString(KEY_SERVER, config.server.trim().lowercase().ifBlank { "sg" })
            .putString(KEY_FANS_JSON, fansArr.toString())
            .putString(KEY_USER_ID, config.userId.trim())
            .putString(KEY_SSECURITY, config.ssecurity.trim())
            .putString(KEY_SERVICE_TOKEN, config.serviceToken.trim())
            .putBoolean(KEY_CLOUD_ENABLED, config.cloudEnabled)
            .putBoolean(KEY_KEEP_ALIVE, config.keepAlive247)
            .putString(KEY_KEEP_ALIVE_MODE, config.keepAliveMode.code)
            .putString(KEY_THEME_MODE, config.themeMode.code)
            .putString(KEY_BG_PRESET, config.backgroundPreset.code)
            .putLong(KEY_TIMER_END, config.timerEndEpochMs)
            .putLong(KEY_TIMER_ON_END, config.timerOnEndEpochMs)
            .putString(KEY_WIND_STYLE, config.windControlStyle.code)
            .putBoolean(KEY_CLOCK_ENABLED, config.clockScheduleEnabled)
            .putInt(KEY_CLOCK_HOUR, config.clockScheduleHour.coerceIn(0, 23))
            .putInt(KEY_CLOCK_MIN, config.clockScheduleMinute.coerceIn(0, 59))
            .putBoolean(KEY_CLOCK_TURN_ON, config.clockScheduleTurnOn)
            .putString(KEY_SCHEDULE_RULES_JSON, rulesArr.toString())
            .putBoolean(KEY_CYCLE_ENABLED, config.cycleEnabled)
            .putInt(KEY_CYCLE_ON_MIN, config.cycleOnMinutes.coerceIn(1, 120))
            .putInt(KEY_CYCLE_OFF_MIN, config.cycleOffMinutes.coerceIn(1, 120))
            .putBoolean(KEY_TEMP_AUTO_ENABLED, config.tempAutoEnabled)
            .putBoolean(KEY_TEMP_SMART_CURVE, config.tempSmartCurve)
            .putInt(KEY_TEMP_MIN_C, config.tempMinC.coerceIn(16, 35))
            .putInt(KEY_TEMP_MAX_C, config.tempMaxC.coerceIn(22, 45))
            .putBoolean(KEY_TEMP_AUTO_OFF, config.tempAutoOffBelowMin)
            .putInt(KEY_TEMP_AUTO_OFF_THRESHOLD_C, config.tempAutoOffThresholdC.coerceIn(16, 30))
            .putString(KEY_TEMP_RANGE_RULES_JSON, tempRangesArr.toString())
            .putString(KEY_TEMP_COMFORT_SENSITIVITY, config.tempComfortSensitivity.code)
            .putString(KEY_SMART_TEMP_SAMPLES_JSON, smartSamplesArr.toString())
            .putString(KEY_TEMP_CITY, config.tempCityName)
            .putString(KEY_TEMP_LAT, config.tempLat.toString())
            .putString(KEY_TEMP_LON, config.tempLon.toString())
            .putBoolean(KEY_TEMP_USE_GPS, config.tempUseGps)
            .putString(KEY_QINGPING_MAC, config.qingpingMac.trim().uppercase())
            .putString(KEY_QINGPING_NAME, config.qingpingName.trim())
            .putString(KEY_QINGPING_SYNC_MODE, config.qingpingSyncMode.code)
            .putInt(KEY_QINGPING_INTERVAL_MIN, config.qingpingIntervalMinutes.coerceIn(1, 240))
            .putString(KEY_OTA_SOURCE, config.otaUpdateSource.trim())
            .putBoolean(KEY_OTA_AUTO_CHECK, config.otaAutoCheck)
            .apply()
    }

    fun updateWindStyle(style: WindControlStyle) {
        prefs.edit().putString(KEY_WIND_STYLE, style.code).apply()
    }

    fun updateCloudEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CLOUD_ENABLED, enabled).apply()
    }

    fun updateKeepAlive(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_KEEP_ALIVE, enabled).apply()
    }

    fun updateKeepAliveMode(mode: KeepAliveMode) {
        prefs.edit().putString(KEY_KEEP_ALIVE_MODE, mode.code).apply()
    }

    fun updateThemeMode(mode: AppThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.code).apply()
    }

    fun updateBackgroundPreset(preset: BackgroundPreset) {
        prefs.edit().putString(KEY_BG_PRESET, preset.code).apply()
    }

    fun updateLocalIp(ip: String) {
        prefs.edit().putString(KEY_LOCAL_IP, ip.trim()).apply()
    }

    fun updateTimerEndEpochMs(endMs: Long) {
        prefs.edit().putLong(KEY_TIMER_END, endMs).apply()
    }

    fun updateTimerOnEndEpochMs(endMs: Long) {
        prefs.edit().putLong(KEY_TIMER_ON_END, endMs).apply()
    }

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    private fun parseFans(raw: String?): List<FanProfile> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    FanProfile.fromJson(item)?.let { add(it) }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun parseRules(raw: String?): List<FanScheduleRule> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    FanScheduleRule.fromJson(item)?.let { add(it) }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun parseTempRanges(raw: String?): List<TempRangeRule> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    TempRangeRule.fromJson(item)?.let { add(it) }
                }
            }.sortedBy { it.minTempC }
        }.getOrDefault(emptyList())
    }

    private fun parseSmartTempSamples(raw: String?): List<SmartTempSample> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    SmartTempSample.fromJson(item)?.let { add(it) }
                }
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val KEY_DID = "did"
        private const val KEY_TOKEN = "token_hex"
        private const val KEY_LOCAL_IP = "local_ip"
        private const val KEY_NAME = "device_name"
        private const val KEY_MODEL = "model"
        private const val KEY_SERVER = "server"
        private const val KEY_FANS_JSON = "fans_json"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_SSECURITY = "ssecurity"
        private const val KEY_SERVICE_TOKEN = "service_token"
        private const val KEY_CLOUD_ENABLED = "cloud_enabled"
        private const val KEY_KEEP_ALIVE = "keep_alive_247"
        private const val KEY_KEEP_ALIVE_MODE = "keep_alive_mode"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_BG_PRESET = "bg_preset"
        private const val KEY_TIMER_END = "timer_end_epoch_ms"
        private const val KEY_TIMER_ON_END = "timer_on_end_epoch_ms"
        private const val KEY_WIND_STYLE = "wind_control_style"
        private const val KEY_CLOCK_ENABLED = "clock_schedule_enabled"
        private const val KEY_CLOCK_HOUR = "clock_schedule_hour"
        private const val KEY_CLOCK_MIN = "clock_schedule_min"
        private const val KEY_CLOCK_TURN_ON = "clock_schedule_turn_on"
        private const val KEY_SCHEDULE_RULES_JSON = "schedule_rules_json"
        private const val KEY_CYCLE_ENABLED = "cycle_enabled"
        private const val KEY_CYCLE_ON_MIN = "cycle_on_min"
        private const val KEY_CYCLE_OFF_MIN = "cycle_off_min"
        private const val KEY_TEMP_AUTO_ENABLED = "temp_auto_enabled"
        private const val KEY_TEMP_SMART_CURVE = "temp_smart_curve"
        private const val KEY_TEMP_MIN_C = "temp_min_c"
        private const val KEY_TEMP_MAX_C = "temp_max_c"
        private const val KEY_TEMP_AUTO_OFF = "temp_auto_off"
        private const val KEY_TEMP_AUTO_OFF_THRESHOLD_C = "temp_auto_off_threshold_c"
        private const val KEY_TEMP_RANGE_RULES_JSON = "temp_range_rules_json"
        private const val KEY_TEMP_COMFORT_SENSITIVITY = "temp_comfort_sensitivity"
        private const val KEY_SMART_TEMP_SAMPLES_JSON = "smart_temp_samples_json"
        private const val KEY_TEMP_CITY = "temp_city"
        private const val KEY_TEMP_LAT = "temp_lat"
        private const val KEY_TEMP_LON = "temp_lon"
        private const val KEY_TEMP_USE_GPS = "temp_use_gps"
        private const val KEY_QINGPING_MAC = "qingping_mac"
        private const val KEY_QINGPING_NAME = "qingping_name"
        private const val KEY_QINGPING_SYNC_MODE = "qingping_sync_mode"
        private const val KEY_QINGPING_INTERVAL_MIN = "qingping_interval_min"
        private const val KEY_OTA_SOURCE = "ota_update_source"
        private const val KEY_OTA_AUTO_CHECK = "ota_auto_check"
    }
}
