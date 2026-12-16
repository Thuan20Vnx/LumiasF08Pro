package com.lumias.f08pro

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlin.math.abs
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.lumias.f08pro.ui.components.AmbientGlassBackground
import com.lumias.f08pro.ui.components.LiquidGlassBottomBar
import com.lumias.f08pro.ui.components.LiquidNavItem
import com.lumias.f08pro.ui.screens.ModesTimerScreen
import com.lumias.f08pro.ui.screens.OverviewScreen
import com.lumias.f08pro.ui.screens.QrXiaomiSheet
import com.lumias.f08pro.ui.screens.SettingsScreen
import com.lumias.f08pro.ui.theme.LumiasTheme
import com.lumias.f08pro.ui.theme.resolveIsDark
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: FanViewModel by viewModels()

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* optional */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        viewModel.startForegroundKeepAliveIfEnabled()

        setContent {
            val config by viewModel.config.collectAsState()
            val isDark = resolveIsDark(config.themeMode)
            val view = LocalView.current
            SideEffect {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !isDark
                controller.isAppearanceLightNavigationBars = !isDark
            }

            LumiasTheme(
                themeMode = config.themeMode,
                backgroundPreset = config.backgroundPreset
            ) {
                LumiasF08ProApp(viewModel = viewModel)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.setUiActive(true)
    }

    override fun onStop() {
        super.onStop()
        viewModel.setUiActive(false)
    }
}

