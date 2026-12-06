package com.luminastudio.matter.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import com.luminastudio.matter.domain.model.ColorPreset
import com.luminastudio.matter.domain.model.CommissionedBulb
import com.luminastudio.matter.domain.model.LightMode
import com.luminastudio.matter.domain.model.LightingSchedule

@Entity(tableName = "bulbs")
data class BulbEntity(
    @PrimaryKey val nodeId: Long,
    val endpointId: Int,
    val name: String,
    val isOn: Boolean,
    val mode: String,
    val hue: Int,
    val saturation: Int,
    val kelvin: Int,
    val brightness: Int,
    val isSimulated: Boolean,
    val isReachable: Boolean,
    val vendorId: Int,
    val productId: Int,
    val lastUpdatedEpochMs: Long
)

@Entity(tableName = "presets")
data class PresetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val mode: String,
    val hue: Int,
    val saturation: Int,
    val kelvin: Int,
    val brightness: Int,
    val isBuiltIn: Boolean
)

@Entity(tableName = "schedules")
data class ScheduleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val enabled: Boolean,
    val hour: Int,
    val minute: Int,
    val daysMask: Int,
    val targetNodeIdsCsv: String,
    val targetPowerOn: Boolean,
    val mode: String,
    val hue: Int,
    val saturation: Int,
    val kelvin: Int,
    val brightness: Int,
    val transitionTenthsSec: Int
)

class LuminaTypeConverters {
    @TypeConverter
    fun fromLightMode(mode: LightMode): String = mode.name

    @TypeConverter
    fun toLightMode(value: String): LightMode =
        runCatching { LightMode.valueOf(value) }.getOrDefault(LightMode.KELVIN)
}

fun BulbEntity.toDomain(): CommissionedBulb = CommissionedBulb(
    nodeId = nodeId,
    endpointId = endpointId,
    name = name,
    isOn = isOn,
    mode = runCatching { LightMode.valueOf(mode) }.getOrDefault(LightMode.KELVIN),
    hue = hue,
    saturation = saturation,
    kelvin = kelvin,
    brightness = brightness,
    isSimulated = isSimulated,
    isReachable = isReachable,
    vendorId = vendorId,
    productId = productId,
    lastUpdatedEpochMs = lastUpdatedEpochMs
)

fun CommissionedBulb.toEntity(): BulbEntity = BulbEntity(
    nodeId = nodeId,
    endpointId = endpointId,
    name = name,
    isOn = isOn,
    mode = mode.name,
    hue = hue,
    saturation = saturation,
    kelvin = kelvin,
    brightness = brightness,
    isSimulated = isSimulated,
    isReachable = isReachable,
    vendorId = vendorId,
    productId = productId,
    lastUpdatedEpochMs = lastUpdatedEpochMs
)

fun PresetEntity.toDomain(): ColorPreset = ColorPreset(
    id = id,
    name = name,
    mode = runCatching { LightMode.valueOf(mode) }.getOrDefault(LightMode.KELVIN),
    hue = hue,
    saturation = saturation,
    kelvin = kelvin,
    brightness = brightness,
    isBuiltIn = isBuiltIn
)

fun ColorPreset.toEntity(): PresetEntity = PresetEntity(
    id = id,
    name = name,
    mode = mode.name,
    hue = hue,
    saturation = saturation,
    kelvin = kelvin,
    brightness = brightness,
    isBuiltIn = isBuiltIn
)

fun ScheduleEntity.toDomain(): LightingSchedule = LightingSchedule(
    id = id,
    name = name,
    enabled = enabled,
    hour = hour,
    minute = minute,
    daysMask = daysMask,
    targetNodeIds = targetNodeIdsCsv.split(",")
        .mapNotNull { it.trim().toLongOrNull() },
    targetPowerOn = targetPowerOn,
    mode = runCatching { LightMode.valueOf(mode) }.getOrDefault(LightMode.KELVIN),
    hue = hue,
    saturation = saturation,
    kelvin = kelvin,
    brightness = brightness,
    transitionTenthsSec = transitionTenthsSec
)

fun LightingSchedule.toEntity(): ScheduleEntity = ScheduleEntity(
    id = id,
    name = name,
    enabled = enabled,
    hour = hour,
    minute = minute,
    daysMask = daysMask,
    targetNodeIdsCsv = targetNodeIds.joinToString(","),
    targetPowerOn = targetPowerOn,
    mode = mode.name,
    hue = hue,
    saturation = saturation,
    kelvin = kelvin,
    brightness = brightness,
    transitionTenthsSec = transitionTenthsSec
)
