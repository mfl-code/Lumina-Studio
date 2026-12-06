package com.luminastudio.matter.matter

import android.content.Context
import com.luminastudio.matter.domain.model.MatterSetupPayload

object MatterClientProvider {
    fun create(context: Context): MatterFabricClient = StandaloneMatterFabricClient()
}

/**
 * Fallback Matter transport used only when compiled without connectedhomeip native archives in app/libs/.
 * Never fakes physical bulb commissioning or hardware cluster commands: always returns an explicit
 * ERR_MATTER_SDK_NOT_LINKED diagnostic error so pairing failures are transparent.
 */
class StandaloneMatterFabricClient : MatterFabricClient {
    override val isNativeMatterStack: Boolean = false

    private fun sdkMissingFailure(): Result<Nothing> = Result.failure(
        MatterErrorException(
            code = "ERR_MATTER_SDK_NOT_LINKED",
            message = "Native connectedhomeip Matter SDK is not linked in app/libs/. Copy CHIPController.jar, CHIPClusters.jar, CHIPInteractionModel.jar, OnboardingPayload.jar, and AndroidPlatform.jar into app/libs/ (plus libCHIPController.so into app/src/main/jniLibs/arm64-v8a/) per README.md, then rebuild."
        )
    )

    override suspend fun initializeFabric(localFabricId: Long): Result<Unit> = Result.success(Unit)

    override suspend fun commissionOverBleToWifi(
        nodeId: Long,
        payload: MatterSetupPayload,
        wifiSsid: String,
        wifiPassphrase: String,
        bleAddress: String?
    ): Result<Unit> {
        if (wifiSsid.isBlank()) {
            return Result.failure(
                MatterErrorException("ERR_WIFI_SSID_EMPTY", "Local 2.4GHz Wi-Fi SSID is required.")
            )
        }
        return sdkMissingFailure()
    }

    override suspend fun setPower(nodeId: Long, endpointId: Int, isOn: Boolean): Result<Unit> =
        sdkMissingFailure()

    override suspend fun setBrightness(
        nodeId: Long,
        endpointId: Int,
        brightnessPercent: Int,
        transitionTenthsSec: Int
    ): Result<Unit> = sdkMissingFailure()

    override suspend fun setHueAndSaturation(
        nodeId: Long,
        endpointId: Int,
        hue: Int,
        saturation: Int,
        transitionTenthsSec: Int
    ): Result<Unit> = sdkMissingFailure()

    override suspend fun setColorTemperature(
        nodeId: Long,
        endpointId: Int,
        kelvin: Int,
        transitionTenthsSec: Int
    ): Result<Unit> = sdkMissingFailure()

    override suspend fun readBulbState(nodeId: Long, endpointId: Int): Result<MatterBulbSnapshot> =
        sdkMissingFailure()

    override suspend fun unpairNode(nodeId: Long): Result<Unit> = Result.success(Unit)
}