@Composable
fun LumiasF08ProApp(viewModel: FanViewModel) {
    val snapshot by viewModel.snapshot.collectAsState()
    val config by viewModel.config.collectAsState()
    val logs by viewModel.logs.collectAsState()
    val qrState by viewModel.qrState.collectAsState()
    val otaState by viewModel.otaState.collectAsState()

    var showQrSheet by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.checkOtaUpdateOnLaunchIfEnabled()
    }

    val navItems = remember {
        listOf(
            LiquidNavItem("Tổng quan", Icons.Rounded.Air),
            LiquidNavItem("Chế độ", Icons.Rounded.Tune),
            LiquidNavItem("Cài đặt", Icons.Rounded.Settings)
        )
    }

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { navItems.size })
    var pendingTabIndex by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()

    fun navigateToTab(index: Int) {
        val target = index.coerceIn(0, navItems.lastIndex)
        if (target == pagerState.currentPage && pendingTabIndex == null) return
        pendingTabIndex = target
        scope.launch {
            try {
                // Jump cleanly without dragging across the middle page when going 2 <-> 0
                if (abs(target - pagerState.currentPage) > 1) {
                    pagerState.scrollToPage(target)
                } else {
                    pagerState.animateScrollToPage(target)
                }
            } finally {
                pendingTabIndex = null
            }
        }
    }

    AmbientGlassBackground(preset = config.backgroundPreset) {
        Box(modifier = Modifier.fillMaxSize()) {
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 2,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                when (page) {
                    0 -> OverviewScreen(
                        snapshot = snapshot,
                        config = config,
                        onTogglePower = viewModel::togglePower,
                        onSelectLevel = viewModel::setFanLevel,
                        onStepLevel = viewModel::stepFanLevel,
                        onSelectWindStyle = viewModel::setWindControlStyle,
                        onToggleMode = { viewModel.fanManager.toggleMode() },
                        onToggleSwing = { viewModel.fanManager.toggleHorizontalSwing() },
                        onToggleLed = { viewModel.setIndicatorLight(!snapshot.indicatorLight) },
                        onRefresh = viewModel::refreshNow,
                        onOpenQrLogin = {
                            showQrSheet = true
                            viewModel.startQrLogin(config.server)
                        },
                        onOpenTimerTab = {
                            navigateToTab(1)
                        },
                        onSwitchFan = viewModel::switchActiveFan,
                        onRenameFan = viewModel::renameFan
                    )

                    1 -> ModesTimerScreen(
                        snapshot = snapshot,
                        config = config,
                        onSelectMode = viewModel::setMode,
                        onToggleSwing = viewModel::setHorizontalSwing,
                        onToggleLed = viewModel::setIndicatorLight,
                        onSetTimerMinutes = viewModel::setTimerMinutes,
                        onCancelTimer = viewModel::cancelTimer,
                        onSetTimerOnMinutes = viewModel::setTimerOnMinutes,
                        onCancelTimerOn = viewModel::cancelTimerOn,
                        onUpsertScheduleRule = viewModel::upsertScheduleRule,
                        onToggleScheduleRule = viewModel::toggleScheduleRule,
                        onDeleteScheduleRule = viewModel::deleteScheduleRule,
                        onStartCycle = viewModel::startCycle,
                        onStopCycle = viewModel::stopCycle,
                        onUpdateTempAuto = viewModel::updateTempAutoConfig,
                        onUpsertTempRange = viewModel::upsertTempRangeRule,
                        onDeleteTempRange = viewModel::deleteTempRangeRule,
                        onResetTempRanges = viewModel::resetTempRangeRulesToDefault,
                        onSelectComfortSensitivity = viewModel::setTempComfortSensitivity,
                        onResetSmartLearning = viewModel::resetSmartTempLearning,
                        onRefreshTemp = viewModel::refreshTemperatureNow,
                        onEnableKeepAlive = { viewModel.setKeepAlive247(true) }
                    )

                    2 -> SettingsScreen(
                        snapshot = snapshot,
                        config = config,
                        logs = logs,
                        otaState = otaState,
                        onOpenQrLogin = {
                            showQrSheet = true
                            viewModel.startQrLogin(config.server)
                        },
                        onDeviceBound = viewModel::bindDeviceFromProvisioning,
                        onLogoutMiAccount = viewModel::logoutMiAccount,
                        onSwitchFan = viewModel::switchActiveFan,
                        onRenameFan = viewModel::renameFan,
                        onRemoveFan = viewModel::removeFan,
                        onSaveManual = viewModel::saveManualConfig,
                        onClearConfig = viewModel::clearConfig,
                        onToggleCloud = { enabled ->
                            if (enabled && !config.hasCloudCredentials) {
                                viewModel.setCloudEnabled(true)
                                showQrSheet = true
                                viewModel.startQrLogin(config.server)
                            } else {
                                viewModel.setCloudEnabled(enabled)
                            }
                        },
                        onToggleKeepAlive = viewModel::setKeepAlive247,
                        onSelectKeepAliveMode = viewModel::setKeepAliveMode,
                        onSelectThemeMode = viewModel::setThemeMode,
                        onSelectBackgroundPreset = viewModel::setBackgroundPreset,
                        onUpdateQingpingSync = viewModel::updateQingpingSyncConfig,
                        onBindQingping = viewModel::bindQingpingSensor,
                        onClearQingping = viewModel::clearQingpingSensor,
                        onUpdateLocationFallback = viewModel::updateLocationFallbackConfig,
                        onRefreshTemp = viewModel::refreshTemperatureNow,
                        onRefreshLogs = viewModel::refreshNow,
                        onClearLogs = viewModel::clearLogs,
                        onSaveOtaConfig = viewModel::saveOtaConfig,
                        onCheckOtaUpdate = { src -> viewModel.checkForOtaUpdate(src) },
                        onDownloadInstallOta = viewModel::downloadAndInstallOta
                    )
                }
            }

            LiquidGlassBottomBar(
                items = navItems,
                selectedIndex = pendingTabIndex ?: pagerState.currentPage,
                onSelect = ::navigateToTab,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }

    if (showQrSheet) {
        QrXiaomiSheet(
            state = qrState,
            onSelectServer = viewModel::selectQrServer,
            onRetry = { viewModel.startQrLogin(qrState.server) },
            onSelectDevice = { dev ->
                viewModel.selectDeviceFromQr(dev)
                showQrSheet = false
            },
            onDismiss = {
                showQrSheet = false
                viewModel.resetQrState()
            }
        )
    }
}
