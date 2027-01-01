package com.voltcraft.lab.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "charge_sessions")
data class ChargeSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val startWallMs: Long,
    val endWallMs: Long,
    val startLevel: Float,
    val endLevel: Float,
    val startCounterUah: Int,
    val endCounterUah: Int,
    val peakWatts: Double,
    val avgWatts: Double,
    val maxTempC: Double,
    val avgTempC: Double,
    val pluggedSource: String,
    val cableProfileName: String,
    val estimatedCapacityMah: Double?,
    val wasInterrupted: Boolean,
    val isTrueSaturated: Boolean,
    val taperDecayK: Double
)

@Entity(
    tableName = "charge_points",
    foreignKeys = [
        ForeignKey(
            entity = ChargeSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId")]
)
data class ChargePointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sessionId: Long,
    val elapsedSec: Long,
    val levelPercent: Float,
    val powerWatts: Double,
    val currentMa: Double,
    val voltageMv: Int,
    val tempC: Double,
    val chargeCounterUah: Int
)

@Entity(tableName = "sleep_sessions")
data class SleepSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val startWallMs: Long,
    val endWallMs: Long,
    val totalOffMs: Long,
    val awakeMs: Long,
    val deepSleepMs: Long,
    val deepSleepPercent: Double,
    val drainMah: Double,
    val drainPercent: Double,
    val mahPerHour: Double,
    val percentPerHour: Double
)

@Entity(tableName = "screen_sessions")
data class ScreenSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val startWallMs: Long,
    val endWallMs: Long,
    val durationMs: Long,
    val drainMah: Double,
    val drainPercent: Double,
    val mahPerHour: Double,
    val percentPerHour: Double
)

@Entity(
    tableName = "app_drains",
    foreignKeys = [
        ForeignKey(
            entity = ScreenSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["screenSessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("screenSessionId")]
)
data class AppDrainEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val screenSessionId: Long,
    val packageName: String,
    val appLabel: String,
    val foregroundTimeMs: Long,
    val sharePercent: Double,
    val estimatedMah: Double,
    val mahPerHour: Double
)

@Entity(tableName = "cable_profiles")
data class CableProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val adapterSpec: String,
    val createdAtMs: Long
)

@Entity(tableName = "benchmark_results")
data class BenchmarkResultEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val cableProfileId: Long,
    val profileName: String,
    val timestampMs: Long,
    val peakWatts: Double,
    val sustainedAvgWatts: Double,
    val voltageSagStdDevMv: Double,
    val currentRippleIndex: Double,
    val thermalRiseDegPerMin: Double,
    val avgTempC: Double,
    val maxTempC: Double,
    val score: Int,
    val gradeLabel: String,
    val summary: String
)

data class AppDrainAggregate(
    val packageName: String,
    val appLabel: String,
    val totalForegroundMs: Long,
    val totalEstimatedMah: Double
)
