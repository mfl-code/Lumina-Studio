package com.luminastudio.matter.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BulbDao {
    @Query("SELECT * FROM bulbs ORDER BY isSimulated ASC, name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<BulbEntity>>

    @Query("SELECT * FROM bulbs")
    suspend fun getAllOnce(): List<BulbEntity>

    @Query("SELECT * FROM bulbs WHERE nodeId = :nodeId LIMIT 1")
    suspend fun getByNodeId(nodeId: Long): BulbEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(bulb: BulbEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(bulbs: List<BulbEntity>)

    @Query("DELETE FROM bulbs WHERE nodeId = :nodeId")
    suspend fun deleteByNodeId(nodeId: Long)

    @Query("DELETE FROM bulbs WHERE isSimulated = 1")
    suspend fun deleteSimulatedBulbs()
}

@Dao
interface PresetDao {
    @Query("SELECT * FROM presets ORDER BY isBuiltIn ASC, name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<PresetEntity>>

    @Query("SELECT COUNT(*) FROM presets")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(preset: PresetEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(presets: List<PresetEntity>)

    @Update
    suspend fun update(preset: PresetEntity)

    @Query("DELETE FROM presets WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface ScheduleDao {
    @Query("SELECT * FROM schedules ORDER BY hour ASC, minute ASC")
    fun observeAll(): Flow<List<ScheduleEntity>>

    @Query("SELECT * FROM schedules")
    suspend fun getAllOnce(): List<ScheduleEntity>

    @Query("SELECT * FROM schedules WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ScheduleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(schedule: ScheduleEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(schedules: List<ScheduleEntity>)

    @Query("DELETE FROM schedules WHERE id = :id")
    suspend fun deleteById(id: Long)
}
