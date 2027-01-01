package com.voltcraft.lab.data

import com.voltcraft.lab.core.CapacityHealthEstimator
import com.voltcraft.lab.core.ChargeSessionPoint
import com.voltcraft.lab.core.SessionCapacitySample
import com.voltcraft.lab.data.db.AppDrainAggregate
import com.voltcraft.lab.data.db.BenchmarkResultEntity
import com.voltcraft.lab.data.db.CableProfileEntity
import com.voltcraft.lab.data.db.ChargePointEntity
import com.voltcraft.lab.data.db.ChargeSessionEntity
import com.voltcraft.lab.data.db.ScreenSessionEntity
import com.voltcraft.lab.data.db.SleepSessionEntity
import com.voltcraft.lab.data.db.VoltCraftDatabase
import com.voltcraft.lab.data.export.DiagnosticsExporter
import com.voltcraft.lab.data.prefs.SettingsStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

class BatteryRepository(
    private val db: VoltCraftDatabase,
    val settings: SettingsStore
) {
    private val dao = db.dao()

    private val _fgsFallbackActive = MutableStateFlow(false)
    val fgsFallbackActive: StateFlow<Boolean> = _fgsFallbackActive.asStateFlow()

    fun setFgsFallbackActive(active: Boolean) {
        _fgsFallbackActive.value = active
    }

    val chargeSessions: Flow<List<ChargeSessionEntity>> = dao.observeChargeSessions(60)
    val sleepSessions: Flow<List<SleepSessionEntity>> = dao.observeSleepSessions(50)
    val screenSessions: Flow<List<ScreenSessionEntity>> = dao.observeScreenSessions(50)
    val appDrains: Flow<List<AppDrainAggregate>> = dao.observeAggregatedAppDrains(12)
    val cableProfiles: Flow<List<CableProfileEntity>> = dao.observeCableProfiles()
    val benchmarksLeaderboard: Flow<List<BenchmarkResultEntity>> = dao.observeBenchmarksLeaderboard()

    val estimatedCapacityMah: Flow<Double?> = dao.observeCapacitySessions(15).map { list ->
        val samples = list.mapNotNull { entity ->
            val est = entity.estimatedCapacityMah ?: return@mapNotNull null
            SessionCapacitySample(
                sessionId = entity.id,
                timestampMs = entity.startWallMs,
                deltaLevelPercent = (entity.endLevel - entity.startLevel).toDouble(),
                estimatedMah = est
            )
        }
        CapacityHealthEstimator.estimateCapacityWeightedMedian(samples)
    }

    suspend fun getEstimatedCapacitySnapshot(): Double? {
        val list = dao.getCapacitySessions(15)
        val samples = list.mapNotNull { entity ->
            val est = entity.estimatedCapacityMah ?: return@mapNotNull null
            SessionCapacitySample(
                sessionId = entity.id,
                timestampMs = entity.startWallMs,
                deltaLevelPercent = (entity.endLevel - entity.startLevel).toDouble(),
                estimatedMah = est
            )
        }
        return CapacityHealthEstimator.estimateCapacityWeightedMedian(samples)
    }

    suspend fun getSessionPoints(sessionId: Long): List<ChargeSessionPoint> {
        return dao.getChargePoints(sessionId).map {
            ChargeSessionPoint(
                elapsedSec = it.elapsedSec,
                levelPercent = it.levelPercent,
                powerWatts = it.powerWatts,
                currentMa = it.currentMa,
                voltageMv = it.voltageMv,
                tempC = it.tempC,
                chargeCounterUah = it.chargeCounterUah
            )
        }
    }

    suspend fun startChargeSession(entity: ChargeSessionEntity): Long {
        return dao.insertChargeSession(entity)
    }

    suspend fun flushChargePoints(points: List<ChargePointEntity>) {
        if (points.isNotEmpty()) {
            dao.insertChargePoints(points)
        }
    }

    suspend fun finalizeChargeSession(session: ChargeSessionEntity) {
        dao.updateChargeSession(session)
        db.pruneAll()
    }

    suspend fun deleteChargeSession(sessionId: Long) {
        dao.deleteChargeSession(sessionId)
    }

    suspend fun addCableProfile(name: String, adapterSpec: String): Long {
        val id = dao.insertCableProfile(
            CableProfileEntity(
                name = name.trim(),
                adapterSpec = adapterSpec.trim(),
                createdAtMs = System.currentTimeMillis()
            )
        )
        settings.updateActiveCable(id, name.trim())
        return id
    }

    suspend fun deleteCableProfile(id: Long) {
        dao.deleteCableProfile(id)
    }

    suspend fun saveBenchmark(result: BenchmarkResultEntity): Long {
        val id = dao.insertBenchmarkResult(result)
        dao.pruneBenchmarks(100)
        return id
    }

    suspend fun deleteBenchmark(id: Long) {
        dao.deleteBenchmark(id)
    }

    suspend fun exportCsv(): String {
        val sessions = dao.getRecentChargeSessions(60)
        val pts = sessions.associate { it.id to dao.getChargePoints(it.id) }
        val benchmarks = dao.getRecentBenchmarks(60)
        val sleeps = dao.getRecentSleepSessions(60)
        return DiagnosticsExporter.toCsv(sessions, pts, benchmarks, sleeps)
    }

    suspend fun exportJson(): String {
        val prefs = settings.getSettings()
        val est = getEstimatedCapacitySnapshot()
        val health = est?.let { CapacityHealthEstimator.computeHealthPercent(it, prefs.designCapacityMah.toDouble()) }
        val sessions = dao.getRecentChargeSessions(60)
        val pts = sessions.associate { it.id to dao.getChargePoints(it.id) }
        val benchmarks = dao.getRecentBenchmarks(60)
        val sleeps = dao.getRecentSleepSessions(60)
        return DiagnosticsExporter.toJson(prefs.designCapacityMah, est, health, sessions, pts, benchmarks, sleeps)
    }
}
