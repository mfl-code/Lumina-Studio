package com.luminastudio.matter.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.luminastudio.matter.data.repository.LuminaRepository
import com.luminastudio.matter.domain.model.ColorPreset
import com.luminastudio.matter.domain.model.CommissionedBulb
import com.luminastudio.matter.domain.model.DiscoveredBleDevice
import com.luminastudio.matter.domain.model.DiscoveredMdnsBulb
import com.luminastudio.matter.domain.model.LightMode
import com.luminastudio.matter.domain.model.LightingSchedule
import com.luminastudio.matter.domain.model.MatterSetupPayload
import com.luminastudio.matter.matter.BleCommissioningScanner
import com.luminastudio.matter.matter.BleScanEvent
import com.luminastudio.matter.matter.LocalMdnsBrowser
import com.luminastudio.matter.matter.toErrorCodeAndMessage
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TransportError(
    val code: String,
    val message: String
)

data class StudioNotice(
    val message: String,
    val isError: Boolean = false
)

data class StudioUiState(
    val bulbs: List<CommissionedBulb> = emptyList(),
    val selectedNodeId: Long? = null,
    val presets: List<ColorPreset> = emptyList(),
    val schedules: List<LightingSchedule> = emptyList(),
    val discoveredBleDevices: List<DiscoveredBleDevice> = emptyList(),
    val discoveredMdnsBulbs: List<DiscoveredMdnsBulb> = emptyList(),
    val isScanningBle: Boolean = false,
    val bleScanStartedAtMs: Long? = null,
    val nearbyBleBeaconCount: Int = 0,
    val isPairingInProgress: Boolean = false,
    val isNativeMatterStack: Boolean = false,
    val savedWifiSsid: String = "",
    val savedWifiPassphrase: String = "",
    val pairingError: TransportError? = null,
    val bleScanError: TransportError? = null,
    val notice: StudioNotice? = null
) {
    val selectedBulb: CommissionedBulb?
        get() = bulbs.firstOrNull { it.nodeId == selectedNodeId } ?: bulbs.firstOrNull()
}

