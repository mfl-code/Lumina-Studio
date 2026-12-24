package com.luminastudio.matter.matter

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import chip.devicecontroller.AttestationInfo
import chip.devicecontroller.ChipClusters
import chip.devicecontroller.ChipDeviceController
import chip.devicecontroller.CommissionParameters
import chip.devicecontroller.ControllerParams
import chip.devicecontroller.DeviceAttestationDelegate
import chip.devicecontroller.GetConnectedDeviceCallbackJni.GetConnectedDeviceCallback
import chip.devicecontroller.ICDDeviceInfo
import chip.devicecontroller.NetworkCredentials
import chip.platform.AndroidBleManager
import chip.platform.AndroidChipPlatform
import chip.platform.AndroidNfcCommissioningManager
import chip.platform.BleCallback
import chip.platform.ChipMdnsCallbackImpl
import chip.platform.DiagnosticDataProviderImpl
import chip.platform.NsdManagerServiceBrowser
import chip.platform.NsdManagerServiceResolver
import chip.platform.PreferencesConfigurationManager
import chip.platform.PreferencesKeyValueStoreManager
import com.luminastudio.matter.domain.model.LightMode
import com.luminastudio.matter.domain.model.MatterSetupPayload
import com.luminastudio.matter.domain.util.ColorMath
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

object MatterClientProvider {
    fun create(context: Context): MatterFabricClient = ChipMatterFabricClient(context.applicationContext)
}

/**
 * Full open-source Matter (connectedhomeip) Android SDK transport.
 * Uses ChipDeviceController + AndroidBleManager + local NsdManager mDNS/IPv6.
 * Zero Google Play Services, zero vendor SDKs, zero cloud dependencies.
 */
class ChipMatterFabricClient(private val context: Context) : MatterFabricClient {
    override val isNativeMatterStack: Boolean = true

    private val initMutex = Mutex()
    private val commissionMutex = Mutex()
    private val connectMutex = Mutex()
    private var chipPlatform: AndroidChipPlatform? = null
    private var deviceController: ChipDeviceController? = null
    private val bleManager by lazy { AndroidBleManager(context) }

    override suspend fun initializeFabric(localFabricId: Long): Result<Unit> = initMutex.withLock {
        runCatching {
            if (deviceController != null) return@runCatching
            ChipDeviceController.loadJni()
            chipPlatform = AndroidChipPlatform(
                bleManager,
                AndroidNfcCommissioningManager(),
                PreferencesKeyValueStoreManager(context),
                PreferencesConfigurationManager(context),
                NsdManagerServiceResolver(
                    context,
                    NsdManagerServiceResolver.NsdManagerResolverAvailState()
                ),
                NsdManagerServiceBrowser(context),
                ChipMdnsCallbackImpl(),
                DiagnosticDataProviderImpl(context)
            )
            deviceController = ChipDeviceController(
                ControllerParams.newBuilder()
                    .setControllerVendorId(0xFFF1)
                    .setFabricId(localFabricId)
                    .build()
            )
        }.recoverCatching { err ->
            throw MatterErrorException(
                code = "ERR_MATTER_INIT_FAILED",
                message = "Failed to initialize native Matter stack: ${err.message ?: err::class.simpleName}",
                cause = err
            )
        }
    }

