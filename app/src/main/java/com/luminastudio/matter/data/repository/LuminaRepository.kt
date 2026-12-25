package com.luminastudio.matter.data.repository

import com.luminastudio.matter.data.local.BulbDao
import com.luminastudio.matter.data.local.KeystoreFabricStore
import com.luminastudio.matter.data.local.PresetDao
import com.luminastudio.matter.data.local.ScheduleDao
import com.luminastudio.matter.data.local.toDomain
import com.luminastudio.matter.data.local.toEntity
import com.luminastudio.matter.domain.model.ColorPreset
import com.luminastudio.matter.domain.model.CommissionedBulb
import com.luminastudio.matter.domain.model.LightMode
import com.luminastudio.matter.domain.model.LightingSchedule
import com.luminastudio.matter.domain.model.MatterSetupPayload
import com.luminastudio.matter.matter.MatterFabricClient
import com.luminastudio.matter.scheduler.ScheduleAlarmScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class LuminaRepository(
    private val bulbDao: BulbDao,
    private val presetDao: PresetDao,
    private val scheduleDao: ScheduleDao,
    private val fabricStore: KeystoreFabricStore,
    private val matterClient: MatterFabricClient,
    private val alarmScheduler: ScheduleAlarmScheduler
) {
    val bulbs: Flow<List<CommissionedBulb>> =
        bulbDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    val presets: Flow<List<ColorPreset>> =
        presetDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    val schedules: Flow<List<LightingSchedule>> =
        scheduleDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    val isNativeMatterStack: Boolean
        get() = matterClient.isNativeMatterStack

    suspend fun initialize(): Result<Unit> {
        val fabricId = fabricStore.getOrCreateLocalFabricId()
        return matterClient.initializeFabric(fabricId)
    }

    fun getLastSelectedNodeId(): Long? = fabricStore.getActiveSelectedNodeId()

    fun setLastSelectedNodeId(nodeId: Long) {
        fabricStore.setActiveSelectedNodeId(nodeId)
    }

    fun getSavedWifiCredentials(): Pair<String, String> =
        fabricStore.getSavedWifiSsid() to fabricStore.getSavedWifiPassphrase()

    fun saveWifiCredentials(ssid: String, passphrase: String) {
        fabricStore.saveWifiCredentials(ssid, passphrase)
    }

    fun clearSavedWifiCredentials() {
        fabricStore.clearSavedWifiCredentials()
    }

    suspend fun setBulbPower(nodeId: Long, isOn: Boolean): Result<Unit> {
        val current = bulbDao.getByNodeId(nodeId)?.toDomain()
            ?: return Result.failure(IllegalArgumentException("Bulb not found"))
        if (current.isSimulated) {
            bulbDao.upsert(current.copy(isOn = isOn, lastUpdatedEpochMs = System.currentTimeMillis()).toEntity())
            return Result.success(Unit)
        }
        val result = matterClient.setPower(nodeId, current.endpointId, isOn)
        if (result.isSuccess) {
            bulbDao.upsert(
                current.copy(
                    isOn = isOn,
                    isReachable = true,
                    lastUpdatedEpochMs = System.currentTimeMillis()
                ).toEntity()
            )
        } else {
            updateReachability(nodeId, false)
        }
        return result
    }

    suspend fun setAllBulbsPower(isOn: Boolean): Result<Unit> {
        val all = bulbDao.getAllOnce().map { it.toDomain() }
        var lastError: Throwable? = null
        all.forEach { bulb ->
            val res = setBulbPower(bulb.nodeId, isOn)
            if (res.isFailure) lastError = res.exceptionOrNull()
        }
        return lastError?.let { Result.failure(it) } ?: Result.success(Unit)
    }

    suspend fun updateBulbBrightnessLocal(nodeId: Long, brightness: Int) {
        val current = bulbDao.getByNodeId(nodeId)?.toDomain() ?: return
        bulbDao.upsert(
            current.copy(
                isOn = true,
                brightness = brightness.coerceIn(1, 100),
                lastUpdatedEpochMs = System.currentTimeMillis()
            ).toEntity()
        )
    }

    suspend fun sendBulbBrightnessMatter(nodeId: Long, brightness: Int, transitionTenthsSec: Int = 2): Result<Unit> {
        val current = bulbDao.getByNodeId(nodeId)?.toDomain() ?: return Result.success(Unit)
        if (current.isSimulated) return Result.success(Unit)
        val res = matterClient.setBrightness(nodeId, current.endpointId, brightness, transitionTenthsSec)
        updateReachability(nodeId, res.isSuccess)
        return res
    }

    suspend fun updateBulbHueSatLocal(nodeId: Long, hue: Int, saturation: Int) {
        val current = bulbDao.getByNodeId(nodeId)?.toDomain() ?: return
        bulbDao.upsert(
            current.copy(
                isOn = true,
                mode = LightMode.RGB,
                hue = hue.coerceIn(0, 254),
                saturation = saturation.coerceIn(0, 254),
                lastUpdatedEpochMs = System.currentTimeMillis()
            ).toEntity()
        )
    }

    suspend fun sendBulbHueSatMatter(
        nodeId: Long,
        hue: Int,
        saturation: Int,
        transitionTenthsSec: Int = 2
    ): Result<Unit> {
        val current = bulbDao.getByNodeId(nodeId)?.toDomain() ?: return Result.success(Unit)
        if (current.isSimulated) return Result.success(Unit)
        val res = matterClient.setHueAndSaturation(nodeId, current.endpointId, hue, saturation, transitionTenthsSec)
        updateReachability(nodeId, res.isSuccess)
        return res
    }

    suspend fun updateBulbKelvinLocal(nodeId: Long, kelvin: Int) {
        val current = bulbDao.getByNodeId(nodeId)?.toDomain() ?: return
        bulbDao.upsert(
            current.copy(
                isOn = true,
                mode = LightMode.KELVIN,
                kelvin = kelvin.coerceIn(2000, 6500),
                lastUpdatedEpochMs = System.currentTimeMillis()
            ).toEntity()
        )
    }

    suspend fun sendBulbKelvinMatter(nodeId: Long, kelvin: Int, transitionTenthsSec: Int = 2): Result<Unit> {
        val current = bulbDao.getByNodeId(nodeId)?.toDomain() ?: return Result.success(Unit)
        if (current.isSimulated) return Result.success(Unit)
        val res = matterClient.setColorTemperature(nodeId, current.endpointId, kelvin, transitionTenthsSec)
        updateReachability(nodeId, res.isSuccess)
        return res
    }

    suspend fun setBulbMode(nodeId: Long, mode: LightMode): Result<Unit> {
        val current = bulbDao.getByNodeId(nodeId)?.toDomain() ?: return Result.success(Unit)
        if (current.isSimulated) {
            bulbDao.upsert(current.copy(mode = mode, isOn = true, lastUpdatedEpochMs = System.currentTimeMillis()).toEntity())
            return Result.success(Unit)
        }
        val res = when (mode) {
            LightMode.RGB -> matterClient.setHueAndSaturation(nodeId, current.endpointId, current.hue, current.saturation)
            LightMode.KELVIN -> matterClient.setColorTemperature(nodeId, current.endpointId, current.kelvin)
        }
        if (res.isSuccess) {
            bulbDao.upsert(
                current.copy(
                    mode = mode,
                    isOn = true,
                    isReachable = true,
                    lastUpdatedEpochMs = System.currentTimeMillis()
                ).toEntity()
            )
        } else {
            updateReachability(nodeId, false)
        }
        return res
    }

    suspend fun warmUpBulbConnection(nodeId: Long): Result<Unit> {
        val current = bulbDao.getByNodeId(nodeId)?.toDomain() ?: return Result.success(Unit)
        if (current.isSimulated) return Result.success(Unit)
        initialize()
        val res = matterClient.readBulbState(nodeId, current.endpointId)
        updateReachability(nodeId, res.isSuccess)
        return res.map { }
    }

    suspend fun restoreBulbLightState(
        nodeId: Long,
        snapshot: CommissionedBulb,
        reachable: Boolean = false
    ) {
        val current = bulbDao.getByNodeId(nodeId)?.toDomain() ?: return
        bulbDao.upsert(
            current.copy(
                isOn = snapshot.isOn,
                mode = snapshot.mode,
                hue = snapshot.hue,
                saturation = snapshot.saturation,
                kelvin = snapshot.kelvin,
                brightness = snapshot.brightness,
                isReachable = reachable
            ).toEntity()
        )
    }

    suspend fun applyPresetToBulb(nodeId: Long, preset: ColorPreset, transitionTenthsSec: Int = 4): Result<Unit> {
        val current = bulbDao.getByNodeId(nodeId)?.toDomain()
            ?: return Result.failure(IllegalArgumentException("Bulb not found"))
        val updated = current.copy(
            isOn = true,
            mode = preset.mode,
            hue = preset.hue,
            saturation = preset.saturation,
            kelvin = preset.kelvin,
            brightness = preset.brightness,
            isReachable = true,
            lastUpdatedEpochMs = System.currentTimeMillis()
        )
        if (current.isSimulated) {
            bulbDao.upsert(updated.toEntity())
            return Result.success(Unit)
        }

        matterClient.setPower(nodeId, current.endpointId, true)
        matterClient.setBrightness(nodeId, current.endpointId, preset.brightness, transitionTenthsSec)
        val colorRes = when (preset.mode) {
            LightMode.RGB -> matterClient.setHueAndSaturation(
                nodeId, current.endpointId, preset.hue, preset.saturation, transitionTenthsSec
            )
            LightMode.KELVIN -> matterClient.setColorTemperature(
                nodeId, current.endpointId, preset.kelvin, transitionTenthsSec
            )
        }
        if (colorRes.isSuccess) {
            bulbDao.upsert(updated.toEntity())
        } else {
            updateReachability(nodeId, false)
        }
        return colorRes
    }

    suspend fun applyPresetToAllBulbs(preset: ColorPreset): Result<Unit> {
        val all = bulbDao.getAllOnce().map { it.toDomain() }
        var firstError: Throwable? = null
        all.forEach { bulb ->
            val res = applyPresetToBulb(bulb.nodeId, preset)
            if (res.isFailure && firstError == null) firstError = res.exceptionOrNull()
        }
        return firstError?.let { Result.failure(it) } ?: Result.success(Unit)
    }

    suspend fun commissionMatterBulb(
        bulbName: String,
        payload: MatterSetupPayload,
        wifiSsid: String,
        wifiPassphrase: String,
        bleAddress: String?
    ): Result<CommissionedBulb> {
        val nodeId = fabricStore.allocateNextNodeId()
        val res = matterClient.commissionOverBleToWifi(
            nodeId = nodeId,
            payload = payload,
            wifiSsid = wifiSsid,
            wifiPassphrase = wifiPassphrase,
            bleAddress = bleAddress
        )
        return res.map {
            val bulb = CommissionedBulb(
                nodeId = nodeId,
                endpointId = 1,
                name = bulbName.trim().ifBlank { "Matter Bulb #$nodeId" },
                isOn = true,
                mode = LightMode.KELVIN,
                hue = 24,
                saturation = 180,
                kelvin = 3000,
                brightness = 80,
                isSimulated = false,
                isReachable = true,
                vendorId = payload.vendorId,
                productId = payload.productId
            )
            bulbDao.upsert(bulb.toEntity())
            fabricStore.setActiveSelectedNodeId(nodeId)
            bulb
        }
    }

    suspend fun addLocalDemoBulb(name: String): CommissionedBulb {
        val nodeId = fabricStore.allocateNextNodeId()
        val bulb = CommissionedBulb(
            nodeId = nodeId,
            endpointId = 1,
            name = name.trim().ifBlank { "Studio Bulb" },
            isOn = true,
            mode = LightMode.KELVIN,
            hue = 24,
            saturation = 180,
            kelvin = 2900,
            brightness = 75,
            isSimulated = true,
            isReachable = true
        )
        bulbDao.upsert(bulb.toEntity())
        fabricStore.setActiveSelectedNodeId(nodeId)
        return bulb
    }

    suspend fun renameBulb(nodeId: Long, newName: String) {
        val current = bulbDao.getByNodeId(nodeId)?.toDomain() ?: return
        val cleaned = newName.trim()
        if (cleaned.isNotEmpty()) {
            bulbDao.upsert(current.copy(name = cleaned).toEntity())
        }
    }

    suspend fun removeBulb(nodeId: Long) {
        val current = bulbDao.getByNodeId(nodeId)?.toDomain()
        if (current != null && !current.isSimulated) {
            matterClient.unpairNode(nodeId)
        }
        bulbDao.deleteByNodeId(nodeId)
    }

    suspend fun savePreset(preset: ColorPreset): Long {
        return presetDao.upsert(preset.toEntity())
    }

    suspend fun deletePreset(id: Long) {
        presetDao.deleteById(id)
    }

    suspend fun saveSchedule(schedule: LightingSchedule): Long {
        val id = scheduleDao.upsert(schedule.toEntity())
        val saved = schedule.copy(id = if (schedule.id == 0L) id else schedule.id)
        if (saved.enabled) alarmScheduler.scheduleNext(saved) else alarmScheduler.cancel(saved.id)
        return saved.id
    }

    suspend fun setScheduleEnabled(scheduleId: Long, enabled: Boolean) {
        val existing = scheduleDao.getById(scheduleId)?.toDomain() ?: return
        val updated = existing.copy(enabled = enabled)
        scheduleDao.upsert(updated.toEntity())
        if (enabled) alarmScheduler.scheduleNext(updated) else alarmScheduler.cancel(scheduleId)
    }

    suspend fun deleteSchedule(scheduleId: Long) {
        alarmScheduler.cancel(scheduleId)
        scheduleDao.deleteById(scheduleId)
    }

    suspend fun executeSchedule(scheduleId: Long): Result<Unit> {
        val schedule = scheduleDao.getById(scheduleId)?.toDomain()
            ?: return Result.failure(IllegalArgumentException("Schedule not found"))
        val allBulbs = bulbDao.getAllOnce().map { it.toDomain() }
        val targets = if (schedule.targetNodeIds.isEmpty()) {
            allBulbs
        } else {
            allBulbs.filter { it.nodeId in schedule.targetNodeIds }
        }

        var firstErr: Throwable? = null
        targets.forEach { bulb ->
            if (!schedule.targetPowerOn) {
                val res = setBulbPower(bulb.nodeId, false)
                if (res.isFailure && firstErr == null) firstErr = res.exceptionOrNull()
            } else {
                val updated = bulb.copy(
                    isOn = true,
                    mode = schedule.mode,
                    hue = schedule.hue,
                    saturation = schedule.saturation,
                    kelvin = schedule.kelvin,
                    brightness = schedule.brightness,
                    isReachable = true,
                    lastUpdatedEpochMs = System.currentTimeMillis()
                )
                if (bulb.isSimulated) {
                    bulbDao.upsert(updated.toEntity())
                } else {
                    matterClient.setPower(bulb.nodeId, bulb.endpointId, true)
                    matterClient.setBrightness(
                        bulb.nodeId,
                        bulb.endpointId,
                        schedule.brightness,
                        schedule.transitionTenthsSec
                    )
                    val colorRes = when (schedule.mode) {
                        LightMode.RGB -> matterClient.setHueAndSaturation(
                            bulb.nodeId,
                            bulb.endpointId,
                            schedule.hue,
                            schedule.saturation,
                            schedule.transitionTenthsSec
                        )
                        LightMode.KELVIN -> matterClient.setColorTemperature(
                            bulb.nodeId,
                            bulb.endpointId,
                            schedule.kelvin,
                            schedule.transitionTenthsSec
                        )
                    }
                    if (colorRes.isSuccess) {
                        bulbDao.upsert(updated.toEntity())
                    } else {
                        updateReachability(bulb.nodeId, false)
                        if (firstErr == null) firstErr = colorRes.exceptionOrNull()
                    }
                }
            }
        }
        return firstErr?.let { Result.failure(it) } ?: Result.success(Unit)
    }

    suspend fun rescheduleAllEnabled() {
        val all = scheduleDao.getAllOnce().map { it.toDomain() }
        alarmScheduler.rescheduleAll(all)
    }

    private suspend fun updateReachability(nodeId: Long, reachable: Boolean) {
        val existing = bulbDao.getByNodeId(nodeId)?.toDomain() ?: return
        if (existing.isReachable != reachable) {
            bulbDao.upsert(existing.copy(isReachable = reachable).toEntity())
        }
    }
}
