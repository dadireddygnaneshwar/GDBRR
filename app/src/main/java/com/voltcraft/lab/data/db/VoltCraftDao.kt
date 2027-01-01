package com.voltcraft.lab.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface VoltCraftDao {

    @Insert
    suspend fun insertChargeSession(session: ChargeSessionEntity): Long

    @Update
    suspend fun updateChargeSession(session: ChargeSessionEntity)

    @Insert
    suspend fun insertChargePoints(points: List<ChargePointEntity>)

    @Query("SELECT * FROM charge_sessions ORDER BY startWallMs DESC LIMIT :limit")
    fun observeChargeSessions(limit: Int = 60): Flow<List<ChargeSessionEntity>>

    @Query("SELECT * FROM charge_sessions ORDER BY startWallMs DESC LIMIT :limit")
    suspend fun getRecentChargeSessions(limit: Int = 60): List<ChargeSessionEntity>

    @Query("SELECT * FROM charge_sessions WHERE id = :id LIMIT 1")
    suspend fun getChargeSession(id: Long): ChargeSessionEntity?

    @Query("SELECT * FROM charge_sessions WHERE estimatedCapacityMah IS NOT NULL AND wasInterrupted = 0 ORDER BY startWallMs DESC LIMIT :limit")
    suspend fun getCapacitySessions(limit: Int = 15): List<ChargeSessionEntity>

    @Query("SELECT * FROM charge_sessions WHERE estimatedCapacityMah IS NOT NULL AND wasInterrupted = 0 ORDER BY startWallMs DESC LIMIT :limit")
    fun observeCapacitySessions(limit: Int = 15): Flow<List<ChargeSessionEntity>>

    @Query("SELECT * FROM charge_points WHERE sessionId = :sessionId ORDER BY elapsedSec ASC")
    suspend fun getChargePoints(sessionId: Long): List<ChargePointEntity>

    @Query("DELETE FROM charge_sessions WHERE id = :sessionId")
    suspend fun deleteChargeSession(sessionId: Long)

    @Query(
        "DELETE FROM charge_sessions WHERE id NOT IN " +
            "(SELECT id FROM charge_sessions ORDER BY startWallMs DESC LIMIT :keep)"
    )
    suspend fun pruneChargeSessions(keep: Int = 90)

    // Sleep sessions
    @Insert
    suspend fun insertSleepSession(session: SleepSessionEntity): Long

    @Query("SELECT * FROM sleep_sessions ORDER BY endWallMs DESC LIMIT :limit")
    fun observeSleepSessions(limit: Int = 50): Flow<List<SleepSessionEntity>>

    @Query("SELECT * FROM sleep_sessions ORDER BY endWallMs DESC LIMIT :limit")
    suspend fun getRecentSleepSessions(limit: Int = 50): List<SleepSessionEntity>

    @Query(
        "DELETE FROM sleep_sessions WHERE id NOT IN " +
            "(SELECT id FROM sleep_sessions ORDER BY endWallMs DESC LIMIT :keep)"
    )
    suspend fun pruneSleepSessions(keep: Int = 120)

    // Screen-on sessions & per-app drain
    @Insert
    suspend fun insertScreenSession(session: ScreenSessionEntity): Long

    @Insert
    suspend fun insertAppDrains(drains: List<AppDrainEntity>)

    @Query("SELECT * FROM screen_sessions ORDER BY endWallMs DESC LIMIT :limit")
    fun observeScreenSessions(limit: Int = 50): Flow<List<ScreenSessionEntity>>

    @Query(
        "SELECT packageName, MAX(appLabel) AS appLabel, " +
            "SUM(foregroundTimeMs) AS totalForegroundMs, " +
            "SUM(estimatedMah) AS totalEstimatedMah " +
            "FROM app_drains GROUP BY packageName ORDER BY totalEstimatedMah DESC LIMIT :limit"
    )
    fun observeAggregatedAppDrains(limit: Int = 12): Flow<List<AppDrainAggregate>>

    @Query(
        "DELETE FROM screen_sessions WHERE id NOT IN " +
            "(SELECT id FROM screen_sessions ORDER BY endWallMs DESC LIMIT :keep)"
    )
    suspend fun pruneScreenSessions(keep: Int = 120)

    // Cable profiles & benchmarks
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCableProfile(profile: CableProfileEntity): Long

    @Query("SELECT * FROM cable_profiles ORDER BY createdAtMs DESC")
    fun observeCableProfiles(): Flow<List<CableProfileEntity>>

    @Query("DELETE FROM cable_profiles WHERE id = :id")
    suspend fun deleteCableProfile(id: Long)

    @Insert
    suspend fun insertBenchmarkResult(result: BenchmarkResultEntity): Long

    @Query("SELECT * FROM benchmark_results ORDER BY score DESC, sustainedAvgWatts DESC")
    fun observeBenchmarksLeaderboard(): Flow<List<BenchmarkResultEntity>>

    @Query("SELECT * FROM benchmark_results ORDER BY timestampMs DESC LIMIT :limit")
    suspend fun getRecentBenchmarks(limit: Int = 50): List<BenchmarkResultEntity>

    @Query("DELETE FROM benchmark_results WHERE id = :id")
    suspend fun deleteBenchmark(id: Long)

    @Query(
        "DELETE FROM benchmark_results WHERE id NOT IN " +
            "(SELECT id FROM benchmark_results ORDER BY timestampMs DESC LIMIT :keep)"
    )
    suspend fun pruneBenchmarks(keep: Int = 100)
}
