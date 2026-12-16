package com.lumias.f08pro.network

import android.content.Context
import com.lumias.f08pro.cloud.XiaomiCloudClient
import com.lumias.f08pro.data.DevicePrefs
import com.lumias.f08pro.data.FanProfile
import com.lumias.f08pro.data.FanScheduleRule
import com.lumias.f08pro.data.KeepAliveMode
import com.lumias.f08pro.data.QingpingSyncMode
import com.lumias.f08pro.data.SavedDeviceConfig
import com.lumias.f08pro.data.TempComfortSensitivity
import com.lumias.f08pro.data.TempRangeRule
import com.lumias.f08pro.protocol.ConnectionMode
import com.lumias.f08pro.protocol.FanMode
import com.lumias.f08pro.protocol.FanSnapshot
import com.lumias.f08pro.protocol.LumiasProtocol
import com.lumias.f08pro.service.LumiasForegroundService
import com.lumias.f08pro.widget.LumiasWidgetHub
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class LumiasFanManager(
    private val appContext: Context,
    val prefs: DevicePrefs
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val ioMutex = Mutex()
    private val lanClient = MiioLanClient()
    private val cloudClient = XiaomiCloudClient()

    private val _config = MutableStateFlow(prefs.load())
    val config: StateFlow<SavedDeviceConfig> = _config.asStateFlow()

    private val _snapshot = MutableStateFlow(
        FanSnapshot(
            deviceName = _config.value.deviceName,
            deviceIp = _config.value.localIp,
            timerRemainingSec = calcRemainingTimerSec(_config.value.timerEndEpochMs),
            timerOnRemainingSec = calcRemainingTimerSec(_config.value.timerOnEndEpochMs)
        )
    )
    val snapshot: StateFlow<FanSnapshot> = _snapshot.asStateFlow()

    private val _logs = MutableStateFlow<List<String>>(emptyList())
    val logs: StateFlow<List<String>> = _logs.asStateFlow()

    @Volatile
    private var uiActive = false

    @Volatile
    private var lastControlCommandMs = 0L

    private var consecutiveLanFailures = 0

    private var pollingJob: Job? = null
    private var timerJob: Job? = null
    private var liveGattJob: Job? = null
    private var cyclePhaseEndMs: Long = 0L
    private var cycleInOnPhase: Boolean = true
    private var lastClockTriggerMinuteKey: String = ""
    private val triggeredRuleMinuteKeys = mutableMapOf<String, String>()
    private var lastTempCheckMs: Long = 0L
    private var lastAutoTempApplyMs: Long = 0L
    private var lastLiveWidgetPushMs: Long = 0L
    private var smartLearnJob: Job? = null
    @Volatile
    private var manualTempOverrideAtMs: Long = 0L
    @Volatile
    private var manualTempOverrideTempC: Double? = null
    @Volatile
    private var manualTempOverrideBandId: String? = null
    @Volatile
    private var scheduleTempHoldActive: Boolean = false
    @Volatile
    private var lastScheduleCommandMs: Long = 0L

    init {
        restoreCloudSession(_config.value)
        syncForegroundServiceState()
    }

    private fun restoreCloudSession(cfg: SavedDeviceConfig) {
        if (cfg.hasCloudCredentials) {
            cloudClient.restoreSession(cfg.userId, cfg.ssecurity, cfg.serviceToken)
        }
    }

    fun setUiActive(active: Boolean) {
        uiActive = active
        val cfg = _config.value
        syncBackgroundWorkState()
        if (active && cfg.isConfigured) {
            requestPollNow()
        }
        if (active && cfg.qingpingMac.isNotBlank() &&
            cfg.qingpingSyncMode != QingpingSyncMode.LIVE &&
            System.currentTimeMillis() - lastTempCheckMs > 60_000L
        ) {
            refreshTemperatureNow(applyToFan = cfg.tempAutoEnabled)
        }
    }

    private fun shouldRunBackgroundService(cfg: SavedDeviceConfig): Boolean {
        if (!cfg.isConfigured || !cfg.keepAlive247) return false
        if (cfg.keepAliveMode == KeepAliveMode.ALWAYS) return true
        // In MINIMAL mode, only run background service if:
        // - There is an active countdown (ON/OFF), HH:mm schedule rule, or session cycle, OR
        // - Temp Auto-Wind is enabled AND the fan is currently ON (never burn battery when fan is OFF!)
        val hasTimedAutomation = cfg.timerEndEpochMs > 0L ||
            cfg.timerOnEndEpochMs > 0L ||
            cfg.activeScheduleRules.isNotEmpty() ||
            cfg.cycleEnabled
        val needTempBg = cfg.tempAutoEnabled && _snapshot.value.power
        return hasTimedAutomation || needTempBg
    }

    /**
     * Master battery-saving coordinator:
     * When UI is in background AND no background keep-alive/automation is needed
     * (e.g., Minimal mode with no active timers/schedules/cycles/temp-auto),
     * ALL background loops (UDP polling, timer ticker, BLE GATT stream, foreground service)
     * are completely stopped -> ZERO idle CPU / Wi-Fi / BLE wakeups!
     */
    private fun syncBackgroundWorkState() {
        val cfg = _config.value
        val needBgService = shouldRunBackgroundService(cfg)

        // 1. Foreground service
        runCatching {
            if (needBgService) {
                LumiasForegroundService.start(appContext)
            } else {
                LumiasForegroundService.stop(appContext)
            }
        }

        // 2. UDP/Cloud polling loop
        if (cfg.isConfigured && (uiActive || needBgService)) {
            ensurePollingStarted()
        } else {
            stopPolling()
        }

        // 3. Automation / BLE timer ticker
        val hasTimedAutomation = cfg.timerEndEpochMs > 0L ||
            cfg.timerOnEndEpochMs > 0L ||
            cfg.activeScheduleRules.isNotEmpty() ||
            cfg.cycleEnabled
        val needTimer = hasTimedAutomation ||
            (cfg.tempAutoEnabled && (_snapshot.value.power || uiActive)) ||
            (uiActive && cfg.qingpingMac.isNotBlank())
        if (needTimer) {
            if (timerJob?.isActive != true) {
                startTimerTicker()
            }
        } else {
            timerJob?.cancel()
            timerJob = null
        }

        // 4. Persistent BLE GATT stream (only while UI is visible OR actively running Temp Auto in background)
        syncQingpingLiveStream()
    }

    private fun syncQingpingLiveStream() {
        val cfg = _config.value
        val needBgService = shouldRunBackgroundService(cfg)
        val wantLive = cfg.qingpingMac.isNotBlank() &&
            cfg.qingpingSyncMode == QingpingSyncMode.LIVE &&
            (uiActive || (needBgService && cfg.tempAutoEnabled))
        if (!wantLive) {
            liveGattJob?.cancel()
            liveGattJob = null
            return
        }
        if (liveGattJob?.isActive == true) return
        liveGattJob = scope.launch {
            while (isActive) {
                val c = _config.value
                val stillWant = c.qingpingMac.isNotBlank() &&
                    c.qingpingSyncMode == QingpingSyncMode.LIVE &&
                    (uiActive || (shouldRunBackgroundService(c) && c.tempAutoEnabled))
                if (!stillWant) break
                if (QingpingBleScanner.hasBlePermissions(appContext) && QingpingBleScanner.isBluetoothEnabled(appContext)) {
                    runCatching {
                        QingpingBleScanner.observeLiveGatt(appContext, c.qingpingMac).collect { reading ->
                            val t = reading.tempC ?: return@collect
                            lastTempCheckMs = System.currentTimeMillis()
                            val label = c.qingpingName.ifBlank { reading.name }
                            val prevSnap = _snapshot.value
                            _snapshot.update {
                                it.copy(
                                    currentTempC = t,
                                    currentHumidityPct = reading.humidityPct ?: it.currentHumidityPct,
                                    sensorBatteryPct = reading.batteryPct ?: it.sensorBatteryPct,
                                    tempSourceLabel = label
                                )
                            }
                            val latestCfg = _config.value
                            val now = System.currentTimeMillis()
                            if (latestCfg.tempAutoEnabled && latestCfg.isConfigured && now - lastAutoTempApplyMs >= 25_000L) {
                                lastAutoTempApplyMs = now
                                applyTempReadingToFan(t, reading.humidityPct, label, latestCfg)
                            }
                            val tempDelta = kotlin.math.abs((prevSnap.currentTempC ?: -99.0) - t)
                            if (tempDelta >= 0.2 || now - lastLiveWidgetPushMs >= 20_000L) {
                                lastLiveWidgetPushMs = now
                                pushWidgetsAsync()
                            }
                        }
                    }
                }
                delay(5_000L) // reconnect backoff if BLE temporarily dropped
            }
        }
    }

    fun applyConfig(newConfig: SavedDeviceConfig) {
        prefs.save(newConfig)
        _config.value = newConfig
        lanClient.invalidateHandshake()
        restoreCloudSession(newConfig)
        _snapshot.update {
            it.copy(
                deviceName = newConfig.deviceName,
                deviceIp = newConfig.localIp,
                timerRemainingSec = calcRemainingTimerSec(newConfig.timerEndEpochMs),
                timerOnRemainingSec = calcRemainingTimerSec(newConfig.timerOnEndEpochMs),
                lastError = null
            )
        }
        appendLog("Đã lưu cấu hình: ${newConfig.deviceName} (${newConfig.localIp.ifBlank { "Cloud" }} · ${newConfig.server.uppercase()})")
        syncForegroundServiceState()
        if (newConfig.isConfigured && uiActive) {
            requestPollNow()
        }
        pushWidgets()
    }

    fun syncForegroundServiceState() {
        syncBackgroundWorkState()
    }

    fun clearConfig() {
        prefs.clearAll()
        val empty = prefs.load()
        _config.value = empty
        lanClient.invalidateHandshake()
        pollingJob?.cancel()
        pollingJob = null
        _snapshot.value = FanSnapshot()
        appendLog("Đã xóa toàn bộ cấu hình thiết bị")
        syncForegroundServiceState()
        pushWidgets()
    }

    fun addOrUpdateFan(profile: FanProfile, setActive: Boolean = true) {
        val cur = _config.value
        val existingList = cur.fans.toMutableList()
        val idx = existingList.indexOfFirst { it.did == profile.did }
        val normalized = if (idx >= 0) {
            // Preserve custom user name if existing profile had one and new name is generic
            val prev = existingList[idx]
            val keptName = if (prev.deviceName.isNotBlank() && prev.deviceName != "Lumias F08 Pro" &&
                (profile.deviceName.isBlank() || profile.deviceName == "Lumias F08 Pro")
            ) prev.deviceName else profile.deviceName.ifBlank { "Lumias F08 Pro" }
            profile.copy(deviceName = keptName)
        } else {
            profile.copy(deviceName = profile.deviceName.ifBlank { "Lumias F08 Pro" })
        }
        if (idx >= 0) existingList[idx] = normalized else existingList.add(normalized)

        val updated = if (setActive || cur.did.isBlank()) {
            cur.copy(
                did = normalized.did,
                tokenHex = normalized.tokenHex,
                localIp = normalized.localIp,
                deviceName = normalized.deviceName,
                model = normalized.model,
                server = normalized.server,
                fans = existingList
            )
        } else {
            cur.copy(fans = existingList)
        }
        applyConfig(updated)
    }

    fun switchActiveFan(did: String) {
        val cur = _config.value
        val target = cur.fans.firstOrNull { it.did == did } ?: return
        if (target.did == cur.did) return
        val updated = cur.copy(
            did = target.did,
            tokenHex = target.tokenHex,
            localIp = target.localIp,
            deviceName = target.deviceName,
            model = target.model,
            server = target.server
        )
        _snapshot.update {
            it.copy(
                connectionMode = ConnectionMode.CONNECTING,
                deviceName = target.deviceName,
                deviceIp = target.localIp,
                lastError = null
            )
        }
        applyConfig(updated)
        appendLog("Đã chuyển sang quạt: ${target.deviceName} (${target.localIp.ifBlank { "Cloud" }})")
    }

    fun renameFan(did: String, newName: String) {
        val clean = newName.trim().ifBlank { return }
        val cur = _config.value
        val updatedFans = cur.fans.map { fan ->
            if (fan.did == did) fan.copy(deviceName = clean) else fan
        }
        val updated = cur.copy(
            deviceName = if (cur.did == did) clean else cur.deviceName,
            fans = updatedFans
        )
        prefs.save(updated)
        _config.value = updated
        if (cur.did == did) {
            _snapshot.update { it.copy(deviceName = clean) }
        }
        appendLog("Đã đổi tên quạt thành: $clean")
        pushWidgets()
    }

    fun removeFan(did: String) {
        val cur = _config.value
        val remaining = cur.fans.filterNot { it.did == did }
        if (remaining.isEmpty()) {
            val updated = cur.copy(
                did = "",
                tokenHex = "",
                localIp = "",
                deviceName = "Lumias F08 Pro",
                fans = emptyList()
            )
            lanClient.invalidateHandshake()
            pollingJob?.cancel()
            pollingJob = null
            prefs.save(updated)
            _config.value = updated
            _snapshot.value = FanSnapshot()
            appendLog("Đã xóa quạt khỏi danh sách")
            syncForegroundServiceState()
            pushWidgets()
            return
        }
        val nextActive = if (cur.did == did) remaining.first() else {
            remaining.firstOrNull { it.did == cur.did } ?: remaining.first()
        }
        val updated = cur.copy(
            did = nextActive.did,
            tokenHex = nextActive.tokenHex,
            localIp = nextActive.localIp,
            deviceName = nextActive.deviceName,
            model = nextActive.model,
            server = nextActive.server,
            fans = remaining
        )
        applyConfig(updated)
        appendLog("Đã xóa quạt · Đang chọn: ${nextActive.deviceName}")
    }

    fun ensurePollingStarted() {
        if (pollingJob?.isActive == true) return
        pollingJob = scope.launch {
            while (isActive) {
                val cfg = _config.value
                val allowBg = shouldRunBackgroundService(cfg)
                if (!cfg.isConfigured || (!uiActive && !allowBg)) {
                    break
                }
                pollOnceInternal(cfg)
                val intervalMs = when {
                    uiActive -> 8_000L
                    cfg.keepAliveMode == KeepAliveMode.ALWAYS -> 60_000L
                    else -> 90_000L
                }
                delay(intervalMs)
            }
            pollingJob = null
        }
    }

    fun stopPolling() {
        pollingJob?.cancel()
        pollingJob = null
    }

    fun requestPollNow() {
        scope.launch {
            val cfg = _config.value
            if (!cfg.isConfigured) return@launch
            pollOnceInternal(cfg)
        }
    }

    fun setPower(on: Boolean) {
        sendControl(
            optimistic = { it.copy(power = on) },
            siid = LumiasProtocol.SIID_FAN,
            piid = LumiasProtocol.PIID_POWER,
            value = on,
            actionLabel = if (on) "Bật quạt" else "Tắt quạt"
        )
        if (!on && _config.value.timerEndEpochMs > 0L) {
            cancelTimer()
        }
        if (on && _config.value.timerOnEndEpochMs > 0L) {
            cancelTimerOn()
        }
        if (!on) {
            scheduleTempHoldActive = false
        }
        // Re-evaluate MINIMAL background service (stops service when fan turns OFF if only tempAuto was on)
        syncBackgroundWorkState()
    }

    fun togglePower() {
        setPower(!_snapshot.value.power)
    }

    fun setFanLevel(level: Int) {
        setFanLevelInternal(level = level, isManual = true)
    }

    private fun setFanLevelInternal(level: Int, isManual: Boolean) {
        val clamped = level.coerceIn(LumiasProtocol.MIN_LEVEL, LumiasProtocol.MAX_LEVEL)
        if (isManual) {
            onManualFanLevelChanged(clamped, fromRemote = false)
        }
        val wasOff = !_snapshot.value.power
        val cfg = _config.value
        if (wasOff && cfg.hasLanConfig) {
            // Batch power=true + fan-level into a single UDP packet for half the latency
            lastControlCommandMs = System.currentTimeMillis()
            val previous = _snapshot.value
            _snapshot.update { it.copy(power = true, fanLevel = clamped) }
            pushWidgets()
            scope.launch {
                val batch = org.json.JSONArray().apply {
                    put(org.json.JSONObject().apply {
                        put("did", cfg.did)
                        put("siid", LumiasProtocol.SIID_FAN)
                        put("piid", LumiasProtocol.PIID_POWER)
                        put("value", true)
                    })
                    put(org.json.JSONObject().apply {
                        put("did", cfg.did)
                        put("siid", LumiasProtocol.SIID_FAN)
                        put("piid", LumiasProtocol.PIID_FAN_LEVEL)
                        put("value", clamped)
                    })
                }
                ioMutex.withLock {
                    try {
                        if (lanClient.setProperties(cfg.localIp, cfg.tokenHex, batch)) {
                            _snapshot.update {
                                it.copy(
                                    connectionMode = ConnectionMode.LAN,
                                    lastUpdatedMs = System.currentTimeMillis(),
                                    lastError = null
                                )
                            }
                            appendLog("[LAN] Bật quạt + Cấp $clamped → OK")
                            pushWidgets()
                            return@launch
                        }
                    } catch (_: Exception) {
                        lanClient.invalidateHandshake()
                    }
                }
                // Fallback to sequential (Cloud or retry)
                _snapshot.value = previous
                sendPropertyInternal(
                    siid = LumiasProtocol.SIID_FAN,
                    piid = LumiasProtocol.PIID_POWER,
                    value = true,
                    optimistic = { it.copy(power = true, fanLevel = clamped) },
                    actionLabel = "Bật quạt (Cấp $clamped)"
                )
                sendPropertyInternal(
                    siid = LumiasProtocol.SIID_FAN,
                    piid = LumiasProtocol.PIID_FAN_LEVEL,
                    value = clamped,
                    optimistic = { it.copy(power = true, fanLevel = clamped) },
                    actionLabel = "Đặt tốc độ cấp $clamped"
                )
            }
            return
        }
        sendControl(
            optimistic = { it.copy(power = true, fanLevel = clamped) },
            siid = LumiasProtocol.SIID_FAN,
            piid = LumiasProtocol.PIID_FAN_LEVEL,
            value = clamped,
            actionLabel = "Đặt tốc độ cấp $clamped"
        )
    }

    private fun onManualFanLevelChanged(level: Int, fromRemote: Boolean) {
        val cfg = _config.value
        val snap = _snapshot.value
        val curTemp = snap.currentTempC
        scheduleTempHoldActive = false
        manualTempOverrideAtMs = System.currentTimeMillis()
        manualTempOverrideTempC = curTemp
        manualTempOverrideBandId = if (curTemp != null && !cfg.tempSmartCurve) {
            cfg.tempRangeRules.firstOrNull { it.matches(curTemp) }?.id
        } else {
            null
        }

        if (!cfg.tempAutoEnabled || !cfg.tempSmartCurve || curTemp == null) return

        // Debounce 3.5s so rapid swiping (e.g. 5 -> 4 -> 3 -> 2) only learns the final settled level
        smartLearnJob?.cancel()
        smartLearnJob = scope.launch {
            delay(3_500L)
            val latestCfg = _config.value
            val latestSnap = _snapshot.value
            val t = latestSnap.currentTempC ?: return@launch
            if (!latestCfg.tempAutoEnabled || !latestCfg.tempSmartCurve || !latestSnap.power) return@launch
            if (latestSnap.fanLevel != level) return@launch

            val updatedSamples = TemperatureService.recordSmartSample(
                existing = latestCfg.smartTempSamples,
                tempC = t,
                humidityPct = latestSnap.currentHumidityPct,
                level = level
            )
            val updatedCfg = latestCfg.copy(smartTempSamples = updatedSamples)
            prefs.save(updatedCfg)
            _config.value = updatedCfg
            val srcTag = if (fromRemote) " (remote)" else ""
            appendLog(
                "[Học thông minh] Đã nhớ %.1f°C → Cấp %d%s (đã học %d lần)"
                    .format(Locale.US, t, level, srcTag, updatedSamples.size)
            )
        }
    }

    private fun clearManualTempOverride() {
        manualTempOverrideAtMs = 0L
        manualTempOverrideTempC = null
        manualTempOverrideBandId = null
        scheduleTempHoldActive = false
    }

    fun stepFanLevel(delta: Int) {
        val cur = _snapshot.value
        val next = if (!cur.power && delta > 0) {
            LumiasProtocol.MIN_LEVEL
        } else {
            (cur.fanLevel + delta).coerceIn(LumiasProtocol.MIN_LEVEL, LumiasProtocol.MAX_LEVEL)
        }
        setFanLevel(next)
    }

    fun setMode(mode: FanMode) {
        sendControl(
            optimistic = { it.copy(mode = mode) },
            siid = LumiasProtocol.SIID_FAN,
            piid = LumiasProtocol.PIID_MODE,
            value = mode.code,
            actionLabel = "Chế độ ${mode.label}"
        )
    }

    fun toggleMode() {
        val next = if (_snapshot.value.mode == FanMode.BASIC) FanMode.SLEEP else FanMode.BASIC
        setMode(next)
    }

    fun setHorizontalSwing(enabled: Boolean) {
        sendControl(
            optimistic = { it.copy(horizontalSwing = enabled) },
            siid = LumiasProtocol.SIID_FAN,
            piid = LumiasProtocol.PIID_HORIZONTAL_SWING,
            value = enabled,
            actionLabel = if (enabled) "Bật đảo gió ngang" else "Tắt đảo gió ngang"
        )
    }

    fun toggleHorizontalSwing() {
        setHorizontalSwing(!_snapshot.value.horizontalSwing)
    }

    fun setIndicatorLight(enabled: Boolean) {
        sendControl(
            optimistic = { it.copy(indicatorLight = enabled) },
            siid = LumiasProtocol.SIID_INDICATOR_LIGHT,
            piid = LumiasProtocol.PIID_LED_ON,
            value = enabled,
            actionLabel = if (enabled) "Bật đèn LED" else "Tắt đèn LED"
        )
    }

    fun toggleIndicatorLight() {
        setIndicatorLight(!_snapshot.value.indicatorLight)
    }

    fun setTimerMinutes(minutes: Int) {
        if (minutes <= 0) {
            cancelTimer()
            return
        }
        val endMs = System.currentTimeMillis() + minutes * 60_000L
        var updated = _config.value.copy(timerEndEpochMs = endMs)
        // Mutual exclusion: Countdown OFF cancels one-shot OFF schedule rules (same action)
        var cancelledConflict = false
        val cleanedRules = updated.scheduleRules.map { rule ->
            if (rule.enabled && !rule.repeatDaily && rule.powerAction == 2) {
                cancelledConflict = true
                rule.copy(enabled = false)
            } else rule
        }
        if (cancelledConflict || (updated.clockScheduleEnabled && !updated.clockScheduleTurnOn)) {
            updated = updated.copy(clockScheduleEnabled = false, scheduleRules = cleanedRules)
            appendLog("Tự hủy Hẹn giờ tắt đồng hồ để tránh xung đột với Đếm ngược tự tắt")
        }
        prefs.save(updated)
        _config.value = updated
        _snapshot.update { it.copy(timerRemainingSec = minutes * 60) }
        appendLog("Đặt đếm ngược tự tắt sau $minutes phút")
        syncForegroundServiceState()
        pushWidgets()
    }

    fun cancelTimer() {
        prefs.updateTimerEndEpochMs(0L)
        _config.update { it.copy(timerEndEpochMs = 0L) }
        _snapshot.update { it.copy(timerRemainingSec = 0) }
        appendLog("Đã hủy đếm ngược tự tắt")
        syncForegroundServiceState()
        pushWidgets()
    }

    fun setTimerOnMinutes(minutes: Int) {
        if (minutes <= 0) {
            cancelTimerOn()
            return
        }
        val endMs = System.currentTimeMillis() + minutes * 60_000L
        var updated = _config.value.copy(timerOnEndEpochMs = endMs)
        // Mutual exclusion: Countdown ON cancels one-shot ON schedule rules (same action)
        var cancelledConflict = false
        val cleanedRules = updated.scheduleRules.map { rule ->
            if (rule.enabled && !rule.repeatDaily && rule.powerAction == 1) {
                cancelledConflict = true
                rule.copy(enabled = false)
            } else rule
        }
        if (cancelledConflict || (updated.clockScheduleEnabled && updated.clockScheduleTurnOn)) {
            updated = updated.copy(clockScheduleEnabled = false, scheduleRules = cleanedRules)
            appendLog("Tự hủy Hẹn giờ bật đồng hồ để tránh xung đột với Đếm ngược tự bật")
        }
        prefs.save(updated)
        _config.value = updated
        _snapshot.update { it.copy(timerOnRemainingSec = minutes * 60) }
        appendLog("Đặt đếm ngược tự bật sau $minutes phút")
        syncForegroundServiceState()
        pushWidgets()
    }

    fun cancelTimerOn() {
        prefs.updateTimerOnEndEpochMs(0L)
        _config.update { it.copy(timerOnEndEpochMs = 0L) }
        _snapshot.update { it.copy(timerOnRemainingSec = 0) }
        appendLog("Đã hủy đếm ngược tự bật")
        syncForegroundServiceState()
        pushWidgets()
    }

    fun upsertScheduleRule(rule: FanScheduleRule) {
        triggeredRuleMinuteKeys.remove(rule.id)
        val cur = _config.value
        val list = cur.scheduleRules.toMutableList()
        val idx = list.indexOfFirst { it.id == rule.id }
        if (idx >= 0) list[idx] = rule else list.add(rule)
        val sorted = list.sortedWith(compareBy<FanScheduleRule> { it.hour }.thenBy { it.minute })

        var updated = cur.copy(scheduleRules = sorted)
        // Mutual exclusion with same-action one-shot countdown
        if (rule.enabled && !rule.repeatDaily) {
            if (rule.powerAction == 2 && updated.timerEndEpochMs > 0L) {
                updated = updated.copy(timerEndEpochMs = 0L)
                _snapshot.update { it.copy(timerRemainingSec = 0) }
                appendLog("Tự hủy Đếm ngược tự tắt để tránh xung đột với lịch ${rule.formatTime()}")
            } else if (rule.powerAction == 1 && updated.timerOnEndEpochMs > 0L) {
                updated = updated.copy(timerOnEndEpochMs = 0L)
                _snapshot.update { it.copy(timerOnRemainingSec = 0) }
                appendLog("Tự hủy Đếm ngược tự bật để tránh xung đột với lịch ${rule.formatTime()}")
            }
        }
        prefs.save(updated)
        _config.value = updated
        appendLog("Đã lưu lịch ${rule.formatTime()} → ${rule.summaryText()}")
        syncForegroundServiceState()
        pushWidgets()
    }

    fun toggleScheduleRule(ruleId: String, enabled: Boolean) {
        val cur = _config.value
        val rule = cur.scheduleRules.firstOrNull { it.id == ruleId } ?: return
        upsertScheduleRule(rule.copy(enabled = enabled))
    }

    fun deleteScheduleRule(ruleId: String) {
        triggeredRuleMinuteKeys.remove(ruleId)
        val cur = _config.value
        val updated = cur.copy(scheduleRules = cur.scheduleRules.filterNot { it.id == ruleId })
        prefs.save(updated)
        _config.value = updated
        appendLog("Đã xóa 1 lịch hẹn giờ")
        syncForegroundServiceState()
        pushWidgets()
    }

    fun setClockSchedule(enabled: Boolean, hour: Int, minute: Int, turnOn: Boolean) {
        val rule = FanScheduleRule(
            id = "legacy_clock",
            enabled = enabled,
            hour = hour.coerceIn(0, 23),
            minute = minute.coerceIn(0, 59),
            repeatDaily = false,
            powerAction = if (turnOn) 1 else 2
        )
        upsertScheduleRule(rule)
    }

    fun updateTempAutoConfig(
        enabled: Boolean,
        smartCurve: Boolean,
        minC: Int,
        maxC: Int,
        autoOffBelowMin: Boolean,
        autoOffThresholdC: Int,
        cityName: String,
        lat: Double,
        lon: Double,
        useGps: Boolean
    ) {
        val cleanMin = minC.coerceIn(16, 35)
        val cleanMax = maxC.coerceIn(cleanMin + 2, 45)
        val cleanOffThresh = autoOffThresholdC.coerceIn(16, 30)
        val updated = _config.value.copy(
            tempAutoEnabled = enabled,
            tempSmartCurve = smartCurve,
            tempMinC = cleanMin,
            tempMaxC = cleanMax,
            tempAutoOffBelowMin = autoOffBelowMin,
            tempAutoOffThresholdC = cleanOffThresh,
            tempCityName = cityName,
            tempLat = lat,
            tempLon = lon,
            tempUseGps = useGps
        )
        prefs.save(updated)
        _config.value = updated
        clearManualTempOverride()
        appendLog(
            if (enabled) {
                val modeDesc = if (smartCurve) "Tự động thông minh (${updated.tempComfortSensitivity.label})"
                else "Tùy chỉnh ${updated.tempRangeRules.size} khoảng nhiệt độ"
                "Bật tự chỉnh gió theo nhiệt độ ($modeDesc)"
            } else {
                "Đã tắt tự chỉnh gió theo nhiệt độ"
            }
        )
        syncForegroundServiceState()
        if (enabled) {
            val curT = _snapshot.value.currentTempC
            val freshWindowMs = if (updated.qingpingMac.isNotBlank()) 10 * 60_000L else 90_000L
            if (curT != null && System.currentTimeMillis() - lastTempCheckMs < freshWindowMs) {
                applyTempReadingToFan(
                    tempC = curT,
                    humidityPct = _snapshot.value.currentHumidityPct,
                    sourceLabel = _snapshot.value.tempSourceLabel,
                    cfg = updated,
                    forceImmediate = true
                )
            } else {
                refreshTemperatureNow(applyToFan = true, forceImmediate = true)
            }
        }
        pushWidgets()
    }

    fun updateLocationFallbackConfig(useGps: Boolean, cityName: String, lat: Double, lon: Double) {
        val updated = _config.value.copy(
            tempUseGps = useGps,
            tempCityName = cityName,
            tempLat = lat,
            tempLon = lon
        )
        prefs.save(updated)
        _config.value = updated
        appendLog("[Vị trí] ${if (useGps) "Ưu tiên GPS · Dự phòng: $cityName" else "Tỉnh/Thành: $cityName"}")
        if (updated.qingpingMac.isBlank()) {
            refreshTemperatureNow(applyToFan = updated.tempAutoEnabled, forceImmediate = false)
        }
        pushWidgets()
    }

    fun upsertTempRangeRule(rule: TempRangeRule) {
        val cur = _config.value
        val resolved = TemperatureService.upsertRangeResolvingConflicts(rule, cur.tempRangeRules)
        val updated = cur.copy(tempRangeRules = resolved)
        prefs.save(updated)
        _config.value = updated
        clearManualTempOverride()
        appendLog("[Nhiệt độ] Đã lưu khoảng ${rule.formatRange()} → ${rule.formatAction()} (${resolved.size} khoảng không trùng)")
        if (updated.tempAutoEnabled && !updated.tempSmartCurve) {
            val curT = _snapshot.value.currentTempC
            if (curT != null) {
                applyTempReadingToFan(curT, _snapshot.value.currentHumidityPct, _snapshot.value.tempSourceLabel, updated, forceImmediate = true)
            }
        }
        pushWidgets()
    }

    fun deleteTempRangeRule(ruleId: String) {
        val cur = _config.value
        val remaining = cur.tempRangeRules.filterNot { it.id == ruleId }
        if (remaining.isEmpty()) return
        val updated = cur.copy(tempRangeRules = remaining)
        prefs.save(updated)
        _config.value = updated
        clearManualTempOverride()
        appendLog("[Nhiệt độ] Đã xóa 1 khoảng nhiệt độ (còn ${remaining.size} khoảng)")
        pushWidgets()
    }

    fun resetTempRangeRulesToDefault() {
        val cur = _config.value
        val updated = cur.copy(tempRangeRules = TempRangeRule.defaultRanges())
        prefs.save(updated)
        _config.value = updated
        clearManualTempOverride()
        appendLog("[Nhiệt độ] Đã khôi phục 5 khoảng nhiệt độ mặc định")
        if (updated.tempAutoEnabled && !updated.tempSmartCurve) {
            val curT = _snapshot.value.currentTempC
            if (curT != null) {
                applyTempReadingToFan(curT, _snapshot.value.currentHumidityPct, _snapshot.value.tempSourceLabel, updated, forceImmediate = true)
            }
        }
        pushWidgets()
    }

    fun setTempComfortSensitivity(sensitivity: TempComfortSensitivity) {
        val cur = _config.value
        val updated = cur.copy(tempComfortSensitivity = sensitivity)
        prefs.save(updated)
        _config.value = updated
        clearManualTempOverride()
        appendLog("[Học thông minh] Khẩu vị gió: ${sensitivity.label}")
        if (updated.tempAutoEnabled && updated.tempSmartCurve) {
            val curT = _snapshot.value.currentTempC
            if (curT != null) {
                applyTempReadingToFan(curT, _snapshot.value.currentHumidityPct, _snapshot.value.tempSourceLabel, updated, forceImmediate = true)
            }
        }
        pushWidgets()
    }

    fun resetSmartTempLearning() {
        smartLearnJob?.cancel()
        val cur = _config.value
        val updated = cur.copy(smartTempSamples = emptyList())
        prefs.save(updated)
        _config.value = updated
        clearManualTempOverride()
        appendLog("[Học thông minh] Đã đặt lại toàn bộ dữ liệu học cá nhân")
        if (updated.tempAutoEnabled && updated.tempSmartCurve) {
            val curT = _snapshot.value.currentTempC
            if (curT != null) {
                applyTempReadingToFan(curT, _snapshot.value.currentHumidityPct, _snapshot.value.tempSourceLabel, updated, forceImmediate = true)
            }
        }
        pushWidgets()
    }

    fun updateQingpingSyncConfig(mode: QingpingSyncMode, intervalMinutes: Int) {
        val cleanInterval = intervalMinutes.coerceIn(1, 240)
        val updated = _config.value.copy(
            qingpingSyncMode = mode,
            qingpingIntervalMinutes = cleanInterval
        )
        prefs.save(updated)
        _config.value = updated
        val desc = when (mode) {
            QingpingSyncMode.AUTO -> "Tự động (3p khi mở / 10p nền)"
            QingpingSyncMode.LIVE -> "Luôn đọc thời gian thực"
            QingpingSyncMode.INTERVAL -> if (cleanInterval >= 60) "Xen kẽ mỗi ${cleanInterval / 60} giờ" else "Xen kẽ mỗi $cleanInterval phút"
        }
        appendLog("[BLE] Tần suất đọc đồng hồ Qingping: $desc")
        syncBackgroundWorkState()
    }

    fun bindQingpingSensor(mac: String, name: String, tempC: Double? = null, humidityPct: Double? = null, batteryPct: Int? = null) {
        val cleanMac = mac.trim().uppercase()
        val cleanName = name.trim().ifBlank { "Qingping Alarm Clock" }
        val updated = _config.value.copy(qingpingMac = cleanMac, qingpingName = cleanName)
        prefs.save(updated)
        _config.value = updated
        if (tempC != null || humidityPct != null) {
            lastTempCheckMs = System.currentTimeMillis()
            _snapshot.update {
                it.copy(
                    currentTempC = tempC ?: it.currentTempC,
                    currentHumidityPct = humidityPct ?: it.currentHumidityPct,
                    sensorBatteryPct = batteryPct ?: it.sensorBatteryPct,
                    tempSourceLabel = cleanName
                )
            }
        }
        appendLog("[BLE] Đã liên kết cảm biến $cleanName ($cleanMac)")
        syncBackgroundWorkState()
        if (tempC == null) {
            refreshTemperatureNow(applyToFan = updated.tempAutoEnabled)
        } else if (updated.tempAutoEnabled && updated.isConfigured) {
            applyTempReadingToFan(tempC, humidityPct, cleanName, updated)
        }
        pushWidgets()
    }

    fun clearQingpingSensor() {
        liveGattJob?.cancel()
        liveGattJob = null
        val updated = _config.value.copy(qingpingMac = "", qingpingName = "")
        prefs.save(updated)
        _config.value = updated
        _snapshot.update { it.copy(currentHumidityPct = null, sensorBatteryPct = null) }
        appendLog("[BLE] Đã hủy liên kết đồng hồ Qingping")
        syncBackgroundWorkState()
        pushWidgets()
    }

    fun refreshTemperatureNow(
        applyToFan: Boolean = _config.value.tempAutoEnabled,
        forceImmediate: Boolean = false
    ) {
        scope.launch {
            val cfg = _config.value

            // 1. Priority: Local Qingping Bluetooth Alarm Clock (CGD1) via direct shared GATT.
            // IMPORTANT: When a Qingping indoor thermometer is paired, NEVER fall back silently to
            // outdoor Open-Meteo weather (outdoor night air can be 8-10°C colder than indoor room
            // temp and would falsely trigger Auto-Off!).
            if (cfg.qingpingMac.isNotBlank()) {
                if (!QingpingBleScanner.hasBlePermissions(appContext) ||
                    !QingpingBleScanner.isBluetoothEnabled(appContext)
                ) {
                    appendLog("[BLE] Bluetooth đang tắt hoặc thiếu quyền — giữ nguyên nhiệt độ phòng gần nhất")
                    return@launch
                }
                var match = QingpingBleScanner.readViaGatt(
                    context = appContext,
                    mac = cfg.qingpingMac,
                    timeoutMs = 5_000L
                )
                // Quick retry once if GATT was momentarily busy with Qingping+ app
                if (match == null || match.tempC == null) {
                    delay(600L)
                    match = QingpingBleScanner.readViaGatt(
                        context = appContext,
                        mac = cfg.qingpingMac,
                        timeoutMs = 5_000L
                    )
                }
                // Only fall back to low-power passive BLE scan if direct GATT returned null AND UI is active
                if ((match == null || match.tempC == null) && uiActive) {
                    val scanResults = QingpingBleScanner.scanSensors(
                        context = appContext,
                        durationMs = 3_000L,
                        targetMac = cfg.qingpingMac
                    )
                    match = scanResults.firstOrNull { it.mac.equals(cfg.qingpingMac, ignoreCase = true) } ?: match
                }
                if (match != null && match.tempC != null) {
                    lastTempCheckMs = System.currentTimeMillis()
                    val label = cfg.qingpingName.ifBlank { match.name }
                    _snapshot.update {
                        it.copy(
                            currentTempC = match.tempC,
                            currentHumidityPct = match.humidityPct ?: it.currentHumidityPct,
                            sensorBatteryPct = match.batteryPct ?: it.sensorBatteryPct,
                            tempSourceLabel = label
                        )
                    }
                    val humStr = match.humidityPct?.let { String.format(Locale.US, " · %.1f%%", it) }.orEmpty()
                    if (applyToFan && cfg.tempAutoEnabled && cfg.isConfigured) {
                        applyTempReadingToFan(match.tempC, match.humidityPct, "$label$humStr", cfg, forceImmediate = forceImmediate)
                    } else {
                        appendLog("[BLE $label] %.1f°C%s".format(Locale.US, match.tempC, humStr))
                    }
                    pushWidgets()
                } else {
                    appendLog("[BLE] Tạm chưa đọc được đồng hồ Qingping — giữ nguyên nhiệt độ phòng gần nhất (không dùng thời tiết ngoài trời)")
                }
                return@launch
            }

            // 2. Fallback: Live local weather via Open-Meteo (only when NO Qingping BLE sensor is linked)
            val reading = TemperatureService.fetchCurrentTemperature(
                context = appContext,
                useGps = cfg.tempUseGps,
                fallbackLat = cfg.tempLat,
                fallbackLon = cfg.tempLon,
                fallbackCity = cfg.tempCityName
            )
            if (reading == null) {
                appendLog("[Nhiệt độ] Không đọc được cảm biến BLE hay thời tiết khu vực")
                return@launch
            }
            lastTempCheckMs = System.currentTimeMillis()
            _snapshot.update {
                it.copy(
                    currentTempC = reading.tempC,
                    tempSourceLabel = reading.sourceLabel
                )
            }
            if (applyToFan && cfg.tempAutoEnabled && cfg.isConfigured) {
                applyTempReadingToFan(reading.tempC, null, reading.sourceLabel, cfg, forceImmediate = forceImmediate)
            } else {
                appendLog("[Nhiệt độ] Hiện tại %.1f°C (${reading.sourceLabel})".format(Locale.US, reading.tempC))
            }
            pushWidgets()
        }
    }

    private fun applyTempReadingToFan(
        tempC: Double,
        humidityPct: Double?,
        sourceLabel: String,
        cfg: SavedDeviceConfig,
        forceImmediate: Boolean = false
    ) {
        val snap = _snapshot.value
        if (!snap.power) {
            // Respect user's manual OFF state: never turn an OFF fan back ON unexpectedly
            return
        }

        val tempFmt = String.format(Locale.US, "%.1f°C", tempC)
        val result = TemperatureService.evaluateTargetFanState(
            tempC = tempC,
            autoOffBelowMin = cfg.tempAutoOffBelowMin,
            smartCurve = cfg.tempSmartCurve,
            autoOffThresholdC = cfg.tempAutoOffThresholdC,
            customRanges = cfg.tempRangeRules,
            sensitivity = cfg.tempComfortSensitivity,
            smartSamples = cfg.smartTempSamples,
            humidityPct = humidityPct,
            currentPower = snap.power,
            currentLevel = snap.fanLevel,
            useHysteresis = !forceImmediate
        )

        // Schedule priority hold: when a timed HH:mm schedule explicitly set a fan level
        // (e.g. 02:00 -> Level 1), NEVER override that speed level back via Auto-Temp!
        if (!forceImmediate && scheduleTempHoldActive && result.shouldBeOn) {
            return
        }

        // Respect recent manual adjustment so Auto-Temp NEVER immediately fights the user
        if (!forceImmediate && manualTempOverrideAtMs > 0L) {
            val overrideAgeMs = System.currentTimeMillis() - manualTempOverrideAtMs
            if (overrideAgeMs < MANUAL_TEMP_HOLD_MS) {
                if (cfg.tempSmartCurve) {
                    val overrideT = manualTempOverrideTempC
                    if (overrideT != null && kotlin.math.abs(tempC - overrideT) < 0.8) {
                        return
                    }
                } else {
                    if (result.matchedRuleId != null && result.matchedRuleId == manualTempOverrideBandId) {
                        return
                    }
                }
            }
        }

        if (result.keepCurrent) {
            return
        }

        if (!result.shouldBeOn) {
            clearManualTempOverride()
            appendLog("[Nhiệt độ $tempFmt] ($sourceLabel) → Tự tắt quạt")
            setPower(false)
        } else if (snap.fanLevel != result.targetLevel) {
            clearManualTempOverride()
            appendLog("[Nhiệt độ $tempFmt] ($sourceLabel) → Tự đặt Cấp ${result.targetLevel}")
            setFanLevelInternal(result.targetLevel, isManual = false)
        } else if (forceImmediate) {
            appendLog("[Nhiệt độ $tempFmt] ($sourceLabel) · Giữ nguyên Cấp ${result.targetLevel}")
        }
    }

    private fun executeScheduleRule(rule: FanScheduleRule) {
        val cfg = _config.value
        val cur = _snapshot.value
        val props = mutableListOf<Triple<Int, Int, Any>>()

        // Determine power target
        var targetPower = cur.power
        var targetLevel = cur.fanLevel
        var targetSwing = cur.horizontalSwing
        var targetMode = cur.mode

        when (rule.powerAction) {
            1 -> {
                targetPower = true
                props += Triple(LumiasProtocol.SIID_FAN, LumiasProtocol.PIID_POWER, true)
            }
            2 -> {
                targetPower = false
                props += Triple(LumiasProtocol.SIID_FAN, LumiasProtocol.PIID_POWER, false)
            }
        }
        // If turning OFF, don't override power back ON with speed/swing
        if (rule.powerAction != 2) {
            if (rule.fanLevel in LumiasProtocol.MIN_LEVEL..LumiasProtocol.MAX_LEVEL) {
                if (!targetPower && rule.powerAction == 0) {
                    targetPower = true
                    props += Triple(LumiasProtocol.SIID_FAN, LumiasProtocol.PIID_POWER, true)
                }
                targetLevel = rule.fanLevel
                props += Triple(LumiasProtocol.SIID_FAN, LumiasProtocol.PIID_FAN_LEVEL, rule.fanLevel)
            }
            when (rule.swingAction) {
                1 -> {
                    targetSwing = true
                    props += Triple(LumiasProtocol.SIID_FAN, LumiasProtocol.PIID_HORIZONTAL_SWING, true)
                }
                2 -> {
                    targetSwing = false
                    props += Triple(LumiasProtocol.SIID_FAN, LumiasProtocol.PIID_HORIZONTAL_SWING, false)
                }
            }
            when (rule.modeAction) {
                1 -> {
                    targetMode = FanMode.BASIC
                    props += Triple(LumiasProtocol.SIID_FAN, LumiasProtocol.PIID_MODE, FanMode.BASIC.code)
                }
                2 -> {
                    targetMode = FanMode.SLEEP
                    props += Triple(LumiasProtocol.SIID_FAN, LumiasProtocol.PIID_MODE, FanMode.SLEEP.code)
                }
            }
        }
        // Handle schedule-driven Temperature Auto ON/OFF action
        var updatedCfgAfterTemp: SavedDeviceConfig? = null
        if (rule.powerAction != 2 && rule.tempAutoAction in 1..2) {
            val wantTempAuto = rule.tempAutoAction == 1
            if (wantTempAuto && !targetPower && rule.powerAction == 0) {
                // If user scheduled "Bật theo nhiệt độ" while fan was OFF, turn fan ON too
                targetPower = true
                props += Triple(LumiasProtocol.SIID_FAN, LumiasProtocol.PIID_POWER, true)
            }
            val newCfg = cfg.copy(tempAutoEnabled = wantTempAuto)
            prefs.save(newCfg)
            _config.value = newCfg
            updatedCfgAfterTemp = newCfg
            if (wantTempAuto) {
                clearManualTempOverride()
                appendLog("[Lịch ${rule.formatTime()}] Tự động BẬT chỉnh gió theo nhiệt độ")
            } else {
                appendLog("[Lịch ${rule.formatTime()}] Tự động TẮT chỉnh gió theo nhiệt độ")
            }
            syncForegroundServiceState()
        }

        if (props.isEmpty()) {
            // Only tempAutoAction changed (fan was already ON): apply current temp immediately if turned ON
            if (updatedCfgAfterTemp?.tempAutoEnabled == true) {
                val curT = _snapshot.value.currentTempC
                if (curT != null) {
                    applyTempReadingToFan(curT, _snapshot.value.currentHumidityPct, _snapshot.value.tempSourceLabel, updatedCfgAfterTemp, forceImmediate = true)
                } else {
                    refreshTemperatureNow(applyToFan = true, forceImmediate = true)
                }
            }
            pushWidgets()
            return
        }

        val nowMs = System.currentTimeMillis()
        lastControlCommandMs = nowMs
        lastScheduleCommandMs = nowMs
        // Never learn scheduled speed changes, and hold Auto-Temp so it doesn't revert the scheduled level
        smartLearnJob?.cancel()
        if (rule.powerAction == 2) {
            scheduleTempHoldActive = false
        } else if (rule.fanLevel in LumiasProtocol.MIN_LEVEL..LumiasProtocol.MAX_LEVEL) {
            scheduleTempHoldActive = true
            if (_config.value.tempAutoEnabled) {
                appendLog("[Lịch ${rule.formatTime()}] Giữ cố định Cấp ${rule.fanLevel} (không học & không để Tự động nhiệt độ đổi lại số)")
            }
        }
        _snapshot.update {
            it.copy(
                power = targetPower,
                fanLevel = targetLevel,
                horizontalSwing = targetSwing,
                mode = targetMode
            )
        }
        pushWidgets()

        val shouldApplyTempAfterProps = updatedCfgAfterTemp?.tempAutoEnabled == true &&
            rule.fanLevel !in LumiasProtocol.MIN_LEVEL..LumiasProtocol.MAX_LEVEL
        val tempCfgToApply = updatedCfgAfterTemp

        scope.launch {
            if (cfg.hasLanConfig && props.size > 1) {
                val batch = org.json.JSONArray().apply {
                    props.forEach { (siid, piid, value) ->
                        put(org.json.JSONObject().apply {
                            put("did", cfg.did)
                            put("siid", siid)
                            put("piid", piid)
                            put("value", value)
                        })
                    }
                }
                val batchOk = ioMutex.withLock {
                    runCatching { lanClient.setProperties(cfg.localIp, cfg.tokenHex, batch) }.getOrDefault(false)
                }
                if (batchOk) {
                    lastControlCommandMs = System.currentTimeMillis()
                    _snapshot.update {
                        it.copy(
                            connectionMode = ConnectionMode.LAN,
                            lastUpdatedMs = System.currentTimeMillis(),
                            lastError = null
                        )
                    }
                    appendLog("[Lịch ${rule.formatTime()}] ${rule.summaryText()} → OK")
                    if (shouldApplyTempAfterProps && tempCfgToApply != null) {
                        val curT = _snapshot.value.currentTempC
                        if (curT != null) {
                            applyTempReadingToFan(curT, _snapshot.value.currentHumidityPct, _snapshot.value.tempSourceLabel, tempCfgToApply, forceImmediate = true)
                        } else {
                            refreshTemperatureNow(applyToFan = true, forceImmediate = true)
                        }
                    }
                    pushWidgetsAsync()
                    return@launch
                }
            }
            // Fallback or single property: send sequentially
            for ((siid, piid, value) in props) {
                sendPropertyInternal(
                    siid = siid,
                    piid = piid,
                    value = value,
                    optimistic = { it },
                    actionLabel = "Lịch ${rule.formatTime()}",
                    alreadyOptimistic = true
                )
            }
            if (shouldApplyTempAfterProps && tempCfgToApply != null) {
                val curT = _snapshot.value.currentTempC
                if (curT != null) {
                    applyTempReadingToFan(curT, _snapshot.value.currentHumidityPct, _snapshot.value.tempSourceLabel, tempCfgToApply, forceImmediate = true)
                } else {
                    refreshTemperatureNow(applyToFan = true, forceImmediate = true)
                }
            }
        }
    }

    fun startCycle(onMinutes: Int, offMinutes: Int) {
        val onM = onMinutes.coerceIn(1, 120)
        val offM = offMinutes.coerceIn(1, 120)
        val updated = _config.value.copy(
            cycleEnabled = true,
            cycleOnMinutes = onM,
            cycleOffMinutes = offM
        )
        prefs.save(updated)
        _config.value = updated
        cycleInOnPhase = true
        cyclePhaseEndMs = System.currentTimeMillis() + onM * 60_000L
        _snapshot.update {
            it.copy(
                cycleActive = true,
                cycleIsOnPhase = true,
                cycleRemainingSec = onM * 60
            )
        }
        appendLog("Bật chế độ theo phiên: chạy ${onM}p, nghỉ ${offM}p")
        syncForegroundServiceState()
        setPower(true)
    }

    fun stopCycle() {
        val updated = _config.value.copy(cycleEnabled = false)
        prefs.save(updated)
        _config.value = updated
        cyclePhaseEndMs = 0L
        _snapshot.update {
            it.copy(
                cycleActive = false,
                cycleRemainingSec = 0
            )
        }
        appendLog("Đã dừng chế độ chạy theo phiên")
        syncForegroundServiceState()
        pushWidgets()
    }

    private fun startTimerTicker() {
        timerJob?.cancel()
        // Restore active cycle if persisted
        val initialCfg = _config.value
        if (initialCfg.cycleEnabled && cyclePhaseEndMs == 0L) {
            cycleInOnPhase = true
            cyclePhaseEndMs = System.currentTimeMillis() + initialCfg.cycleOnMinutes * 60_000L
        }
        timerJob = scope.launch {
            while (isActive) {
                val cfg = _config.value

                // 1. Countdown off-timer
                val endMs = cfg.timerEndEpochMs
                if (endMs > 0L) {
                    val remaining = calcRemainingTimerSec(endMs)
                    if (remaining <= 0) {
                        prefs.updateTimerEndEpochMs(0L)
                        _config.update { it.copy(timerEndEpochMs = 0L) }
                        _snapshot.update { it.copy(timerRemainingSec = 0) }
                        appendLog("Hết đếm ngược → Tự động tắt quạt")
                        setPower(false)
                        syncForegroundServiceState()
                    } else if (_snapshot.value.timerRemainingSec != remaining) {
                        _snapshot.update { it.copy(timerRemainingSec = remaining) }
                        if (remaining % 60 == 0 || remaining <= 10) {
                            pushWidgets()
                        }
                    }
                }

                // 1b. Countdown on-timer
                val onEndMs = cfg.timerOnEndEpochMs
                if (onEndMs > 0L) {
                    val remainingOn = calcRemainingTimerSec(onEndMs)
                    if (remainingOn <= 0) {
                        prefs.updateTimerOnEndEpochMs(0L)
                        _config.update { it.copy(timerOnEndEpochMs = 0L) }
                        _snapshot.update { it.copy(timerOnRemainingSec = 0) }
                        appendLog("Hết đếm ngược → Tự động bật quạt")
                        setPower(true)
                        syncForegroundServiceState()
                    } else if (_snapshot.value.timerOnRemainingSec != remainingOn) {
                        _snapshot.update { it.copy(timerOnRemainingSec = remainingOn) }
                        if (remainingOn % 60 == 0 || remainingOn <= 10) {
                            pushWidgets()
                        }
                    }
                }

                // 2. Multi-rule HH:mm schedules (power, speed level 1..7, swing ON/OFF, mode)
                if (cfg.scheduleRules.any { it.enabled }) {
                    val cal = java.util.Calendar.getInstance()
                    val nowH = cal.get(java.util.Calendar.HOUR_OF_DAY)
                    val nowM = cal.get(java.util.Calendar.MINUTE)
                    val minuteKey = "${cal.get(java.util.Calendar.DAY_OF_YEAR)}-$nowH-$nowM"
                    var rulesChanged = false
                    val updatedRules = cfg.scheduleRules.map { rule ->
                        if (rule.enabled && rule.hour == nowH && rule.minute == nowM &&
                            triggeredRuleMinuteKeys[rule.id] != minuteKey
                        ) {
                            triggeredRuleMinuteKeys[rule.id] = minuteKey
                            appendLog("Đến giờ %02d:%02d → %s".format(nowH, nowM, rule.summaryText()))
                            executeScheduleRule(rule)
                            if (!rule.repeatDaily) {
                                rulesChanged = true
                                rule.copy(enabled = false)
                            } else {
                                rule
                            }
                        } else {
                            rule
                        }
                    }
                    if (rulesChanged) {
                        val cleared = _config.value.copy(scheduleRules = updatedRules)
                        prefs.save(cleared)
                        _config.value = cleared
                        syncForegroundServiceState()
                        pushWidgets()
                    }
                }

                // 2b. Periodic Temperature check respecting QingpingSyncMode (AUTO / LIVE / INTERVAL)
                val wantTempPoll = (cfg.tempAutoEnabled && cfg.isConfigured && (_snapshot.value.power || uiActive)) ||
                    (cfg.qingpingMac.isNotBlank() && uiActive)
                if (wantTempPoll) {
                    if (cfg.qingpingMac.isNotBlank() && cfg.qingpingSyncMode == QingpingSyncMode.LIVE) {
                        if (liveGattJob?.isActive != true) syncQingpingLiveStream()
                    } else {
                        val nowMs = System.currentTimeMillis()
                        val interval = when {
                            cfg.qingpingMac.isNotBlank() && cfg.qingpingSyncMode == QingpingSyncMode.INTERVAL ->
                                cfg.qingpingIntervalMinutes.coerceIn(1, 240) * 60_000L
                            cfg.qingpingMac.isNotBlank() ->
                                if (uiActive) BLE_TEMP_POLL_INTERVAL_MS else 10 * 60_000L
                            else -> TEMP_POLL_INTERVAL_MS
                        }
                        if (nowMs - lastTempCheckMs >= interval) {
                            lastTempCheckMs = nowMs
                            refreshTemperatureNow(applyToFan = cfg.tempAutoEnabled)
                        }
                    }
                }

                // 3. Repeating On/Off session cycle
                if (cfg.cycleEnabled) {
                    if (cyclePhaseEndMs <= 0L) {
                        cycleInOnPhase = true
                        cyclePhaseEndMs = System.currentTimeMillis() + cfg.cycleOnMinutes * 60_000L
                    }
                    val remSec = calcRemainingTimerSec(cyclePhaseEndMs)
                    if (remSec <= 0) {
                        cycleInOnPhase = !cycleInOnPhase
                        val nextMins = if (cycleInOnPhase) cfg.cycleOnMinutes else cfg.cycleOffMinutes
                        cyclePhaseEndMs = System.currentTimeMillis() + nextMins * 60_000L
                        appendLog(
                            if (cycleInOnPhase) "Phiên mới: Tự động BẬT quạt (${nextMins}p)"
                            else "Phiên nghỉ: Tự động TẮT quạt (${nextMins}p)"
                        )
                        setPower(cycleInOnPhase)
                        _snapshot.update {
                            it.copy(
                                cycleActive = true,
                                cycleIsOnPhase = cycleInOnPhase,
                                cycleRemainingSec = nextMins * 60
                            )
                        }
                    } else if (_snapshot.value.cycleRemainingSec != remSec || !_snapshot.value.cycleActive) {
                        _snapshot.update {
                            it.copy(
                                cycleActive = true,
                                cycleIsOnPhase = cycleInOnPhase,
                                cycleRemainingSec = remSec
                            )
                        }
                    }
                } else if (_snapshot.value.cycleActive) {
                    _snapshot.update { it.copy(cycleActive = false, cycleRemainingSec = 0) }
                }

                // Adaptive sleep to prevent unnecessary CPU wakeups in background
                val latestCfg = _config.value
                val hasTimedAuto = latestCfg.timerEndEpochMs > 0L ||
                    latestCfg.timerOnEndEpochMs > 0L ||
                    latestCfg.activeScheduleRules.isNotEmpty() ||
                    latestCfg.cycleEnabled
                val stillNeed = hasTimedAuto ||
                    (latestCfg.tempAutoEnabled && (_snapshot.value.power || uiActive)) ||
                    (uiActive && latestCfg.qingpingMac.isNotBlank())
                if (!stillNeed) {
                    break
                }
                val hasCountdownOrCycle = latestCfg.timerEndEpochMs > 0L ||
                    latestCfg.timerOnEndEpochMs > 0L ||
                    latestCfg.cycleEnabled
                val sleepMs = when {
                    uiActive && hasCountdownOrCycle -> 1_000L
                    hasCountdownOrCycle -> {
                        val minRem = listOfNotNull(
                            if (latestCfg.timerEndEpochMs > 0L) calcRemainingTimerSec(latestCfg.timerEndEpochMs) else null,
                            if (latestCfg.timerOnEndEpochMs > 0L) calcRemainingTimerSec(latestCfg.timerOnEndEpochMs) else null,
                            if (latestCfg.cycleEnabled && cyclePhaseEndMs > 0L) calcRemainingTimerSec(cyclePhaseEndMs) else null
                        ).minOrNull() ?: 60
                        if (minRem <= 15) 1_000L else 10_000L
                    }
                    else -> 15_000L // Only HH:mm schedule or periodic temp check -> wake every 15s (4x/min instead of 60x/min!)
                }
                delay(sleepMs)
            }
            timerJob = null
        }
    }

    private fun sendControl(
        optimistic: (FanSnapshot) -> FanSnapshot,
        siid: Int,
        piid: Int,
        value: Any,
        actionLabel: String
    ) {
        // Apply optimistic update immediately on caller thread (0ms UI latency)
        // Launch UDP packet FIRST before scheduling async widget update
        lastControlCommandMs = System.currentTimeMillis()
        val previous = _snapshot.value
        _snapshot.update(optimistic)
        scope.launch {
            sendPropertyInternal(siid, piid, value, optimistic, actionLabel, alreadyOptimistic = true, rollbackSnapshot = previous)
        }
        pushWidgetsAsync()
    }

    private suspend fun sendPropertyInternal(
        siid: Int,
        piid: Int,
        value: Any,
        optimistic: (FanSnapshot) -> FanSnapshot,
        actionLabel: String,
        alreadyOptimistic: Boolean = false,
        rollbackSnapshot: FanSnapshot? = null
    ) {
        val cfg = _config.value
        if (!cfg.isConfigured) {
            _snapshot.update { it.copy(lastError = "Chưa kết nối quạt. Vào Cài đặt để đăng nhập QR Xiaomi.") }
            appendLog("Bỏ qua '$actionLabel': chưa có cấu hình thiết bị")
            return
        }

        val previous = rollbackSnapshot ?: _snapshot.value
        if (!alreadyOptimistic) {
            lastControlCommandMs = System.currentTimeMillis()
            _snapshot.update(optimistic)
            pushWidgets()
        }

        val tStart = System.currentTimeMillis()
        ioMutex.withLock {
            var lanError: String? = null
            var lanAckTimeout = false
            if (cfg.hasLanConfig) {
                try {
                    val ok = lanClient.setProperty(cfg.localIp, cfg.tokenHex, cfg.did, siid, piid, value)
                    if (ok) {
                        val rtt = System.currentTimeMillis() - tStart
                        lastControlCommandMs = System.currentTimeMillis()
                        _snapshot.update {
                            it.copy(
                                connectionMode = ConnectionMode.LAN,
                                lastUpdatedMs = System.currentTimeMillis(),
                                lastError = null
                            )
                        }
                        appendLog("[LAN] $actionLabel → OK (${rtt}ms)")
                        pushWidgetsAsync()
                        return
                    }
                } catch (e: java.net.SocketTimeoutException) {
                    lanError = "Quạt không phản hồi trên Wi-Fi LAN (hết thời gian chờ)"
                    lanAckTimeout = true
                } catch (e: Exception) {
                    lanError = friendlyError(e)
                    lanClient.invalidateHandshake()
                }
            }

            // If we were already connected over LAN and only missed the UDP ACK,
            // do NOT double-send via Cloud (the fan likely already executed & beeped once).
            if (lanAckTimeout && previous.connectionMode == ConnectionMode.LAN) {
                lastControlCommandMs = System.currentTimeMillis()
                appendLog("[LAN] $actionLabel → Đã gửi (chờ đồng bộ)")
                return
            }

            if (cfg.hasCloudConfig) {
                try {
                    val ok = cloudClient.setProperty(cfg.server, cfg.did, siid, piid, value)
                    if (ok) {
                        val rtt = System.currentTimeMillis() - tStart
                        lastControlCommandMs = System.currentTimeMillis()
                        _snapshot.update {
                            it.copy(
                                connectionMode = ConnectionMode.CLOUD,
                                lastUpdatedMs = System.currentTimeMillis(),
                                lastError = null
                            )
                        }
                        appendLog("[Cloud ${cfg.server.uppercase()}] $actionLabel → OK (${rtt}ms)")
                        pushWidgetsAsync()
                        return
                    }
                } catch (e: Exception) {
                    val msg = "Lỗi gửi lệnh: ${e.message ?: lanError ?: "Không rõ"}"
                    _snapshot.value = previous.copy(lastError = msg)
                    appendLog("[Lỗi] $actionLabel: $msg")
                    pushWidgets()
                    return
                }
            }

            val msg = lanError ?: "Không gửi được lệnh đến quạt"
            _snapshot.value = previous.copy(
                connectionMode = ConnectionMode.DISCONNECTED,
                lastError = msg
            )
            appendLog("[Lỗi] $actionLabel: $msg")
            pushWidgets()
        }
    }

    private suspend fun pollOnceInternal(cfg: SavedDeviceConfig) {
        // Never overwrite fresh user commands with stale poll data within 2.5s grace window
        if (System.currentTimeMillis() - lastControlCommandMs < CONTROL_POLL_GRACE_MS) {
            return
        }
        val pollStartMs = System.currentTimeMillis()
        ioMutex.withLock {
            if (lastControlCommandMs > pollStartMs ||
                System.currentTimeMillis() - lastControlCommandMs < CONTROL_POLL_GRACE_MS
            ) {
                return
            }
            if (_snapshot.value.connectionMode == ConnectionMode.DISCONNECTED) {
                _snapshot.update { it.copy(connectionMode = ConnectionMode.CONNECTING) }
            }

            var lanErr: String? = null
            if (cfg.hasLanConfig) {
                try {
                    val arr = lanClient.getProperties(cfg.localIp, cfg.tokenHex, cfg.did)
                    consecutiveLanFailures = 0
                    if (lastControlCommandMs > pollStartMs) return
                    val updated = LumiasProtocol.applyPropertyResults(_snapshot.value, arr).copy(
                        connectionMode = ConnectionMode.LAN,
                        deviceName = cfg.deviceName,
                        deviceIp = cfg.localIp,
                        timerRemainingSec = calcRemainingTimerSec(cfg.timerEndEpochMs),
                        timerOnRemainingSec = calcRemainingTimerSec(cfg.timerOnEndEpochMs)
                    )
                    val prevSnap = _snapshot.value
                    val powerChanged = updated.power != prevSnap.power
                    val levelChanged = updated.fanLevel != prevSnap.fanLevel
                    val changed = powerChanged ||
                        levelChanged ||
                        updated.mode != prevSnap.mode ||
                        updated.horizontalSwing != prevSnap.horizontalSwing ||
                        updated.connectionMode != prevSnap.connectionMode
                    _snapshot.value = updated
                    if (changed) {
                        appendLog("[LAN] Đồng bộ: ${if (updated.power) "BẬT Cấp ${updated.fanLevel}" else "TẮT"} · ${updated.mode.shortLabel}")
                    }
                    // Detect manual adjustment via physical fan button / IR remote -> learn from it!
                    // Exclude recent schedule commands so scheduled level changes are NEVER learned.
                    val nowPollMs = System.currentTimeMillis()
                    if (levelChanged && updated.power && prevSnap.power &&
                        nowPollMs - lastControlCommandMs > 8_000L &&
                        nowPollMs - lastScheduleCommandMs > 15_000L
                    ) {
                        onManualFanLevelChanged(updated.fanLevel, fromRemote = true)
                    }
                    if (powerChanged && !updated.power) {
                        scheduleTempHoldActive = false
                    }
                    if (powerChanged) syncBackgroundWorkState()
                    pushWidgets()
                    return
                } catch (e: Exception) {
                    lanErr = friendlyError(e)
                    lanClient.invalidateHandshake()
                    consecutiveLanFailures++
                    // Auto-rediscover fan IP on LAN if router reassigned a new IP
                    if (consecutiveLanFailures >= 2 && cfg.did.isNotBlank()) {
                        val discoveredIp = MiioLanDiscovery.findDeviceIpByDid(cfg.did, 2500L)
                        if (!discoveredIp.isNullOrBlank() && discoveredIp != cfg.localIp) {
                            consecutiveLanFailures = 0
                            val syncedFans = cfg.fans.map { f ->
                                if (f.did == cfg.did) f.copy(localIp = discoveredIp) else f
                            }
                            val newCfg = cfg.copy(localIp = discoveredIp, fans = syncedFans)
                            prefs.save(newCfg)
                            _config.value = newCfg
                            _snapshot.update { it.copy(deviceIp = discoveredIp) }
                            appendLog("[LAN] Tự động cập nhật IP mới của quạt: $discoveredIp")
                            return
                        }
                    }
                }
            }

            if (cfg.hasCloudConfig) {
                try {
                    val arr = cloudClient.getProperties(cfg.server, cfg.did)
                    if (lastControlCommandMs > pollStartMs) return
                    val updated = LumiasProtocol.applyPropertyResults(_snapshot.value, arr).copy(
                        connectionMode = ConnectionMode.CLOUD,
                        deviceName = cfg.deviceName,
                        deviceIp = cfg.localIp,
                        timerRemainingSec = calcRemainingTimerSec(cfg.timerEndEpochMs),
                        timerOnRemainingSec = calcRemainingTimerSec(cfg.timerOnEndEpochMs)
                    )
                    val powerChanged = updated.power != _snapshot.value.power
                    val changed = powerChanged ||
                        updated.fanLevel != _snapshot.value.fanLevel ||
                        updated.mode != _snapshot.value.mode ||
                        updated.horizontalSwing != _snapshot.value.horizontalSwing ||
                        updated.connectionMode != _snapshot.value.connectionMode
                    _snapshot.value = updated
                    if (changed) {
                        appendLog("[Cloud ${cfg.server.uppercase()}] Đồng bộ: ${if (updated.power) "BẬT Cấp ${updated.fanLevel}" else "TẮT"}")
                    }
                    if (powerChanged) syncBackgroundWorkState()
                    pushWidgets()
                    return
                } catch (e: Exception) {
                    val err = friendlyError(e)
                    _snapshot.update {
                        it.copy(
                            connectionMode = ConnectionMode.DISCONNECTED,
                            lastError = err
                        )
                    }
                    appendLog("[Mất kết nối] $err")
                    pushWidgets()
                    return
                }
            }

            _snapshot.update {
                it.copy(
                    connectionMode = ConnectionMode.DISCONNECTED,
                    lastError = lanErr ?: "Không tìm thấy quạt trên mạng LAN"
                )
            }
            pushWidgets()
        }
    }

    fun appendLog(message: String) {
        val ts = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        val line = "[$ts] $message"
        _logs.update { current ->
            (listOf(line) + current).take(120)
        }
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }

    private fun pushWidgets() {
        pushWidgetsAsync()
    }

    private fun pushWidgetsAsync() {
        val snap = _snapshot.value
        scope.launch(Dispatchers.Default) {
            runCatching { LumiasWidgetHub.updateAll(appContext, snap) }
        }
    }

    private fun friendlyError(e: Exception): String {
        val raw = e.message.orEmpty().lowercase()
        return when {
            e is java.net.SocketTimeoutException || raw.contains("timed out") || raw.contains("timeout") ->
                "Quạt không phản hồi (hết thời gian chờ)"
            e is java.net.NoRouteToHostException || e is java.net.ConnectException || raw.contains("unreachable") ->
                "Không tìm thấy đường mạng tới quạt (kiểm tra Wi-Fi nhà)"
            e is java.net.UnknownHostException ->
                "Không có kết nối mạng"
            raw.isBlank() -> "Mất kết nối tới quạt"
            else -> e.message!!
        }
    }

    private fun calcRemainingTimerSec(endEpochMs: Long): Int {
        if (endEpochMs <= 0L) return 0
        val diff = ((endEpochMs - System.currentTimeMillis()) / 1000L).toInt()
        return diff.coerceAtLeast(0)
    }

    companion object {
        private const val CONTROL_POLL_GRACE_MS = 2_500L
        private const val BLE_TEMP_POLL_INTERVAL_MS = 3 * 60_000L
        private const val TEMP_POLL_INTERVAL_MS = 15 * 60_000L
        private const val MANUAL_TEMP_HOLD_MS = 45 * 60_000L
    }
}
