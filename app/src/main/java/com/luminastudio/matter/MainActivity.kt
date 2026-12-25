package com.luminastudio.matter

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import com.luminastudio.matter.ui.theme.LuminaIcons
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luminastudio.matter.ui.screens.PairingSheet
import com.luminastudio.matter.ui.screens.PresetsScreen
import com.luminastudio.matter.ui.screens.SchedulesScreen
import com.luminastudio.matter.ui.screens.StudioScreen
import com.luminastudio.matter.ui.theme.LuminaColors
import com.luminastudio.matter.ui.theme.LuminaStudioTheme
import com.luminastudio.matter.ui.viewmodel.BulbStudioViewModel

enum class LuminaTab(val label: String, val icon: ImageVector) {
    STUDIO("Studio", LuminaIcons.Lightbulb),
    PRESETS("Presets", LuminaIcons.Palette),
    SCHEDULES("Schedules", LuminaIcons.Schedule)
}

class MainActivity : ComponentActivity() {

    private val viewModel: BulbStudioViewModel by viewModels {
        val container = (application as LuminaApplication).container
        BulbStudioViewModel.Factory(
            repository = container.repository,
            bleScanner = container.bleScanner,
            mdnsBrowser = container.mdnsBrowser
        )
    }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            LuminaStudioTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                var activeTab by rememberSaveable { mutableStateOf(LuminaTab.STUDIO) }
                var showPairingSheet by rememberSaveable { mutableStateOf(false) }
                val snackbarHostState = remember { SnackbarHostState() }
                val lifecycleOwner = LocalLifecycleOwner.current

                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            viewModel.warmUpSelectedBulb()
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                var lastNoticeIsError by remember { mutableStateOf(false) }

                LaunchedEffect(state.notice) {
                    val notice = state.notice
                    if (notice != null && notice.message.isNotBlank()) {
                        lastNoticeIsError = notice.isError
                        snackbarHostState.showSnackbar(
                            message = notice.message,
                            actionLabel = if (notice.isError) "Dismiss" else null,
                            duration = if (notice.isError) SnackbarDuration.Long else SnackbarDuration.Short
                        )
                        viewModel.dismissToast()
                    }
                }

