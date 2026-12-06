package com.luminastudio.matter.matter

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.location.LocationManager
import android.os.Build
import android.os.ParcelUuid
import androidx.core.location.LocationManagerCompat
import com.luminastudio.matter.domain.model.DiscoveredBleDevice
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

sealed interface BleScanEvent {
    data class Devices(
        val devices: List<DiscoveredBleDevice>,
        val totalBleBeaconsSeen: Int
    ) : BleScanEvent

    data class Error(val code: String, val message: String) : BleScanEvent
}

/**
 * Direct Android BluetoothLeScanner for Matter CHIPoBLE peripherals (Service UUID 0xFFF6).
 * Scans without restrictive setServiceUuid filters because Matter bulbs normally advertise
 * 0xFFF6 inside BLE Service Data (AD type 0x16) rather than Service UUID lists (AD type 0x03).
 * Runs 100% locally with zero Google Play Services involvement.
 */
class BleCommissioningScanner(private val context: Context) {

    fun scanForMatterDevices(
        targetDiscriminator: Int? = null,
        isShortDiscriminator: Boolean = false
    ): Flow<BleScanEvent> = callbackFlow {
        val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = btManager?.adapter
        val scanner = adapter?.bluetoothLeScanner

        if (adapter == null) {
            discoveredDevices.clear()
            trySend(BleScanEvent.Error("ERR_BLE_UNSUPPORTED", "Bluetooth hardware is unavailable on this device."))
            close()
            return@callbackFlow
        }
        if (!adapter.isEnabled || scanner == null) {
            discoveredDevices.clear()
            trySend(BleScanEvent.Error("ERR_BLE_DISABLED", "Bluetooth is turned off. Enable Bluetooth to scan for Matter bulbs."))
            close()
            return@callbackFlow
        }
        discoveredDevices.clear()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            val locationOn = locationManager != null && LocationManagerCompat.isLocationEnabled(locationManager)
            if (!locationOn) {
                trySend(
                    BleScanEvent.Error(
                        "ERR_LOCATION_DISABLED",
                        "Android Location Services must be turned on for Bluetooth LE scanning on Android 11 and older."
                    )
                )
                close()
                return@callbackFlow
            }
        }

        val foundMatter = linkedMapOf<String, DiscoveredBleDevice>()
        val seenAnyBleAddresses = linkedSetOf<String>()
        var lastBeaconUpdateMs = 0L

        fun emitSnapshot(force: Boolean) {
            val now = System.currentTimeMillis()
            if (!force && now - lastBeaconUpdateMs < 400L) return
            lastBeaconUpdateMs = now
            val sorted = foundMatter.values.sortedWith(
                compareByDescending<DiscoveredBleDevice> { it.matchesPayload }
                    .thenByDescending { it.rssi }
            )
            trySend(BleScanEvent.Devices(sorted, seenAnyBleAddresses.size))
        }