    @SuppressLint("MissingPermission")
    override suspend fun commissionOverBleToWifi(
        nodeId: Long,
        payload: MatterSetupPayload,
        wifiSsid: String,
        wifiPassphrase: String,
        bleAddress: String?
    ): Result<Unit> = commissionMutex.withLock {
        runCatching {
            val controller = deviceController ?: throw MatterErrorException(
                "ERR_MATTER_NOT_INITIALIZED",
                "Matter fabric controller is not initialized."
            )
            if (wifiSsid.isBlank()) {
                throw MatterErrorException("ERR_WIFI_SSID_EMPTY", "Local 2.4GHz Wi-Fi SSID is required.")
            }
            val address = bleAddress ?: throw MatterErrorException(
                "ERR_BLE_DEVICE_NOT_SELECTED",
                "Select a discovered Matter BLE bulb from the scan list before pairing."
            )
            val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
                ?: throw MatterErrorException("ERR_BLE_UNSUPPORTED", "Bluetooth service unavailable.")
            val adapter = btManager.adapter
                ?: throw MatterErrorException("ERR_BLE_ADAPTER_DISABLED", "Bluetooth is disabled.")
            if (!adapter.isEnabled) {
                BleCommissioningScanner.clearCachedDevices()
                throw MatterErrorException("ERR_BLE_ADAPTER_DISABLED", "Turn on Bluetooth to commission over BLE.")
            }

            val initialDevice = BleCommissioningScanner.cachedDevice(address)
                ?: adapter.getRemoteDevice(address)
            var lastStage = "BLE_CONNECT"
            var lastStageError: String? = null
            var activeGatt: BluetoothGatt? = null
            var activeConnId = 0
            var commissioningSucceeded = false

            try {
                withTimeout(75_000L) {
                    val timeoutScope = this
                    val (gatt, connId) = connectMatterGattWithRetry(
                        initialDevice = initialDevice,
                        adapter = adapter,
                        address = address,
                        payload = payload,
                        onStageChanged = { lastStage = it },
                        onActiveHandles = { g, id ->
                            activeGatt = g
                            activeConnId = id
                        }
                    )

                    lastStage = "PASE_WIFI_PROVISIONING"
                    suspendCancellableCoroutine<Unit> { pairCont ->
                        // Local-first offline controller without Google/vendor cloud DCL trust store:
                        // allow user-initiated QR/PIN commissioning when commercial PAA roots are absent locally.
                        controller.setDeviceAttestationDelegate(
                            120,
                            object : DeviceAttestationDelegate {
                                override fun onDeviceAttestationCompleted(
                                    devicePtr: Long,
                                    attestationInfo: AttestationInfo?,
                                    errorCode: Long
                                ) {
                                    lastStage = if (errorCode == 0L) {
                                        "ATTESTATION_VERIFIED"
                                    } else {
                                        "ATTESTATION_LOCAL_TRUST"
                                    }
                                    // Dispatch off CHIP stack thread before calling continueCommissioning (acquires StackLock).
                                    timeoutScope.launch(Dispatchers.IO) {
                                        val resumeResult = runCatching {
                                            controller.continueCommissioning(devicePtr, true)
                                        }
                                        resumeResult.onFailure { err ->
                                            if (pairCont.isActive) {
                                                pairCont.resumeWithException(
                                                    MatterErrorException(
                                                        "ERR_MATTER_ATTESTATION_CONTINUE",
                                                        "Failed to continue after device attestation (code $errorCode): ${err.message ?: err::class.simpleName}",
                                                        err
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        )

                        controller.setCompletionListener(object : ChipDeviceController.CompletionListener {
                            override fun onConnectDeviceComplete() = Unit
                            override fun onStatusUpdate(status: Int) = Unit

                            override fun onCommissioningComplete(nodeId: Long, errorCode: Long) {
                                if (pairCont.isActive) {
                                    if (errorCode == 0L) {
                                        commissioningSucceeded = true
                                        pairCont.resume(Unit)
                                    } else {
                                        val hex = errorCode.toString(16).uppercase()
                                        val detail = lastStageError?.let { " ($it)" }.orEmpty()
                                        pairCont.resumeWithException(
                                            MatterErrorException(
                                                "ERR_MATTER_COMMISSION_0x$hex",
                                                "Matter commissioning failed at stage '$lastStage' with CHIP error $errorCode (0x$hex)$detail."
                                            )
                                        )
                                    }
                                }
                            }

                            override fun onPairingComplete(errorCode: Long) {
                                if (errorCode != 0L && pairCont.isActive) {
                                    val hex = errorCode.toString(16).uppercase()
                                    pairCont.resumeWithException(
                                        MatterErrorException(
                                            "ERR_MATTER_PASE_0x$hex",
                                            "PASE authentication failed (wrong PIN or discriminator?) with code $errorCode (0x$hex)."
                                        )
                                    )
                                }
                            }

                            override fun onPairingDeleted(errorCode: Long) = Unit
                            override fun onNotifyChipConnectionClosed() = Unit
                            override fun onCloseBleComplete() = Unit

                            override fun onError(error: Throwable) {
                                if (pairCont.isActive) {
                                    pairCont.resumeWithException(
                                        MatterErrorException(
                                            "ERR_MATTER_STACK",
                                            "Matter error at stage '$lastStage': ${error.message ?: error::class.simpleName}",
                                            error
                                        )
                                    )
                                }
                            }

                            override fun onOpCSRGenerationComplete(csr: ByteArray) {
                                lastStage = "NOC_SIGNING"
                            }

                            override fun onReadCommissioningInfo(
                                vendorId: Int,
                                productId: Int,
                                wifiEndpointId: Int,
                                threadEndpointId: Int
                            ) {
                                lastStage = "NETWORK_CONFIG"
                            }

                            override fun onCommissioningStageStart(nodeId: Long, stage: String) {
                                if (stage.isNotBlank()) lastStage = stage
                            }

                            override fun onCommissioningStatusUpdate(
                                nodeId: Long,
                                stage: String?,
                                errorCode: Long
                            ) {
                                if (!stage.isNullOrBlank()) lastStage = stage
                                // Non-terminal stage errors (e.g., AttestationVerification before DeviceAttestationDelegate
                                // runs) are handled by AutoCommissioner and finalized via onCommissioningComplete.
                                if (errorCode != 0L) {
                                    val hex = errorCode.toString(16).uppercase()
                                    lastStageError = "$lastStage: $errorCode (0x$hex)"
                                }
                            }

                            override fun onICDRegistrationInfoRequired() = Unit

                            override fun onICDRegistrationComplete(
                                errorCode: Long,
                                icdDeviceInfo: ICDDeviceInfo
                            ) = Unit
                        })

                        val wifiCredentials = NetworkCredentials.forWiFi(
                            NetworkCredentials.WiFiCredentials(wifiSsid, wifiPassphrase)
                        )
                        val commissionParams = CommissionParameters.Builder()
                            .setNetworkCredentials(wifiCredentials)
                            .build()
                        controller.pairDeviceThroughBLE(
                            gatt,
                            connId,
                            nodeId,
                            payload.setupPinCode,
                            commissionParams
                        )
                    }
                }
            } catch (timeout: TimeoutCancellationException) {
                throw MatterErrorException(
                    code = "ERR_COMMISSION_TIMEOUT",
                    message = "Matter BLE/Wi-Fi commissioning timed out after 75s at stage '$lastStage'. Verify bulb pairing mode, 2.4GHz Wi-Fi credentials, and IPv6/mDNS router support.",
                    cause = timeout
                )
            } finally {
                runCatching { controller.close() }
                val leftoverGatt = activeGatt
                val leftoverConnId = activeConnId
                if (!commissioningSucceeded && leftoverGatt != null && leftoverConnId > 0) {
                    runCatching {
                        bleManager.callback.onConnectionStateChange(
                            leftoverGatt,
                            0x13, // GATT_CONN_TERMINATE_LOCAL_HOST so native BleLayer drops the endpoint
                            BluetoothProfile.STATE_DISCONNECTED
                        )
                    }
                }
                if (leftoverGatt != null) {
                    refreshGattCache(leftoverGatt)
                    runCatching { leftoverGatt.disconnect() }
                    runCatching { leftoverGatt.close() }
                }
                if (leftoverConnId > 0) {
                    runCatching { bleManager.removeConnection(leftoverConnId) }
                }
                activeGatt = null
                activeConnId = 0
                if (!commissioningSucceeded) {
                    delay(600L)
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun connectMatterGattWithRetry(
        initialDevice: BluetoothDevice,
        adapter: BluetoothAdapter,
        address: String,
        payload: MatterSetupPayload,
        onStageChanged: (String) -> Unit,
        onActiveHandles: (BluetoothGatt?, Int) -> Unit
    ): Pair<BluetoothGatt, Int> {
        var lastError: MatterErrorException? = null
        var currentDevice = initialDevice

        for (attempt in 1..3) {
            if (attempt == 2) {
                onStageChanged("BLE_RESCAN")
                val fresh = BleCommissioningScanner.awaitFreshMatterDevice(
                    context = context,
                    targetDiscriminator = payload.discriminator,
                    isShortDiscriminator = payload.isShortDiscriminator,
                    fallbackAddress = address
                )
                if (fresh != null) {
                    currentDevice = fresh
                } else if (adapter.isEnabled) {
                    currentDevice = adapter.getRemoteDevice(address)
                }
            }

            val useAutoConnect = (attempt == 3)
            val attemptTimeoutMs = if (useAutoConnect) 15_000L else 12_000L
            var attemptStage = "BLE_CONNECT"
            onStageChanged(attemptStage)

            try {
                val result = withTimeoutOrNull(attemptTimeoutMs) {
                    withContext(Dispatchers.Main) {
                        suspendCancellableCoroutine<Pair<BluetoothGatt, Int>> { gattCont ->
                            val wrappedCallback = bleManager.callback
                            var state = BLE_STATE_INIT
                            var localGatt: BluetoothGatt? = null
                            var localConnId = 0

                            fun cleanupAttemptGatt(gatt: BluetoothGatt?, notifyChipDisconnect: Boolean) {
                                if (notifyChipDisconnect && gatt != null && localConnId > 0) {
                                    runCatching {
                                        wrappedCallback.onConnectionStateChange(
                                            gatt,
                                            0x13,
                                            BluetoothProfile.STATE_DISCONNECTED
                                        )
                                    }
                                }
                                if (gatt != null) {
                                    refreshGattCache(gatt)
                                    runCatching { gatt.disconnect() }
                                    runCatching { gatt.close() }
                                }
                                if (localConnId > 0) {
                                    runCatching { bleManager.removeConnection(localConnId) }
                                    localConnId = 0
                                }
                                onActiveHandles(null, 0)
                            }

                            val gattCallback = object : BluetoothGattCallback() {
                                override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                                    if (status != BluetoothGatt.GATT_SUCCESS) {
                                        cleanupAttemptGatt(gatt, notifyChipDisconnect = (localConnId > 0))
                                        if (gattCont.isActive) {
                                            val hint = if (status == 133) {
                                                " Keep the bulb powered on near the phone (or power-cycle the bulb off/on once) and tap Scan BLE before retrying."
                                            } else {
                                                ""
                                            }
                                            gattCont.resumeWithException(
                                                MatterErrorException(
                                                    "ERR_BLE_GATT_$status",
                                                    "BLE GATT connection failed at stage $attemptStage (Android GATT status $status).$hint"
                                                )
                                            )
                                        }
                                        return
                                    }

                                    if (newState == BluetoothProfile.STATE_CONNECTED) {
                                        if (localConnId == 0) {
                                            localConnId = bleManager.addConnection(gatt)
                                            onActiveHandles(gatt, localConnId)
                                            bleManager.setBleCallback(object : BleCallback {
                                                override fun onCloseBleComplete(connId: Int) {
                                                    onActiveHandles(gatt, 0)
                                                }

                                                override fun onNotifyChipConnectionClosed(connId: Int) {
                                                    runCatching { gatt.close() }
                                                    onActiveHandles(null, 0)
                                                }
                                            })
                                        }
                                        wrappedCallback.onConnectionStateChange(gatt, status, newState)

                                        attemptStage = "BLE_DISCOVER_SERVICES"
                                        onStageChanged(attemptStage)
                                        state = BLE_STATE_DISCOVER_SERVICE
                                        if (!gatt.discoverServices()) {
                                            cleanupAttemptGatt(gatt, notifyChipDisconnect = true)
                                            if (gattCont.isActive) {
                                                gattCont.resumeWithException(
                                                    MatterErrorException(
                                                        "ERR_BLE_DISCOVER_START",
                                                        "Failed to start BLE GATT service discovery."
                                                    )
                                                )
                                            }
                                        }
                                    } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                                        if (localConnId > 0) {
                                            wrappedCallback.onConnectionStateChange(gatt, status, newState)
                                        }
                                        if (state != BLE_STATE_READY) {
                                            cleanupAttemptGatt(gatt, notifyChipDisconnect = false)
                                        }
                                        if (gattCont.isActive) {
                                            gattCont.resumeWithException(
                                                MatterErrorException(
                                                    "ERR_BLE_DISCONNECTED",
                                                    "BLE connection disconnected unexpectedly during stage '$attemptStage'."
                                                )
                                            )
                                        }
                                    }
                                }

                                override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                                    wrappedCallback.onServicesDiscovered(gatt, status)
                                    if (state != BLE_STATE_DISCOVER_SERVICE) return
                                    if (status != BluetoothGatt.GATT_SUCCESS) {
                                        cleanupAttemptGatt(gatt, notifyChipDisconnect = true)
                                        if (gattCont.isActive) {
                                            gattCont.resumeWithException(
                                                MatterErrorException(
                                                    "ERR_BLE_SERVICES_$status",
                                                    "BLE GATT service discovery failed (status $status)."
                                                )
                                            )
                                        }
                                        return
                                    }
                                    attemptStage = "BLE_REQUEST_MTU"
                                    onStageChanged(attemptStage)
                                    state = BLE_STATE_REQUEST_MTU
                                    if (!gatt.requestMtu(247) && gattCont.isActive) {
                                        state = BLE_STATE_READY
                                        gattCont.resume(gatt to localConnId)
                                    }
                                }

                                override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
                                    wrappedCallback.onMtuChanged(gatt, mtu, status)
                                    if (state != BLE_STATE_REQUEST_MTU) return
                                    state = BLE_STATE_READY
                                    if (gattCont.isActive) {
                                        gattCont.resume(gatt to localConnId)
                                    }
                                }

                                @Deprecated("Deprecated in API 33")
                                override fun onCharacteristicChanged(
                                    gatt: BluetoothGatt,
                                    characteristic: BluetoothGattCharacteristic
                                ) {
                                    @Suppress("DEPRECATION")
                                    wrappedCallback.onCharacteristicChanged(gatt, characteristic)
                                }

                                @Deprecated("Deprecated in API 33")
                                override fun onCharacteristicRead(
                                    gatt: BluetoothGatt,
                                    characteristic: BluetoothGattCharacteristic,
                                    status: Int
                                ) {
                                    @Suppress("DEPRECATION")
                                    wrappedCallback.onCharacteristicRead(gatt, characteristic, status)
                                }

                                override fun onCharacteristicWrite(
                                    gatt: BluetoothGatt,
                                    characteristic: BluetoothGattCharacteristic,
                                    status: Int
                                ) {
                                    wrappedCallback.onCharacteristicWrite(gatt, characteristic, status)
                                }

                                @Deprecated("Deprecated in API 33")
                                override fun onDescriptorRead(
                                    gatt: BluetoothGatt,
                                    descriptor: BluetoothGattDescriptor,
                                    status: Int
                                ) {
                                    @Suppress("DEPRECATION")
                                    wrappedCallback.onDescriptorRead(gatt, descriptor, status)
                                }

                                override fun onDescriptorWrite(
                                    gatt: BluetoothGatt,
                                    descriptor: BluetoothGattDescriptor,
                                    status: Int
                                ) {
                                    wrappedCallback.onDescriptorWrite(gatt, descriptor, status)
                                }

                                override fun onReadRemoteRssi(gatt: BluetoothGatt, rssi: Int, status: Int) {
                                    wrappedCallback.onReadRemoteRssi(gatt, rssi, status)
                                }

                                override fun onReliableWriteCompleted(gatt: BluetoothGatt, status: Int) {
                                    wrappedCallback.onReliableWriteCompleted(gatt, status)
                                }
                            }

                            localGatt = currentDevice.connectGatt(
                                context,
                                useAutoConnect,
                                gattCallback,
                                BluetoothDevice.TRANSPORT_LE
                            ) ?: run {
                                if (gattCont.isActive) {
                                    gattCont.resumeWithException(
                                        MatterErrorException(
                                            "ERR_BLE_CONNECT_NULL",
                                            "Android connectGatt returned null for $address."
                                        )
                                    )
                                }
                                return@suspendCancellableCoroutine
                            }
                            onActiveHandles(localGatt, 0)

                            gattCont.invokeOnCancellation {
                                cleanupAttemptGatt(localGatt, notifyChipDisconnect = (localConnId > 0))
                            }
                        }
                    }
                }
                if (result != null) {
                    return result
                }
                lastError = MatterErrorException(
                    "ERR_BLE_GATT_TIMEOUT",
                    "BLE GATT connection timed out at stage $attemptStage."
                )
            } catch (ex: MatterErrorException) {
                lastError = ex
                val isRetryable = ex.code == "ERR_BLE_GATT_133" ||
                    ex.code == "ERR_BLE_DISCONNECTED" ||
                    ex.code == "ERR_BLE_GATT_TIMEOUT"
                if (!isRetryable || attempt == 3) {
                    throw ex
                }
            }
            delay(1_000L)
        }
        throw lastError ?: MatterErrorException("ERR_BLE_GATT_133", "BLE GATT connection failed.")
    }

    private fun refreshGattCache(gatt: BluetoothGatt) {
        runCatching {
            val refresh = gatt.javaClass.getMethod("refresh")
            refresh.invoke(gatt)
        }
    }

    override suspend fun setPower(nodeId: Long, endpointId: Int, isOn: Boolean): Result<Unit> =
        withConnectedDevicePointer(nodeId) { devicePtr ->
            val cluster = ChipClusters.OnOffCluster(devicePtr, endpointId)
            suspendCancellableCoroutine { cont ->
                val cb = defaultClusterCallback(cont)
                if (isOn) cluster.on(cb) else cluster.off(cb)
            }
        }

    override suspend fun setBrightness(
        nodeId: Long,
        endpointId: Int,
        brightnessPercent: Int,
        transitionTenthsSec: Int
    ): Result<Unit> = withConnectedDevicePointer(nodeId) { devicePtr ->
        val cluster = ChipClusters.LevelControlCluster(devicePtr, endpointId)
        val level = ColorMath.brightnessPercentToMatterLevel(brightnessPercent)
        suspendCancellableCoroutine { cont ->
            cluster.moveToLevelWithOnOff(
                defaultClusterCallback(cont),
                level,
                transitionTenthsSec,
                0,
                0
            )
        }
    }

    override suspend fun setHueAndSaturation(
        nodeId: Long,
        endpointId: Int,
        hue: Int,
        saturation: Int,
        transitionTenthsSec: Int
    ): Result<Unit> = withConnectedDevicePointer(nodeId) { devicePtr ->
        val cluster = ChipClusters.ColorControlCluster(devicePtr, endpointId)
        suspendCancellableCoroutine { cont ->
            cluster.moveToHueAndSaturation(
                defaultClusterCallback(cont),
                hue.coerceIn(0, 254),
                saturation.coerceIn(0, 254),
                transitionTenthsSec,
                0,
                0
            )
        }
    }

    override suspend fun setColorTemperature(
        nodeId: Long,
        endpointId: Int,
        kelvin: Int,
        transitionTenthsSec: Int
    ): Result<Unit> = withConnectedDevicePointer(nodeId) { devicePtr ->
        val cluster = ChipClusters.ColorControlCluster(devicePtr, endpointId)
        val mireds = ColorMath.kelvinToMireds(kelvin)
        suspendCancellableCoroutine { cont ->
            cluster.moveToColorTemperature(
                defaultClusterCallback(cont),
                mireds,
                transitionTenthsSec,
                0,
                0
            )
        }
    }

    override suspend fun readBulbState(nodeId: Long, endpointId: Int): Result<MatterBulbSnapshot> =
        withConnectedDevicePointer(nodeId) { devicePtr ->
            val onOff = ChipClusters.OnOffCluster(devicePtr, endpointId)
            val level = ChipClusters.LevelControlCluster(devicePtr, endpointId)
            val color = ChipClusters.ColorControlCluster(devicePtr, endpointId)

            val isOn = suspendCancellableCoroutine<Boolean> { cont ->
                onOff.readOnOffAttribute(object : ChipClusters.BooleanAttributeCallback {
                    override fun onSuccess(value: Boolean) { if (cont.isActive) cont.resume(value) }
                    override fun onError(error: Exception) { if (cont.isActive) cont.resume(true) }
                })
            }
            val currentLevel = suspendCancellableCoroutine<Int> { cont ->
                level.readCurrentLevelAttribute(object : ChipClusters.LevelControlCluster.CurrentLevelAttributeCallback {
                    override fun onSuccess(value: Int?) {
                        if (cont.isActive) cont.resume(ColorMath.matterLevelToBrightnessPercent(value ?: 200))
                    }
                    override fun onError(error: Exception) { if (cont.isActive) cont.resume(80) }
                })
            }
            val colorMode = suspendCancellableCoroutine<Int> { cont ->
                color.readColorModeAttribute(object : ChipClusters.IntegerAttributeCallback {
                    override fun onSuccess(value: Int) { if (cont.isActive) cont.resume(value) }
                    override fun onError(error: Exception) { if (cont.isActive) cont.resume(2) }
                })
            }
            val hue = suspendCancellableCoroutine<Int> { cont ->
                color.readCurrentHueAttribute(object : ChipClusters.IntegerAttributeCallback {
                    override fun onSuccess(value: Int) { if (cont.isActive) cont.resume(value) }
                    override fun onError(error: Exception) { if (cont.isActive) cont.resume(24) }
                })
            }
            val sat = suspendCancellableCoroutine<Int> { cont ->
                color.readCurrentSaturationAttribute(object : ChipClusters.IntegerAttributeCallback {
                    override fun onSuccess(value: Int) { if (cont.isActive) cont.resume(value) }
                    override fun onError(error: Exception) { if (cont.isActive) cont.resume(180) }
                })
            }
            val mireds = suspendCancellableCoroutine<Int> { cont ->
                color.readColorTemperatureMiredsAttribute(object : ChipClusters.IntegerAttributeCallback {
                    override fun onSuccess(value: Int) { if (cont.isActive) cont.resume(value) }
                    override fun onError(error: Exception) { if (cont.isActive) cont.resume(333) }
                })
            }

            MatterBulbSnapshot(
                isOn = isOn,
                mode = if (colorMode == 2) LightMode.KELVIN else LightMode.RGB,
                hue = hue.coerceIn(0, 254),
                saturation = sat.coerceIn(0, 254),
                kelvin = ColorMath.miredsToKelvin(mireds),
                brightness = currentLevel
            )
        }

    override suspend fun unpairNode(nodeId: Long): Result<Unit> = runCatching {
        val controller = deviceController ?: return@runCatching
        controller.unpairDevice(nodeId)
    }

    private suspend fun <T> withConnectedDevicePointer(
        nodeId: Long,
        block: suspend (Long) -> T
    ): Result<T> {
        val controller = deviceController ?: return Result.failure(
            MatterErrorException(
                "ERR_MATTER_NOT_INITIALIZED",
                "Matter fabric controller is not initialized."
            )
        )

        var lastError: Throwable? = null
        for (attempt in 1..2) {
            try {
                val devicePtr = connectMutex.withLock {
                    withTimeout(10_000L) {
                        suspendCancellableCoroutine<Long> { cont ->
                            controller.getConnectedDevicePointer(
                                nodeId,
                                object : GetConnectedDeviceCallback {
                                    override fun onDeviceConnected(devicePointer: Long) {
                                        if (cont.isActive) cont.resume(devicePointer)
                                    }

                                    override fun onConnectionFailure(nodeId: Long, error: Exception) {
                                        if (cont.isActive) {
                                            cont.resumeWithException(
                                                MatterErrorException(
                                                    "ERR_MATTER_CASE_UNREACHABLE",
                                                    "Could not connect to bulb node $nodeId over local Wi-Fi mDNS/IPv6: ${error.message ?: "timeout"}",
                                                    error
                                                )
                                            )
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
                return Result.success(withTimeout(8_000L) { block(devicePtr) })
            } catch (timeout: TimeoutCancellationException) {
                lastError = MatterErrorException(
                    "ERR_MATTER_CASE_TIMEOUT",
                    "Connection to bulb node $nodeId timed out over local Wi-Fi.",
                    timeout
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (err: Throwable) {
                lastError = err
            }
            if (attempt < 2) {
                delay(350L)
            }
        }
        return Result.failure(
            lastError ?: MatterErrorException(
                "ERR_MATTER_CASE_UNREACHABLE",
                "Could not connect to bulb node $nodeId over local Wi-Fi."
            )
        )
    }

    private fun defaultClusterCallback(
        cont: kotlinx.coroutines.CancellableContinuation<Unit>
    ) = object : ChipClusters.DefaultClusterCallback {
        override fun onSuccess() {
            if (cont.isActive) cont.resume(Unit)
        }

        override fun onError(error: Exception) {
            if (cont.isActive) {
                cont.resumeWithException(
                    MatterErrorException(
                        "ERR_MATTER_CLUSTER_CMD",
                        "Matter cluster command failed: ${error.message ?: error::class.simpleName}",
                        error
                    )
                )
            }
        }
    }

    private companion object {
        const val BLE_STATE_INIT = 1
        const val BLE_STATE_DISCOVER_SERVICE = 2
        const val BLE_STATE_REQUEST_MTU = 3
        const val BLE_STATE_READY = 4
    }
}
