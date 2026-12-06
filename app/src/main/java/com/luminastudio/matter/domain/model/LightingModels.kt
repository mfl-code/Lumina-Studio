package com.luminastudio.matter.domain.model

enum class LightMode {
    RGB,
    KELVIN
}

enum class Weekday(val bit: Int, val shortLabel: String, val calendarDay: Int) {
    MON(1 shl 0, "M", java.util.Calendar.MONDAY),
    TUE(1 shl 1, "T", java.util.Calendar.TUESDAY),
    WED(1 shl 2, "W", java.util.Calendar.WEDNESDAY),
    THU(1 shl 3, "T", java.util.Calendar.THURSDAY),
    FRI(1 shl 4, "F", java.util.Calendar.FRIDAY),
    SAT(1 shl 5, "S", java.util.Calendar.SATURDAY),
    SUN(1 shl 6, "S", java.util.Calendar.SUNDAY);

    companion object {
        const val ALL_DAYS_MASK = 0b1111111
        const val WEEKDAYS_MASK = 0b0011111
        const val WEEKENDS_MASK = 0b1100000

        fun fromBitmask(mask: Int): Set<Weekday> =
            entries.filter { (mask and it.bit) != 0 }.toSet()

        fun toBitmask(days: Set<Weekday>): Int =
            days.fold(0) { acc, d -> acc or d.bit }
    }
}

data class CommissionedBulb(
    val nodeId: Long,
    val endpointId: Int = 1,
    val name: String,
    val isOn: Boolean = true,
    val mode: LightMode = LightMode.KELVIN,
    val hue: Int = 24,            // Matter 0..254
    val saturation: Int = 210,    // Matter 0..254
    val kelvin: Int = 2700,       // 2000K..6500K
    val brightness: Int = 80,     // 1..100%
    val isSimulated: Boolean = false,
    val isReachable: Boolean = true,
    val vendorId: Int = 0,
    val productId: Int = 0,
    val lastUpdatedEpochMs: Long = System.currentTimeMillis()
)

data class ColorPreset(
    val id: Long = 0,
    val name: String,
    val mode: LightMode,
    val hue: Int,
    val saturation: Int,
    val kelvin: Int,
    val brightness: Int,
    val isBuiltIn: Boolean = false
)

data class LightingSchedule(
    val id: Long = 0,
    val name: String,
    val enabled: Boolean = true,
    val hour: Int,
    val minute: Int,
    val daysMask: Int = Weekday.ALL_DAYS_MASK,
    val targetNodeIds: List<Long> = emptyList(), // Empty = all bulbs
    val targetPowerOn: Boolean = true,
    val mode: LightMode = LightMode.KELVIN,
    val hue: Int = 24,
    val saturation: Int = 200,
    val kelvin: Int = 2700,
    val brightness: Int = 75,
    val transitionTenthsSec: Int = 30
)

data class MatterSetupPayload(
    val version: Int,
    val vendorId: Int,
    val productId: Int,
    val commissioningFlow: Int,
    val discoveryCapabilitiesMask: Int,
    val discriminator: Int,
    val setupPinCode: Long,
    val isShortDiscriminator: Boolean = false,
    val rawPayload: String = ""
)

data class DiscoveredBleDevice(
    val address: String,
    val name: String?,
    val discriminator: Int?,
    val rssi: Int,
    val matchesPayload: Boolean = false,
    val vendorId: Int? = null,
    val productId: Int? = null,
    val advVersion: Int? = null,
    val isConnectable: Boolean = true,
    val hasAdditionalData: Boolean = false
)

data class DiscoveredMdnsBulb(
    val instanceName: String,
    val hostAddress: String?,
    val port: Int,
    val nodeIdHex: String?
)

object StarterSeedData {
    val defaultBulbs = listOf(
        CommissionedBulb(
            nodeId = 1001L,
            endpointId = 1,
            name = "Desk Lamp",
            isOn = true,
            mode = LightMode.KELVIN,
            hue = 24,
            saturation = 180,
            kelvin = 3200,
            brightness = 82,
            isSimulated = true,
            isReachable = true
        ),
        CommissionedBulb(
            nodeId = 1002L,
            endpointId = 1,
            name = "Bedside Globe",
            isOn = true,
            mode = LightMode.RGB,
            hue = 18,
            saturation = 225,
            kelvin = 2400,
            brightness = 55,
            isSimulated = true,
            isReachable = true
        ),
        CommissionedBulb(
            nodeId = 1003L,
            endpointId = 1,
            name = "Floor Uplight",
            isOn = false,
            mode = LightMode.RGB,
            hue = 152,
            saturation = 210,
            kelvin = 4500,
            brightness = 68,
            isSimulated = true,
            isReachable = true
        )
    )

    val defaultPresets = listOf(
        ColorPreset(
            name = "Candlelight",
            mode = LightMode.KELVIN,
            hue = 20,
            saturation = 220,
            kelvin = 2100,
            brightness = 42,
            isBuiltIn = true
        ),
        ColorPreset(
            name = "Warm Studio",
            mode = LightMode.KELVIN,
            hue = 24,
            saturation = 180,
            kelvin = 2900,
            brightness = 78,
            isBuiltIn = true
        ),
        ColorPreset(
            name = "Crisp Daylight",
            mode = LightMode.KELVIN,
            hue = 140,
            saturation = 40,
            kelvin = 5600,
            brightness = 95,
            isBuiltIn = true
        ),
        ColorPreset(
            name = "Sunset Ember",
            mode = LightMode.RGB,
            hue = 14,
            saturation = 240,
            kelvin = 2200,
            brightness = 68,
            isBuiltIn = true
        ),
        ColorPreset(
            name = "Deep Lagoon",
            mode = LightMode.RGB,
            hue = 148,
            saturation = 230,
            kelvin = 5000,
            brightness = 64,
            isBuiltIn = true
        ),
        ColorPreset(
            name = "Nordic Lavender",
            mode = LightMode.RGB,
            hue = 188,
            saturation = 195,
            kelvin = 4200,
            brightness = 58,
            isBuiltIn = true
        )
    )

    val defaultSchedules = listOf(
        LightingSchedule(
            name = "Morning Wake",
            enabled = true,
            hour = 7,
            minute = 15,
            daysMask = Weekday.WEEKDAYS_MASK,
            targetNodeIds = emptyList(),
            targetPowerOn = true,
            mode = LightMode.KELVIN,
            hue = 24,
            saturation = 120,
            kelvin = 4800,
            brightness = 85,
            transitionTenthsSec = 150
        ),
        LightingSchedule(
            name = "Evening Wind-Down",
            enabled = true,
            hour = 21,
            minute = 30,
            daysMask = Weekday.ALL_DAYS_MASK,
            targetNodeIds = emptyList(),
            targetPowerOn = true,
            mode = LightMode.KELVIN,
            hue = 18,
            saturation = 220,
            kelvin = 2300,
            brightness = 40,
            transitionTenthsSec = 100
        )
    )
}