        @SuppressLint("MissingPermission")
        fun processResult(result: ScanResult) {
            val address = result.device?.address ?: return
            val isNewBeacon = seenAnyBleAddresses.add(address)

            val record = result.scanRecord
            val serviceData = record?.getServiceData(MATTER_PARCEL_UUID)
            val hasServiceUuid = record?.serviceUuids?.contains(MATTER_PARCEL_UUID) == true

            if (serviceData == null && !hasServiceUuid) {
                if (isNewBeacon) emitSnapshot(force = false)
                return
            }

            val adv = parseMatterBleAdvertisement(serviceData)
            val discriminator = adv?.discriminator
            val matches = if (targetDiscriminator == null || discriminator == null) {
                false
            } else if (isShortDiscriminator) {
                (discriminator ushr 8) == (targetDiscriminator and 0x0F)
            } else {
                discriminator == (targetDiscriminator and 0x0FFF)
            }

            result.device?.let { discoveredDevices[address] = it }

            val name = runCatching { result.device?.name }.getOrNull()
                ?: record?.deviceName
                ?: "Matter Bulb"

            foundMatter[address] = DiscoveredBleDevice(
                address = address,
                name = name,
                discriminator = discriminator,
                rssi = result.rssi,
                matchesPayload = matches,
                vendorId = adv?.vendorId,
                productId = adv?.productId,
                advVersion = adv?.advVersion,
                isConnectable = result.isConnectable,
                hasAdditionalData = adv?.hasAdditionalData ?: false
            )
            emitSnapshot(force = true)
        }

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                processResult(result)
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>) {
                results.forEach { processResult(it) }
            }

            override fun onScanFailed(errorCode: Int) {
                val reason = when (errorCode) {
                    SCAN_FAILED_ALREADY_STARTED -> "BLE scan already active"
                    SCAN_FAILED_APPLICATION_REGISTRATION_FAILED -> "Android BLE app registration failed"
                    SCAN_FAILED_INTERNAL_ERROR -> "Android Bluetooth stack internal error"
                    SCAN_FAILED_FEATURE_UNSUPPORTED -> "BLE extended scan unsupported"
                    else -> "Android BLE scan error code $errorCode"
                }
                trySend(BleScanEvent.Error("ERR_BLE_SCAN_$errorCode", reason))
            }
        }

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        // Emit immediate initial state so UI confirms scanning started before first packet arrives
        trySend(BleScanEvent.Devices(emptyList(), 0))

        runCatching {
            @SuppressLint("MissingPermission")
            scanner.startScan(null, settings, callback)
        }.onFailure { ex ->
            val code = if (ex is SecurityException) "ERR_BLE_PERMISSION" else "ERR_BLE_START_FAILED"
            trySend(BleScanEvent.Error(code, ex.message ?: "Failed to start BLE scan."))
        }

        awaitClose {
            runCatching {
                @SuppressLint("MissingPermission")
                scanner.stopScan(callback)
            }
        }
    }

    private fun parseMatterBleAdvertisement(serviceData: ByteArray?): MatterBleAdvertisement? {
        if (serviceData == null || serviceData.size < 3) return null
        val low = serviceData[1].toInt() and 0xFF
        val high = serviceData[2].toInt() and 0x0F
        val discriminator = (high shl 8) or low
        val advVersion = (serviceData[2].toInt() and 0xF0) ushr 4

        val vendorId = if (serviceData.size >= 5) {
            ((serviceData[4].toInt() and 0xFF) shl 8) or (serviceData[3].toInt() and 0xFF)
        } else {
            null
        }
        val productId = if (serviceData.size >= 7) {
            ((serviceData[6].toInt() and 0xFF) shl 8) or (serviceData[5].toInt() and 0xFF)
        } else {
            null
        }
        val hasAdditionalData = serviceData.size >= 8 && (serviceData[7].toInt() and 0x01) != 0

        return MatterBleAdvertisement(
            discriminator = discriminator,
            advVersion = advVersion,
            vendorId = vendorId,
            productId = productId,
            hasAdditionalData = hasAdditionalData
        )
    }

    private data class MatterBleAdvertisement(
        val discriminator: Int,
        val advVersion: Int,
        val vendorId: Int?,
        val productId: Int?,
        val hasAdditionalData: Boolean
    )

    companion object {
        val MATTER_SERVICE_UUID: UUID = UUID.fromString("0000FFF6-0000-1000-8000-00805F9B34FB")
        val MATTER_PARCEL_UUID: ParcelUuid = ParcelUuid(MATTER_SERVICE_UUID)
        private val discoveredDevices = ConcurrentHashMap<String, BluetoothDevice>()

        fun cachedDevice(address: String): BluetoothDevice? = discoveredDevices[address]

        fun clearCachedDevices() {
            discoveredDevices.clear()
        }

        @SuppressLint("MissingPermission")
        suspend fun awaitFreshMatterDevice(
            context: Context,
            targetDiscriminator: Int?,
            isShortDiscriminator: Boolean,
            fallbackAddress: String?
        ): BluetoothDevice? {
            val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter = btManager?.adapter
            val scanner = adapter?.bluetoothLeScanner
            if (adapter == null || !adapter.isEnabled || scanner == null) {
                discoveredDevices.clear()
                return null
            }

            val found = withTimeoutOrNull(3_000L) {
                suspendCancellableCoroutine<BluetoothDevice?> { cont ->
                    val callback = object : ScanCallback() {
                        override fun onScanResult(callbackType: Int, result: ScanResult) {
                            val dev = result.device ?: return
                            val addr = dev.address ?: return
                            val record = result.scanRecord
                            val serviceData = record?.getServiceData(MATTER_PARCEL_UUID)
                            val hasUuid = record?.serviceUuids?.contains(MATTER_PARCEL_UUID) == true
                            if (serviceData == null && !hasUuid) return

                            val disc = if (serviceData != null && serviceData.size >= 3) {
                                ((serviceData[2].toInt() and 0x0F) shl 8) or (serviceData[1].toInt() and 0xFF)
                            } else null

                            val discMatches = if (targetDiscriminator != null && disc != null) {
                                if (isShortDiscriminator) {
                                    (disc ushr 8) == (targetDiscriminator and 0x0F)
                                } else {
                                    disc == (targetDiscriminator and 0x0FFF)
                                }
                            } else false

                            val addrMatches = fallbackAddress != null && addr.equals(fallbackAddress, ignoreCase = true)
                            if (discMatches || addrMatches) {
                                discoveredDevices[addr] = dev
                                if (cont.isActive) {
                                    runCatching { scanner.stopScan(this) }
                                    cont.resume(dev)
                                }
                            }
                        }

                        override fun onScanFailed(errorCode: Int) {
                            if (cont.isActive) cont.resume(null)
                        }
                    }

                    val settings = ScanSettings.Builder()
                        .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                        .build()

                    runCatching {
                        scanner.startScan(null, settings, callback)
                    }.onFailure {
                        if (cont.isActive) cont.resume(null)
                    }

                    cont.invokeOnCancellation {
                        runCatching { scanner.stopScan(callback) }
                    }
                }
            }
            // Give the Android BLE controller time to exit scan state before connectGatt
            delay(500L)
            return found
        }
    }
}
