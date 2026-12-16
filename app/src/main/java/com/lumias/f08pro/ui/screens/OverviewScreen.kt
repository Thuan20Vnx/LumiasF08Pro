package com.lumias.f08pro.ui.screens

import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SyncAlt
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumias.f08pro.data.SavedDeviceConfig
import com.lumias.f08pro.data.WindControlStyle
import com.lumias.f08pro.protocol.ConnectionMode
import com.lumias.f08pro.protocol.FanMode
import com.lumias.f08pro.protocol.FanSnapshot
import com.lumias.f08pro.protocol.LumiasProtocol
import com.lumias.f08pro.ui.components.AnimatedFanTurbine
import com.lumias.f08pro.ui.components.GlassCard
import com.lumias.f08pro.ui.components.GlassPillBadge
import com.lumias.f08pro.ui.components.StickyFadeHeaderScaffold
import com.lumias.f08pro.ui.components.WindLevelControlHost
import com.lumias.f08pro.ui.theme.LocalLumiasPalette
import com.lumias.f08pro.ui.theme.LumiasColors
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun OverviewScreen(
    snapshot: FanSnapshot,
    config: SavedDeviceConfig,
    onTogglePower: () -> Unit,
    onSelectLevel: (Int) -> Unit,
    onStepLevel: (Int) -> Unit,
    onSelectWindStyle: (WindControlStyle) -> Unit,
    onToggleMode: () -> Unit,
    onToggleSwing: () -> Unit,
    onToggleLed: () -> Unit,
    onRefresh: () -> Unit,
    onOpenQrLogin: () -> Unit,
    onOpenTimerTab: () -> Unit,
    onSwitchFan: (String) -> Unit,
    onRenameFan: (did: String, newName: String) -> Unit
) {
    val p = LocalLumiasPalette.current
    val view = LocalView.current
    fun haptic() = view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

    var showFanSwitcherSheet by remember { mutableStateOf(false) }
    var renameTargetDid by remember { mutableStateOf<String?>(null) }
    var renameInput by remember { mutableStateOf("") }

    val activeRules = config.activeScheduleRules

    StickyFadeHeaderScaffold(
        header = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = config.isConfigured) {
                                haptic()
                                if (config.fans.size > 1) {
                                    showFanSwitcherSheet = true
                                } else {
                                    renameTargetDid = config.did
                                    renameInput = config.deviceName
                                }
                            }
                            .padding(end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = snapshot.deviceName,
                            color = p.ink,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (config.isConfigured) {
                            Icon(
                                imageVector = if (config.fans.size > 1) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.Edit,
                                contentDescription = if (config.fans.size > 1) "Đổi quạt" else "Đổi tên quạt",
                                tint = p.muted,
                                modifier = Modifier.size(if (config.fans.size > 1) 22.dp else 16.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val badgeColor = when (snapshot.connectionMode) {
                            ConnectionMode.LAN -> LumiasColors.EmeraldActive
                            ConnectionMode.CLOUD -> LumiasColors.AppleBlue
                            ConnectionMode.CONNECTING -> LumiasColors.AmberCaution
                            ConnectionMode.DISCONNECTED -> p.muted
                        }
                        GlassPillBadge(
                            text = snapshot.connectionMode.label,
                            accentColor = badgeColor,
                            dotColor = badgeColor
                        )
                        if (config.fans.size > 1) {
                            GlassPillBadge(
                                text = "${config.fans.size} quạt",
                                accentColor = LumiasColors.AppleBlue,
                                modifier = Modifier.clickable {
                                    haptic()
                                    showFanSwitcherSheet = true
                                }
                            )
                        }
                        snapshot.currentTempC?.let { t ->
                            val humText = snapshot.currentHumidityPct?.let {
                                String.format(Locale.US, " · %.0f%%", it)
                            }.orEmpty()
                            GlassPillBadge(
                                text = String.format(Locale.US, "%.1f°C%s", t, humText),
                                accentColor = LumiasColors.AmberCaution,
                                modifier = Modifier.clickable(onClick = onOpenTimerTab)
                            )
                        }
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = p.cardBg,
                    border = BorderStroke(1.dp, p.cardBorder),
                    onClick = {
                        haptic()
                        onRefresh()
                    },
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Làm mới",
                            tint = LumiasColors.AppleBlue,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            }
        }
    ) {
        // First-run QR setup banner if not configured
        if (!config.isConfigured) {
            item {
                GlassCard(highlightBorder = true) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Kết nối quạt Lumias F08 Pro",
                            color = p.ink,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Đăng nhập QR Xiaomi 1 lần (mặc định máy chủ Việt Nam / SG) để tự động lấy IP LAN & Token điều khiển siêu nhanh không cần mở Mi Home.",
                            color = p.muted,
                            fontSize = 13.sp,
                            lineHeight = 19.sp
                        )
                        Button(
                            onClick = onOpenQrLogin,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = LumiasColors.AppleBlue),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.QrCodeScanner,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.size(8.dp))
                            Text(
                                text = "Đăng nhập QR Xiaomi",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Error pill if any
        if (!snapshot.lastError.isNullOrBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = LumiasColors.CoralAlert.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, LumiasColors.CoralAlert.copy(alpha = 0.28f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = snapshot.lastError,
                        color = LumiasColors.CoralAlert,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
        }

        // Hero Turbine Card
        item {
            val hasAutomation = snapshot.timerRemainingSec > 0 ||
                snapshot.timerOnRemainingSec > 0 ||
                activeRules.isNotEmpty() ||
                snapshot.cycleActive ||
                config.tempAutoEnabled

            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                highlightBorder = snapshot.power,
                containerColor = p.previewCardBg
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (hasAutomation) {
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (snapshot.timerRemainingSec > 0) {
                                GlassPillBadge(
                                    text = "Tắt sau ${snapshot.formatTimerRemaining()}",
                                    accentColor = LumiasColors.SleepIndigo,
                                    dotColor = LumiasColors.SleepIndigo,
                                    modifier = Modifier.clickable(onClick = onOpenTimerTab)
                                )
                            }
                            if (snapshot.timerOnRemainingSec > 0) {
                                GlassPillBadge(
                                    text = "Bật sau ${snapshot.formatTimerOnRemaining()}",
                                    accentColor = LumiasColors.EmeraldActive,
                                    dotColor = LumiasColors.EmeraldActive,
                                    modifier = Modifier.clickable(onClick = onOpenTimerTab)
                                )
                            }
                            if (activeRules.isNotEmpty()) {
                                val cal = java.util.Calendar.getInstance()
                                val nowMins = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
                                val sortedByTime = activeRules.sortedBy { it.hour * 60 + it.minute }
                                val nextRule = sortedByTime.firstOrNull { (it.hour * 60 + it.minute) > nowMins }
                                    ?: sortedByTime.first()
                                val shortAction = when {
                                    nextRule.powerAction == 2 -> "Tắt"
                                    nextRule.tempAutoAction == 1 -> "Theo nhiệt độ"
                                    nextRule.fanLevel in 1..7 -> "Cấp ${nextRule.fanLevel}"
                                    nextRule.tempAutoAction == 2 -> "Tắt nhiệt độ"
                                    nextRule.powerAction == 1 -> "Bật"
                                    nextRule.swingAction == 1 -> "Đảo gió"
                                    nextRule.swingAction == 2 -> "Tắt đảo"
                                    nextRule.modeAction == 2 -> "Gió ngủ"
                                    nextRule.modeAction == 1 -> "Gió thường"
                                    else -> "Lịch"
                                }
                                val ruleLabel = if (activeRules.size == 1) {
                                    "${nextRule.formatTime()} · $shortAction"
                                } else {
                                    "Kế tiếp ${nextRule.formatTime()} ($shortAction) · +${activeRules.size - 1}"
                                }
                                GlassPillBadge(
                                    text = ruleLabel,
                                    accentColor = LumiasColors.AppleBlue,
                                    dotColor = LumiasColors.AppleBlue,
                                    modifier = Modifier.clickable(onClick = onOpenTimerTab)
                                )
                            }
                            if (snapshot.cycleActive) {
                                GlassPillBadge(
                                    text = "Phiên: ${snapshot.formatCycleRemaining()}",
                                    accentColor = if (snapshot.cycleIsOnPhase) LumiasColors.EmeraldActive else LumiasColors.AmberCaution,
                                    dotColor = if (snapshot.cycleIsOnPhase) LumiasColors.EmeraldActive else LumiasColors.AmberCaution,
                                    modifier = Modifier.clickable(onClick = onOpenTimerTab)
                                )
                            }
                            if (config.tempAutoEnabled) {
                                val tLabel = snapshot.currentTempC?.let {
                                    String.format(Locale.US, "Nhiệt độ · %.1f°C", it)
                                } ?: if (config.tempSmartCurve) {
                                    "Nhiệt độ thông minh"
                                } else {
                                    "Nhiệt độ (${config.tempRangeRules.size} khoảng)"
                                }
                                GlassPillBadge(
                                    text = tLabel,
                                    accentColor = LumiasColors.AmberCaution,
                                    dotColor = LumiasColors.AmberCaution,
                                    modifier = Modifier.clickable(onClick = onOpenTimerTab)
                                )
                            }
                        }
                    }

                    AnimatedFanTurbine(
                        isOn = snapshot.power,
                        fanLevel = snapshot.fanLevel,
                        mode = snapshot.mode,
                        horizontalSwing = snapshot.horizontalSwing,
                        onTogglePower = {
                            haptic()
                            onTogglePower()
                        }
                    )

                    Spacer(Modifier.height(14.dp))

                    Text(
                        text = if (snapshot.power) {
                            "${snapshot.mode.label} · Cấp ${snapshot.fanLevel}/7"
                        } else {
                            "Quạt đang tắt"
                        },
                        color = p.ink,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(Modifier.height(4.dp))

                    Text(
                        text = buildString {
                            append(if (snapshot.horizontalSwing) "Đang đảo gió ngang" else "Hướng gió cố định")
                            append("  •  ")
                            append(if (snapshot.indicatorLight) "Đèn LED bật" else "Đèn LED tắt")
                        },
                        color = p.muted,
                        fontSize = 12.5.sp
                    )

                    Spacer(Modifier.height(18.dp))

                    // Primary Power Button
                    val powerBg by animateColorAsState(
                        targetValue = if (snapshot.power) LumiasColors.AppleBlue else p.inactivePowerBg,
                        label = "powerBtnBg"
                    )
                    val powerFg by animateColorAsState(
                        targetValue = if (snapshot.power) Color.White else p.ink,
                        label = "powerBtnFg"
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = powerBg,
                        onClick = {
                            haptic()
                            onTogglePower()
                        },
                        modifier = Modifier
                            .fillMaxWidth(0.68f)
                            .height(48.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PowerSettingsNew,
                                contentDescription = null,
                                tint = powerFg,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.size(8.dp))
                            Text(
                                text = if (snapshot.power) "Tắt quạt" else "Bật quạt",
                                color = powerFg,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // 7-Level Wind Speed Control Card (4 switchable styles)
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Cấp độ gió",
                                color = p.ink,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "7 mức động cơ DC biến tần",
                                color = p.muted,
                                fontSize = 12.sp
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StepCircleButton(
                                icon = Icons.Rounded.Remove,
                                contentDescription = "Giảm gió",
                                enabled = snapshot.fanLevel > LumiasProtocol.MIN_LEVEL
                            ) {
                                haptic()
                                onStepLevel(-1)
                            }
                            StepCircleButton(
                                icon = Icons.Rounded.Add,
                                contentDescription = "Tăng gió",
                                enabled = !snapshot.power || snapshot.fanLevel < LumiasProtocol.MAX_LEVEL
                            ) {
                                haptic()
                                onStepLevel(1)
                            }
                        }
                    }

                    // 4-style selector chips (Vuốt ngang | Vuốt dọc | Thanh trượt | Vòng xoay)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        WindControlStyle.entries.forEach { st ->
                            val selected = config.windControlStyle == st
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (selected) p.softBlueSurface else p.subtleSurface,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) LumiasColors.AppleBlue.copy(alpha = 0.45f) else Color.Transparent
                                ),
                                onClick = {
                                    haptic()
                                    onSelectWindStyle(st)
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = st.label,
                                        color = if (selected) LumiasColors.AppleBlue else p.muted,
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    WindLevelControlHost(
                        style = config.windControlStyle,
                        currentLevel = snapshot.fanLevel,
                        isPowerOn = snapshot.power,
                        onSelectLevel = onSelectLevel
                    )
                }
            }
        }

        // Quick Controls Grid (2x2)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    QuickActionGlassTile(
                        title = "Đảo gió",
                        subtitle = if (snapshot.horizontalSwing) "Đang bật" else "Đang tắt",
                        icon = Icons.Rounded.SyncAlt,
                        active = snapshot.horizontalSwing,
                        accent = LumiasColors.AppleBlue,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            haptic()
                            onToggleSwing()
                        }
                    )
                    QuickActionGlassTile(
                        title = "Chế độ gió",
                        subtitle = snapshot.mode.label,
                        icon = if (snapshot.mode == FanMode.SLEEP) Icons.Rounded.Bedtime else Icons.Rounded.Air,
                        active = snapshot.mode == FanMode.SLEEP,
                        accent = LumiasColors.SleepIndigo,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            haptic()
                            onToggleMode()
                        }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    QuickActionGlassTile(
                        title = "Đèn LED",
                        subtitle = if (snapshot.indicatorLight) "Đang sáng" else "Đã tắt",
                        icon = Icons.Rounded.Lightbulb,
                        active = snapshot.indicatorLight,
                        accent = LumiasColors.AmberCaution,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            haptic()
                            onToggleLed()
                        }
                    )
                    val timerSubtitle = when {
                        snapshot.timerRemainingSec > 0 -> "Tắt ${snapshot.formatTimerRemaining()}"
                        snapshot.timerOnRemainingSec > 0 -> "Bật ${snapshot.formatTimerOnRemaining()}"
                        activeRules.isNotEmpty() -> "${activeRules.first().formatTime()} (${activeRules.size} lịch)"
                        snapshot.cycleActive -> snapshot.formatCycleRemaining()
                        config.tempAutoEnabled -> "Theo nhiệt độ"
                        else -> "Tắt"
                    }
                    QuickActionGlassTile(
                        title = "Tự động",
                        subtitle = timerSubtitle,
                        icon = Icons.Rounded.Timer,
                        active = snapshot.timerRemainingSec > 0 || snapshot.timerOnRemainingSec > 0 ||
                            activeRules.isNotEmpty() || snapshot.cycleActive || config.tempAutoEnabled,
                        accent = LumiasColors.EmeraldActive,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            haptic()
                            onOpenTimerTab()
                        }
                    )
                }
            }
        }
    }

    // Fan Switcher Modal Bottom Sheet (when user has multiple fans)
    if (showFanSwitcherSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showFanSwitcherSheet = false },
            sheetState = sheetState,
            containerColor = p.sheetBg
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Chọn quạt điều khiển",
                    color = p.ink,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                config.fans.forEach { fan ->
                    val isCurrent = fan.did == config.did
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isCurrent) p.softBlueSurface else p.cardBg,
                        border = BorderStroke(
                            1.dp,
                            if (isCurrent) LumiasColors.AppleBlue.copy(alpha = 0.5f) else p.cardBorder
                        ),
                        onClick = {
                            haptic()
                            onSwitchFan(fan.did)
                            showFanSwitcherSheet = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = fan.deviceName,
                                    color = p.ink,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "IP: ${fan.localIp.ifBlank { "Cloud" }} · DID ${fan.did}",
                                    color = p.muted,
                                    fontSize = 11.5.sp
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = p.subtleSurface,
                                    onClick = {
                                        showFanSwitcherSheet = false
                                        renameTargetDid = fan.did
                                        renameInput = fan.deviceName
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.Edit, "Đổi tên", tint = p.muted, modifier = Modifier.size(16.dp))
                                    }
                                }
                                if (isCurrent) {
                                    Icon(Icons.Rounded.Check, null, tint = LumiasColors.AppleBlue, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Rename Dialog
    if (renameTargetDid != null) {
        AlertDialog(
            onDismissRequest = { renameTargetDid = null },
            containerColor = p.sheetBg,
            title = { Text("Đổi tên quạt", color = p.ink, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    label = { Text("Tên hiển thị (vd: Quạt phòng ngủ)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        renameTargetDid?.let { did ->
                            if (renameInput.isNotBlank()) onRenameFan(did, renameInput)
                        }
                        renameTargetDid = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LumiasColors.AppleBlue)
                ) {
                    Text("Lưu")
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTargetDid = null }) {
                    Text("Hủy", color = p.muted)
                }
            }
        )
    }
}

@Composable
private fun StepCircleButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val p = LocalLumiasPalette.current
    Surface(
        shape = CircleShape,
        color = if (enabled) p.softBlueSurface else p.subtleSurface,
        onClick = { if (enabled) onClick() },
        modifier = Modifier.size(36.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (enabled) LumiasColors.AppleBlue else p.muted.copy(alpha = 0.5f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun QuickActionGlassTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    active: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val p = LocalLumiasPalette.current
    GlassCard(
        modifier = modifier,
        cornerRadius = 22.dp,
        highlightBorder = active,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        if (active) {
                            Brush.linearGradient(listOf(accent, accent.copy(alpha = 0.78f)))
                        } else {
                            Brush.linearGradient(listOf(p.inactiveTileBg, p.subtleSurface))
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (active) Color.White else p.muted,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = p.ink,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    color = if (active) accent else p.muted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
