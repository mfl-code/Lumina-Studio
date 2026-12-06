package com.luminastudio.matter.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.luminastudio.matter.domain.model.StarterSeedData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [BulbEntity::class, PresetEntity::class, ScheduleEntity::class],
    version = 1,
    exportSchema = false
)
@TypeConverters(LuminaTypeConverters::class)
abstract class LuminaDatabase : RoomDatabase() {
    abstract fun bulbDao(): BulbDao
    abstract fun presetDao(): PresetDao
    abstract fun scheduleDao(): ScheduleDao

    suspend fun ensureSeeded() {
        if (presetDao().count() == 0) {
            presetDao().insertAll(StarterSeedData.defaultPresets.map { it.toEntity() })
        }
        if (bulbDao().getAllOnce().isEmpty()) {
            bulbDao().upsertAll(StarterSeedData.defaultBulbs.map { it.toEntity() })
        }
        if (scheduleDao().getAllOnce().isEmpty()) {
            scheduleDao().insertAll(StarterSeedData.defaultSchedules.map { it.toEntity() })
        }
    }

    companion object {
        @Volatile
        private var INSTANCE: LuminaDatabase? = null

        fun getInstance(context: Context): LuminaDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LuminaDatabase::class.java,
                    "lumina_local_studio.db"
                ).build().also { db ->
                    INSTANCE = db
                    CoroutineScope(Dispatchers.IO).launch {
                        db.ensureSeeded()
                    }
                }
            }
    }
}
