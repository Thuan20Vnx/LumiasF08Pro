package com.lumias.f08pro.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.lumias.f08pro.cloud.XiaomiCloudClient
import com.lumias.f08pro.cloud.XiaomiDeviceCredential
import com.lumias.f08pro.data.SavedDeviceConfig
import com.lumias.f08pro.network.MiHomeProvisioner
import com.lumias.f08pro.ui.theme.LumiasColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddDeviceSheet(
    config: SavedDeviceConfig,
    onOpenQrLogin: () -> Unit,
    onDeviceBound: (XiaomiDeviceCredential) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var isBusy by remember { mutableStateOf(false) }
    var bindKey by remember { mutableStateOf("") }
    var homeSsid by remember { mutableStateOf("") }
    var homePass by remember { mutableStateOf("") }
    var provisionedDid by remember { mutableStateOf("") }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var scannedWifiList by remember { mutableStateOf<List<Pair<String, Int>>>(emptyList()) }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun scanNearby24GhzWifi() {
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return
        runCatching { wm.startScan() }
        val results = runCatching { wm.scanResults }.getOrDefault(emptyList())
        val filtered = results
            .filter { it.frequency in 2400..2500 && !it.SSID.isNullOrBlank() && !it.SSID.contains("_miap", ignoreCase = true) }
            .groupBy { it.SSID }
            .map { (ssid, list) -> ssid to (list.maxOfOrNull { it.level } ?: -100) }
            .sortedByDescending { it.second }
            .take(8)
        scannedWifiList = filtered
    }

    val locationPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            scanNearby24GhzWifi()
        } else {
            errorMsg = "Cần quyền Vị trí để quét danh sách Wi-Fi 2.4GHz xung quanh."
        }
    }

    fun triggerWifiScan() {
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            scanNearby24GhzWifi()
        } else {
            locationPermLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    LaunchedEffect(bindKey) {
        if (bindKey.isNotBlank()) {
            val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
            if (hasPerm) scanNearby24GhzWifi()
        }
    }

    val hasMiSession = config.userId.isNotBlank() && config.ssecurity.isNotBlank() && config.serviceToken.isNotBlank()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFFF6F9FE)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AddCircleOutline,
                    contentDescription = null,
                    tint = LumiasColors.AppleBlue,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "Thêm quạt mới (Thay Mi Home)",
                    color = LumiasColors.DeepInk,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            if (!hasMiSession) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFEBF3FE),
                    border = BorderStroke(1.dp, Color(0x44007AFF)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Cần đăng nhập tài khoản Mi 1 lần trước khi thêm quạt mới để lấy mã ghép nối (bind_key).",
                            color = LumiasColors.DeepInk,
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        )
                        Button(
                            onClick = {
                                onDismiss()
                                onOpenQrLogin()
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = LumiasColors.AppleBlue),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(8.dp))
                            Text("Đăng nhập QR Xiaomi", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            } else {
                // Step 1: Fetch bind_key from Xiaomi Cloud while online
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (bindKey.isNotBlank()) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = LumiasColors.EmeraldActive,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = "Bước 1: Xin mã ghép nối (khi có Internet)",
                                color = LumiasColors.DeepInk,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (bindKey.isNotBlank()) {
                            Text(
                                text = "UID: ${config.userId}  •  bind_key: $bindKey",
                                color = LumiasColors.AppleBlue,
                                fontSize = 11.5.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }

                        Button(
                            onClick = {
                                isBusy = true
                                errorMsg = null
                                statusMsg = "Đang xin mã bind_key từ Xiaomi (${config.server.uppercase()})…"
                                scope.launch {
                                    runCatching {
                                        val client = XiaomiCloudClient()
                                        client.restoreSession(config.userId, config.ssecurity, config.serviceToken)
                                        client.getBindKey(config.server)
                                    }.onSuccess { key ->
                                        bindKey = key
                                        isBusy = false
                                        statusMsg = "Đã lấy mã bind_key! Chuyển sang Bước 2 để nối vào Wi-Fi của quạt."
                                    }.onFailure { e ->
                                        isBusy = false
                                        statusMsg = null
                                        errorMsg = e.message ?: "Không lấy được bind_key"
                                    }
                                }
                            },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = LumiasColors.AppleBlue),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (bindKey.isBlank()) "Lấy mã ghép nối (bind_key)" else "Lấy lại mã ghép nối",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                // Step 2: Connect to Fan AP & send miIO.config_router with uid + bind_key
                if (bindKey.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Bước 2: Nạp Wi-Fi nhà & gắn tài khoản Mi",
                                color = LumiasColors.DeepInk,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Reset Wi-Fi trên quạt → Mở Wi-Fi nối vào sóng của quạt (nwt-fan-zlhw_miap…) → nhập Wi-Fi 2.4GHz nhà bên dưới:",
                                color = LumiasColors.MutedSteel,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        runCatching { context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Wifi, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(5.dp))
                                    Text("Mở Wi-Fi", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                }

                                OutlinedButton(
                                    onClick = { triggerWifiScan() },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    modifier = Modifier.weight(1.2f)
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(5.dp))
                                    Text("Quét Wi-Fi 2.4G", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                }
                            }

                            if (scannedWifiList.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Chạm chọn Wi-Fi 2.4GHz nhà bạn:",
                                        color = LumiasColors.MutedSteel,
                                        fontSize = 11.5.sp
                                    )
                                    scannedWifiList.forEach { (ssid, rssi) ->
                                        val selected = homeSsid == ssid
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (selected) Color(0xFFE6F0FF) else Color(0xFFF4F7FC),
                                            border = BorderStroke(
                                                1.dp,
                                                if (selected) LumiasColors.AppleBlue else Color(0xFFE2E8F0)
                                            ),
                                            onClick = { homeSsid = ssid },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = ssid,
                                                    color = if (selected) LumiasColors.AppleBlue else LumiasColors.DeepInk,
                                                    fontSize = 13.sp,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                                )
                                                Text(
                                                    text = "${rssi} dBm",
                                                    color = LumiasColors.MutedSteel,
                                                    fontSize = 11.sp,
                                                    fontFamily = FontFamily.Monospace
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = homeSsid,
                                onValueChange = { homeSsid = it },
                                label = { Text("Tên Wi-Fi 2.4GHz nhà bạn") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = homePass,
                                onValueChange = { homePass = it },
                                label = { Text("Mật khẩu Wi-Fi nhà") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Button(
                                onClick = {
                                    isBusy = true
                                    errorMsg = null
                                    statusMsg = "Đang quét quạt AP và nạp Wi-Fi + bind_key…"
                                    scope.launch {
                                        runCatching {
                                            val probe = MiHomeProvisioner.probeApFan(context)
                                            val uidLong = config.userId.toLongOrNull() ?: 0L
                                            val reply = MiHomeProvisioner.sendConfigRouter(
                                                context = context,
                                                probe = probe,
                                                homeSsid = homeSsid.trim(),
                                                homePassword = homePass,
                                                miUid = uidLong,
                                                bindKey = bindKey,
                                                server = config.server
                                            )
                                            probe.did to reply
                                        }.onSuccess { (did, reply) ->
                                            provisionedDid = did
                                            isBusy = false
                                            statusMsg = "Quạt DID=$did đã nhận Wi-Fi & bind_key ($reply)! Hãy nối điện thoại lại Wi-Fi nhà rồi bấm Bước 3."
                                        }.onFailure { e ->
                                            isBusy = false
                                            statusMsg = null
                                            errorMsg = e.message ?: "Nạp Wi-Fi thất bại"
                                        }
                                    }
                                },
                                enabled = !isBusy && homeSsid.isNotBlank(),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = LumiasColors.EmeraldActive),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 11.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Nạp Wi-Fi & Ghép nối quạt", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Step 3: Reconnect to home Wi-Fi & fetch permanent LAN IP + Token from Xiaomi Cloud
                if (provisionedDid.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Bước 3: Hoàn tất & lấy Token LAN vĩnh viễn",
                                color = LumiasColors.DeepInk,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Đảm bảo điện thoại đã nối lại Wi-Fi nhà (có Internet), chờ 5 giây để quạt lên mạng rồi bấm nút dưới:",
                                color = LumiasColors.MutedSteel,
                                fontSize = 12.sp
                            )
                            Button(
                                onClick = {
                                    isBusy = true
                                    errorMsg = null
                                    statusMsg = "Đang đồng bộ quạt DID=$provisionedDid từ Xiaomi Cloud…"
                                    scope.launch {
                                        var matched: XiaomiDeviceCredential? = null
                                        var lastErr: String? = null
                                        val client = XiaomiCloudClient()
                                        client.restoreSession(config.userId, config.ssecurity, config.serviceToken)
                                        for (attempt in 1..6) {
                                            runCatching {
                                                withContext(Dispatchers.IO) { client.fetchDevices(config.server) }
                                            }.onSuccess { list ->
                                                matched = list.firstOrNull { it.did == provisionedDid }
                                                    ?: list.firstOrNull { it.isLumiasF08Pro }
                                            }.onFailure { e ->
                                                lastErr = e.message
                                            }
                                            if (matched != null) break
                                            delay(2500L)
                                        }
                                        isBusy = false
                                        val dev = matched
                                        if (dev != null) {
                                            onDeviceBound(dev)
                                            onDismiss()
                                        } else {
                                            statusMsg = null
                                            errorMsg = lastErr ?: "Chưa thấy quạt xuất hiện trên tài khoản Mi. Chờ thêm vài giây rồi bấm thử lại."
                                        }
                                    }
                                },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = LumiasColors.DeepSapphire),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 11.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Hoàn tất & Kết nối quạt", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            if (isBusy) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        color = LumiasColors.AppleBlue,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.size(10.dp))
                    Text(
                        text = statusMsg ?: "Đang xử lý…",
                        color = LumiasColors.MutedSteel,
                        fontSize = 12.5.sp
                    )
                }
            } else if (!statusMsg.isNullOrBlank()) {
                Text(
                    text = statusMsg!!,
                    color = LumiasColors.EmeraldActive,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            if (!errorMsg.isNullOrBlank()) {
                Text(
                    text = errorMsg!!,
                    color = LumiasColors.CoralAlert,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp
                )
            }
        }
    }
}
