package com.luminastudio.matter.matter

import com.luminastudio.matter.domain.model.LightMode
import com.luminastudio.matter.domain.model.MatterSetupPayload

data class MatterBulbSnapshot(
    val isOn: Boolean,
    val mode: LightMode,
    val hue: Int,
    val saturation: Int,
    val kelvin: Int,
    val brightness: Int
)

class MatterErrorException(
    val code: String,
    override val message: String,
    cause: Throwable? = null
) : Exception(message, cause)

fun Throwable.toErrorCodeAndMessage(): Pair<String, String> = when (this) {
    is MatterErrorException -> code to message
    else -> "ERR_MATTER_UNKNOWN" to (message ?: "Unknown Matter transport error")
}

/**
 * Local Matter over Wi-Fi fabric & cluster transport contract.
 * Implemented by ChipMatterFabricClient (matterNative) and
 * StandaloneMatterFabricClient (standalone) — zero Google or vendor servers.
 */
interface MatterFabricClient {
    val isNativeMatterStack: Boolean

    suspend fun initializeFabric(localFabricId: Long): Result<Unit>

    suspend fun commissionOverBleToWifi(
        nodeId: Long,
        payload: MatterSetupPayload,
        wifiSsid: String,
        wifiPassphrase: String,
        bleAddress: String?
    ): Result<Unit>

    suspend fun setPower(nodeId: Long, endpointId: Int, isOn: Boolean): Result<Unit>

    suspend fun setBrightness(
        nodeId: Long,
        endpointId: Int,
        brightnessPercent: Int,
        transitionTenthsSec: Int = 2
    ): Result<Unit>

    suspend fun setHueAndSaturation(
        nodeId: Long,
        endpointId: Int,
        hue: Int,
        saturation: Int,
        transitionTenthsSec: Int = 2
    ): Result<Unit>

    suspend fun setColorTemperature(
        nodeId: Long,
        endpointId: Int,
        kelvin: Int,
        transitionTenthsSec: Int = 2
    ): Result<Unit>

    suspend fun readBulbState(nodeId: Long, endpointId: Int): Result<MatterBulbSnapshot>

    suspend fun unpairNode(nodeId: Long): Result<Unit>
}
