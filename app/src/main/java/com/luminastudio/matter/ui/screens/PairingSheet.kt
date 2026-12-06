package com.luminastudio.matter.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.luminastudio.matter.domain.model.DiscoveredBleDevice
import com.luminastudio.matter.domain.model.DiscoveredMdnsBulb
import com.luminastudio.matter.domain.model.MatterSetupPayload
import com.luminastudio.matter.matter.MatterPayloadParser
import com.luminastudio.matter.ui.theme.LuminaColors
import com.luminastudio.matter.ui.theme.LuminaIcons
import com.luminastudio.matter.ui.theme.MonoTabularReadout
import com.luminastudio.matter.ui.viewmodel.TransportError
import kotlinx.coroutines.delay
import java.util.concurrent.Executors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PairingSheet(
    discoveredBle: List<DiscoveredBleDevice>,
    discoveredMdns: List<DiscoveredMdnsBulb>,
    isScanningBle: Boolean,
    bleScanStartedAtMs: Long?,
    nearbyBleBeaconCount: Int,
    isPairingInProgress: Boolean,
    isNativeMatterStack: Boolean,
    savedWifiSsid: String,
    savedWifiPassphrase: String,
    pairingError: TransportError?,
    bleScanError: TransportError?,
    onClearPairingError: () -> Unit,
    onClearSavedWifi: () -> Unit,
    onBlePermissionDenied: () -> Unit,
    onStartBleScan: (discriminator: Int?, isShort: Boolean) -> Unit,
    onStopBleScan: () -> Unit,
    onCommissionBulb: (
        bulbName: String,
        payload: MatterSetupPayload,
        wifiSsid: String,
        wifiPassphrase: String,
        rememberWifiLocally: Boolean,
        bleAddress: String?
    ) -> Unit,
    onAddDemoBulb: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scrollState = rememberScrollState()
    val mtCodeFocusRequester = remember { FocusRequester() }
    val mtCodeBringIntoView = remember { BringIntoViewRequester() }

    var searchFirstMode by rememberSaveable { mutableStateOf(false) }
    var bulbName by rememberSaveable { mutableStateOf("Studio Bulb") }
    var rawPayload by rememberSaveable { mutableStateOf("") }
    var wifiSsid by rememberSaveable { mutableStateOf(savedWifiSsid) }
    var wifiPassphrase by rememberSaveable { mutableStateOf(savedWifiPassphrase) }
    var rememberWifiLocally by rememberSaveable { mutableStateOf(true) }
    var clearedSavedLocally by rememberSaveable { mutableStateOf(false) }
    var showWifiPassphrase by rememberSaveable { mutableStateOf(false) }
    var selectedBleAddress by rememberSaveable { mutableStateOf<String?>(null) }
    var showQrCamera by rememberSaveable { mutableStateOf(false) }
    var scanElapsedSec by remember { mutableIntStateOf(0) }
    var focusMtCodeTrigger by remember { mutableIntStateOf(0) }

    LaunchedEffect(savedWifiSsid, savedWifiPassphrase) {
        if (!clearedSavedLocally && wifiSsid.isEmpty() && wifiPassphrase.isEmpty() &&
            (savedWifiSsid.isNotEmpty() || savedWifiPassphrase.isNotEmpty())
        ) {
            wifiSsid = savedWifiSsid
            wifiPassphrase = savedWifiPassphrase
        }
    }

    val parsedResult = remember(rawPayload) {
        if (rawPayload.isBlank()) null else MatterPayloadParser.parse(rawPayload)
    }
    val validPayload = parsedResult?.getOrNull()
    val selectedDevice = remember(discoveredBle, selectedBleAddress) {
        discoveredBle.firstOrNull { it.address == selectedBleAddress }
    }

    LaunchedEffect(focusMtCodeTrigger) {
        if (focusMtCodeTrigger > 0) {
            delay(80L)
            runCatching { mtCodeBringIntoView.bringIntoView() }
            runCatching { mtCodeFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(isScanningBle, bleScanStartedAtMs) {
        if (isScanningBle) {
            val startedAt = bleScanStartedAtMs ?: System.currentTimeMillis()
            while (true) {
                scanElapsedSec = ((System.currentTimeMillis() - startedAt).coerceAtLeast(0L) / 1_000L).toInt()
                delay(1_000L)
            }
        } else {
            scanElapsedSec = 0
        }
    }

    LaunchedEffect(discoveredBle, validPayload) {
        if (selectedBleAddress == null) {
            val preferred = discoveredBle.firstOrNull { dev ->
                dev.matchesPayload || (validPayload != null && payloadMatchesDevice(validPayload, dev))
            } ?: discoveredBle.singleOrNull()
            if (preferred != null) {
                selectedBleAddress = preferred.address
            }
        }
    }

    val blePermissions = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        }
    }

    val blePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.all { it }) {
            val parsed = if (searchFirstMode) null else parsedResult?.getOrNull()
            onStartBleScan(parsed?.discriminator, parsed?.isShortDiscriminator ?: false)
        } else {
            onBlePermissionDenied()
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        showQrCamera = granted
    }

    fun triggerBleScan(usePayloadFilter: Boolean) {
        val allGranted = blePermissions.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
        if (allGranted) {
            val p = if (usePayloadFilter) parsedResult?.getOrNull() else null
            onStartBleScan(p?.discriminator, p?.isShortDiscriminator ?: false)
        } else {
            blePermissionLauncher.launch(blePermissions)
        }
    }

    fun selectDeviceForConnection(dev: DiscoveredBleDevice, focusMtInput: Boolean) {
        selectedBleAddress = dev.address
        if (focusMtInput && rawPayload.isBlank()) {
            focusMtCodeTrigger++
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            val isRotatingOrChangingConfig = context.findActivity()?.isChangingConfigurations == true
            if (!isRotatingOrChangingConfig) {
                onStopBleScan()
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LuminaColors.StudioSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Pair Matter Wi-Fi Bulb",
                        color = LuminaColors.InkPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (isNativeMatterStack) "Direct local Matter fabric" else "Standalone local mode",
                        color = LuminaColors.InkSecondary,
                        fontSize = 12.sp
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(44.dp)) {
                    Icon(LuminaIcons.Close, contentDescription = "Close", tint = LuminaColors.InkSecondary)
                }
            }

            // Workflow selector: Scan QR first OR Search nearby bulbs first without QR
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(LuminaColors.ObsidianCanvas)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                PairingWorkflowTab(
                    label = "Scan QR First",
                    selected = !searchFirstMode,
                    onClick = { searchFirstMode = false },
                    modifier = Modifier.weight(1f)
                )
                PairingWorkflowTab(
                    label = "Search Bulbs First",
                    selected = searchFirstMode,
                    onClick = {
                        searchFirstMode = true
                        if (!isScanningBle && discoveredBle.isEmpty()) {
                            val allGranted = blePermissions.all {
                                ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
                            }
                            if (allGranted) {
                                onStartBleScan(null, false)
                            }
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            // Local privacy notice
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(LuminaColors.ObsidianCanvas)
                    .border(1.dp, LuminaColors.HairlineBorder, RoundedCornerShape(14.dp))
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = LuminaIcons.Lock,
                    contentDescription = null,
                    tint = LuminaColors.StatusReachable,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Local-only commissioning: QR decoding, BLE discovery, and encrypted Wi-Fi credentials stay strictly on this device and go only to your bulb—never sent to Google or vendors.",
                    color = LuminaColors.InkSecondary,
                    fontSize = 12.sp
                )
            }

            if (!isNativeMatterStack) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(LuminaColors.StudioAmber.copy(alpha = 0.12f))
                        .border(1.dp, LuminaColors.StudioAmber.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "MATTER SDK STATUS · NOT LINKED",
                        style = MonoTabularReadout.copy(fontSize = 11.sp, color = LuminaColors.StudioAmber)
                    )
                    Text(
                        text = "This build has no compiled connectedhomeip archives in app/libs/. Attempting physical pairing will fail with ERR_MATTER_SDK_NOT_LINKED.",
                        color = LuminaColors.InkPrimary,
                        fontSize = 12.sp
                    )
                }
            }

            if (searchFirstMode) {
                // Step 1: Search nearby Matter bulbs without requiring QR first
                BleDiscoverySection(
                    title = "1. Search Nearby Bulbs (${discoveredBle.size})",
                    scanButtonLabel = if (isScanningBle) "Stop Scan" else "Search Bulbs",
                    discoveredBle = discoveredBle,
                    validPayload = validPayload,
                    selectedBleAddress = selectedBleAddress,
                    isScanningBle = isScanningBle,
                    scanElapsedSec = scanElapsedSec,
                    nearbyBleBeaconCount = nearbyBleBeaconCount,
                    bleScanError = bleScanError,
                    discoveredMdns = discoveredMdns,
                    showConnectAction = true,
                    onToggleScan = {
                        if (isScanningBle) onStopBleScan() else triggerBleScan(usePayloadFilter = false)
                    },
                    onSelectDevice = { dev -> selectDeviceForConnection(dev, focusMtInput = true) }
                )

                if (selectedBleAddress != null || rawPayload.isNotBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(LuminaColors.ElevatedSurface.copy(alpha = 0.5f))
                            .border(1.dp, LuminaColors.HairlineBorder, RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "2. Connect to Light Bulb",
                                color = LuminaColors.InkPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = selectedDevice?.let { dev ->
                                    "${dev.name ?: dev.address} · Disc ${dev.discriminator ?: "?"} — enter or scan its MT-code below to connect."
                                } ?: "Select a discovered bulb above, then enter its MT-code below.",
                                color = LuminaColors.InkSecondary,
                                fontSize = 12.sp
                            )
                        }

                        OutlinedTextField(
                            value = bulbName,
                            onValueChange = { bulbName = it },
                            label = { Text("Bulb name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        MtCodeInputSection(
                            rawPayload = rawPayload,
                            onRawPayloadChange = { rawPayload = it },
                            parsedResult = parsedResult,
                            selectedDevice = selectedDevice,
                            showQrCamera = showQrCamera,
                            onToggleQrCamera = {
                                val hasCam = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasCam) {
                                    showQrCamera = !showQrCamera
                                } else {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            },
                            onQrDecoded = { decoded ->
                                rawPayload = decoded
                                showQrCamera = false
                            },
                            inputModifier = Modifier
                                .bringIntoViewRequester(mtCodeBringIntoView)
                                .focusRequester(mtCodeFocusRequester),
                            helperWhenEmpty = "Put the MT-code (MT:...) or 11/21-digit code for this bulb here, or tap the QR icon to scan it."
                        )
                    }
                } else {
                    Text(
                        text = "Tap Search Bulbs above, then choose Connect on a bulb to enter its MT-code.",
                        color = LuminaColors.InkSecondary,
                        fontSize = 12.sp
                    )
                }
            } else {
                // Classic flow: Scan QR / Enter MT-code first (with BLE scan also available anytime)
                OutlinedTextField(
                    value = bulbName,
                    onValueChange = { bulbName = it },
                    label = { Text("Bulb name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                MtCodeInputSection(
                    rawPayload = rawPayload,
                    onRawPayloadChange = { rawPayload = it },
                    parsedResult = parsedResult,
                    selectedDevice = selectedDevice,
                    showQrCamera = showQrCamera,
                    onToggleQrCamera = {
                        val hasCam = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.CAMERA
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasCam) {
                            showQrCamera = !showQrCamera
                        } else {
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                    onQrDecoded = { decoded ->
                        rawPayload = decoded
                        showQrCamera = false
                    },
                    inputModifier = Modifier
                        .bringIntoViewRequester(mtCodeBringIntoView)
                        .focusRequester(mtCodeFocusRequester),
                    helperWhenEmpty = null
                )

                BleDiscoverySection(
                    title = "Nearby Matter BLE Bulbs (${discoveredBle.size})",
                    scanButtonLabel = if (isScanningBle) "Stop Scan" else "Scan BLE",
                    discoveredBle = discoveredBle,
                    validPayload = validPayload,
                    selectedBleAddress = selectedBleAddress,
                    isScanningBle = isScanningBle,
                    scanElapsedSec = scanElapsedSec,
                    nearbyBleBeaconCount = nearbyBleBeaconCount,
                    bleScanError = bleScanError,
                    discoveredMdns = discoveredMdns,
                    showConnectAction = false,
                    onToggleScan = {
                        if (isScanningBle) onStopBleScan() else triggerBleScan(usePayloadFilter = true)
                    },
                    onSelectDevice = { dev -> selectDeviceForConnection(dev, focusMtInput = false) }
                )
            }

            OutlinedTextField(
                value = wifiSsid,
                onValueChange = { wifiSsid = it },
                label = { Text("Local 2.4GHz Wi-Fi SSID") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = wifiPassphrase,
                onValueChange = { wifiPassphrase = it },
                label = { Text("Wi-Fi Passphrase") },
                visualTransformation = if (showWifiPassphrase) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    IconButton(onClick = { showWifiPassphrase = !showWifiPassphrase }) {
                        Icon(
                            imageVector = if (showWifiPassphrase) {
                                LuminaIcons.VisibilityOff
                            } else {
                                LuminaIcons.Visibility
                            },
                            contentDescription = if (showWifiPassphrase) {
                                "Hide Wi-Fi passphrase"
                            } else {
                                "Show Wi-Fi passphrase"
                            },
                            tint = LuminaColors.InkSecondary
                        )
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { rememberWifiLocally = !rememberWifiLocally }
                ) {
                    Checkbox(
                        checked = rememberWifiLocally,
                        onCheckedChange = { rememberWifiLocally = it }
                    )
                    Text(
                        text = "Save SSID & password locally (encrypted)",
                        color = LuminaColors.InkSecondary,
                        fontSize = 12.sp
                    )
                }
                if (savedWifiSsid.isNotBlank() || savedWifiPassphrase.isNotBlank()) {
                    TextButton(
                        onClick = {
                            clearedSavedLocally = true
                            wifiSsid = ""
                            wifiPassphrase = ""
                            onClearSavedWifi()
                        }
                    ) {
                        Text("Forget", fontSize = 12.sp, color = LuminaColors.InkSecondary)
                    }
                }
            }

            if (pairingError != null) {
                TransportErrorCard(error = pairingError)
            }

            if (selectedBleAddress != null && validPayload == null) {
                Text(
                    text = "Enter or scan the bulb's MT-code in the MT-code box above to connect.",
                    color = LuminaColors.StudioAmber,
                    fontSize = 12.sp
                )
            }

            Button(
                onClick = {
                    if (validPayload != null) {
                        clearedSavedLocally = !rememberWifiLocally
                        onClearPairingError()
                        onCommissionBulb(
                            bulbName,
                            validPayload,
                            wifiSsid,
                            wifiPassphrase,
                            rememberWifiLocally,
                            selectedBleAddress
                        )
                    }
                },
                enabled = validPayload != null && wifiSsid.isNotBlank() && !isPairingInProgress,
                colors = ButtonDefaults.buttonColors(
                    containerColor = LuminaColors.StudioAmber,
                    contentColor = LuminaColors.ObsidianCanvas
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                if (isPairingInProgress) {
                    CircularProgressIndicator(
                        color = LuminaColors.ObsidianCanvas,
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Commissioning Over BLE & Wi-Fi…", fontWeight = FontWeight.SemiBold)
                } else {
                    Text("Pair Bulb Over Matter / Wi-Fi", fontWeight = FontWeight.SemiBold)
                }
            }

            OutlinedButton(
                onClick = {
                    onAddDemoBulb(bulbName.ifBlank { "Studio Demo Bulb" })
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
            ) {
                Text("Add Local Demo Bulb (No Hardware Required)", fontSize = 13.sp, color = LuminaColors.InkPrimary)
            }

            Spacer(modifier = Modifier.height(18.dp))
        }
    }
}

@Composable
private fun PairingWorkflowTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(if (selected) LuminaColors.ElevatedSurface else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) LuminaColors.InkPrimary else LuminaColors.InkSecondary,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MtCodeInputSection(
    rawPayload: String,
    onRawPayloadChange: (String) -> Unit,
    parsedResult: Result<MatterSetupPayload>?,
    selectedDevice: DiscoveredBleDevice?,
    showQrCamera: Boolean,
    onToggleQrCamera: () -> Unit,
    onQrDecoded: (String) -> Unit,
    inputModifier: Modifier,
    helperWhenEmpty: String?
) {
    var showPinBuilder by rememberSaveable { mutableStateOf(false) }
    var setupPinInput by rememberSaveable { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = rawPayload,
                onValueChange = onRawPayloadChange,
                label = { Text("MT-code (MT:...) or 11/21-digit code") },
                placeholder = { Text("MT:...") },
                singleLine = true,
                modifier = inputModifier.weight(1f)
            )
            IconButton(
                onClick = onToggleQrCamera,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(LuminaColors.ElevatedSurface)
            ) {
                Icon(
                    imageVector = LuminaIcons.QrCodeScanner,
                    contentDescription = "Scan Matter QR locally",
                    tint = LuminaColors.StudioAmber
                )
            }
        }

        if (helperWhenEmpty != null && rawPayload.isBlank()) {
            Text(
                text = helperWhenEmpty,
                color = LuminaColors.InkSecondary,
                fontSize = 12.sp
            )
        }

        if (selectedDevice != null && selectedDevice.discriminator != null && rawPayload.isBlank()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(LuminaColors.ObsidianCanvas.copy(alpha = 0.7f))
                    .border(1.dp, LuminaColors.HairlineBorder, RoundedCornerShape(12.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Bluetooth only broadcasts Discriminator ${selectedDevice.discriminator} (not the secret Setup PIN), so the MT-code cannot be fetched automatically from the bulb.",
                    color = LuminaColors.InkSecondary,
                    fontSize = 11.sp
                )
                TextButton(
                    onClick = { showPinBuilder = !showPinBuilder },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Text(
                        text = if (showPinBuilder) "Hide PIN-to-MT builder" else "Have only the 8-digit Setup PIN? Build MT-code",
                        color = LuminaColors.StudioAmber,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                if (showPinBuilder) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = setupPinInput,
                            onValueChange = { input ->
                                setupPinInput = input.filter { it.isDigit() }.take(8)
                                pinError = null
                            },
                            label = { Text("8-digit Setup PIN") },
                            placeholder = { Text("e.g. 20202021") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = {
                                val pin = setupPinInput.toLongOrNull()
                                if (pin == null) {
                                    pinError = "Enter the bulb's numeric Setup PIN."
                                } else {
                                    MatterPayloadParser.encodeQrPayload(
                                        vendorId = selectedDevice.vendorId ?: 0,
                                        productId = selectedDevice.productId ?: 0,
                                        discriminator = selectedDevice.discriminator,
                                        setupPinCode = pin
                                    ).onSuccess { mt ->
                                        pinError = null
                                        showPinBuilder = false
                                        onRawPayloadChange(mt)
                                    }.onFailure { err ->
                                        pinError = err.message
                                    }
                                }
                            },
                            enabled = setupPinInput.isNotBlank(),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("Fill MT-Code", fontSize = 12.sp, color = LuminaColors.StudioAmber)
                        }
                    }
                    if (pinError != null) {
                        Text(
                            text = pinError!!,
                            color = LuminaColors.StatusOffline,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }

        if (showQrCamera) {
            LocalQrScannerPreview(
                onDecoded = { code ->
                    val trimmed = code.trim()
                    if (trimmed.uppercase().startsWith("MT:")) {
                        onQrDecoded(trimmed)
                    }
                }
            )
        }

        parsedResult?.onSuccess { payload ->
            val selectedDisc = selectedDevice?.discriminator
            val discMatchesSelected = selectedDevice == null || payloadMatchesDevice(payload, selectedDevice)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(LuminaColors.ElevatedSurface)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = if (selectedDevice != null && discMatchesSelected) {
                        "Decoded MT-code · Matches selected bulb"
                    } else {
                        "Decoded Matter Payload"
                    },
                    color = LuminaColors.StatusReachable,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Discriminator ${payload.discriminator} · PIN ${payload.setupPinCode} · VID 0x${payload.vendorId.toString(16).uppercase()}",
                    style = MonoTabularReadout.copy(fontSize = 12.sp, color = LuminaColors.InkPrimary)
                )
                if (selectedDevice != null && selectedDisc != null && !discMatchesSelected) {
                    Text(
                        text = "Note: MT-code discriminator (${payload.discriminator}) differs from selected bulb (Disc $selectedDisc). Verify this MT-code belongs to the selected bulb.",
                        color = LuminaColors.StudioAmber,
                        fontSize = 11.sp
                    )
                }
            }
        }?.onFailure { err ->
            Text(
                text = err.message ?: "Invalid Matter pairing payload",
                color = LuminaColors.StatusOffline,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun BleDiscoverySection(
    title: String,
    scanButtonLabel: String,
    discoveredBle: List<DiscoveredBleDevice>,
    validPayload: MatterSetupPayload?,
    selectedBleAddress: String?,
    isScanningBle: Boolean,
    scanElapsedSec: Int,
    nearbyBleBeaconCount: Int,
    bleScanError: TransportError?,
    discoveredMdns: List<DiscoveredMdnsBulb>,
    showConnectAction: Boolean,
    onToggleScan: () -> Unit,
    onSelectDevice: (DiscoveredBleDevice) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                color = LuminaColors.InkSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = onToggleScan,
                modifier = Modifier.height(44.dp)
            ) {
                Icon(LuminaIcons.BluetoothSearching, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(scanButtonLabel, fontSize = 12.sp)
            }
        }

        if (isScanningBle) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(LuminaColors.ElevatedSurface)
                    .border(1.dp, LuminaColors.StudioAmber.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LinearProgressIndicator(
                    color = LuminaColors.StudioAmber,
                    trackColor = LuminaColors.ObsidianCanvas,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Scanning BLE (${scanElapsedSec}s) · $nearbyBleBeaconCount nearby BLE beacon(s) heard · ${discoveredBle.size} Matter (0xFFF6)",
                    style = MonoTabularReadout.copy(fontSize = 11.sp, color = LuminaColors.InkPrimary)
                )
                if (scanElapsedSec >= 8 && discoveredBle.isEmpty()) {
                    Text(
                        text = if (nearbyBleBeaconCount > 0) {
                            "Phone Bluetooth is receiving beacons, but no Matter (0xFFF6) bulb is advertising yet. Power-cycle the bulb off/on to reopen its 15-min Matter pairing window (or confirm the bulb has a Matter QR/logo—non-Matter Tuya/Wi-Fi bulbs don't advertise 0xFFF6)."
                        } else {
                            "No BLE packets received yet. Confirm Bluetooth is on, Location is enabled (Android 11 and older), and keep the phone near the bulb."
                        },
                        color = LuminaColors.InkSecondary,
                        fontSize = 11.sp
                    )
                }
            }
        }

        if (discoveredBle.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                discoveredBle.forEach { dev ->
                    val selected = selectedBleAddress == dev.address
                    val matchesCurrentPayload = dev.matchesPayload ||
                        (validPayload != null && payloadMatchesDevice(validPayload, dev))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (selected) LuminaColors.StudioAmber.copy(alpha = 0.16f)
                                else LuminaColors.ElevatedSurface
                            )
                            .border(
                                1.dp,
                                if (selected) LuminaColors.StudioAmber else LuminaColors.HairlineBorder,
                                RoundedCornerShape(12.dp)
                            )
                            .clickable { onSelectDevice(dev) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = dev.name ?: dev.address,
                                color = LuminaColors.InkPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                            val vidPidText = buildString {
                                append(dev.address)
                                dev.vendorId?.let { vid ->
                                    append(" · VID 0x")
                                    append(vid.toString(16).uppercase().padStart(4, '0'))
                                }
                                dev.productId?.let { pid ->
                                    append(" · PID 0x")
                                    append(pid.toString(16).uppercase().padStart(4, '0'))
                                }
                                if (!dev.isConnectable) {
                                    append(" · Non-connectable")
                                }
                            }
                            Text(
                                text = vidPidText,
                                style = MonoTabularReadout.copy(fontSize = 10.sp, color = LuminaColors.InkSecondary)
                            )
                            if (matchesCurrentPayload) {
                                Text(
                                    text = "Matches MT-code",
                                    color = LuminaColors.StatusReachable,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "Disc ${dev.discriminator ?: "?"}",
                                style = MonoTabularReadout.copy(fontSize = 11.sp, color = LuminaColors.InkPrimary)
                            )
                            val signalLabel = when {
                                dev.rssi >= -60 -> "Strong"
                                dev.rssi >= -75 -> "Good"
                                dev.rssi >= -88 -> "Fair"
                                else -> "Weak"
                            }
                            Text(
                                text = "${dev.rssi} dBm · $signalLabel",
                                style = MonoTabularReadout.copy(fontSize = 10.sp, color = LuminaColors.InkSecondary)
                            )
                        }
                        if (showConnectAction) {
                            OutlinedButton(
                                onClick = { onSelectDevice(dev) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Text(
                                    text = if (selected) "Selected" else "Connect",
                                    fontSize = 11.sp,
                                    color = if (selected) LuminaColors.StudioAmber else LuminaColors.InkPrimary
                                )
                            }
                        }
                    }
                }
            }
        }

        if (bleScanError != null) {
            TransportErrorCard(error = bleScanError)
        }

        if (discoveredMdns.isNotEmpty()) {
            Text(
                text = "Local Wi-Fi mDNS (_matter._tcp.): ${discoveredMdns.size} node(s) visible",
                color = LuminaColors.InkMuted,
                fontSize = 12.sp
            )
        }
    }
}

private fun payloadMatchesDevice(payload: MatterSetupPayload, dev: DiscoveredBleDevice): Boolean {
    val disc = dev.discriminator ?: return false
    return if (payload.isShortDiscriminator) {
        (disc ushr 8) == (payload.discriminator and 0x0F)
    } else {
        disc == (payload.discriminator and 0x0FFF)
    }
}

@Composable
private fun TransportErrorCard(error: TransportError) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(LuminaColors.StatusOffline.copy(alpha = 0.14f))
            .border(1.dp, LuminaColors.StatusOffline.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = LuminaIcons.ErrorOutline,
            contentDescription = null,
            tint = LuminaColors.StatusOffline,
            modifier = Modifier.size(18.dp)
        )
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = error.code,
                style = MonoTabularReadout.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = LuminaColors.StatusOffline
                )
            )
            Text(
                text = error.message,
                color = LuminaColors.InkPrimary,
                fontSize = 12.sp
            )
        }
    }
}

