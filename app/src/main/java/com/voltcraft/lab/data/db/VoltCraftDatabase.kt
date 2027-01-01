package com.voltcraft.lab.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ChargeSessionEntity::class,
        ChargePointEntity::class,
        SleepSessionEntity::class,
        ScreenSessionEntity::class,
        AppDrainEntity::class,
        CableProfileEntity::class,
        BenchmarkResultEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class VoltCraftDatabase : RoomDatabase() {
    abstract fun dao(): VoltCraftDao

    suspend fun pruneAll() {
        val d = dao()
        d.pruneChargeSessions(90)
        d.pruneSleepSessions(120)
        d.pruneScreenSessions(120)
        d.pruneBenchmarks(100)
    }

    companion object {
        @Volatile
        private var instance: VoltCraftDatabase? = null

        fun getInstance(context: Context): VoltCraftDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    VoltCraftDatabase::class.java,
                    "voltcraft.db"
                )
                    .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { instance = it }
            }
        }
    }
}