class BulbStudioViewModel(
    private val repository: LuminaRepository,
    private val bleScanner: BleCommissioningScanner,
    private val mdnsBrowser: LocalMdnsBrowser
) : ViewModel() {

    private val selectedNodeIdFlow = MutableStateFlow(repository.getLastSelectedNodeId())
    private val bleDevicesFlow = MutableStateFlow<List<DiscoveredBleDevice>>(emptyList())
    private val mdnsBulbsFlow = MutableStateFlow<List<DiscoveredMdnsBulb>>(emptyList())
    private val isScanningBleFlow = MutableStateFlow(false)
    private val bleScanStartedAtMsFlow = MutableStateFlow<Long?>(null)
    private val nearbyBleCountFlow = MutableStateFlow(0)
    private val isPairingFlow = MutableStateFlow(false)
    private val pairingErrorFlow = MutableStateFlow<TransportError?>(null)
    private val bleScanErrorFlow = MutableStateFlow<TransportError?>(null)
    private val toastFlow = MutableStateFlow<StudioNotice?>(null)
    private val savedWifiFlow = MutableStateFlow(repository.getSavedWifiCredentials())
    private val pendingRevertSnapshots = mutableMapOf<Long, CommissionedBulb>()

    private var bleScanJob: Job? = null
    private var mdnsScanJob: Job? = null
    private var pendingMatterJob: Job? = null
    private var warmUpJob: Job? = null
    private var lastWarmUpNodeId: Long? = null
    private var lastWarmUpMs: Long = 0L
    private var lastMatterSendMs: Long = 0L

    val uiState: StateFlow<StudioUiState> = combine(
        repository.bulbs,
        selectedNodeIdFlow,
        repository.presets,
        repository.schedules,
        combine(
            bleDevicesFlow,
            mdnsBulbsFlow,
            combine(isScanningBleFlow, bleScanStartedAtMsFlow) { scanning, startedAt -> scanning to startedAt },
            nearbyBleCountFlow,
            combine(isPairingFlow, pairingErrorFlow, bleScanErrorFlow, toastFlow, savedWifiFlow) { pairing, pErr, bErr, toast, savedWifi ->
                FeedbackState(pairing, pErr, bErr, toast, savedWifi)
            }
        ) { ble, mdns, scanState, beaconCount, feedback ->
            DiscoveryAndFeedback(
                ble = ble,
                mdns = mdns,
                scanning = scanState.first,
                scanStartedAtMs = scanState.second,
                beaconCount = beaconCount,
                pairing = feedback.pairing,
                savedWifiSsid = feedback.savedWifi.first,
                savedWifiPassphrase = feedback.savedWifi.second,
                pairingError = feedback.pairingError,
                bleScanError = feedback.bleScanError,
                toast = feedback.toast
            )
        }
    ) { bulbs, selectedId, presets, schedules, extra ->
        val resolvedSelected = selectedId?.takeIf { id -> bulbs.any { it.nodeId == id } }
            ?: bulbs.firstOrNull()?.nodeId
        StudioUiState(
            bulbs = bulbs,
            selectedNodeId = resolvedSelected,
            presets = presets,
            schedules = schedules,
            discoveredBleDevices = extra.ble,
            discoveredMdnsBulbs = extra.mdns,
            isScanningBle = extra.scanning,
            bleScanStartedAtMs = extra.scanStartedAtMs,
            nearbyBleBeaconCount = extra.beaconCount,
            isPairingInProgress = extra.pairing,
            isNativeMatterStack = repository.isNativeMatterStack,
            savedWifiSsid = extra.savedWifiSsid,
            savedWifiPassphrase = extra.savedWifiPassphrase,
            pairingError = extra.pairingError,
            bleScanError = extra.bleScanError,
            notice = extra.toast
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = StudioUiState(
            isNativeMatterStack = repository.isNativeMatterStack,
            savedWifiSsid = savedWifiFlow.value.first,
            savedWifiPassphrase = savedWifiFlow.value.second
        )
    )

    init {
        startMdnsDiscovery()
        viewModelScope.launch {
            val loadedBulbs = repository.bulbs.first { it.isNotEmpty() }
            val initial = selectedNodeIdFlow.value?.let { id -> loadedBulbs.firstOrNull { it.nodeId == id } }
                ?: loadedBulbs.firstOrNull()
            if (initial != null && !initial.isSimulated) {
                warmUpBulb(initial.nodeId, force = false)
            }
        }
    }

    fun selectBulb(nodeId: Long) {
        selectedNodeIdFlow.value = nodeId
        repository.setLastSelectedNodeId(nodeId)
        warmUpBulb(nodeId, force = true)
    }

    fun warmUpSelectedBulb(force: Boolean = false) {
        val target = uiState.value.selectedBulb ?: return
        if (!target.isSimulated) {
            warmUpBulb(target.nodeId, force = force)
        }
    }

    private fun warmUpBulb(nodeId: Long, force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && lastWarmUpNodeId == nodeId && now - lastWarmUpMs < 15_000L) {
            return
        }
        lastWarmUpNodeId = nodeId
        lastWarmUpMs = now
        warmUpJob?.cancel()
        warmUpJob = viewModelScope.launch {
            repository.warmUpBulbConnection(nodeId)
        }
    }

    fun toggleBulbPower(nodeId: Long, targetOn: Boolean) {
        val bulbName = uiState.value.bulbs.firstOrNull { it.nodeId == nodeId }?.name
        viewModelScope.launch {
            val res = repository.setBulbPower(nodeId, targetOn)
            res.exceptionOrNull()?.let { err ->
                showNotice(formatCommandError(bulbName, err), isError = true)
            }
        }
    }

    fun toggleAllBulbs(targetOn: Boolean) {
        viewModelScope.launch {
            val res = repository.setAllBulbsPower(targetOn)
            res.exceptionOrNull()?.let { err ->
                showNotice(formatCommandError(null, err, plural = true), isError = true)
            } ?: showToast(if (targetOn) "All bulbs powered on" else "All bulbs powered off")
        }
    }

    fun setBulbMode(nodeId: Long, mode: LightMode) {
        val bulbName = uiState.value.bulbs.firstOrNull { it.nodeId == nodeId }?.name
        viewModelScope.launch {
            val res = repository.setBulbMode(nodeId, mode)
            res.exceptionOrNull()?.let { err ->
                showNotice(formatCommandError(bulbName, err), isError = true)
            }
        }
    }

    fun updateBrightness(nodeId: Long, brightness: Int, commitFinal: Boolean) {
        captureRevertSnapshotIfNeeded(nodeId)
        viewModelScope.launch {
            repository.updateBulbBrightnessLocal(nodeId, brightness)
        }
        dispatchThrottledMatter(nodeId, commitFinal) {
            repository.sendBulbBrightnessMatter(nodeId, brightness)
        }
    }

    fun updateHueAndSaturation(nodeId: Long, hue: Int, saturation: Int, commitFinal: Boolean) {
        captureRevertSnapshotIfNeeded(nodeId)
        viewModelScope.launch {
            repository.updateBulbHueSatLocal(nodeId, hue, saturation)
        }
        dispatchThrottledMatter(nodeId, commitFinal) {
            repository.sendBulbHueSatMatter(nodeId, hue, saturation)
        }
    }

    fun updateKelvin(nodeId: Long, kelvin: Int, commitFinal: Boolean) {
        captureRevertSnapshotIfNeeded(nodeId)
        viewModelScope.launch {
            repository.updateBulbKelvinLocal(nodeId, kelvin)
        }
        dispatchThrottledMatter(nodeId, commitFinal) {
            repository.sendBulbKelvinMatter(nodeId, kelvin)
        }
    }

    private fun captureRevertSnapshotIfNeeded(nodeId: Long) {
        if (pendingRevertSnapshots.containsKey(nodeId)) return
        val bulb = uiState.value.bulbs.firstOrNull { it.nodeId == nodeId } ?: return
        if (!bulb.isSimulated) {
            pendingRevertSnapshots[nodeId] = bulb
        }
    }

    private fun dispatchThrottledMatter(
        nodeId: Long,
        commitFinal: Boolean,
        block: suspend () -> Result<Unit>
    ) {
        val now = System.currentTimeMillis()
        if (commitFinal) {
            pendingMatterJob?.cancel()
            viewModelScope.launch {
                lastMatterSendMs = System.currentTimeMillis()
                val res = block()
                val err = res.exceptionOrNull()
                if (err == null) {
                    pendingRevertSnapshots.remove(nodeId)
                } else {
                    val snapshot = pendingRevertSnapshots.remove(nodeId)
                    if (snapshot != null) {
                        repository.restoreBulbLightState(nodeId, snapshot, reachable = false)
                    }
                    val bulbName = snapshot?.name ?: uiState.value.bulbs.firstOrNull { it.nodeId == nodeId }?.name
                    showNotice(formatCommandError(bulbName, err), isError = true)
                }
            }
            return
        }
        if (now - lastMatterSendMs >= 80L) {
            lastMatterSendMs = now
            viewModelScope.launch { block() }
        } else if (pendingMatterJob?.isActive != true) {
            pendingMatterJob = viewModelScope.launch {
                delay(80L)
                lastMatterSendMs = System.currentTimeMillis()
                block()
            }
        }
    }

    fun applyPresetToSelected(preset: ColorPreset) {
        val bulb = uiState.value.selectedBulb ?: return
        val nodeId = bulb.nodeId
        viewModelScope.launch {
            val res = repository.applyPresetToBulb(nodeId, preset)
            res.exceptionOrNull()?.let { err ->
                showNotice(formatCommandError(bulb.name, err), isError = true)
            } ?: showToast("Applied ${preset.name}")
        }
    }

    fun applyPresetToAll(preset: ColorPreset) {
        viewModelScope.launch {
            val res = repository.applyPresetToAllBulbs(preset)
            res.exceptionOrNull()?.let { err ->
                showNotice(formatCommandError(null, err, plural = true), isError = true)
            } ?: showToast("Applied ${preset.name} to all bulbs")
        }
    }

    fun saveCurrentAsPreset(name: String) {
        val bulb = uiState.value.selectedBulb ?: return
        val cleaned = name.trim()
        if (cleaned.isEmpty()) return
        viewModelScope.launch {
            repository.savePreset(
                ColorPreset(
                    name = cleaned,
                    mode = bulb.mode,
                    hue = bulb.hue,
                    saturation = bulb.saturation,
                    kelvin = bulb.kelvin,
                    brightness = bulb.brightness,
                    isBuiltIn = false
                )
            )
            showToast("Saved preset \"$cleaned\"")
        }
    }

    fun saveOrUpdatePreset(preset: ColorPreset) {
        viewModelScope.launch {
            repository.savePreset(preset)
            showToast("Saved ${preset.name}")
        }
    }

    fun deletePreset(id: Long) {
        viewModelScope.launch {
            repository.deletePreset(id)
            showToast("Preset removed")
        }
    }

    fun saveSchedule(schedule: LightingSchedule) {
        viewModelScope.launch {
            repository.saveSchedule(schedule)
            showToast("Schedule \"${schedule.name}\" saved")
        }
    }

    fun toggleScheduleEnabled(id: Long, enabled: Boolean) {
        viewModelScope.launch {
            repository.setScheduleEnabled(id, enabled)
        }
    }

    fun deleteSchedule(id: Long) {
        viewModelScope.launch {
            repository.deleteSchedule(id)
            showToast("Schedule deleted")
        }
    }

    fun runScheduleNow(schedule: LightingSchedule) {
        viewModelScope.launch {
            val res = repository.executeSchedule(schedule.id)
            res.exceptionOrNull()?.let { err ->
                showNotice(formatCommandError(null, err, plural = true), isError = true)
            } ?: showToast("Triggered \"${schedule.name}\"")
        }
    }

    fun renameBulb(nodeId: Long, newName: String) {
        viewModelScope.launch {
            repository.renameBulb(nodeId, newName)
            showToast("Bulb renamed")
        }
    }

    fun removeBulb(nodeId: Long) {
        viewModelScope.launch {
            repository.removeBulb(nodeId)
            showToast("Bulb unpaired from local fabric")
        }
    }

    fun addDemoBulb(name: String) {
        viewModelScope.launch {
            val added = repository.addLocalDemoBulb(name)
            selectedNodeIdFlow.value = added.nodeId
            showToast("Added demo bulb \"${added.name}\"")
        }
    }

    fun startBleScan(targetDiscriminator: Int? = null, isShort: Boolean = false) {
        bleScanJob?.cancel()
        bleScanErrorFlow.value = null
        nearbyBleCountFlow.value = 0
        bleScanStartedAtMsFlow.value = System.currentTimeMillis()
        isScanningBleFlow.value = true
        bleScanJob = viewModelScope.launch {
            bleScanner.scanForMatterDevices(targetDiscriminator, isShort).collect { event ->
                when (event) {
                    is BleScanEvent.Devices -> {
                        bleDevicesFlow.value = event.devices
                        nearbyBleCountFlow.value = event.totalBleBeaconsSeen
                    }
                    is BleScanEvent.Error -> {
                        bleScanErrorFlow.value = TransportError(event.code, event.message)
                        isScanningBleFlow.value = false
                        bleScanStartedAtMsFlow.value = null
                    }
                }
            }
        }
    }

    fun stopBleScan() {
        bleScanJob?.cancel()
        bleScanJob = null
        isScanningBleFlow.value = false
        bleScanStartedAtMsFlow.value = null
    }

    fun reportBlePermissionDenied() {
        isScanningBleFlow.value = false
        bleScanErrorFlow.value = TransportError(
            code = "ERR_BLE_PERMISSION_DENIED",
            message = "Bluetooth/Location permission was denied. Grant Nearby Devices permission in Android Settings to scan for Matter bulbs."
        )
    }

    fun clearPairingError() {
        pairingErrorFlow.value = null
    }

    fun clearSavedWifiCredentials() {
        repository.clearSavedWifiCredentials()
        savedWifiFlow.value = "" to ""
        showToast("Cleared locally stored Wi-Fi credentials")
    }

    fun commissionMatterBulb(
        bulbName: String,
        payload: MatterSetupPayload,
        wifiSsid: String,
        wifiPassphrase: String,
        rememberWifiLocally: Boolean,
        bleAddress: String?,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            if (rememberWifiLocally && wifiSsid.isNotBlank()) {
                repository.saveWifiCredentials(wifiSsid, wifiPassphrase)
                savedWifiFlow.value = wifiSsid.trim() to wifiPassphrase
            } else if (!rememberWifiLocally) {
                repository.clearSavedWifiCredentials()
                savedWifiFlow.value = "" to ""
            }
            pairingErrorFlow.value = null
            isPairingFlow.value = true
            val activeScan = bleScanJob
            if (activeScan != null) {
                bleScanJob = null
                isScanningBleFlow.value = false
                bleScanStartedAtMsFlow.value = null
                activeScan.cancelAndJoin()
                delay(600L)
            }
            val res = repository.commissionMatterBulb(
                bulbName = bulbName,
                payload = payload,
                wifiSsid = wifiSsid,
                wifiPassphrase = wifiPassphrase,
                bleAddress = bleAddress
            )
            isPairingFlow.value = false
            if (res.isSuccess) {
                val paired = res.getOrThrow()
                selectedNodeIdFlow.value = paired.nodeId
                showToast("Paired \"${paired.name}\" onto local Matter Wi-Fi fabric")
                onSuccess()
            } else {
                val err = res.exceptionOrNull()
                val (code, msg) = err?.toErrorCodeAndMessage()
                    ?: ("ERR_MATTER_COMMISSION" to "Matter Wi-Fi commissioning failed.")
                pairingErrorFlow.value = TransportError(code, msg)
                showToast("[$code] $msg")
            }
        }
    }

    fun dismissToast() {
        toastFlow.value = null
    }

    private fun formatCommandError(
        bulbName: String?,
        error: Throwable,
        plural: Boolean = false
    ): String {
        val (code, msg) = error.toErrorCodeAndMessage()
        val isUnreachable = code == "ERR_MATTER_CASE_TIMEOUT" || code == "ERR_MATTER_CASE_UNREACHABLE"
        return if (isUnreachable) {
            if (plural) {
                "Couldn't reach one or more bulbs. Check their power and Wi-Fi — their colors in the app are unchanged."
            } else if (!bulbName.isNullOrBlank()) {
                "Couldn't reach \"$bulbName\". Check that its power is on and it's on Wi-Fi — kept its current color."
            } else {
                "Couldn't reach this bulb. Check that its power is on and it's on Wi-Fi — kept its current color."
            }
        } else {
            msg
        }
    }

    private fun showToast(message: String) {
        toastFlow.value = StudioNotice(message = message, isError = false)
    }

    private fun showNotice(message: String, isError: Boolean) {
        toastFlow.value = StudioNotice(message = message, isError = isError)
    }

    private fun startMdnsDiscovery() {
        mdnsScanJob?.cancel()
        mdnsScanJob = viewModelScope.launch {
            mdnsBrowser.browseMatterServices().collect { list ->
                mdnsBulbsFlow.value = list
            }
        }
    }

    override fun onCleared() {
        bleScanJob?.cancel()
        mdnsScanJob?.cancel()
        warmUpJob?.cancel()
        super.onCleared()
    }

    private data class FeedbackState(
        val pairing: Boolean,
        val pairingError: TransportError?,
        val bleScanError: TransportError?,
        val toast: StudioNotice?,
        val savedWifi: Pair<String, String>
    )

    private data class DiscoveryAndFeedback(
        val ble: List<DiscoveredBleDevice>,
        val mdns: List<DiscoveredMdnsBulb>,
        val scanning: Boolean,
        val scanStartedAtMs: Long?,
        val beaconCount: Int,
        val pairing: Boolean,
        val savedWifiSsid: String,
        val savedWifiPassphrase: String,
        val pairingError: TransportError?,
        val bleScanError: TransportError?,
        val toast: StudioNotice?
    )

    class Factory(
        private val repository: LuminaRepository,
        private val bleScanner: BleCommissioningScanner,
        private val mdnsBrowser: LocalMdnsBrowser
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return BulbStudioViewModel(repository, bleScanner, mdnsBrowser) as T
        }
    }
}