/**
 * 100% offline CameraX + ZXing QR code analyzer. No Google ML Kit or cloud barcode API.
 */
@Composable
private fun LocalQrScannerPreview(onDecoded: (String) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    val reader = remember {
        MultiFormatReader().apply {
            setHints(mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)))
        }
    }

    DisposableEffect(Unit) {
        onDispose { executor.shutdown() }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(210.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(LuminaColors.ObsidianCanvas)
            .border(1.dp, LuminaColors.HairlineBorder, RoundedCornerShape(16.dp))
    ) {
        AndroidView(
            factory = { ctx ->
                val previewView = PreviewView(ctx)
                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                cameraProviderFuture.addListener({
                    val cameraProvider = cameraProviderFuture.get()
                    val preview = Preview.Builder().build().apply {
                        surfaceProvider = previewView.surfaceProvider
                    }
                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .apply {
                            setAnalyzer(executor) { imageProxy ->
                                try {
                                    val buffer = imageProxy.planes[0].buffer
                                    val bytes = ByteArray(buffer.remaining())
                                    buffer.get(bytes)
                                    val source = PlanarYUVLuminanceSource(
                                        bytes,
                                        imageProxy.width,
                                        imageProxy.height,
                                        0,
                                        0,
                                        imageProxy.width,
                                        imageProxy.height,
                                        false
                                    )
                                    val bitmap = BinaryBitmap(HybridBinarizer(source))
                                    val decoded = runCatching { reader.decodeWithState(bitmap).text }.getOrNull()
                                    if (!decoded.isNullOrBlank()) {
                                        ContextCompat.getMainExecutor(ctx).execute {
                                            onDecoded(decoded)
                                        }
                                    }
                                } finally {
                                    reader.reset()
                                    imageProxy.close()
                                }
                            }
                        }

                    runCatching {
                        cameraProvider.unbindAll()
                        cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            analysis
                        )
                    }
                }, ContextCompat.getMainExecutor(ctx))
                previewView
            },
            modifier = Modifier.matchParentSize()
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
