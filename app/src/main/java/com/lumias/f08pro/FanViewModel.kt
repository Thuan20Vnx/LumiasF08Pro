package com.lumias.f08pro

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lumias.f08pro.cloud.XiaomiCloudClient
import com.lumias.f08pro.cloud.XiaomiDeviceCredential
import com.lumias.f08pro.cloud.XiaomiLoginResult
import com.lumias.f08pro.data.AppThemeMode
import com.lumias.f08pro.data.BackgroundPreset
import com.lumias.f08pro.data.FanProfile
import com.lumias.f08pro.data.FanScheduleRule
import com.lumias.f08pro.data.KeepAliveMode
import com.lumias.f08pro.data.QingpingSyncMode
import com.lumias.f08pro.data.SavedDeviceConfig
import com.lumias.f08pro.data.TempComfortSensitivity
import com.lumias.f08pro.data.TempRangeRule
import com.lumias.f08pro.data.WindControlStyle
import com.lumias.f08pro.network.OtaInstallResult
import com.lumias.f08pro.network.OtaReleaseInfo
import com.lumias.f08pro.network.OtaUpdateManager
import com.lumias.f08pro.protocol.FanMode
import java.io.File
import com.lumias.f08pro.service.LumiasForegroundService
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class QrLoginUiState(
    val isLoading: Boolean = false,
    val qrBitmap: Bitmap? = null,
    val loginUrl: String? = null,
    val statusText: String = "",
    val error: String? = null,
    val server: String = "sg",
    val loginResult: XiaomiLoginResult? = null
)

data class OtaUiState(
    val isChecking: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadPercent: Int = 0,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val release: OtaReleaseInfo? = null,
    val downloadedApkFile: File? = null,
    val statusMessage: String? = null,
    val error: String? = null
)

class FanViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as LumiasApplication
    val fanManager = app.fanManager

    val snapshot = fanManager.snapshot
    val config = fanManager.config
    val logs = fanManager.logs

    private val _qrState = MutableStateFlow(QrLoginUiState(server = config.value.server))
    val qrState: StateFlow<QrLoginUiState> = _qrState.asStateFlow()

    private val _otaState = MutableStateFlow(OtaUiState())
    val otaState: StateFlow<OtaUiState> = _otaState.asStateFlow()

    private var qrJob: Job? = null
    private var otaJob: Job? = null
    private var autoOtaCheckedOnce = false

    fun setUiActive(active: Boolean) {
        fanManager.setUiActive(active)
    }

    fun startForegroundKeepAliveIfEnabled() {
        fanManager.syncForegroundServiceState()
    }

    fun setKeepAlive247(enabled: Boolean) {
        app.devicePrefs.updateKeepAlive(enabled)
        val updated = config.value.copy(keepAlive247 = enabled)
        fanManager.applyConfig(updated)
    }

    fun setKeepAliveMode(mode: KeepAliveMode) {
        app.devicePrefs.updateKeepAliveMode(mode)
        val updated = config.value.copy(keepAliveMode = mode)
        fanManager.applyConfig(updated)
    }

    fun setThemeMode(mode: AppThemeMode) {
        app.devicePrefs.updateThemeMode(mode)
        val updated = config.value.copy(themeMode = mode)
        fanManager.applyConfig(updated)
    }

    fun setBackgroundPreset(preset: BackgroundPreset) {
        app.devicePrefs.updateBackgroundPreset(preset)
        val updated = config.value.copy(backgroundPreset = preset)
        fanManager.applyConfig(updated)
    }

    fun setCloudEnabled(enabled: Boolean) {
        app.devicePrefs.updateCloudEnabled(enabled)
        val updated = config.value.copy(cloudEnabled = enabled)
        fanManager.applyConfig(updated)
    }

    fun togglePower() = fanManager.togglePower()
    fun setPower(on: Boolean) = fanManager.setPower(on)
    fun setFanLevel(level: Int) = fanManager.setFanLevel(level)
    fun stepFanLevel(delta: Int) = fanManager.stepFanLevel(delta)
    fun setMode(mode: FanMode) = fanManager.setMode(mode)
    fun setHorizontalSwing(enabled: Boolean) = fanManager.setHorizontalSwing(enabled)
    fun setIndicatorLight(enabled: Boolean) = fanManager.setIndicatorLight(enabled)
    fun setTimerMinutes(minutes: Int) = fanManager.setTimerMinutes(minutes)
    fun cancelTimer() = fanManager.cancelTimer()
    fun setTimerOnMinutes(minutes: Int) = fanManager.setTimerOnMinutes(minutes)
    fun cancelTimerOn() = fanManager.cancelTimerOn()
    fun setClockSchedule(enabled: Boolean, hour: Int, minute: Int, turnOn: Boolean) =
        fanManager.setClockSchedule(enabled, hour, minute, turnOn)
    fun upsertScheduleRule(rule: FanScheduleRule) = fanManager.upsertScheduleRule(rule)
    fun toggleScheduleRule(ruleId: String, enabled: Boolean) = fanManager.toggleScheduleRule(ruleId, enabled)
    fun deleteScheduleRule(ruleId: String) = fanManager.deleteScheduleRule(ruleId)
    fun startCycle(onMinutes: Int, offMinutes: Int) = fanManager.startCycle(onMinutes, offMinutes)
    fun stopCycle() = fanManager.stopCycle()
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
    ) = fanManager.updateTempAutoConfig(
        enabled, smartCurve, minC, maxC, autoOffBelowMin, autoOffThresholdC, cityName, lat, lon, useGps
    )
    fun updateLocationFallbackConfig(useGps: Boolean, cityName: String, lat: Double, lon: Double) =
        fanManager.updateLocationFallbackConfig(useGps, cityName, lat, lon)
    fun updateQingpingSyncConfig(mode: QingpingSyncMode, intervalMinutes: Int) =
        fanManager.updateQingpingSyncConfig(mode, intervalMinutes)
    fun refreshTemperatureNow() = fanManager.refreshTemperatureNow(forceImmediate = true)
    fun upsertTempRangeRule(rule: TempRangeRule) = fanManager.upsertTempRangeRule(rule)
    fun deleteTempRangeRule(ruleId: String) = fanManager.deleteTempRangeRule(ruleId)
    fun resetTempRangeRulesToDefault() = fanManager.resetTempRangeRulesToDefault()
    fun setTempComfortSensitivity(sensitivity: TempComfortSensitivity) =
        fanManager.setTempComfortSensitivity(sensitivity)
    fun resetSmartTempLearning() = fanManager.resetSmartTempLearning()
    fun bindQingpingSensor(mac: String, name: String, tempC: Double? = null, humidityPct: Double? = null, batteryPct: Int? = null) =
        fanManager.bindQingpingSensor(mac, name, tempC, humidityPct, batteryPct)
    fun clearQingpingSensor() = fanManager.clearQingpingSensor()
    fun switchActiveFan(did: String) = fanManager.switchActiveFan(did)
    fun renameFan(did: String, newName: String) = fanManager.renameFan(did, newName)
    fun removeFan(did: String) = fanManager.removeFan(did)
    fun setWindControlStyle(style: WindControlStyle) {
        app.devicePrefs.updateWindStyle(style)
        val updated = config.value.copy(windControlStyle = style)
        fanManager.applyConfig(updated)
    }
    fun refreshNow() = fanManager.requestPollNow()
    fun clearLogs() = fanManager.clearLogs()

    fun saveOtaConfig(source: String, autoCheck: Boolean) {
        val updated = config.value.copy(
            otaUpdateSource = source.trim(),
            otaAutoCheck = autoCheck
        )
        fanManager.applyConfig(updated)
    }

    fun checkOtaUpdateOnLaunchIfEnabled() {
        if (autoOtaCheckedOnce) return
        val cfg = config.value
        if (!cfg.otaAutoCheck || cfg.otaUpdateSource.isBlank()) return
        autoOtaCheckedOnce = true
        checkForOtaUpdate(silent = true)
    }

    fun checkForOtaUpdate(sourceOverride: String? = null, silent: Boolean = false) {
        val src = (sourceOverride ?: config.value.otaUpdateSource).trim()
        if (src.isBlank()) {
            if (!silent) {
                _otaState.value = _otaState.value.copy(
                    error = "Hãy nhập GitHub repo (vd: tenban/lumias-f08pro) hoặc link update.json trước."
                )
            }
            return
        }
        if (sourceOverride != null && src != config.value.otaUpdateSource) {
            saveOtaConfig(src, config.value.otaAutoCheck)
        }
        otaJob?.cancel()
        _otaState.value = _otaState.value.copy(
            isChecking = true,
            error = null,
            statusMessage = if (silent) null else "Đang kiểm tra bản cập nhật mới…"
        )
        otaJob = viewModelScope.launch {
            try {
                val info = OtaUpdateManager.checkForUpdate(app, src)
                _otaState.value = _otaState.value.copy(
                    isChecking = false,
                    release = info,
                    downloadedApkFile = null,
                    statusMessage = if (info.isNewer) {
                        "Có bản cập nhật mới: v${info.versionName}"
                    } else {
                        "Bạn đang dùng phiên bản mới nhất (v${OtaUpdateManager.getCurrentVersion(app).versionName})"
                    },
                    error = null
                )
            } catch (e: Exception) {
                _otaState.value = _otaState.value.copy(
                    isChecking = false,
                    statusMessage = null,
                    error = if (silent) null else (e.message ?: "Không thể kiểm tra cập nhật")
                )
            }
        }
    }

    fun downloadAndInstallOta() {
        val rel = _otaState.value.release ?: return
        val existingFile = _otaState.value.downloadedApkFile
        if (existingFile != null && existingFile.exists()) {
            triggerOtaInstall(existingFile)
            return
        }
        otaJob?.cancel()
        _otaState.value = _otaState.value.copy(
            isDownloading = true,
            downloadPercent = 0,
            downloadedBytes = 0L,
            totalBytes = rel.apkSizeBytes,
            error = null,
            statusMessage = "Đang tải Lumias F08 Pro v${rel.versionName}…"
        )
        otaJob = viewModelScope.launch {
            try {
                val apkFile = OtaUpdateManager.downloadApk(app, rel.apkUrl) { dl, total, pct ->
                    _otaState.value = _otaState.value.copy(
                        isDownloading = true,
                        downloadPercent = pct.coerceIn(0, 100),
                        downloadedBytes = dl,
                        totalBytes = if (total > 0) total else rel.apkSizeBytes
                    )
                }
                _otaState.value = _otaState.value.copy(
                    isDownloading = false,
                    downloadPercent = 100,
                    downloadedApkFile = apkFile,
                    statusMessage = "Tải xong! Đang mở trình cài đặt…"
                )
                triggerOtaInstall(apkFile)
            } catch (e: Exception) {
                _otaState.value = _otaState.value.copy(
                    isDownloading = false,
                    error = e.message ?: "Tải bản cập nhật thất bại"
                )
            }
        }
    }

    fun triggerOtaInstall(file: File? = _otaState.value.downloadedApkFile) {
        if (file == null) return
        when (OtaUpdateManager.installApk(app, file)) {
            OtaInstallResult.LAUNCHED -> {
                _otaState.value = _otaState.value.copy(
                    statusMessage = "Đã mở trình cài đặt — xác nhận Cập nhật để hoàn tất (giữ nguyên dữ liệu).",
                    error = null
                )
            }
            OtaInstallResult.NEED_INSTALL_PERMISSION -> {
                _otaState.value = _otaState.value.copy(
                    statusMessage = "Hãy bật quyền 'Cho phép từ nguồn này' rồi quay lại bấm Cài đặt ngay.",
                    error = null
                )
            }
            OtaInstallResult.FILE_MISSING -> {
                _otaState.value = _otaState.value.copy(
                    downloadedApkFile = null,
                    error = "Không tìm thấy tệp APK đã tải, hãy tải lại."
                )
            }
        }
    }

    fun saveManualConfig(did: String, localIp: String, tokenHex: String, server: String, deviceName: String = "Lumias F08 Pro") {
        val cleanDid = did.trim()
        val profile = FanProfile(
            did = cleanDid,
            tokenHex = tokenHex.trim().lowercase(),
            localIp = localIp.trim(),
            deviceName = deviceName.trim().ifBlank { "Lumias F08 Pro" },
            model = "nwt.fan.zlhw",
            server = server.trim().lowercase().ifBlank { "sg" }
        )
        fanManager.addOrUpdateFan(profile, setActive = true)
    }

    fun clearConfig() {
        LumiasForegroundService.stop(app)
        fanManager.clearConfig()
    }

    fun logoutMiAccount() {
        val cur = config.value
        val updated = cur.copy(
            userId = "",
            ssecurity = "",
            serviceToken = "",
            cloudEnabled = false
        )
        fanManager.applyConfig(updated)
    }

    fun selectQrServer(server: String) {
        if (_qrState.value.server == server && _qrState.value.qrBitmap != null) return
        startQrLogin(server)
    }

    fun startQrLogin(server: String = _qrState.value.server) {
        qrJob?.cancel()
        _qrState.value = QrLoginUiState(
            isLoading = true,
            statusText = "Đang tạo mã QR Xiaomi (${if (server == "sg") "Việt Nam / SG" else "Trung Quốc / CN"})…",
            server = server
        )
        qrJob = viewModelScope.launch {
            try {
                val client = XiaomiCloudClient()
                val session = client.startQrLogin()
                _qrState.value = _qrState.value.copy(
                    isLoading = false,
                    qrBitmap = session.qrBitmap,
                    loginUrl = session.loginUrl,
                    statusText = "Mở app Mi Home → Quét mã QR bên trên hoặc bấm mở trực tiếp trên máy này"
                )

                val result = client.awaitQrAndFetchDevices(
                    longPollingUrl = session.longPollingUrl,
                    timeoutSec = session.timeoutSec,
                    server = server
                )
                // Persist Mi account session immediately so "Add New Device" can fetch bind_key even if device list is empty
                val updatedWithSession = config.value.copy(
                    userId = result.userId,
                    ssecurity = result.ssecurity,
                    serviceToken = result.serviceToken,
                    server = result.server
                )
                fanManager.applyConfig(updatedWithSession)
                _qrState.value = _qrState.value.copy(
                    isLoading = false,
                    loginResult = result,
                    statusText = "Tìm thấy ${result.devices.size} thiết bị trên máy chủ ${server.uppercase()}"
                )
            } catch (e: Exception) {
                _qrState.value = _qrState.value.copy(
                    isLoading = false,
                    error = e.message ?: "Đăng nhập QR thất bại"
                )
            }
        }
    }

    fun bindDeviceFromProvisioning(device: XiaomiDeviceCredential) {
        val profile = FanProfile(
            did = device.did,
            tokenHex = device.tokenHex,
            localIp = device.localIp,
            deviceName = device.name.ifBlank { "Lumias F08 Pro" },
            model = device.model.ifBlank { "nwt.fan.zlhw" },
            server = config.value.server
        )
        fanManager.addOrUpdateFan(profile, setActive = true)
    }

    fun selectDeviceFromQr(device: XiaomiDeviceCredential) {
        val result = _qrState.value.loginResult ?: return
        // First persist Mi session credentials
        val withSession = config.value.copy(
            server = result.server,
            userId = result.userId,
            ssecurity = result.ssecurity,
            serviceToken = result.serviceToken
        )
        fanManager.applyConfig(withSession)
        // Then add or update this fan in multi-fan list and activate it
        val profile = FanProfile(
            did = device.did,
            tokenHex = device.tokenHex,
            localIp = device.localIp,
            deviceName = device.name.ifBlank { "Lumias F08 Pro" },
            model = device.model.ifBlank { "nwt.fan.zlhw" },
            server = result.server
        )
        fanManager.addOrUpdateFan(profile, setActive = true)
        resetQrState()
    }

    fun resetQrState() {
        qrJob?.cancel()
        _qrState.value = QrLoginUiState(server = config.value.server)
    }

    override fun onCleared() {
        qrJob?.cancel()
        otaJob?.cancel()
        super.onCleared()
    }
}
