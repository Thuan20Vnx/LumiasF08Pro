package com.lumias.f08pro.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumias.f08pro.QrLoginUiState
import com.lumias.f08pro.cloud.XiaomiDeviceCredential
import com.lumias.f08pro.ui.components.GlassPillBadge
import com.lumias.f08pro.ui.theme.LumiasColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QrXiaomiSheet(
    state: QrLoginUiState,
    onSelectServer: (String) -> Unit,
    onRetry: () -> Unit,
    onSelectDevice: (XiaomiDeviceCredential) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    LaunchedEffect(Unit) {
        if (state.qrBitmap == null && !state.isLoading && state.loginResult == null) {
            onRetry()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFFF6F9FE)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Đăng nhập QR Xiaomi",
                color = LumiasColors.DeepInk,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )

            // Server switcher (Default VN/SG)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (state.server != "cn") LumiasColors.AppleBlue else Color(0xFFE2E8F0),
                    onClick = { onSelectServer("sg") },
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "Việt Nam / Quốc tế (SG)",
                            color = if (state.server != "cn") Color.White else LumiasColors.DeepInk,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (state.server == "cn") LumiasColors.AppleBlue else Color(0xFFE2E8F0),
                    onClick = { onSelectServer("cn") },
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "Trung Quốc (CN)",
                            color = if (state.server == "cn") Color.White else LumiasColors.DeepInk,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Important warning not to remove from Mi Home
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = LumiasColors.AmberCaution.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, LumiasColors.AmberCaution.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = LumiasColors.AmberCaution,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Lưu ý: Không xóa quạt khỏi app Mi Home sau khi kết nối để tránh thiết bị tự đổi token mới.",
                        color = LumiasColors.DeepInk,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp
                    )
                }
            }

            if (state.loginResult != null) {
                val devices = state.loginResult.devices
                Text(
                    text = if (devices.isEmpty()) {
                        "Không tìm thấy thiết bị nào ở máy chủ ${state.server.uppercase()}. Hãy thử đổi vùng VN/SG ↔ CN."
                    } else {
                        "Chọn quạt Lumias F08 Pro của bạn:"
                    },
                    color = LumiasColors.MutedSteel,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(devices) { dev ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (dev.isLumiasF08Pro) Color(0xFFE6F0FF) else Color.White,
                            border = BorderStroke(
                                width = if (dev.isLumiasF08Pro) 1.5.dp else 1.dp,
                                color = if (dev.isLumiasF08Pro) LumiasColors.AppleBlue else Color(0xFFE2E8F0)
                            ),
                            onClick = { onSelectDevice(dev) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = dev.name,
                                        color = LumiasColors.DeepInk,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${dev.model}  •  IP: ${dev.localIp.ifBlank { "Cloud" }}",
                                        color = LumiasColors.MutedSteel,
                                        fontSize = 11.5.sp
                                    )
                                }
                                if (dev.isLumiasF08Pro) {
                                    GlassPillBadge(
                                        text = "F08 Pro",
                                        accentColor = LumiasColors.AppleBlue
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (state.isLoading) {
                Box(
                    modifier = Modifier
                        .size(200.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.White),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = LumiasColors.AppleBlue)
                }
                Text(
                    text = state.statusText,
                    color = LumiasColors.MutedSteel,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
            } else if (state.error != null) {
                Text(
                    text = state.error,
                    color = LumiasColors.CoralAlert,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = onRetry,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = LumiasColors.AppleBlue)
                ) {
                    Text("Tạo lại mã QR", fontWeight = FontWeight.SemiBold)
                }
            } else if (state.qrBitmap != null) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier.size(216.dp)
                ) {
                    Image(
                        bitmap = state.qrBitmap.asImageBitmap(),
                        contentDescription = "Mã QR đăng nhập Xiaomi",
                        modifier = Modifier.padding(12.dp)
                    )
                }
                Text(
                    text = state.statusText,
                    color = LumiasColors.MutedSteel,
                    fontSize = 12.5.sp,
                    textAlign = TextAlign.Center
                )
                if (!state.loginUrl.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(state.loginUrl)))
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInBrowser,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.size(8.dp))
                        Text("Mở trang xác nhận ngay trên máy này", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