                Scaffold(
                    containerColor = LuminaColors.ObsidianCanvas,
                    snackbarHost = {
                        SnackbarHost(hostState = snackbarHostState) { data ->
                            val borderColor = if (lastNoticeIsError) {
                                LuminaColors.StatusOffline.copy(alpha = 0.6f)
                            } else {
                                LuminaColors.HairlineBorder
                            }
                            Snackbar(
                                modifier = Modifier
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                                    .border(1.dp, borderColor, RoundedCornerShape(16.dp)),
                                shape = RoundedCornerShape(16.dp),
                                containerColor = LuminaColors.StudioSurface,
                                contentColor = LuminaColors.InkPrimary,
                                action = data.visuals.actionLabel?.let { label ->
                                    {
                                        TextButton(onClick = { data.dismiss() }) {
                                            Text(
                                                text = label,
                                                color = LuminaColors.StudioAmber,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (lastNoticeIsError) {
                                        Icon(
                                            imageVector = LuminaIcons.ErrorOutline,
                                            contentDescription = null,
                                            tint = LuminaColors.StatusOffline,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Text(
                                        text = data.visuals.message,
                                        color = LuminaColors.InkPrimary,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        }
                    },
                    topBar = {
                        TopAppBar(
                            title = {
                                Text(
                                    text = "Lumina Studio",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = LuminaColors.InkPrimary
                                )
                            },
                            actions = {
                                IconButton(onClick = { showPairingSheet = true }) {
                                    Icon(
                                        imageVector = LuminaIcons.Add,
                                        contentDescription = "Pair Matter Bulb",
                                        tint = LuminaColors.StudioAmber
                                    )
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = LuminaColors.ObsidianCanvas
                            )
                        )
                    },
                    bottomBar = {
                        NavigationBar(containerColor = LuminaColors.StudioSurface) {
                            LuminaTab.entries.forEach { tab ->
                                val selected = activeTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { activeTab = tab },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = { Text(tab.label, fontSize = 11.sp) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = LuminaColors.StudioAmber,
                                        selectedTextColor = LuminaColors.StudioAmber,
                                        indicatorColor = LuminaColors.ElevatedSurface,
                                        unselectedIconColor = LuminaColors.InkSecondary,
                                        unselectedTextColor = LuminaColors.InkSecondary
                                    )
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    when (activeTab) {
                        LuminaTab.STUDIO -> StudioScreen(
                            state = state,
                            onSelectBulb = viewModel::selectBulb,
                            onTogglePower = viewModel::toggleBulbPower,
                            onToggleAll = viewModel::toggleAllBulbs,
                            onModeChange = viewModel::setBulbMode,
                            onHueSatChange = viewModel::updateHueAndSaturation,
                            onKelvinChange = viewModel::updateKelvin,
                            onBrightnessChange = viewModel::updateBrightness,
                            onApplyPreset = viewModel::applyPresetToSelected,
                            onSaveCurrentPreset = viewModel::saveCurrentAsPreset,
                            onRenameBulb = viewModel::renameBulb,
                            onRemoveBulb = viewModel::removeBulb,
                            onOpenPairing = { showPairingSheet = true },
                            modifier = Modifier.padding(innerPadding)
                        )

                        LuminaTab.PRESETS -> PresetsScreen(
                            presets = state.presets,
                            selectedBulb = state.selectedBulb,
                            onApplyToSelected = viewModel::applyPresetToSelected,
                            onApplyToAll = viewModel::applyPresetToAll,
                            onSavePreset = viewModel::saveOrUpdatePreset,
                            onDeletePreset = viewModel::deletePreset,
                            modifier = Modifier.padding(innerPadding)
                        )

                        LuminaTab.SCHEDULES -> SchedulesScreen(
                            schedules = state.schedules,
                            bulbs = state.bulbs,
                            onToggleSchedule = viewModel::toggleScheduleEnabled,
                            onSaveSchedule = viewModel::saveSchedule,
                            onDeleteSchedule = viewModel::deleteSchedule,
                            onRunNow = viewModel::runScheduleNow,
                            modifier = Modifier.padding(innerPadding)
                        )
                    }
                }

                if (showPairingSheet) {
                    PairingSheet(
                        discoveredBle = state.discoveredBleDevices,
                        discoveredMdns = state.discoveredMdnsBulbs,
                        isScanningBle = state.isScanningBle,
                        bleScanStartedAtMs = state.bleScanStartedAtMs,
                        nearbyBleBeaconCount = state.nearbyBleBeaconCount,
                        isPairingInProgress = state.isPairingInProgress,
                        isNativeMatterStack = state.isNativeMatterStack,
                        savedWifiSsid = state.savedWifiSsid,
                        savedWifiPassphrase = state.savedWifiPassphrase,
                        pairingError = state.pairingError,
                        bleScanError = state.bleScanError,
                        onClearPairingError = viewModel::clearPairingError,
                        onClearSavedWifi = viewModel::clearSavedWifiCredentials,
                        onBlePermissionDenied = viewModel::reportBlePermissionDenied,
                        onStartBleScan = viewModel::startBleScan,
                        onStopBleScan = viewModel::stopBleScan,
                        onCommissionBulb = { name, payload, ssid, pass, rememberLocally, bleAddr ->
                            viewModel.commissionMatterBulb(
                                bulbName = name,
                                payload = payload,
                                wifiSsid = ssid,
                                wifiPassphrase = pass,
                                rememberWifiLocally = rememberLocally,
                                bleAddress = bleAddr,
                                onSuccess = {
                                    viewModel.stopBleScan()
                                    showPairingSheet = false
                                }
                            )
                        },
                        onAddDemoBulb = viewModel::addDemoBulb,
                        onDismiss = {
                            viewModel.stopBleScan()
                            viewModel.clearPairingError()
                            showPairingSheet = false
                        }
                    )
                }
            }
        }
    }
}
