package com.lumias.f08pro.ui.screens

import android.Manifest
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeviceThermostat
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SyncAlt
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumias.f08pro.data.FanScheduleRule
import com.lumias.f08pro.data.QingpingSyncMode
import com.lumias.f08pro.data.SavedDeviceConfig
import com.lumias.f08pro.data.TempComfortSensitivity
import com.lumias.f08pro.data.TempRangeRule
import com.lumias.f08pro.network.QingpingBleScanner
import com.lumias.f08pro.network.QingpingReading
import com.lumias.f08pro.network.TemperatureService
import com.lumias.f08pro.protocol.FanMode
import com.lumias.f08pro.protocol.FanSnapshot
import com.lumias.f08pro.ui.components.AppleSwitch
import com.lumias.f08pro.ui.components.GlassCard
import com.lumias.f08pro.ui.components.GlassPillBadge
import com.lumias.f08pro.ui.components.StickyFadeHeaderScaffold
import com.lumias.f08pro.ui.theme.LocalLumiasPalette
import com.lumias.f08pro.ui.theme.LumiasColors
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ModesTimerScreen(
    snapshot: FanSnapshot,
    config: SavedDeviceConfig,
    onSelectMode: (FanMode) -> Unit,
    onToggleSwing: (Boolean) -> Unit,
    onToggleLed: (Boolean) -> Unit,
    onSetTimerMinutes: (Int) -> Unit,
    onCancelTimer: () -> Unit,
    onSetTimerOnMinutes: (Int) -> Unit,
    onCancelTimerOn: () -> Unit,
    onUpsertScheduleRule: (FanScheduleRule) -> Unit,
    onToggleScheduleRule: (ruleId: String, enabled: Boolean) -> Unit,
    onDeleteScheduleRule: (ruleId: String) -> Unit,
    onStartCycle: (onMinutes: Int, offMinutes: Int) -> Unit,
    onStopCycle: () -> Unit,
    onUpdateTempAuto: (
        enabled: Boolean,
        smartCurve: Boolean,
        minC: Int,
        maxC: Int,
        autoOffBelowMin: Boolean,
        cityName: String,
        lat: Double,
        lon: Double,
        useGps: Boolean
    ) -> Unit,
    onUpsertTempRange: (TempRangeRule) -> Unit,
    onDeleteTempRange: (ruleId: String) -> Unit,
    onResetTempRanges: () -> Unit,
    onSelectComfortSensitivity: (TempComfortSensitivity) -> Unit,
    onResetSmartLearning: () -> Unit,
    onUpdateQingpingSync: (mode: QingpingSyncMode, intervalMinutes: Int) -> Unit,
    onRefreshTemp: () -> Unit,
    onBindQingping: (mac: String, name: String, tempC: Double?, humidityPct: Double?, batteryPct: Int?) -> Unit,
    onClearQingping: () -> Unit,
    onEnableKeepAlive: () -> Unit
) {
    val p = LocalLumiasPalette.current
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    fun haptic() = view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

    var bleScanning by remember { mutableStateOf(false) }
    var bleFoundList by remember { mutableStateOf<List<QingpingReading>>(emptyList()) }
    var bleStatusMsg by remember { mutableStateOf<String?>(null) }

    fun launchQingpingScan() {
        if (!QingpingBleScanner.isBluetoothEnabled(context)) {
            bleStatusMsg = "Hãy bật Bluetooth trên điện thoại trước khi quét đồng hồ Qingping."
            return
        }
        bleScanning = true
        bleStatusMsg = "Đang quét sóng BLE từ đồng hồ Qingping (7 giây)…"
        bleFoundList = emptyList()
        scope.launch {
            val found = QingpingBleScanner.scanSensors(
                context = context,
                durationMs = 7_500L,
                onLiveUpdate = { list -> bleFoundList = list }
            )
            bleFoundList = found
            bleScanning = false
            bleStatusMsg = if (found.isEmpty()) {
                "Chưa thấy đồng hồ Qingping gần đây. Đảm bảo đồng hồ ở gần điện thoại (< 8m)."
            } else {
                "Tìm thấy ${found.size} cảm biến BLE — chạm vào để liên kết."
            }
        }
    }

    val blePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        if (granted.values.all { it }) {
            launchQingpingScan()
        } else {
            bleStatusMsg = "Cần cấp quyền Thiết bị ở gần (Bluetooth) để đọc nhiệt độ/độ ẩm từ đồng hồ Qingping."
        }
    }

    fun requestAndScanQingping() {
        if (QingpingBleScanner.hasBlePermissions(context)) {
            launchQingpingScan()
        } else {
            val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
            } else {
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
            }
            blePermissionLauncher.launch(perms)
        }
    }

    var customMinutes by remember { mutableFloatStateOf(60f) }
    var countdownModeIsOn by remember { mutableStateOf(false) } // false = Tự tắt, true = Tự bật
    var selectedAutoTab by remember { mutableIntStateOf(0) } // 0=Đếm ngược, 1=Hẹn giờ, 2=Phiên, 3=Nhiệt độ
    var cycleOnMins by remember(config.cycleOnMinutes) { mutableIntStateOf(config.cycleOnMinutes) }
    var cycleOffMins by remember(config.cycleOffMinutes) { mutableIntStateOf(config.cycleOffMinutes) }

    // Schedule rule editor bottom sheet state
    var editingRule by remember { mutableStateOf<FanScheduleRule?>(null) }
    // Custom temperature range editor bottom sheet state
    var editingTempRange by remember { mutableStateOf<TempRangeRule?>(null) }
    var showResetSmartLearnConfirm by remember { mutableStateOf(false) }
    var showResetTempRangesConfirm by remember { mutableStateOf(false) }

    // Temp auto local state
    var tempSmartCurve by remember(config.tempSmartCurve) { mutableStateOf(config.tempSmartCurve) }
    var tempMin by remember(config.tempMinC) { mutableIntStateOf(config.tempMinC) }
    var tempMax by remember(config.tempMaxC) { mutableIntStateOf(config.tempMaxC) }
    var tempAutoOff by remember(config.tempAutoOffBelowMin) { mutableStateOf(config.tempAutoOffBelowMin) }
    var tempUseGps by remember(config.tempUseGps) { mutableStateOf(config.tempUseGps) }
    var tempCity by remember(config.tempCityName) { mutableStateOf(config.tempCityName) }
    var tempLat by remember(config.tempLat) { mutableStateOf(config.tempLat) }
    var tempLon by remember(config.tempLon) { mutableStateOf(config.tempLon) }
    var showLocationSection by remember { mutableStateOf(false) }

    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    val isBatteryIgnored = pm.isIgnoringBatteryOptimizations(context.packageName)
    val activeRules = config.activeScheduleRules
    val anyTimerRunning = snapshot.timerRemainingSec > 0 ||
        snapshot.timerOnRemainingSec > 0 ||
        activeRules.isNotEmpty() ||
        snapshot.cycleActive ||
        config.tempAutoEnabled
    val missingBgPermissions = !config.keepAlive247 || !isBatteryIgnored

    StickyFadeHeaderScaffold(
        header = {
            Column {
                Text(
                    text = "Chế độ & Tự động",
                    color = p.ink,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Kiểu gió, lịch hẹn theo phút, chạy phiên & chỉnh gió theo nhiệt độ",
                    color = p.muted,
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    ) {
        // Permission Warning Banner when any automation is active without keepAlive or battery exemption
        if (anyTimerRunning && missingBgPermissions) {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = LumiasColors.AmberCaution.copy(alpha = 0.14f),
                    border = BorderStroke(1.2.dp, LumiasColors.AmberCaution.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = LumiasColors.AmberCaution,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Cảnh báo quyền chạy nền cho hẹn giờ",
                                color = p.ink,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = buildString {
                                append("Lịch tự động có thể không chạy khi khóa máy vì: ")
                                val reasons = mutableListOf<String>()
                                if (!config.keepAlive247) reasons += "Chưa bật Chạy ngầm 24/7"
                                if (!isBatteryIgnored) reasons += "Chưa cấp quyền Bỏ qua tối ưu pin"
                                append(reasons.joinToString(" & "))
                                append(".")
                            },
                            color = p.ink,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!config.keepAlive247) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = LumiasColors.AppleBlue,
                                    onClick = {
                                        haptic()
                                        onEnableKeepAlive()
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "Bật chạy ngầm 24/7",
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                            if (!isBatteryIgnored) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = LumiasColors.AmberCaution,
                                    onClick = {
                                        runCatching {
                                            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                                data = Uri.parse("package:${context.packageName}")
                                            }
                                            context.startActivity(intent)
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "Bỏ qua tối ưu pin",
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Active Automation Summary Strip (shown right ABOVE Wind Modes whenever any automation is running)
        if (anyTimerRunning) {
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    highlightBorder = true
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Lịch tự động đang chạy",
                            color = p.ink,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (snapshot.timerRemainingSec > 0) {
                                ActiveAutomationChip(
                                    label = "Tắt sau ${snapshot.formatTimerRemaining()}",
                                    accent = LumiasColors.SleepIndigo,
                                    onCancel = {
                                        haptic()
                                        onCancelTimer()
                                    }
                                )
                            }
                            if (snapshot.timerOnRemainingSec > 0) {
                                ActiveAutomationChip(
                                    label = "Bật sau ${snapshot.formatTimerOnRemaining()}",
                                    accent = LumiasColors.EmeraldActive,
                                    onCancel = {
                                        haptic()
                                        onCancelTimerOn()
                                    }
                                )
                            }
                            activeRules.forEach { rule ->
                                ActiveAutomationChip(
                                    label = "${rule.formatTime()} · ${rule.summaryText()}",
                                    accent = LumiasColors.AppleBlue,
                                    onCancel = {
                                        haptic()
                                        onToggleScheduleRule(rule.id, false)
                                    }
                                )
                            }
                            if (snapshot.cycleActive) {
                                ActiveAutomationChip(
                                    label = "Phiên: ${snapshot.formatCycleRemaining()}",
                                    accent = if (snapshot.cycleIsOnPhase) LumiasColors.EmeraldActive else LumiasColors.AmberCaution,
                                    onCancel = {
                                        haptic()
                                        onStopCycle()
                                    }
                                )
                            }
                            if (config.tempAutoEnabled) {
                                val tStr = snapshot.currentTempC?.let {
                                    String.format(Locale.US, "Nhiệt độ %.1f°C", it)
                                } ?: if (config.tempSmartCurve) {
                                    "Nhiệt độ thông minh"
                                } else {
                                    "Nhiệt độ (${config.tempRangeRules.size} khoảng)"
                                }
                                ActiveAutomationChip(
                                    label = tStr,
                                    accent = LumiasColors.AmberCaution,
                                    onCancel = {
                                        haptic()
                                        onUpdateTempAuto(
                                            false, tempSmartCurve, tempMin, tempMax, tempAutoOff, tempCity, tempLat, tempLon, tempUseGps
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Wind Modes
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ModeChoiceCard(
                    title = "Gió thường",
                    description = "Luồng gió đều, giữ đúng cấp độ 1–7",
                    icon = Icons.Rounded.Air,
                    selected = snapshot.mode == FanMode.BASIC,
                    accent = LumiasColors.AppleBlue,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        haptic()
                        onSelectMode(FanMode.BASIC)
                    }
                )
                ModeChoiceCard(
                    title = "Gió ngủ",
                    description = "Êm ái 34dB, dịu nhẹ cho giấc ngủ",
                    icon = Icons.Rounded.Bedtime,
                    selected = snapshot.mode == FanMode.SLEEP,
                    accent = LumiasColors.SleepIndigo,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        haptic()
                        onSelectMode(FanMode.SLEEP)
                    }
                )
            }
        }

        // Hardware toggles
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Điều khiển phần cứng",
                        color = p.ink,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.SyncAlt, null, tint = LumiasColors.AppleBlue, modifier = Modifier.size(20.dp))
                            Column {
                                Text("Đảo gió ngang Trái–Phải", color = p.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text("Quay đều khắp không gian phòng", color = p.muted, fontSize = 11.5.sp)
                            }
                        }
                        AppleSwitch(checked = snapshot.horizontalSwing, onCheckedChange = { haptic(); onToggleSwing(it) })
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Lightbulb, null, tint = LumiasColors.AmberCaution, modifier = Modifier.size(20.dp))
                            Column {
                                Text("Đèn LED thân quạt", color = p.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text("Tắt đèn ban đêm tránh chói mắt", color = p.muted, fontSize = 11.5.sp)
                            }
                        }
                        AppleSwitch(checked = snapshot.indicatorLight, onCheckedChange = { haptic(); onToggleLed(it) })
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                if (snapshot.fault == 0) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                                null,
                                tint = if (snapshot.fault == 0) LumiasColors.EmeraldActive else LumiasColors.CoralAlert,
                                modifier = Modifier.size(20.dp)
                            )
                            Text("Tình trạng động cơ", color = p.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                        GlassPillBadge(
                            text = if (snapshot.fault == 0) "Bình thường" else "Mã lỗi #${snapshot.fault}",
                            accentColor = if (snapshot.fault == 0) LumiasColors.EmeraldActive else LumiasColors.CoralAlert
                        )
                    }
                }
            }
        }

        // Unified Automation Card (4 tabs: Đếm ngược | Hẹn giờ | Phiên | Nhiệt độ)
        item {
            val tabItems = listOf(
                Triple("Đếm ngược", snapshot.timerRemainingSec > 0 || snapshot.timerOnRemainingSec > 0, LumiasColors.SleepIndigo),
                Triple("Hẹn giờ", activeRules.isNotEmpty(), LumiasColors.AppleBlue),
                Triple("Phiên", snapshot.cycleActive, LumiasColors.EmeraldActive),
                Triple("Nhiệt độ", config.tempAutoEnabled, LumiasColors.AmberCaution)
            )
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                highlightBorder = anyTimerRunning
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // 4-tab segmented switcher
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(p.subtleSurface)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        tabItems.forEachIndexed { idx, (label, isActive, dotAccent) ->
                            val selected = selectedAutoTab == idx
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) p.cardBg else Color.Transparent)
                                    .clickable {
                                        haptic()
                                        selectedAutoTab = idx
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (isActive) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(dotAccent)
                                        )
                                    }
                                    Text(
                                        text = label,
                                        color = if (selected) LumiasColors.AppleBlue else p.muted,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    AnimatedContent(
                        targetState = selectedAutoTab,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "autoTabContent"
                    ) { tab ->
                        when (tab) {
                            // TAB 0: Đếm ngược tự động (Tự tắt / Tự bật)
                            0 -> {
                                val activeAccent = if (countdownModeIsOn) LumiasColors.EmeraldActive else LumiasColors.SleepIndigo
                                val currentRemaining = if (countdownModeIsOn) snapshot.timerOnRemainingSec else snapshot.timerRemainingSec

                                fun applyCountdown(mins: Int) {
                                    if (countdownModeIsOn) {
                                        if (activeRules.any { !it.repeatDaily && it.powerAction == 1 }) {
                                            Toast.makeText(context, "Đã tự hủy Hẹn giờ bật trùng để tránh xung đột", Toast.LENGTH_SHORT).show()
                                        }
                                        onSetTimerOnMinutes(mins)
                                    } else {
                                        if (activeRules.any { !it.repeatDaily && it.powerAction == 2 }) {
                                            Toast.makeText(context, "Đã tự hủy Hẹn giờ tắt trùng để tránh xung đột", Toast.LENGTH_SHORT).show()
                                        }
                                        onSetTimerMinutes(mins)
                                    }
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(Icons.Rounded.Timer, null, tint = activeAccent, modifier = Modifier.size(20.dp))
                                        Column {
                                            Text("Đếm ngược tự động", color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                            Text(
                                                if (countdownModeIsOn) "Tự bật quạt sau khoảng thời gian chọn"
                                                else "Tự tắt quạt sau khoảng thời gian chọn",
                                                color = p.muted,
                                                fontSize = 11.5.sp
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(38.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(p.subtleSurface)
                                            .padding(4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxSize()
                                                .clip(RoundedCornerShape(9.dp))
                                                .background(if (!countdownModeIsOn) LumiasColors.SleepIndigo else Color.Transparent)
                                                .clickable {
                                                    haptic()
                                                    countdownModeIsOn = false
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "Đếm ngược tự tắt",
                                                color = if (!countdownModeIsOn) Color.White else p.muted,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxSize()
                                                .clip(RoundedCornerShape(9.dp))
                                                .background(if (countdownModeIsOn) LumiasColors.EmeraldActive else Color.Transparent)
                                                .clickable {
                                                    haptic()
                                                    countdownModeIsOn = true
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "Đếm ngược tự bật",
                                                color = if (countdownModeIsOn) Color.White else p.muted,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }

                                    val presets = listOf(30 to "30p", 60 to "1 giờ", 120 to "2 giờ", 240 to "4 giờ", 420 to "7 giờ")
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        presets.forEach { (mins, label) ->
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(36.dp)
                                                    .clip(RoundedCornerShape(11.dp))
                                                    .background(activeAccent.copy(alpha = 0.14f))
                                                    .clickable {
                                                        haptic()
                                                        applyCountdown(mins)
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(label, color = activeAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                            }
                                        }
                                    }

                                    val roundedMins = ((customMinutes / 15f).roundToInt() * 15).coerceIn(15, 420)
                                    val customLabel = if (roundedMins >= 60) {
                                        val h = roundedMins / 60
                                        val m = roundedMins % 60
                                        if (m == 0) "$h giờ" else "${h}g ${m}p"
                                    } else {
                                        "$roundedMins phút"
                                    }

                                    Column {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("Tùy chỉnh", color = p.muted, fontSize = 12.sp)
                                            Text(customLabel, color = activeAccent, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Slider(
                                            value = customMinutes,
                                            onValueChange = { customMinutes = it },
                                            valueRange = 15f..420f,
                                            colors = SliderDefaults.colors(
                                                thumbColor = activeAccent,
                                                activeTrackColor = activeAccent,
                                                inactiveTrackColor = p.inactiveTrack
                                            )
                                        )
                                    }

                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Button(
                                            onClick = {
                                                haptic()
                                                applyCountdown(roundedMins)
                                            },
                                            shape = RoundedCornerShape(14.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = activeAccent),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 11.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                text = if (countdownModeIsOn) "Tự bật sau $customLabel" else "Tự tắt sau $customLabel",
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                        }
                                        if (currentRemaining > 0) {
                                            Button(
                                                onClick = {
                                                    haptic()
                                                    if (countdownModeIsOn) onCancelTimerOn() else onCancelTimer()
                                                },
                                                shape = RoundedCornerShape(14.dp),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = LumiasColors.CoralAlert.copy(alpha = 0.14f),
                                                    contentColor = LumiasColors.CoralAlert
                                                ),
                                                modifier = Modifier.height(44.dp)
                                            ) {
                                                Text("Hủy", fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }

                            // TAB 1: Multi-Rule Schedule (HH:mm -> Power, Wind Level 1..7, Swing ON/OFF, Mode)
                            1 -> {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Rounded.AccessTime, null, tint = LumiasColors.AppleBlue, modifier = Modifier.size(20.dp))
                                            Column {
                                                Text("Lịch tự động theo giờ & phút", color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                                Text("Tự bật/tắt, đổi cấp gió 1–7, bật/tắt đảo gió đúng phút", color = p.muted, fontSize = 11.5.sp)
                                            }
                                        }
                                    }

                                    if (config.scheduleRules.isEmpty()) {
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = p.subtleSurface,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = "Chưa có lịch hẹn nào. Bấm nút bên dưới để thêm lịch tự đổi cấp gió, đảo gió hoặc bật/tắt theo từng giờ phút.",
                                                color = p.muted,
                                                fontSize = 12.sp,
                                                lineHeight = 17.sp,
                                                modifier = Modifier.padding(14.dp)
                                            )
                                        }
                                    } else {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            config.scheduleRules.forEach { rule ->
                                                Surface(
                                                    shape = RoundedCornerShape(14.dp),
                                                    color = if (rule.enabled) p.softBlueSurface else p.subtleSurface,
                                                    border = BorderStroke(
                                                        1.dp,
                                                        if (rule.enabled) LumiasColors.AppleBlue.copy(alpha = 0.35f) else Color.Transparent
                                                    ),
                                                    onClick = { editingRule = rule },
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                    ) {
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Row(
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                            ) {
                                                                Text(
                                                                    text = rule.formatTime(),
                                                                    color = if (rule.enabled) LumiasColors.AppleBlue else p.muted,
                                                                    fontSize = 18.sp,
                                                                    fontWeight = FontWeight.Bold
                                                                )
                                                                Text(
                                                                    text = if (rule.repeatDaily) "Hằng ngày" else "1 lần",
                                                                    color = p.muted,
                                                                    fontSize = 11.sp,
                                                                    fontWeight = FontWeight.Medium
                                                                )
                                                            }
                                                            Text(
                                                                text = rule.summaryText(),
                                                                color = p.ink,
                                                                fontSize = 12.5.sp,
                                                                fontWeight = FontWeight.Medium,
                                                                maxLines = 2,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                        AppleSwitch(
                                                            checked = rule.enabled,
                                                            onCheckedChange = { en ->
                                                                haptic()
                                                                onToggleScheduleRule(rule.id, en)
                                                            }
                                                        )
                                                        Icon(
                                                            imageVector = Icons.Rounded.DeleteOutline,
                                                            contentDescription = "Xóa lịch",
                                                            tint = LumiasColors.CoralAlert.copy(alpha = 0.8f),
                                                            modifier = Modifier
                                                                .size(20.dp)
                                                                .clickable {
                                                                    haptic()
                                                                    onDeleteScheduleRule(rule.id)
                                                                }
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    Button(
                                        onClick = {
                                            haptic()
                                            val cal = java.util.Calendar.getInstance()
                                            editingRule = FanScheduleRule(
                                                id = UUID.randomUUID().toString().take(8),
                                                enabled = true,
                                                hour = cal.get(java.util.Calendar.HOUR_OF_DAY),
                                                minute = cal.get(java.util.Calendar.MINUTE),
                                                repeatDaily = true,
                                                powerAction = 0,
                                                fanLevel = 2,
                                                swingAction = 0,
                                                modeAction = 0
                                            )
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = LumiasColors.AppleBlue),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 11.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.size(6.dp))
                                        Text("Thêm lịch hẹn theo giờ phút", fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            // TAB 2: Bật / Tắt luân phiên theo phiên
                            2 -> {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(Icons.Rounded.Loop, null, tint = LumiasColors.EmeraldActive, modifier = Modifier.size(20.dp))
                                        Column {
                                            Text("Bật / Tắt luân phiên theo phiên", color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                            Text("Tự bật rồi tự tắt lặp lại (tránh lạnh ban đêm)", color = p.muted, fontSize = 11.5.sp)
                                        }
                                    }

                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("Thời gian CHẠY mỗi phiên: $cycleOnMins phút", color = p.ink, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            listOf(5, 10, 15, 20, 30).forEach { m ->
                                                val sel = cycleOnMins == m
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(34.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(if (sel) LumiasColors.EmeraldActive else p.subtleSurface)
                                                        .clickable {
                                                            haptic()
                                                            cycleOnMins = m
                                                        },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text("${m}p", color = if (sel) Color.White else p.ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                                }
                                            }
                                        }
                                    }

                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("Thời gian NGHỈ mỗi phiên: $cycleOffMins phút", color = p.ink, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            listOf(5, 10, 15, 20, 30).forEach { m ->
                                                val sel = cycleOffMins == m
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(34.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(if (sel) LumiasColors.AppleBlue else p.subtleSurface)
                                                        .clickable {
                                                            haptic()
                                                            cycleOffMins = m
                                                        },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text("${m}p", color = if (sel) Color.White else p.ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                                }
                                            }
                                        }
                                    }

                                    Button(
                                        onClick = {
                                            haptic()
                                            if (snapshot.cycleActive) onStopCycle() else onStartCycle(cycleOnMins, cycleOffMins)
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (snapshot.cycleActive) LumiasColors.CoralAlert else LumiasColors.EmeraldActive
                                        ),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 11.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = if (snapshot.cycleActive) "Dừng chạy theo phiên" else "Bắt đầu phiên (${cycleOnMins}p chạy · ${cycleOffMins}p nghỉ)",
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            // TAB 3: Chỉnh gió tự động theo nhiệt độ (Qingping BLE + Open-Meteo)
                            else -> {
                                fun saveTemp(enabled: Boolean = config.tempAutoEnabled) {
                                    onUpdateTempAuto(
                                        enabled, tempSmartCurve, tempMin, tempMax, tempAutoOff, tempCity, tempLat, tempLon, tempUseGps
                                    )
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Rounded.DeviceThermostat, null, tint = LumiasColors.AmberCaution, modifier = Modifier.size(21.dp))
                                            Column {
                                                Text("Chỉnh gió theo nhiệt độ", color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                                Text(
                                                    if (tempSmartCurve) "Tự động học thói quen · ${config.tempComfortSensitivity.label}"
                                                    else "Tùy chỉnh ${config.tempRangeRules.size} khoảng nhiệt độ không xung đột",
                                                    color = p.muted,
                                                    fontSize = 11.5.sp
                                                )
                                            }
                                        }
                                        AppleSwitch(
                                            checked = config.tempAutoEnabled,
                                            onCheckedChange = { en ->
                                                haptic()
                                                saveTemp(en)
                                            }
                                        )
                                    }

                                    // Current temperature & humidity strip
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = p.subtleSurface,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                val tempText = snapshot.currentTempC?.let { t ->
                                                    val hum = snapshot.currentHumidityPct?.let {
                                                        String.format(Locale.US, " · %.1f%%", it)
                                                    }.orEmpty()
                                                    String.format(Locale.US, "%.1f°C%s", t, hum)
                                                } ?: "Chưa đo"
                                                val previewTarget = snapshot.currentTempC?.let { t ->
                                                    val res = TemperatureService.evaluateTargetFanState(
                                                        tempC = t,
                                                        autoOffBelowMin = tempAutoOff,
                                                        smartCurve = tempSmartCurve,
                                                        customRanges = config.tempRangeRules,
                                                        sensitivity = config.tempComfortSensitivity,
                                                        smartSamples = config.smartTempSamples,
                                                        humidityPct = snapshot.currentHumidityPct,
                                                        currentPower = snapshot.power,
                                                        currentLevel = snapshot.fanLevel,
                                                        useHysteresis = false
                                                    )
                                                    when {
                                                        res.keepCurrent -> "→ Giữ nguyên"
                                                        !res.shouldBeOn -> "→ Tự tắt"
                                                        else -> "→ Cấp ${res.targetLevel}"
                                                    }
                                                } ?: "Bấm làm mới để đo"
                                                Text(
                                                    text = "$tempText  $previewTarget",
                                                    color = p.ink,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                val battStr = snapshot.sensorBatteryPct?.let { " · Pin $it%" }.orEmpty()
                                                Text(
                                                    text = "Nguồn: ${snapshot.tempSourceLabel.ifBlank { if (config.qingpingMac.isNotBlank()) config.qingpingName else if (tempUseGps) "GPS / $tempCity" else tempCity }}$battStr",
                                                    color = p.muted,
                                                    fontSize = 11.sp
                                                )
                                            }
                                            Surface(
                                                shape = CircleShape,
                                                color = p.softBlueSurface,
                                                onClick = {
                                                    haptic()
                                                    onRefreshTemp()
                                                },
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(Icons.Rounded.Refresh, "Đo ngay", tint = LumiasColors.AppleBlue, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        }
                                    }

                                    // Qingping Bluetooth Alarm Clock (CGD1) BLE Sensor Card + Sync Frequency Selector
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = p.softBlueSurface.copy(alpha = if (p.isDark) 0.7f else 0.65f),
                                        border = BorderStroke(1.dp, LumiasColors.AppleBlue.copy(alpha = 0.25f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Icon(Icons.AutoMirrored.Rounded.BluetoothSearching, null, tint = LumiasColors.AppleBlue, modifier = Modifier.size(18.dp))
                                                    Column {
                                                        Text(
                                                            text = if (config.qingpingMac.isNotBlank()) config.qingpingName.ifBlank { "Đồng hồ Qingping" }
                                                            else "Đồng hồ Qingping Bluetooth",
                                                            color = p.ink,
                                                            fontSize = 13.sp,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                        Text(
                                                            text = if (config.qingpingMac.isNotBlank()) "MAC: ${config.qingpingMac} · Đọc trực tiếp BLE"
                                                            else "Đọc nhiệt độ & độ ẩm phòng không cần kết nối mạng",
                                                            color = p.muted,
                                                            fontSize = 11.sp
                                                        )
                                                    }
                                                }
                                                if (config.qingpingMac.isNotBlank()) {
                                                    Surface(
                                                        shape = RoundedCornerShape(50),
                                                        color = LumiasColors.CoralAlert.copy(alpha = 0.14f),
                                                        onClick = {
                                                            haptic()
                                                            onClearQingping()
                                                        }
                                                    ) {
                                                        Text(
                                                            text = "Hủy",
                                                            color = LumiasColors.CoralAlert,
                                                            fontSize = 11.5.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                        )
                                                    }
                                                }
                                            }

                                            // BLE Sync Frequency Controls when Qingping is linked
                                            if (config.qingpingMac.isNotBlank()) {
                                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    Text(
                                                        text = "Tần suất cập nhật Bluetooth",
                                                        color = p.ink,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(36.dp)
                                                            .clip(RoundedCornerShape(11.dp))
                                                            .background(p.cardBg)
                                                            .padding(3.dp),
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        QingpingSyncMode.entries.forEach { sm ->
                                                            val sel = config.qingpingSyncMode == sm
                                                            Box(
                                                                modifier = Modifier
                                                                    .weight(1f)
                                                                    .fillMaxSize()
                                                                    .clip(RoundedCornerShape(8.dp))
                                                                    .background(if (sel) LumiasColors.AppleBlue else Color.Transparent)
                                                                    .clickable {
                                                                        haptic()
                                                                        onUpdateQingpingSync(sm, config.qingpingIntervalMinutes)
                                                                    },
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                Text(
                                                                    text = sm.label,
                                                                    color = if (sel) Color.White else p.muted,
                                                                    fontSize = 11.5.sp,
                                                                    fontWeight = FontWeight.SemiBold
                                                                )
                                                            }
                                                        }
                                                    }

                                                    Text(
                                                        text = when (config.qingpingSyncMode) {
                                                            QingpingSyncMode.AUTO -> "Tự động: 3 phút/lần khi đang mở hoặc tự chỉnh gió, 10 phút/lần ở chế độ nền."
                                                            QingpingSyncMode.LIVE -> "Luôn đọc liên tục theo thời gian thực (~2 giây/lần, phản hồi tức thì nhưng tốn pin hơn)."
                                                            QingpingSyncMode.INTERVAL -> {
                                                                val m = config.qingpingIntervalMinutes
                                                                val lbl = if (m >= 60) "${m / 60} giờ" else "$m phút"
                                                                "Đọc xen kẽ mỗi $lbl một lần để tiết kiệm pin đồng hồ và điện thoại."
                                                            }
                                                        },
                                                        color = p.muted,
                                                        fontSize = 11.sp,
                                                        lineHeight = 15.sp
                                                    )

                                                    AnimatedVisibility(visible = config.qingpingSyncMode == QingpingSyncMode.INTERVAL) {
                                                        val intervals = listOf(
                                                            1 to "1p",
                                                            3 to "3p",
                                                            5 to "5p",
                                                            15 to "15p",
                                                            30 to "30p",
                                                            60 to "1 giờ",
                                                            120 to "2 giờ"
                                                        )
                                                        FlowRow(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                                        ) {
                                                            intervals.forEach { (mins, lbl) ->
                                                                val sel = config.qingpingIntervalMinutes == mins
                                                                Surface(
                                                                    shape = RoundedCornerShape(50),
                                                                    color = if (sel) LumiasColors.AppleBlue else p.cardBg,
                                                                    onClick = {
                                                                        haptic()
                                                                        onUpdateQingpingSync(QingpingSyncMode.INTERVAL, mins)
                                                                    }
                                                                ) {
                                                                    Text(
                                                                        text = lbl,
                                                                        color = if (sel) Color.White else p.ink,
                                                                        fontSize = 11.5.sp,
                                                                        fontWeight = FontWeight.SemiBold,
                                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }

                                            Button(
                                                onClick = {
                                                    haptic()
                                                    requestAndScanQingping()
                                                },
                                                enabled = !bleScanning,
                                                shape = RoundedCornerShape(12.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = LumiasColors.AppleBlue),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                if (bleScanning) {
                                                    CircularProgressIndicator(
                                                        color = Color.White,
                                                        strokeWidth = 2.dp,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(Modifier.size(8.dp))
                                                    Text("Đang quét đồng hồ Qingping…", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                                } else {
                                                    Icon(Icons.AutoMirrored.Rounded.BluetoothSearching, null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.size(6.dp))
                                                    Text(
                                                        if (config.qingpingMac.isNotBlank()) "Quét lại cảm biến Qingping"
                                                        else "Quét đồng hồ Qingping gần đây",
                                                        fontSize = 12.5.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            }

                                            bleStatusMsg?.let { msg ->
                                                Text(
                                                    text = msg,
                                                    color = p.muted,
                                                    fontSize = 11.sp,
                                                    lineHeight = 15.sp
                                                )
                                            }

                                            if (bleFoundList.isNotEmpty()) {
                                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    bleFoundList.forEach { dev ->
                                                        Surface(
                                                            shape = RoundedCornerShape(12.dp),
                                                            color = p.cardBg,
                                                            border = BorderStroke(1.dp, p.cardBorder),
                                                            onClick = {
                                                                haptic()
                                                                onBindQingping(dev.mac, dev.name, dev.tempC, dev.humidityPct, dev.batteryPct)
                                                                bleStatusMsg = "Đã liên kết ${dev.name}!"
                                                                bleFoundList = emptyList()
                                                            },
                                                            modifier = Modifier.fillMaxWidth()
                                                        ) {
                                                            Row(
                                                                modifier = Modifier
                                                                    .fillMaxWidth()
                                                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                                verticalAlignment = Alignment.CenterVertically
                                                            ) {
                                                                Column(modifier = Modifier.weight(1f)) {
                                                                    Text(dev.name, color = p.ink, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                                                    Text("${dev.mac} · ${dev.rssi} dBm", color = p.muted, fontSize = 10.5.sp)
                                                                }
                                                                val readingBadge = when {
                                                                    dev.tempC != null -> buildString {
                                                                        append(String.format(Locale.US, "%.1f°C", dev.tempC))
                                                                        dev.humidityPct?.let { append(String.format(Locale.US, " · %.0f%%", it)) }
                                                                    }
                                                                    dev.isConnectedGatt -> "Đang kết nối BLE"
                                                                    dev.isEncryptedOnly -> "MiBeacon mã hóa"
                                                                    else -> "Chạm để kết nối"
                                                                }
                                                                GlassPillBadge(
                                                                    text = readingBadge,
                                                                    accentColor = if (dev.tempC != null || dev.isConnectedGatt) LumiasColors.EmeraldActive else LumiasColors.AmberCaution
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Wind adjustment curve mode: Tự động thông minh vs Tùy chỉnh ngưỡng
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            text = "Chế độ điều chỉnh cấp gió",
                                            color = p.ink,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(38.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(p.subtleSurface)
                                                .padding(4.dp),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxSize()
                                                    .clip(RoundedCornerShape(9.dp))
                                                    .background(if (tempSmartCurve) LumiasColors.AmberCaution else Color.Transparent)
                                                    .clickable {
                                                        haptic()
                                                        tempSmartCurve = true
                                                        saveTemp()
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "Tự động thông minh",
                                                    color = if (tempSmartCurve) Color.White else p.muted,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxSize()
                                                    .clip(RoundedCornerShape(9.dp))
                                                    .background(if (!tempSmartCurve) LumiasColors.AppleBlue else Color.Transparent)
                                                    .clickable {
                                                        haptic()
                                                        tempSmartCurve = false
                                                        saveTemp()
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "Tùy chỉnh ngưỡng",
                                                    color = if (!tempSmartCurve) Color.White else p.muted,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }

                                        if (tempSmartCurve) {
                                            // 1. Personal Comfort Sensitivity selector (Gió dịu / Cân bằng / Gió mạnh)
                                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Text(
                                                    text = "Khẩu vị gió (cảm nhận nhiệt)",
                                                    color = p.ink,
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(36.dp)
                                                        .clip(RoundedCornerShape(11.dp))
                                                        .background(p.subtleSurface)
                                                        .padding(3.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    TempComfortSensitivity.entries.forEach { sens ->
                                                        val sel = config.tempComfortSensitivity == sens
                                                        val chipColor = when (sens) {
                                                            TempComfortSensitivity.GENTLE -> LumiasColors.EmeraldActive
                                                            TempComfortSensitivity.BALANCED -> LumiasColors.AppleBlue
                                                            TempComfortSensitivity.STRONG -> LumiasColors.AmberCaution
                                                        }
                                                        Box(
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .fillMaxSize()
                                                                .clip(RoundedCornerShape(8.dp))
                                                                .background(if (sel) chipColor else Color.Transparent)
                                                                .clickable {
                                                                    haptic()
                                                                    onSelectComfortSensitivity(sens)
                                                                },
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Text(
                                                                text = sens.label,
                                                                color = if (sel) Color.White else p.muted,
                                                                fontSize = 11.5.sp,
                                                                fontWeight = FontWeight.SemiBold
                                                            )
                                                        }
                                                    }
                                                }
                                                Text(
                                                    text = when (config.tempComfortSensitivity) {
                                                        TempComfortSensitivity.GENTLE -> "Dành cho người chịu lạnh kém: ưu tiên mức gió nhẹ 1–3, dịu hơn ban đêm."
                                                        TempComfortSensitivity.BALANCED -> "Mức gió cân bằng theo nhiệt độ, độ ẩm phòng và khung giờ ngày/đêm."
                                                        TempComfortSensitivity.STRONG -> "Ưu tiên mát sâu hơn (+1 cấp gió) cho người chịu nóng kém."
                                                    },
                                                    color = p.muted,
                                                    fontSize = 11.sp,
                                                    lineHeight = 15.sp
                                                )
                                            }

                                            // 2. Adaptive Learning Status & Live Predicted Curve Card
                                            val learnSummary = remember(config.tempComfortSensitivity, config.smartTempSamples) {
                                                TemperatureService.computeLearningSummary(
                                                    sensitivity = config.tempComfortSensitivity,
                                                    samples = config.smartTempSamples
                                                )
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(14.dp),
                                                color = p.subtleSurface,
                                                border = BorderStroke(
                                                    1.dp,
                                                    if (learnSummary.sampleCount > 0) LumiasColors.EmeraldActive.copy(alpha = 0.35f)
                                                    else Color.Transparent
                                                ),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(12.dp),
                                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                            modifier = Modifier.weight(1f)
                                                        ) {
                                                            Icon(
                                                                Icons.Rounded.AutoAwesome,
                                                                null,
                                                                tint = LumiasColors.AmberCaution,
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                            Text(
                                                                text = if (learnSummary.sampleCount > 0)
                                                                    "Tự học thói quen · ${learnSummary.sampleCount} lần"
                                                                else
                                                                    "Tự học theo thói quen của bạn",
                                                                color = p.ink,
                                                                fontSize = 12.5.sp,
                                                                fontWeight = FontWeight.Bold
                                                            )
                                                        }
                                                        if (learnSummary.sampleCount > 0) {
                                                            Surface(
                                                                shape = RoundedCornerShape(50),
                                                                color = LumiasColors.CoralAlert.copy(alpha = 0.13f),
                                                                onClick = {
                                                                    haptic()
                                                                    showResetSmartLearnConfirm = true
                                                                }
                                                            ) {
                                                                Text(
                                                                    text = "Đặt lại",
                                                                    color = LumiasColors.CoralAlert,
                                                                    fontSize = 11.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                                                )
                                                            }
                                                        }
                                                    }

                                                    Text(
                                                        text = if (learnSummary.sampleCount > 0) {
                                                            "${learnSummary.trendLabel}. Khi bạn chỉnh quạt thủ công, app giữ nguyên mức bạn chọn và tự học để lần sau phù hợp hơn (không nhảy ngược lại)."
                                                        } else {
                                                            "Khi bạn tự tăng/giảm cấp gió (trên app hoặc remote), app sẽ ghi nhớ thói quen ở nhiệt độ đó và KHÔNG ép nhảy lại mức cũ."
                                                        },
                                                        color = p.muted,
                                                        fontSize = 11.sp,
                                                        lineHeight = 15.5.sp
                                                    )

                                                    // Mini live preview across 4 reference temperatures
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        listOf(25, 28, 30, 33).forEach { sampleT ->
                                                            val res = TemperatureService.evaluateTargetFanState(
                                                                tempC = sampleT.toDouble(),
                                                                autoOffBelowMin = false,
                                                                smartCurve = true,
                                                                sensitivity = config.tempComfortSensitivity,
                                                                smartSamples = config.smartTempSamples,
                                                                humidityPct = snapshot.currentHumidityPct,
                                                                useHysteresis = false
                                                            )
                                                            Surface(
                                                                shape = RoundedCornerShape(10.dp),
                                                                color = p.cardBg,
                                                                modifier = Modifier.weight(1f)
                                                            ) {
                                                                Column(
                                                                    modifier = Modifier.padding(vertical = 6.dp),
                                                                    horizontalAlignment = Alignment.CenterHorizontally
                                                                ) {
                                                                    Text(
                                                                        text = "${sampleT}°C",
                                                                        color = p.muted,
                                                                        fontSize = 10.5.sp,
                                                                        fontWeight = FontWeight.Medium
                                                                    )
                                                                    Text(
                                                                        text = "Cấp ${res.targetLevel}",
                                                                        color = LumiasColors.AppleBlue,
                                                                        fontSize = 12.sp,
                                                                        fontWeight = FontWeight.Bold
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }

                                            // Auto-off below cool threshold toggle (Smart Auto only, avoiding conflict with custom ranges)
                                            val offThresh = when (config.tempComfortSensitivity) {
                                                TempComfortSensitivity.GENTLE -> 24
                                                TempComfortSensitivity.BALANCED -> 23
                                                TempComfortSensitivity.STRONG -> 22
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text("Tự tắt khi mát hơn ${offThresh}°C", color = p.ink, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                                                    Text("Tiết kiệm điện & tránh lạnh về đêm", color = p.muted, fontSize = 11.5.sp)
                                                }
                                                AppleSwitch(
                                                    checked = tempAutoOff,
                                                    onCheckedChange = {
                                                        haptic()
                                                        tempAutoOff = it
                                                        saveTemp()
                                                    }
                                                )
                                            }
                                        } else {
                                            // CUSTOM TEMPERATURE RANGES LIST (with conflict-free management)
                                            val sortedRanges = remember(config.tempRangeRules) {
                                                config.tempRangeRules.sortedBy { it.minTempC }
                                            }
                                            val rangeGaps = remember(sortedRanges) {
                                                TemperatureService.findRangeGaps(sortedRanges)
                                            }

                                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Text(
                                                    text = "Chạm từng khoảng để chỉnh nhiệt độ & cấp gió (tự động xử lý tránh xung đột, độ trễ ±0.3°C chống nhảy liên tục).",
                                                    color = p.muted,
                                                    fontSize = 11.sp,
                                                    lineHeight = 15.5.sp
                                                )

                                                sortedRanges.forEach { band ->
                                                    val isCurrentBand = snapshot.currentTempC?.let { band.matches(it) } == true
                                                    val actionColor = if (band.fanLevel <= 0) LumiasColors.CoralAlert else LumiasColors.AppleBlue
                                                    Surface(
                                                        shape = RoundedCornerShape(14.dp),
                                                        color = if (isCurrentBand) p.softBlueSurface else p.subtleSurface,
                                                        border = BorderStroke(
                                                            1.dp,
                                                            if (isCurrentBand) LumiasColors.AppleBlue.copy(alpha = 0.45f) else Color.Transparent
                                                        ),
                                                        onClick = {
                                                            haptic()
                                                            editingTempRange = band
                                                        },
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        Row(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                        ) {
                                                            Column(modifier = Modifier.weight(1f)) {
                                                                Row(
                                                                    verticalAlignment = Alignment.CenterVertically,
                                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                                ) {
                                                                    Text(
                                                                        text = band.formatRange(),
                                                                        color = p.ink,
                                                                        fontSize = 14.sp,
                                                                        fontWeight = FontWeight.Bold
                                                                    )
                                                                    if (isCurrentBand) {
                                                                        Surface(
                                                                            shape = RoundedCornerShape(50),
                                                                            color = LumiasColors.EmeraldActive.copy(alpha = 0.16f)
                                                                        ) {
                                                                            Text(
                                                                                text = "Hiện tại",
                                                                                color = LumiasColors.EmeraldActive,
                                                                                fontSize = 10.sp,
                                                                                fontWeight = FontWeight.Bold,
                                                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                                            )
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                            Surface(
                                                                shape = RoundedCornerShape(50),
                                                                color = actionColor.copy(alpha = 0.15f)
                                                            ) {
                                                                Text(
                                                                    text = band.formatAction(),
                                                                    color = actionColor,
                                                                    fontSize = 12.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                                )
                                                            }
                                                            if (sortedRanges.size > 1) {
                                                                Icon(
                                                                    imageVector = Icons.Rounded.DeleteOutline,
                                                                    contentDescription = "Xóa khoảng",
                                                                    tint = LumiasColors.CoralAlert.copy(alpha = 0.78f),
                                                                    modifier = Modifier
                                                                        .size(20.dp)
                                                                        .clickable {
                                                                            haptic()
                                                                            onDeleteTempRange(band.id)
                                                                        }
                                                                )
                                                            }
                                                        }
                                                    }
                                                }

                                                if (rangeGaps.isNotEmpty()) {
                                                    val gapStr = rangeGaps.joinToString(", ") { "${it.first}–${it.second}°C" }
                                                    Surface(
                                                        shape = RoundedCornerShape(12.dp),
                                                        color = LumiasColors.AmberCaution.copy(alpha = 0.13f),
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        Text(
                                                            text = "Khoảng chưa đặt ($gapStr): quạt sẽ giữ nguyên cấp gió hiện tại.",
                                                            color = LumiasColors.AmberCaution,
                                                            fontSize = 11.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                                        )
                                                    }
                                                }

                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Button(
                                                        onClick = {
                                                            haptic()
                                                            editingTempRange = TemperatureService.suggestNewRange(sortedRanges)
                                                        },
                                                        shape = RoundedCornerShape(12.dp),
                                                        colors = ButtonDefaults.buttonColors(containerColor = LumiasColors.AppleBlue),
                                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                                        modifier = Modifier.weight(1f)
                                                    ) {
                                                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.size(5.dp))
                                                        Text("Thêm khoảng nhiệt độ", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                    Surface(
                                                        shape = RoundedCornerShape(12.dp),
                                                        color = p.subtleSurface,
                                                        onClick = {
                                                            haptic()
                                                            showResetTempRangesConfirm = true
                                                        }
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                        ) {
                                                            Icon(Icons.Rounded.RestartAlt, null, tint = p.muted, modifier = Modifier.size(16.dp))
                                                            Text("Mặc định", color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Collapsible GPS & Fallback City section (hidden by default for clean UI)
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = p.subtleSurface,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable { showLocationSection = !showLocationSection },
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Icon(Icons.Rounded.LocationOn, null, tint = LumiasColors.AppleBlue, modifier = Modifier.size(18.dp))
                                                    Column {
                                                        Text("Địa điểm GPS & Dự phòng", color = p.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                                        Text(
                                                            text = if (tempUseGps) "GPS · Dự phòng: $tempCity" else "Tỉnh/Thành: $tempCity",
                                                            color = p.muted,
                                                            fontSize = 11.sp
                                                        )
                                                    }
                                                }
                                                Icon(
                                                    imageVector = if (showLocationSection) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                                    contentDescription = null,
                                                    tint = p.muted,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }

                                            AnimatedVisibility(visible = showLocationSection) {
                                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text("Ưu tiên vị trí GPS máy", color = p.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                                            Text("Dùng khi không có đồng hồ Bluetooth", color = p.muted, fontSize = 11.sp)
                                                        }
                                                        AppleSwitch(
                                                            checked = tempUseGps,
                                                            onCheckedChange = {
                                                                haptic()
                                                                tempUseGps = it
                                                                saveTemp()
                                                            }
                                                        )
                                                    }

                                                    FlowRow(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        TemperatureService.VN_CITIES.forEach { city ->
                                                            val sel = tempCity == city.name
                                                            Surface(
                                                                shape = RoundedCornerShape(50),
                                                                color = if (sel) LumiasColors.AppleBlue else p.cardBg,
                                                                onClick = {
                                                                    haptic()
                                                                    tempCity = city.name
                                                                    tempLat = city.lat
                                                                    tempLon = city.lon
                                                                    saveTemp()
                                                                    onRefreshTemp()
                                                                }
                                                            ) {
                                                                Text(
                                                                    text = city.name,
                                                                    color = if (sel) Color.White else p.ink,
                                                                    fontSize = 11.5.sp,
                                                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Schedule Rule Editor Bottom Sheet (HH:mm -> Power, Level 1..7, Swing ON/OFF, Mode)
    editingRule?.let { initial ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var hour by remember(initial.id) { mutableIntStateOf(initial.hour) }
        var minute by remember(initial.id) { mutableIntStateOf(initial.minute) }
        var repeatDaily by remember(initial.id) { mutableStateOf(initial.repeatDaily) }
        var powerAction by remember(initial.id) { mutableIntStateOf(initial.powerAction) }
        var fanLevel by remember(initial.id) { mutableIntStateOf(initial.fanLevel) }
        var swingAction by remember(initial.id) { mutableIntStateOf(initial.swingAction) }
        var modeAction by remember(initial.id) { mutableIntStateOf(initial.modeAction) }

        ModalBottomSheet(
            onDismissRequest = { editingRule = null },
            sheetState = sheetState,
            containerColor = p.sheetBg
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Thiết lập lịch theo giờ & phút",
                    color = p.ink,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )

                // Time Picker + Repeat Daily
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = p.softBlueSurface,
                        onClick = {
                            TimePickerDialog(
                                context,
                                { _, h, m ->
                                    hour = h
                                    minute = m
                                },
                                hour,
                                minute,
                                true
                            ).show()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "%02d:%02d".format(hour, minute),
                                color = LumiasColors.AppleBlue,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Lặp hằng ngày", color = p.ink, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                            Text(if (repeatDaily) "Mỗi ngày" else "Chỉ 1 lần", color = p.muted, fontSize = 11.5.sp)
                        }
                        AppleSwitch(checked = repeatDaily, onCheckedChange = { repeatDaily = it })
                    }
                }

                // 1. Nguồn quạt
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Nguồn quạt", color = p.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0 to "Giữ nguyên", 1 to "Bật quạt", 2 to "Tắt quạt").forEach { (code, label) ->
                            val sel = powerAction == code
                            val activeColor = when (code) {
                                1 -> LumiasColors.EmeraldActive
                                2 -> LumiasColors.CoralAlert
                                else -> LumiasColors.AppleBlue
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (sel) activeColor else p.subtleSurface)
                                    .clickable {
                                        haptic()
                                        powerAction = code
                                        if (code == 2) {
                                            fanLevel = 0
                                            swingAction = 0
                                            modeAction = 0
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(label, color = if (sel) Color.White else p.ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                if (powerAction != 2) {
                    // 2. Tự chỉnh số (Cấp gió 1..7)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Tự chỉnh cấp gió", color = p.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            listOf(0 to "—", 1 to "1", 2 to "2", 3 to "3", 4 to "4", 5 to "5", 6 to "6", 7 to "7").forEach { (lvl, lbl) ->
                                val sel = fanLevel == lvl
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (sel) LumiasColors.AppleBlue else p.subtleSurface)
                                        .clickable {
                                            haptic()
                                            fanLevel = lvl
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(lbl, color = if (sel) Color.White else p.ink, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // 3. Tự bật / tắt đảo gió
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Đảo gió ngang", color = p.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(0 to "Giữ nguyên", 1 to "Bật đảo gió", 2 to "Tắt đảo gió").forEach { (code, label) ->
                                val sel = swingAction == code
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (sel) LumiasColors.AppleBlue else p.subtleSurface)
                                        .clickable {
                                            haptic()
                                            swingAction = code
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(label, color = if (sel) Color.White else p.ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    // 4. Chế độ gió
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Chế độ gió", color = p.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(0 to "Giữ nguyên", 1 to "Gió thường", 2 to "Gió ngủ").forEach { (code, label) ->
                                val sel = modeAction == code
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (sel) LumiasColors.SleepIndigo else p.subtleSurface)
                                        .clickable {
                                            haptic()
                                            modeAction = code
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(label, color = if (sel) Color.White else p.ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        haptic()
                        val saved = FanScheduleRule(
                            id = initial.id,
                            enabled = true,
                            hour = hour,
                            minute = minute,
                            repeatDaily = repeatDaily,
                            powerAction = powerAction,
                            fanLevel = fanLevel,
                            swingAction = swingAction,
                            modeAction = modeAction
                        )
                        if (saved.powerAction == 0 && saved.fanLevel == 0 && saved.swingAction == 0 && saved.modeAction == 0) {
                            Toast.makeText(context, "Hãy chọn ít nhất 1 hành động (Bật/Tắt, Cấp gió hoặc Đảo gió)", Toast.LENGTH_SHORT).show()
                        } else {
                            onUpsertScheduleRule(saved)
                            editingRule = null
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = LumiasColors.AppleBlue),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Lưu lịch %02d:%02d".format(hour, minute), fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    // Custom Temperature Range Editor Bottom Sheet (with real-time conflict check & auto-resolve)
    editingTempRange?.let { initial ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var lowerOpen by remember(initial.id) { mutableStateOf(initial.isLowerOpen) }
        var upperOpen by remember(initial.id) { mutableStateOf(initial.isUpperOpen) }
        var minVal by remember(initial.id) {
            mutableIntStateOf(
                if (initial.isLowerOpen) (initial.maxTempC - 3).coerceIn(15, 40)
                else initial.minTempC.coerceIn(15, 40)
            )
        }
        var maxVal by remember(initial.id) {
            mutableIntStateOf(
                if (initial.isUpperOpen) (initial.minTempC + 3).coerceIn(16, 42)
                else initial.maxTempC.coerceIn(16, 42)
            )
        }
        var selectedLevel by remember(initial.id) { mutableIntStateOf(initial.fanLevel.coerceIn(0, 7)) }

        val effMin = if (lowerOpen) TempRangeRule.OPEN_MIN else minVal
        val effMax = if (upperOpen) TempRangeRule.OPEN_MAX else maxVal
        val invalidBounds = effMin >= effMax
        val candidate = TempRangeRule(
            id = initial.id,
            minTempC = effMin,
            maxTempC = effMax,
            fanLevel = selectedLevel
        )
        val conflicts = if (invalidBounds) {
            emptyList()
        } else {
            TemperatureService.findRangeConflicts(candidate, config.tempRangeRules)
        }

        ModalBottomSheet(
            onDismissRequest = { editingTempRange = null },
            sheetState = sheetState,
            containerColor = p.sheetBg
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Chỉnh khoảng nhiệt độ",
                        color = p.ink,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold
                    )
                    GlassPillBadge(
                        text = if (invalidBounds) "Khoảng nhiệt độ chưa hợp lệ" else "${candidate.formatRange()} → ${candidate.formatAction()}",
                        accentColor = if (invalidBounds) LumiasColors.CoralAlert else LumiasColors.AppleBlue
                    )
                }

                // Bound controls: Min (°C) and Max (°C)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Lower bound card
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = p.subtleSurface,
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("Từ nhiệt độ (≥)", color = p.muted, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                            if (lowerOpen) {
                                Text(
                                    text = "Không giới hạn",
                                    color = LumiasColors.AppleBlue,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(vertical = 8.dp)
                                )
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = p.cardBg,
                                        onClick = {
                                            haptic()
                                            minVal = (minVal - 1).coerceAtLeast(15)
                                        },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Rounded.Remove, null, tint = p.ink, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    Text(
                                        text = "${minVal}°C",
                                        color = p.ink,
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Surface(
                                        shape = CircleShape,
                                        color = p.cardBg,
                                        onClick = {
                                            haptic()
                                            minVal = (minVal + 1).coerceAtMost(40)
                                        },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Rounded.Add, null, tint = p.ink, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (lowerOpen) LumiasColors.AppleBlue else p.cardBg,
                                onClick = {
                                    haptic()
                                    val next = !lowerOpen
                                    lowerOpen = next
                                    if (next && upperOpen) upperOpen = false
                                }
                            ) {
                                Text(
                                    text = if (lowerOpen) "Đang mở (<)" else "Đặt mức dưới (<)",
                                    color = if (lowerOpen) Color.White else p.muted,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    // Upper bound card
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = p.subtleSurface,
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("Đến dưới (<)", color = p.muted, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                            if (upperOpen) {
                                Text(
                                    text = "Trở lên (∞)",
                                    color = LumiasColors.AmberCaution,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(vertical = 8.dp)
                                )
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = p.cardBg,
                                        onClick = {
                                            haptic()
                                            maxVal = (maxVal - 1).coerceAtLeast(16)
                                        },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Rounded.Remove, null, tint = p.ink, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    Text(
                                        text = "${maxVal}°C",
                                        color = p.ink,
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Surface(
                                        shape = CircleShape,
                                        color = p.cardBg,
                                        onClick = {
                                            haptic()
                                            maxVal = (maxVal + 1).coerceAtMost(42)
                                        },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Rounded.Add, null, tint = p.ink, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (upperOpen) LumiasColors.AmberCaution else p.cardBg,
                                onClick = {
                                    haptic()
                                    val next = !upperOpen
                                    upperOpen = next
                                    if (next && lowerOpen) lowerOpen = false
                                }
                            ) {
                                Text(
                                    text = if (upperOpen) "Đang mở (≥)" else "Đặt mức trên (≥)",
                                    color = if (upperOpen) Color.White else p.muted,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }

                // Target fan level selector (Tắt / Cấp 1..7)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Cấp gió áp dụng", color = p.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        listOf(0 to "Tắt", 1 to "1", 2 to "2", 3 to "3", 4 to "4", 5 to "5", 6 to "6", 7 to "7").forEach { (lvl, lbl) ->
                            val sel = selectedLevel == lvl
                            val bg = when {
                                sel && lvl == 0 -> LumiasColors.CoralAlert
                                sel -> LumiasColors.AppleBlue
                                else -> p.subtleSurface
                            }
                            Box(
                                modifier = Modifier
                                    .weight(if (lvl == 0) 1.35f else 1f)
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(bg)
                                    .clickable {
                                        haptic()
                                        selectedLevel = lvl
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = lbl,
                                    color = if (sel) Color.White else p.ink,
                                    fontSize = if (lvl == 0) 11.5.sp else 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Real-time Conflict Detection Banner
                when {
                    invalidBounds -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = LumiasColors.CoralAlert.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, LumiasColors.CoralAlert.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.WarningAmber, null, tint = LumiasColors.CoralAlert, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "Nhiệt độ bắt đầu (${minVal}°C) phải nhỏ hơn nhiệt độ kết thúc (${maxVal}°C).",
                                    color = LumiasColors.CoralAlert,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    conflicts.isNotEmpty() -> {
                        val conflictDesc = conflicts.joinToString(", ") { "${it.formatRange()} (${it.formatAction()})" }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = LumiasColors.AmberCaution.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, LumiasColors.AmberCaution.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.WarningAmber, null, tint = LumiasColors.AmberCaution, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "Trùng khoảng với: $conflictDesc. Khi bấm lưu, app sẽ tự động cắt/tách khoảng trùng để đảm bảo không xung đột.",
                                    color = p.ink,
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp
                                )
                            }
                        }
                    }

                    else -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = LumiasColors.EmeraldActive.copy(alpha = 0.12f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Icon(Icons.Rounded.CheckCircle, null, tint = LumiasColors.EmeraldActive, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "Khoảng nhiệt độ hợp lệ, không xung đột với các khoảng khác.",
                                    color = LumiasColors.EmeraldActive,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        haptic()
                        onUpsertTempRange(candidate)
                        editingTempRange = null
                    },
                    enabled = !invalidBounds,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (conflicts.isNotEmpty()) LumiasColors.AmberCaution else LumiasColors.AppleBlue
                    ),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (conflicts.isNotEmpty()) "Tự khớp không trùng & Lưu" else "Lưu khoảng nhiệt độ",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    // Confirmation dialog before resetting Smart Auto learned data
    if (showResetSmartLearnConfirm) {
        AlertDialog(
            onDismissRequest = { showResetSmartLearnConfirm = false },
            containerColor = p.sheetBg,
            title = {
                Text(
                    text = "Đặt lại dữ liệu tự học?",
                    color = p.ink,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Bạn có chắc muốn xóa toàn bộ ${config.smartTempSamples.size} lần học thói quen gió cá nhân không? Sau khi xóa, chế độ Tự động thông minh sẽ quay về mức mặc định.",
                    color = p.muted,
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        haptic()
                        showResetSmartLearnConfirm = false
                        onResetSmartLearning()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LumiasColors.CoralAlert)
                ) {
                    Text("Xóa & Đặt lại", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetSmartLearnConfirm = false }) {
                    Text("Hủy", color = p.muted, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    // Confirmation dialog before resetting custom temperature ranges to default
    if (showResetTempRangesConfirm) {
        AlertDialog(
            onDismissRequest = { showResetTempRangesConfirm = false },
            containerColor = p.sheetBg,
            title = {
                Text(
                    text = "Khôi phục khoảng mặc định?",
                    color = p.ink,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Toàn bộ các khoảng nhiệt độ bạn đã tùy chỉnh sẽ được thay thế bằng 5 khoảng mặc định ban đầu.",
                    color = p.muted,
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        haptic()
                        showResetTempRangesConfirm = false
                        onResetTempRanges()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LumiasColors.AppleBlue)
                ) {
                    Text("Khôi phục", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetTempRangesConfirm = false }) {
                    Text("Hủy", color = p.muted, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }
}

@Composable
private fun ActiveAutomationChip(
    label: String,
    accent: Color,
    onCancel: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.30f))
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Text(
                text = label,
                color = accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.18f))
                    .clickable(onClick = onCancel),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Hủy",
                    tint = accent,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}

@Composable
private fun ModeChoiceCard(
    title: String,
    description: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val p = LocalLumiasPalette.current
    GlassCard(
        modifier = modifier,
        cornerRadius = 22.dp,
        highlightBorder = selected,
        onClick = onClick
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(if (selected) accent else p.inactiveTileBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, title, tint = if (selected) Color.White else p.muted, modifier = Modifier.size(19.dp))
            }
            Text(title, color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(description, color = p.muted, fontSize = 12.sp, lineHeight = 16.sp)
        }
    }
}
