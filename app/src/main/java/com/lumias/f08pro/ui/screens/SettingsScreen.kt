package com.lumias.f08pro.ui.screens

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeviceThermostat
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.lumias.f08pro.OtaUiState
import com.lumias.f08pro.cloud.XiaomiDeviceCredential
import com.lumias.f08pro.data.AppThemeMode
import com.lumias.f08pro.data.BackgroundPreset
import com.lumias.f08pro.data.KeepAliveMode
import com.lumias.f08pro.data.QingpingSyncMode
import com.lumias.f08pro.data.SavedDeviceConfig
import com.lumias.f08pro.network.OtaUpdateManager
import com.lumias.f08pro.network.QingpingBleScanner
import com.lumias.f08pro.network.QingpingReading
import com.lumias.f08pro.network.TemperatureService
import com.lumias.f08pro.protocol.FanSnapshot
import com.lumias.f08pro.ui.components.AppleSwitch
import com.lumias.f08pro.ui.components.GlassCard
import com.lumias.f08pro.ui.components.GlassPillBadge
import com.lumias.f08pro.ui.components.StickyFadeHeaderScaffold
import com.lumias.f08pro.ui.theme.LocalLumiasPalette
import com.lumias.f08pro.ui.theme.LumiasColors
import com.lumias.f08pro.widget.LumiasBarWidgetProvider
import com.lumias.f08pro.widget.LumiasCompactWidgetProvider
import com.lumias.f08pro.widget.LumiasFullWidgetProvider
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    snapshot: FanSnapshot,
    config: SavedDeviceConfig,
    logs: List<String>,
    otaState: OtaUiState,
    onOpenQrLogin: () -> Unit,
    onDeviceBound: (XiaomiDeviceCredential) -> Unit,
    onLogoutMiAccount: () -> Unit,
    onSwitchFan: (String) -> Unit,
    onRenameFan: (did: String, newName: String) -> Unit,
    onRemoveFan: (String) -> Unit,
    onSaveManual: (did: String, ip: String, token: String, server: String, deviceName: String) -> Unit,
    onClearConfig: () -> Unit,
    onToggleCloud: (Boolean) -> Unit,
    onToggleKeepAlive: (Boolean) -> Unit,
    onSelectKeepAliveMode: (KeepAliveMode) -> Unit,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onSelectBackgroundPreset: (BackgroundPreset) -> Unit,
    onUpdateQingpingSync: (mode: QingpingSyncMode, intervalMinutes: Int) -> Unit,
    onBindQingping: (mac: String, name: String, tempC: Double?, humidityPct: Double?, batteryPct: Int?) -> Unit,
    onClearQingping: () -> Unit,
    onUpdateLocationFallback: (useGps: Boolean, cityName: String, lat: Double, lon: Double) -> Unit,
    onRefreshTemp: () -> Unit,
    onRefreshLogs: () -> Unit,
    onClearLogs: () -> Unit,
    onSaveOtaConfig: (source: String, autoCheck: Boolean) -> Unit,
    onCheckOtaUpdate: (source: String) -> Unit,
    onDownloadInstallOta: () -> Unit
) {
    val p = LocalLumiasPalette.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var showAdvanced by remember { mutableStateOf(false) }
    var showManual by remember { mutableStateOf(false) }
    var showLogSheet by remember { mutableStateOf(false) }
    var showAddDeviceSheet by remember { mutableStateOf(false) }
    var showAppearanceSection by remember { mutableStateOf(false) }
    var showWidgetSection by remember { mutableStateOf(false) }
    var showSensorSection by remember { mutableStateOf(false) }
    var showGpsSection by remember { mutableStateOf(false) }
    var showSystemSection by remember { mutableStateOf(false) }
    var showOtaSection by remember { mutableStateOf(false) }
    var showQingpingInfoDialog by remember { mutableStateOf(false) }
    var showGpsInfoDialog by remember { mutableStateOf(false) }
    var showConfirmDisconnectQingping by remember { mutableStateOf(false) }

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

    val appVersion = remember { OtaUpdateManager.getCurrentVersion(context) }

    var renameTargetDid by remember { mutableStateOf<String?>(null) }
    var renameInput by remember { mutableStateOf("") }

    val pm = remember { context.getSystemService(Context.POWER_SERVICE) as PowerManager }
    var isBatteryIgnored by remember { mutableStateOf(pm.isIgnoringBatteryOptimizations(context.packageName)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isBatteryIgnored = pm.isIgnoringBatteryOptimizations(context.packageName)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var nameInput by remember(config.deviceName) { mutableStateOf(config.deviceName) }
    var didInput by remember(config.did) { mutableStateOf(config.did) }
    var ipInput by remember(config.localIp) { mutableStateOf(config.localIp) }
    var tokenInput by remember(config.tokenHex) { mutableStateOf(config.tokenHex) }
    var serverInput by remember(config.server) { mutableStateOf(config.server) }

    fun pinWidget(providerClass: Class<*>, label: String) {
        val mgr = AppWidgetManager.getInstance(context)
        if (mgr.isRequestPinAppWidgetSupported) {
            val comp = ComponentName(context, providerClass)
            if (!mgr.requestPinAppWidget(comp, null, null)) {
                Toast.makeText(context, "Không thể ghim widget $label", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(context, "Trình khởi chạy không hỗ trợ ghim nhanh", Toast.LENGTH_SHORT).show()
        }
    }

    StickyFadeHeaderScaffold(
        header = {
            Text(
                text = "Cài đặt",
                color = p.ink,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )
        }
    ) {
        // Card 1: Multi-Fan Manager & Account
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Header row: Title + LAN/Cloud pill
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (config.fans.size > 1) "Danh sách quạt (${config.fans.size})"
                                else if (config.isConfigured) config.deviceName else "Chưa kết nối quạt",
                                color = p.ink,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (config.isConfigured) {
                                    "Đang chọn: ${config.deviceName} · ${config.localIp.ifBlank { "Cloud" }}"
                                } else {
                                    "Quét QR tài khoản Mi hoặc thêm quạt mới"
                                },
                                color = p.muted,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        GlassPillBadge(
                            text = if (config.cloudEnabled) "LAN + Cloud" else "Chỉ LAN",
                            accentColor = if (config.cloudEnabled) LumiasColors.AppleBlue else LumiasColors.EmeraldActive
                        )
                    }

                    // Saved Fans List (Supports 1, 2, or more fans with 1-tap switch, rename & delete)
                    if (config.fans.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            config.fans.forEach { fan ->
                                val isCurrent = fan.did == config.did
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (isCurrent) p.softBlueSurface else p.subtleSurface)
                                        .border(
                                            1.dp,
                                            if (isCurrent) LumiasColors.AppleBlue.copy(alpha = 0.45f) else Color.Transparent,
                                            RoundedCornerShape(14.dp)
                                        )
                                        .clickable { onSwitchFan(fan.did) }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (isCurrent) {
                                        Box(
                                            modifier = Modifier
                                                .size(20.dp)
                                                .clip(CircleShape)
                                                .background(LumiasColors.AppleBlue),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(13.dp))
                                        }
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(20.dp)
                                                .clip(CircleShape)
                                                .border(1.5.dp, p.muted.copy(alpha = 0.5f), CircleShape)
                                        )
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = fan.deviceName,
                                            color = p.ink,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "IP: ${fan.localIp.ifBlank { "Đang dò…" }} · DID ${fan.did}",
                                            color = p.muted,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    // Rename button
                                    Surface(
                                        shape = CircleShape,
                                        color = p.cardBg,
                                        onClick = {
                                            renameTargetDid = fan.did
                                            renameInput = fan.deviceName
                                        },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Rounded.Edit, "Đổi tên", tint = LumiasColors.AppleBlue, modifier = Modifier.size(15.dp))
                                        }
                                    }

                                    // Delete single fan button
                                    Surface(
                                        shape = CircleShape,
                                        color = p.cardBg,
                                        onClick = {
                                            onRemoveFan(fan.did)
                                            Toast.makeText(context, "Đã xóa ${fan.deviceName}", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Rounded.DeleteOutline, "Xóa quạt", tint = LumiasColors.CoralAlert, modifier = Modifier.size(15.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Primary 2-button action row: Quét QR Mi (chọn/thêm quạt) | + Thêm quạt mới
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onOpenQrLogin,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = LumiasColors.AppleBlue),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 11.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(
                                if (config.fans.isNotEmpty()) "Thêm từ QR Mi" else "Quét QR Mi",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = p.softGreenSurface,
                            border = BorderStroke(1.dp, Color(0x4434C759)),
                            onClick = { showAddDeviceSheet = true },
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.AddCircleOutline,
                                    contentDescription = null,
                                    tint = LumiasColors.EmeraldActive,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.size(5.dp))
                                Text(
                                    text = "Thêm quạt mới",
                                    color = p.ink,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    // Signed-in Mi account compact strip + Logout
                    if (config.userId.isNotBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(p.subtleSurface)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Tài khoản Mi: ${config.userId} (${config.server.uppercase()})",
                                color = p.ink,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable {
                                        onLogoutMiAccount()
                                        Toast.makeText(context, "Đã đăng xuất tài khoản Mi", Toast.LENGTH_SHORT).show()
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                                    contentDescription = "Đăng xuất",
                                    tint = LumiasColors.CoralAlert,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Đăng xuất",
                                    color = LumiasColors.CoralAlert,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = p.divider)

                    // Remote Cloud toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Điều khiển từ xa (Cloud)",
                                color = p.ink,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (config.cloudEnabled) "Bật — dùng được khi ra ngoài 4G/5G" else "Tắt — chỉ chạy Wi-Fi LAN tại nhà",
                                color = p.muted,
                                fontSize = 11.5.sp
                            )
                        }
                        AppleSwitch(
                            checked = config.cloudEnabled,
                            onCheckedChange = onToggleCloud
                        )
                    }

                    HorizontalDivider(color = p.divider)

                    // Collapsible Advanced row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showAdvanced = !showAdvanced }
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Sao chép cấu hình & Nâng cao",
                            color = p.muted,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Icon(
                            imageVector = if (showAdvanced) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = p.muted,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    AnimatedVisibility(visible = showAdvanced) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (config.isConfigured) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = p.softBlueSurface,
                                        onClick = {
                                            val json = JSONObject().apply {
                                                put("did", config.did)
                                                put("ip", config.localIp)
                                                put("token", config.tokenHex)
                                                put("server", config.server)
                                                put("name", config.deviceName)
                                            }.toString()
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText("LumiasF08Pro", json))
                                            Toast.makeText(context, "Đã sao chép mã LAN", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(36.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "Sao chép mã LAN",
                                                color = LumiasColors.AppleBlue,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = p.subtleSurface,
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        val text = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty().trim()
                                        runCatching {
                                            val obj = JSONObject(text)
                                            val d = obj.optString("did")
                                            val ip = obj.optString("ip")
                                            val tk = obj.optString("token")
                                            val sv = obj.optString("server", "sg")
                                            val nm = obj.optString("name", "Lumias F08 Pro")
                                            require(d.isNotBlank() && tk.length == 32)
                                            onSaveManual(d, ip, tk, sv, nm)
                                            Toast.makeText(context, "Đã dán cấu hình LAN!", Toast.LENGTH_SHORT).show()
                                        }.onFailure {
                                            Toast.makeText(context, "Clipboard không có mã hợp lệ", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(36.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "Dán mã LAN",
                                            color = p.ink,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(onClick = { showManual = !showManual }) {
                                    Text(
                                        text = if (showManual) "Ẩn nhập thủ công" else "Thêm / Sửa thủ công",
                                        color = LumiasColors.AppleBlue,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                if (config.isConfigured) {
                                    TextButton(onClick = onClearConfig) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteForever,
                                            contentDescription = null,
                                            tint = LumiasColors.CoralAlert,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(Modifier.size(4.dp))
                                        Text(
                                            text = "Xóa tất cả",
                                            color = LumiasColors.CoralAlert,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }

                            if (showManual) {
                                OutlinedTextField(
                                    value = nameInput,
                                    onValueChange = { nameInput = it },
                                    label = { Text("Tên quạt (vd: Quạt phòng khách)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = didInput,
                                    onValueChange = { didInput = it },
                                    label = { Text("Device ID (DID)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = ipInput,
                                    onValueChange = { ipInput = it },
                                    label = { Text("IP LAN (vd 192.168.1.17)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = tokenInput,
                                    onValueChange = { tokenInput = it },
                                    label = { Text("Token 32 ký tự hex") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ServerChip("Việt Nam (SG)", serverInput != "cn", Modifier.weight(1f)) { serverInput = "sg" }
                                    ServerChip("Trung Quốc (CN)", serverInput == "cn", Modifier.weight(1f)) { serverInput = "cn" }
                                }
                                Button(
                                    onClick = {
                                        onSaveManual(didInput, ipInput, tokenInput, serverInput, nameInput)
                                        showManual = false
                                        Toast.makeText(context, "Đã lưu quạt $nameInput", Toast.LENGTH_SHORT).show()
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = LumiasColors.DeepSapphire),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Lưu cấu hình", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Card 2: Appearance (Collapsible, hidden by default for a clean Settings page)
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showAppearanceSection = !showAppearanceSection }
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Palette, null, tint = LumiasColors.AppleBlue, modifier = Modifier.size(20.dp))
                            Column {
                                Text(
                                    text = "Giao diện & Nền",
                                    color = p.ink,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${config.themeMode.label} · ${config.backgroundPreset.label}",
                                    color = p.muted,
                                    fontSize = 11.5.sp
                                )
                            }
                        }
                        Icon(
                            imageVector = if (showAppearanceSection) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = p.muted,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    AnimatedVisibility(visible = showAppearanceSection) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            // Theme Mode selector: Sáng | Tối | Hệ thống
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(p.subtleSurface)
                                    .padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                AppThemeMode.entries.forEach { mode ->
                                    val sel = config.themeMode == mode
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(if (sel) LumiasColors.AppleBlue else Color.Transparent)
                                            .clickable { onSelectThemeMode(mode) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = mode.label,
                                            color = if (sel) Color.White else p.muted,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }

                            // Background Preset swatches (2 balanced rows for 5 presets incl. Liquid Glass)
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Màu nền (Preset)",
                                    color = p.muted,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                val presetRows = remember {
                                    listOf(
                                        listOf(BackgroundPreset.PURE_WHITE, BackgroundPreset.ICE_GLASS, BackgroundPreset.SOFT_MINT),
                                        listOf(BackgroundPreset.WARM_SAND, BackgroundPreset.LIQUID_GLASS)
                                    )
                                }
                                presetRows.forEach { rowPresets ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        rowPresets.forEach { preset ->
                                            val sel = config.backgroundPreset == preset
                                            val swatchBrush = when (preset) {
                                                BackgroundPreset.PURE_WHITE -> Brush.linearGradient(
                                                    if (p.isDark) listOf(Color(0xFF090D14), Color(0xFF1C2433))
                                                    else listOf(Color(0xFFFFFFFF), Color(0xFFF1F5F9))
                                                )
                                                BackgroundPreset.ICE_GLASS -> Brush.linearGradient(
                                                    if (p.isDark) listOf(Color(0xFF102542), Color(0xFF1D3B66))
                                                    else listOf(Color(0xFFD6E9FF), Color(0xFFEBF4FF))
                                                )
                                                BackgroundPreset.SOFT_MINT -> Brush.linearGradient(
                                                    if (p.isDark) listOf(Color(0xFF0E2C24), Color(0xFF164236))
                                                    else listOf(Color(0xFFD8F5E9), Color(0xFFECFAF4))
                                                )
                                                BackgroundPreset.WARM_SAND -> Brush.linearGradient(
                                                    if (p.isDark) listOf(Color(0xFF2B2218), Color(0xFF3E3123))
                                                    else listOf(Color(0xFFF6ECDC), Color(0xFFFDF7EC))
                                                )
                                                BackgroundPreset.LIQUID_GLASS -> Brush.linearGradient(
                                                    if (p.isDark) listOf(Color(0xFF38BDF8), Color(0xFF818CF8), Color(0xFF2DD4BF))
                                                    else listOf(Color(0xFF93C5FD), Color(0xFFC4B5FD), Color(0xFF99F6E4))
                                                )
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(14.dp),
                                                color = if (sel) p.softBlueSurface else p.subtleSurface,
                                                border = BorderStroke(
                                                    if (sel) 1.5.dp else 1.dp,
                                                    if (sel) LumiasColors.AppleBlue else p.cardBorder
                                                ),
                                                onClick = { onSelectBackgroundPreset(preset) },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(vertical = 9.dp, horizontal = 6.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(22.dp)
                                                            .clip(CircleShape)
                                                            .background(swatchBrush)
                                                            .border(1.dp, p.muted.copy(alpha = 0.35f), CircleShape)
                                                    )
                                                    Text(
                                                        text = preset.label,
                                                        color = if (sel) LumiasColors.AppleBlue else p.ink,
                                                        fontSize = 11.5.sp,
                                                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                                        maxLines = 1,
                                                        softWrap = false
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

        // Card 3: MagicOS 11 Native Liquid Glass Widgets (Collapsible, hidden by default)
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showWidgetSection = !showWidgetSection }
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Dashboard, null, tint = LumiasColors.AppleBlue, modifier = Modifier.size(20.dp))
                            Column {
                                Text(
                                    text = "Widget màn hình chính",
                                    color = p.ink,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Ghim nhanh kích thước 4×2 · 4×1 · 2×2",
                                    color = p.muted,
                                    fontSize = 11.5.sp
                                )
                            }
                        }
                        Icon(
                            imageVector = if (showWidgetSection) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = p.muted,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    AnimatedVisibility(visible = showWidgetSection) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            WidgetPinMiniCard(
                                sizeLabel = "4×2",
                                desc = "Đầy đủ",
                                icon = Icons.Rounded.Dashboard,
                                modifier = Modifier.weight(1f),
                                onPin = { pinWidget(LumiasFullWidgetProvider::class.java, "4×2") }
                            )
                            WidgetPinMiniCard(
                                sizeLabel = "4×1",
                                desc = "Thanh ngang",
                                icon = Icons.Rounded.ViewAgenda,
                                modifier = Modifier.weight(1f),
                                onPin = { pinWidget(LumiasBarWidgetProvider::class.java, "4×1") }
                            )
                            WidgetPinMiniCard(
                                sizeLabel = "2×2",
                                desc = "Vuông gọn",
                                icon = Icons.Rounded.GridView,
                                modifier = Modifier.weight(1f),
                                onPin = { pinWidget(LumiasCompactWidgetProvider::class.java, "2×2") }
                            )
                        }
                    }
                }
            }
        }

        // Card 3b: Qingping Bluetooth Sensor & GPS Fallback (Collapsible, hidden by default)
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showSensorSection = !showSensorSection }
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.DeviceThermostat, null, tint = LumiasColors.AmberCaution, modifier = Modifier.size(20.dp))
                            Column {
                                Text(
                                    text = "Cảm biến Qingping & Vị trí GPS",
                                    color = p.ink,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                val sensorSummary = if (config.qingpingMac.isNotBlank()) {
                                    val reading = snapshot.currentTempC?.let { t ->
                                        val hum = snapshot.currentHumidityPct?.let { String.format(Locale.US, " · %.0f%%", it) }.orEmpty()
                                        String.format(Locale.US, "%.1f°C%s", t, hum)
                                    } ?: "Đã liên kết BLE"
                                    "Qingping: $reading"
                                } else {
                                    if (config.tempUseGps) "GPS · Dự phòng: ${config.tempCityName}"
                                    else "Thời tiết: ${config.tempCityName}"
                                }
                                Text(
                                    text = sensorSummary,
                                    color = p.muted,
                                    fontSize = 11.5.sp
                                )
                            }
                        }
                        Icon(
                            imageVector = if (showSensorSection) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = p.muted,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    AnimatedVisibility(visible = showSensorSection) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            HorizontalDivider(color = p.divider)

                            // Sub-card A: Qingping Bluetooth Alarm Clock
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
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                ) {
                                                    Text(
                                                        text = if (config.qingpingMac.isNotBlank()) config.qingpingName.ifBlank { "Đồng hồ Qingping" }
                                                        else "Đồng hồ Qingping Bluetooth",
                                                        color = p.ink,
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false)
                                                    )
                                                    Icon(
                                                        imageVector = Icons.Rounded.Info,
                                                        contentDescription = "Lưu ý dùng Qingping",
                                                        tint = if (showQingpingInfoDialog) LumiasColors.AppleBlue else p.muted,
                                                        modifier = Modifier
                                                            .size(17.dp)
                                                            .clip(CircleShape)
                                                            .clickable { showQingpingInfoDialog = true }
                                                    )
                                                }
                                                Text(
                                                    text = if (config.qingpingMac.isNotBlank()) "MAC: ${config.qingpingMac} · Đọc trực tiếp BLE"
                                                    else "Đọc nhiệt độ & độ ẩm phòng không cần mạng",
                                                    color = p.muted,
                                                    fontSize = 11.sp
                                                )
                                            }
                                        }
                                        if (config.qingpingMac.isNotBlank()) {
                                            Surface(
                                                shape = RoundedCornerShape(50),
                                                color = LumiasColors.CoralAlert.copy(alpha = 0.14f),
                                                onClick = { showConfirmDisconnectQingping = true }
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
                                                    QingpingSyncMode.AUTO -> "Tự động: 3 phút/lần khi đang mở, 10 phút/lần ở chế độ nền."
                                                    QingpingSyncMode.LIVE -> "Luôn đọc liên tục thời gian thực (~2 giây/lần, tốn pin hơn)."
                                                    QingpingSyncMode.INTERVAL -> {
                                                        val m = config.qingpingIntervalMinutes
                                                        val lbl = if (m >= 60) "${m / 60} giờ" else "$m phút"
                                                        "Đọc xen kẽ mỗi $lbl một lần để tiết kiệm pin."
                                                    }
                                                },
                                                color = p.muted,
                                                fontSize = 11.sp,
                                                lineHeight = 15.sp
                                            )

                                            AnimatedVisibility(visible = config.qingpingSyncMode == QingpingSyncMode.INTERVAL) {
                                                val intervals = listOf(
                                                    1 to "1p", 3 to "3p", 5 to "5p",
                                                    15 to "15p", 30 to "30p", 60 to "1 giờ", 120 to "2 giờ"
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
                                                            onClick = { onUpdateQingpingSync(QingpingSyncMode.INTERVAL, mins) }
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
                                        onClick = { requestAndScanQingping() },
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

                            // Sub-card B: GPS & Fallback City (collapsible with (i) warning icon)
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
                                            .clickable { showGpsSection = !showGpsSection },
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Rounded.LocationOn, null, tint = LumiasColors.AppleBlue, modifier = Modifier.size(18.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                ) {
                                                    Text("Địa điểm GPS & Dự phòng", color = p.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                                    Icon(
                                                        imageVector = Icons.Rounded.Info,
                                                        contentDescription = "Lưu ý GPS",
                                                        tint = if (showGpsInfoDialog) LumiasColors.AppleBlue else p.muted,
                                                        modifier = Modifier
                                                            .size(16.dp)
                                                            .clip(CircleShape)
                                                            .clickable { showGpsInfoDialog = true }
                                                    )
                                                }
                                                Text(
                                                    text = if (config.tempUseGps) "GPS · Dự phòng: ${config.tempCityName}" else "Tỉnh/Thành: ${config.tempCityName}",
                                                    color = p.muted,
                                                    fontSize = 11.sp
                                                )
                                            }
                                        }
                                        Icon(
                                            imageVector = if (showGpsSection) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                            contentDescription = null,
                                            tint = p.muted,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }

                                    AnimatedVisibility(visible = showGpsSection) {
                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text("Ưu tiên vị trí GPS máy", color = p.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                                    Text("Chỉ dùng khi không liên kết đồng hồ Qingping", color = p.muted, fontSize = 11.sp)
                                                }
                                                AppleSwitch(
                                                    checked = config.tempUseGps,
                                                    onCheckedChange = { useGps ->
                                                        onUpdateLocationFallback(useGps, config.tempCityName, config.tempLat, config.tempLon)
                                                    }
                                                )
                                            }

                                            FlowRow(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                TemperatureService.VN_CITIES.forEach { city ->
                                                    val sel = config.tempCityName == city.name
                                                    Surface(
                                                        shape = RoundedCornerShape(50),
                                                        color = if (sel) LumiasColors.AppleBlue else p.cardBg,
                                                        onClick = {
                                                            onUpdateLocationFallback(config.tempUseGps, city.name, city.lat, city.lon)
                                                            if (config.qingpingMac.isBlank()) onRefreshTemp()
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

        // Card 4: System, Honor Background & Logs (Collapsible, hidden by default)
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showSystemSection = !showSystemSection }
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.RocketLaunch, null, tint = LumiasColors.AppleBlue, modifier = Modifier.size(20.dp))
                            Column {
                                Text(
                                    text = "Chạy ngầm 24/7 & Hệ thống",
                                    color = p.ink,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = buildString {
                                        append(if (config.keepAlive247) "Chạy ngầm: ${config.keepAliveMode.label}" else "Chạy ngầm: Tắt")
                                        append(" · Nhật ký (${logs.size})")
                                    },
                                    color = p.muted,
                                    fontSize = 11.5.sp
                                )
                            }
                        }
                        Icon(
                            imageVector = if (showSystemSection) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = p.muted,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    AnimatedVisibility(visible = showSystemSection) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            HorizontalDivider(color = p.divider)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Chạy ngầm 24/7 & Hẹn giờ",
                                        color = p.ink,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Giữ kết nối, cập nhật Widget & lịch tự động",
                                        color = p.muted,
                                        fontSize = 11.5.sp
                                    )
                                }
                                AppleSwitch(
                                    checked = config.keepAlive247,
                                    onCheckedChange = onToggleKeepAlive
                                )
                            }

                            AnimatedVisibility(visible = config.keepAlive247) {
                                if (isBatteryIgnored) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(38.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(p.subtleSurface)
                                                .padding(4.dp),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            KeepAliveMode.entries.forEach { mode ->
                                                val selected = config.keepAliveMode == mode
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .fillMaxSize()
                                                        .clip(RoundedCornerShape(9.dp))
                                                        .background(if (selected) LumiasColors.AppleBlue else Color.Transparent)
                                                        .clickable { onSelectKeepAliveMode(mode) },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = mode.label,
                                                        color = if (selected) Color.White else p.muted,
                                                        fontSize = 12.5.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = if (config.keepAliveMode == KeepAliveMode.ALWAYS) {
                                                "Luôn giữ kết nối ổn định 24/7 nhưng tốn pin hơn."
                                            } else {
                                                "Chỉ chạy ngầm khi có hẹn giờ, đếm ngược, theo phiên hoặc nhiệt độ; tự tắt khi kết thúc để tiết kiệm pin."
                                            },
                                            color = p.muted,
                                            fontSize = 11.5.sp,
                                            lineHeight = 16.sp
                                        )
                                    }
                                } else {
                                    Text(
                                        text = "Cấp quyền Bỏ qua tối ưu pin bên dưới để chọn chế độ Luôn bật hoặc Tối thiểu (tiết kiệm pin).",
                                        color = LumiasColors.AmberCaution,
                                        fontSize = 11.5.sp,
                                        lineHeight = 16.sp
                                    )
                                }
                            }

                            HorizontalDivider(color = p.divider)

                            SettingsListRow(
                                icon = Icons.Rounded.BatteryChargingFull,
                                title = "Bỏ qua tối ưu pin",
                                subtitle = if (isBatteryIgnored) "Đã cấp quyền" else "Tránh hệ thống tắt kết nối khi khóa máy"
                            ) {
                                runCatching {
                                    val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                    }
                                    context.startActivity(intent)
                                }.onFailure {
                                    context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                                }
                            }

                            HorizontalDivider(color = p.divider)

                            SettingsListRow(
                                icon = Icons.Rounded.RocketLaunch,
                                title = "Khởi chạy ứng dụng (Honor)",
                                subtitle = "Pin → Khởi chạy ứng dụng → chuyển sang Thủ công"
                            ) {
                                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                }
                                context.startActivity(intent)
                            }

                            HorizontalDivider(color = p.divider)

                            SettingsListRow(
                                icon = Icons.Rounded.Terminal,
                                title = "Nhật ký kết nối",
                                subtitle = logs.firstOrNull() ?: "Xem gói tin Wi-Fi LAN & Xiaomi Cloud",
                                badgeText = "${logs.size}"
                            ) {
                                showLogSheet = true
                            }
                        }
                    }
                }
            }
        }

        // Card 5: In-App OTA Update (Collapsible, hidden by default)
        item {
            val hasNewOta = otaState.release?.isNewer == true
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                highlightBorder = hasNewOta
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showOtaSection = !showOtaSection }
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Rounded.SystemUpdate,
                                null,
                                tint = if (hasNewOta) LumiasColors.EmeraldActive else LumiasColors.AppleBlue,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = "Cập nhật ứng dụng (OTA)",
                                    color = p.ink,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (hasNewOta) {
                                        "Có bản mới v${otaState.release?.versionName} · Chạm để cập nhật"
                                    } else {
                                        "Hiện tại: v${appVersion.versionName} (Mã ${appVersion.versionCode})"
                                    },
                                    color = if (hasNewOta) LumiasColors.EmeraldActive else p.muted,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (hasNewOta) FontWeight.SemiBold else FontWeight.Normal
                                )
                            }
                        }
                        if (hasNewOta) {
                            GlassPillBadge(
                                text = "Mới",
                                accentColor = LumiasColors.EmeraldActive
                            )
                            Spacer(Modifier.size(4.dp))
                        }
                        Icon(
                            imageVector = if (showOtaSection) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = p.muted,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    AnimatedVisibility(visible = showOtaSection) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            HorizontalDivider(color = p.divider)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Tự kiểm tra khi mở ứng dụng",
                                        color = p.ink,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Tự báo khi có phiên bản mới",
                                        color = p.muted,
                                        fontSize = 11.sp
                                    )
                                }
                                AppleSwitch(
                                    checked = config.otaAutoCheck,
                                    onCheckedChange = { enabled ->
                                        onSaveOtaConfig(SavedDeviceConfig.DEFAULT_OTA_SOURCE, enabled)
                                    }
                                )
                            }

                            Button(
                                onClick = {
                                    onCheckOtaUpdate(SavedDeviceConfig.DEFAULT_OTA_SOURCE)
                                },
                                enabled = !otaState.isChecking && !otaState.isDownloading,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = LumiasColors.AppleBlue),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (otaState.isChecking) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.size(8.dp))
                                    Text("Đang kiểm tra…", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                } else {
                                    Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text("Kiểm tra cập nhật", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            otaState.statusMessage?.let { msg ->
                                Text(
                                    text = msg,
                                    color = if (hasNewOta) LumiasColors.EmeraldActive else p.muted,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    lineHeight = 16.sp
                                )
                            }

                            otaState.error?.let { err ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = LumiasColors.CoralAlert.copy(alpha = 0.12f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = err,
                                        color = LumiasColors.CoralAlert,
                                        fontSize = 11.5.sp,
                                        lineHeight = 16.sp,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }

                            otaState.release?.takeIf { it.isNewer }?.let { rel ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = p.softBlueSurface,
                                    border = BorderStroke(1.dp, LumiasColors.EmeraldActive.copy(alpha = 0.4f)),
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
                                            Text(
                                                text = rel.title.ifBlank { "Phiên bản v${rel.versionName}" },
                                                color = p.ink,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (rel.apkSizeBytes > 0L) {
                                                val mb = rel.apkSizeBytes / (1024.0 * 1024.0)
                                                Text(
                                                    text = String.format(java.util.Locale.US, "%.1f MB", mb),
                                                    color = p.muted,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }

                                        if (rel.changelog.isNotBlank()) {
                                            Text(
                                                text = rel.changelog,
                                                color = p.ink.copy(alpha = 0.85f),
                                                fontSize = 12.sp,
                                                lineHeight = 17.sp
                                            )
                                        }

                                        if (otaState.isDownloading) {
                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                LinearProgressIndicator(
                                                    progress = { (otaState.downloadPercent.coerceIn(0, 100)) / 100f },
                                                    color = LumiasColors.EmeraldActive,
                                                    trackColor = p.inactiveTrack,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(6.dp)
                                                        .clip(RoundedCornerShape(50))
                                                )
                                                val dlMb = otaState.downloadedBytes / (1024.0 * 1024.0)
                                                val totText = if (otaState.totalBytes > 0L) {
                                                    String.format(java.util.Locale.US, " / %.1f MB", otaState.totalBytes / (1024.0 * 1024.0))
                                                } else ""
                                                Text(
                                                    text = String.format(java.util.Locale.US, "Đang tải: %d%% (%.1f MB%s)", otaState.downloadPercent, dlMb, totText),
                                                    color = p.muted,
                                                    fontSize = 11.sp
                                                )
                                            }
                                        }

                                        Button(
                                            onClick = onDownloadInstallOta,
                                            enabled = !otaState.isDownloading,
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = LumiasColors.EmeraldActive),
                                            contentPadding = PaddingValues(vertical = 10.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = if (otaState.downloadedApkFile != null) "Cài đặt ngay (v${rel.versionName})"
                                                else "Tải & Cài đặt v${rel.versionName}",
                                                fontSize = 13.5.sp,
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
        }
    }

    // Info/Warning Dialog: Qingping Bluetooth Alarm Clock
    if (showQingpingInfoDialog) {
        AlertDialog(
            onDismissRequest = { showQingpingInfoDialog = false },
            containerColor = p.sheetBg,
            title = {
                Text("Lưu ý dùng đồng hồ Qingping", color = p.ink, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    text = "• Đọc trực tiếp nhiệt độ & độ ẩm phòng qua Bluetooth (hoạt động song song kể cả khi đang mở app Qingping+).\n\n" +
                        "• Nên đặt đồng hồ cách điện thoại dưới 8 mét và bật Bluetooth.\n\n" +
                        "• Khi đã liên kết đồng hồ, ứng dụng chỉ dùng nhiệt độ phòng thực tế (không tự nhảy sang thời tiết ngoài trời để tránh tắt nhầm quạt).\n\n" +
                        "• Chế độ 'Luôn đọc' phản hồi tức thì nhưng tốn pin hơn 'Tự động' hoặc 'Xen kẽ'.",
                    color = p.muted,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = { showQingpingInfoDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = LumiasColors.AppleBlue)
                ) {
                    Text("Đã hiểu", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // Info/Warning Dialog: GPS & Fallback Weather
    if (showGpsInfoDialog) {
        AlertDialog(
            onDismissRequest = { showGpsInfoDialog = false },
            containerColor = p.sheetBg,
            title = {
                Text("Lưu ý Địa điểm GPS & Dự phòng", color = p.ink, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    text = "• Chỉ dùng để lấy nhiệt độ thời tiết ngoài trời khi bạn CHƯA liên kết đồng hồ Qingping.\n\n" +
                        "• Cần kết nối Internet và quyền Vị trí (nếu bật ưu tiên GPS).\n\n" +
                        "• Lưu ý: Nhiệt độ ngoài trời (nhất là ban đêm) có thể chênh lệch 5–10°C so với nhiệt độ thực tế trong phòng kín.",
                    color = p.muted,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = { showGpsInfoDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = LumiasColors.AppleBlue)
                ) {
                    Text("Đã hiểu", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // Confirm Disconnect Qingping Dialog
    if (showConfirmDisconnectQingping) {
        AlertDialog(
            onDismissRequest = { showConfirmDisconnectQingping = false },
            containerColor = p.sheetBg,
            title = {
                Text("Hủy liên kết đồng hồ Qingping?", color = p.ink, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    text = "Bạn có chắc muốn ngắt kết nối với ${config.qingpingName.ifBlank { "Đồng hồ Qingping" }} (${config.qingpingMac}) không? Ứng dụng sẽ dừng đọc nhiệt độ & độ ẩm phòng từ cảm biến này.",
                    color = p.muted,
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmDisconnectQingping = false
                        onClearQingping()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LumiasColors.CoralAlert)
                ) {
                    Text("Xác nhận hủy", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDisconnectQingping = false }) {
                    Text("Quay lại", color = p.muted, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    // Rename Fan Dialog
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

    if (showAddDeviceSheet) {
        AddDeviceSheet(
            config = config,
            onOpenQrLogin = onOpenQrLogin,
            onDeviceBound = { dev ->
                onDeviceBound(dev)
                Toast.makeText(context, "Đã thêm & kết nối ${dev.name} thành công!", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showAddDeviceSheet = false }
        )
    }

    if (showLogSheet) {
        val logSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showLogSheet = false },
            sheetState = logSheetState,
            containerColor = p.sheetBg
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Nhật ký kết nối",
                            color = p.ink,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Gói tin Wi-Fi LAN & Xiaomi Cloud",
                            color = p.muted,
                            fontSize = 12.5.sp
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            shape = CircleShape,
                            color = p.cardBg,
                            border = BorderStroke(1.dp, p.cardBorder),
                            onClick = onRefreshLogs,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Làm mới", tint = LumiasColors.AppleBlue, modifier = Modifier.size(18.dp))
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = p.cardBg,
                            border = BorderStroke(1.dp, p.cardBorder),
                            onClick = onClearLogs,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Xóa nhật ký", tint = p.muted, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = p.cardBg,
                    border = BorderStroke(1.dp, p.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 240.dp, max = 440.dp)
                ) {
                    if (logs.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Chưa có sự kiện nào được ghi nhận.",
                                color = p.muted,
                                fontSize = 13.sp
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(logs) { line ->
                                val color = when {
                                    line.contains("[Lỗi]") || line.contains("[Mất kết nối]") -> LumiasColors.CoralAlert
                                    line.contains("[LAN]") -> LumiasColors.EmeraldActive
                                    line.contains("[Cloud") || line.contains("[Lịch") -> LumiasColors.AppleBlue
                                    line.contains("[Nhiệt độ") -> LumiasColors.AmberCaution
                                    else -> p.ink
                                }
                                Text(
                                    text = line,
                                    color = color,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    lineHeight = 17.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsListRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badgeText: String? = null,
    onClick: () -> Unit
) {
    val p = LocalLumiasPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(p.softBlueSurface),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = LumiasColors.AppleBlue,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = p.ink,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = p.muted,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (badgeText != null) {
            GlassPillBadge(text = badgeText, accentColor = LumiasColors.AppleBlue)
        } else {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = p.muted,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun ServerChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val p = LocalLumiasPalette.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) LumiasColors.AppleBlue else p.subtleSurface,
        onClick = onClick,
        modifier = modifier.height(36.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                color = if (selected) Color.White else p.ink,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun WidgetPinMiniCard(
    sizeLabel: String,
    desc: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onPin: () -> Unit
) {
    val p = LocalLumiasPalette.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = p.subtleSurface,
        border = BorderStroke(1.dp, p.cardBorder),
        onClick = onPin,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(p.softBlueSurface),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = LumiasColors.AppleBlue, modifier = Modifier.size(18.dp))
            }
            Text(
                text = sizeLabel,
                color = p.ink,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = desc,
                color = p.muted,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
            Spacer(Modifier.height(2.dp))
            Surface(
                shape = RoundedCornerShape(50),
                color = LumiasColors.AppleBlue,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "+ Ghim",
                    color = Color.White,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = 5.dp)
                )
            }
        }
    }
}
