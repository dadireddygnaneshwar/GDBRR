package com.voltcraft.lab.ui

import android.app.Activity
import android.app.Application
import android.os.BatteryManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.voltcraft.lab.VoltCraftApp
import com.voltcraft.lab.core.CableBenchmarkReport
import com.voltcraft.lab.core.CableBenchmarkScorer
import com.voltcraft.lab.core.CapacityHealthEstimator
import com.voltcraft.lab.core.CcCvEtaPredictor
import com.voltcraft.lab.core.CellArchitecture
import com.voltcraft.lab.core.ChargePhase
import com.voltcraft.lab.core.ChargeSessionPoint
import com.voltcraft.lab.core.ChargingStatus
import com.voltcraft.lab.core.DiagnosticMarker
import com.voltcraft.lab.core.EtaPrediction
import com.voltcraft.lab.core.FloatRingBuffer
import com.voltcraft.lab.core.NormalizedSample
import com.voltcraft.lab.core.PluggedSource
import com.voltcraft.lab.core.ThermalCliffDetector
import com.voltcraft.lab.data.db.AppDrainAggregate
import com.voltcraft.lab.data.db.BenchmarkResultEntity
import com.voltcraft.lab.data.db.CableProfileEntity
import com.voltcraft.lab.data.db.ChargeSessionEntity
import com.voltcraft.lab.data.db.ScreenSessionEntity
import com.voltcraft.lab.data.db.SleepSessionEntity
import com.voltcraft.lab.data.prefs.VoltCraftSettings
import com.voltcraft.lab.data.prefs.WidgetSnapshot
import com.voltcraft.lab.hardware.HardwareTelemetryEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.coroutines.coroutineContext
import kotlin.math.abs

data class BenchmarkUiState(
    val isRunning: Boolean = false,
    val elapsedSec: Int = 0,
    val targetSec: Int = 60,
    val liveWatts: Double = 0.0,
    val liveVoltageMv: Int = 0,
    val liveCurrentMa: Double = 0.0,
    val liveTempC: Double = 0.0,
    val sampleCount: Int = 0,
    val lastReport: CableBenchmarkReport? = null,
    val errorMessage: String? = null
)

data class DrainDetectiveState(
    val tareBaselineMw: Double? = null,
    val tareBaselineMa: Double? = null,
    val torchEnabled: Boolean = false,
    val speakerEnabled: Boolean = false,
    val brightnessFraction: Float = -1f, // -1 = system auto
    val preferredRefreshHz: Float = 0f   // 0 = system default
)

data class SelectedSessionXRay(
    val session: ChargeSessionEntity,
    val points: List<ChargeSessionPoint>,
    val markers: List<DiagnosticMarker>
)

class VoltCraftViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as VoltCraftApp
    val repository = app.repository
    val settingsStore = app.settingsStore
    val subsystemToggler = app.subsystemToggler
    val floatingHud = app.floatingHud
    val orchestrator = app.orchestrator

    val settings: StateFlow<VoltCraftSettings> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), VoltCraftSettings())

    val chargeSessions: StateFlow<List<ChargeSessionEntity>> = repository.chargeSessions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sleepSessions: StateFlow<List<SleepSessionEntity>> = repository.sleepSessions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val screenSessions: StateFlow<List<ScreenSessionEntity>> = repository.screenSessions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val appDrains: StateFlow<List<AppDrainAggregate>> = repository.appDrains
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val cableProfiles: StateFlow<List<CableProfileEntity>> = repository.cableProfiles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val benchmarks: StateFlow<List<BenchmarkResultEntity>> = repository.benchmarksLeaderboard
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val estimatedCapacityMah: StateFlow<Double?> = repository.estimatedCapacityMah
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val fgsFallbackActive: StateFlow<Boolean> = repository.fgsFallbackActive

    private val _liveSample = MutableStateFlow(
        NormalizedSample(
            timestampMs = System.currentTimeMillis(),
            elapsedRealtimeMs = 0L,
            currentMa = 0.0,
            currentAvgMa = 0.0,
            voltageMv = 0,
            effectivePowerMultiplier = 1.0,
            powerWatts = 0.0,
            powerMw = 0.0,
            tempC = 0.0,
            levelPercent = 0f,
            chargeCounterUah = -1,
            status = ChargingStatus.UNKNOWN,
            plugged = PluggedSource.NONE,
            technology = "Li-ion",
            healthCode = BatteryManager.BATTERY_HEALTH_GOOD,
            cycleCount = -1,
            thermalHeadroom = Float.NaN,
            detectedUnitIsMicroAmps = false,
            invertedPolarity = false
        )
    )
    val liveSample: StateFlow<NormalizedSample> = _liveSample.asStateFlow()

    private val _eta = MutableStateFlow(
        EtaPrediction(null, null, ChargePhase.DISCHARGING, 0.0)
    )
    val eta: StateFlow<EtaPrediction> = _eta.asStateFlow()

    // Fixed primitive ring buffers (zero allocation per tick / draw frame)
    private val wattsRing = FloatRingBuffer(60)
    private val tempRing = FloatRingBuffer(60)
    val sparklineWattsBuffer = FloatArray(60)
    val sparklineTempBuffer = FloatArray(60)
    private val _sparklineVersion = MutableStateFlow(0)
    val sparklineVersion: StateFlow<Int> = _sparklineVersion.asStateFlow()
    private var _sparklineCount = 0
    val sparklineCount: Int get() = _sparklineCount

    // Rolling current window for smooth ETA
    private val currentAvgRing = FloatRingBuffer(10)

    private val _benchmarkState = MutableStateFlow(BenchmarkUiState())
    val benchmarkState: StateFlow<BenchmarkUiState> = _benchmarkState.asStateFlow()
    private val benchmarkPoints = ArrayList<ChargeSessionPoint>(130)
    private var benchmarkStartMs = 0L

    private val _drainDetective = MutableStateFlow(DrainDetectiveState())
    val drainDetective: StateFlow<DrainDetectiveState> = _drainDetective.asStateFlow()

    private val _selectedXRay = MutableStateFlow<SelectedSessionXRay?>(null)
    val selectedXRay: StateFlow<SelectedSessionXRay?> = _selectedXRay.asStateFlow()

    private val _highSpeedLabActive = MutableStateFlow(false)
    fun setHighSpeedLabActive(active: Boolean) {
        _highSpeedLabActive.value = active
    }

    private var lastWidgetUpdateMs = 0L

    /**
     * Scoped strictly to Lifecycle.State.STARTED from MainActivity.
     * Immediately halts when app enters background — zero background polling.
     */
    suspend fun runForegroundTelemetryLoop() {
        while (coroutineContext.isActive) {
            val s = settings.value
            val sample = app.telemetryEngine.readNormalized(s.cellArchitecture, s.customMultiplier)
            _liveSample.value = sample

            wattsRing.push(sample.powerWatts.toFloat())
            tempRing.push(sample.tempC.toFloat())
            _sparklineCount = wattsRing.copyInto(sparklineWattsBuffer)
            tempRing.copyInto(sparklineTempBuffer)
            _sparklineVersion.value = _sparklineVersion.value + 1

            currentAvgRing.push(abs(sample.currentMa).toFloat())
            var sumI = 0.0
            for (i in 0 until currentAvgRing.size) sumI += currentAvgRing.getAt(i)
            val rollingI = if (currentAvgRing.size > 0) sumI / currentAvgRing.size else abs(sample.currentMa)

            val capMah = estimatedCapacityMah.value ?: s.designCapacityMah.toDouble()
            _eta.value = CcCvEtaPredictor.predict(
                levelPercent = sample.levelPercent,
                rollingCurrentMa = rollingI,
                capacityMah = capMah,
                isCharging = sample.isPluggedIn && sample.status != ChargingStatus.DISCHARGING,
                learnedTaperK = s.learnedTaperK
            )

            // Guard alerts while user actively watches screen
            if (!sample.isPluggedIn) {
                app.alarmController.evaluateBatteryGuardOnly(sample, s)
            }

            // Capture benchmark sample if running
            if (_benchmarkState.value.isRunning) {
                val elapsedSec = ((sample.timestampMs - benchmarkStartMs) / 1000L).coerceAtLeast(0L)
                if (!sample.isPluggedIn) {
                    cancelBenchmark("Charger disconnected during benchmark.")
                } else {
                    benchmarkPoints.add(
                        ChargeSessionPoint(
                            elapsedSec = elapsedSec,
                            levelPercent = sample.levelPercent,
                            powerWatts = sample.powerWatts.coerceAtLeast(0.0),
                            currentMa = sample.currentMa,
                            voltageMv = sample.voltageMv,
                            tempC = sample.tempC,
                            chargeCounterUah = sample.chargeCounterUah
                        )
                    )
                    _benchmarkState.value = _benchmarkState.value.copy(
                        elapsedSec = elapsedSec.toInt().coerceAtMost(60),
                        liveWatts = sample.powerWatts.coerceAtLeast(0.0),
                        liveVoltageMv = sample.voltageMv,
                        liveCurrentMa = sample.currentMa,
                        liveTempC = sample.tempC,
                        sampleCount = benchmarkPoints.size
                    )
                    if (elapsedSec >= 60L) {
                        finishBenchmark()
                    }
                }
            }

            // Push widget snapshot throttled (max once per 20s while app open)
            if (sample.timestampMs - lastWidgetUpdateMs >= 20_000L) {
                lastWidgetUpdateMs = sample.timestampMs
                val est = estimatedCapacityMah.value
                val health = est?.let {
                    CapacityHealthEstimator.computeHealthPercent(it, s.designCapacityMah.toDouble()).toFloat()
                } ?: 0f
                val snap = WidgetSnapshot(
                    levelPercent = sample.levelPercent.toInt(),
                    powerWatts = sample.powerWatts.toFloat(),
                    tempC = sample.tempC.toFloat(),
                    healthPercent = health,
                    isCharging = sample.isPluggedIn
                )
                settingsStore.saveWidgetSnapshot(snap)
                VoltCraftWidgetProviderHelper.push(app, snap)
            }

            val intervalMs = if (_benchmarkState.value.isRunning || _highSpeedLabActive.value) 500L else 1000L
            delay(intervalMs)
        }
    }

    // --- Cable Benchmark Actions ---

    fun startBenchmark() {
        val sample = _liveSample.value
        if (!sample.isPluggedIn) {
            _benchmarkState.value = _benchmarkState.value.copy(
                isRunning = false,
                errorMessage = "Plug in a USB-C charger & cable first to benchmark."
            )
            return
        }
        benchmarkPoints.clear()
        benchmarkStartMs = System.currentTimeMillis()
        _benchmarkState.value = BenchmarkUiState(
            isRunning = true,
            elapsedSec = 0,
            targetSec = 60,
            liveWatts = sample.powerWatts.coerceAtLeast(0.0),
            liveVoltageMv = sample.voltageMv,
            liveCurrentMa = sample.currentMa,
            liveTempC = sample.tempC,
            sampleCount = 0,
            lastReport = null,
            errorMessage = null
        )
    }

    fun cancelBenchmark(message: String? = null) {
        benchmarkPoints.clear()
        _benchmarkState.value = BenchmarkUiState(
            isRunning = false,
            errorMessage = message
        )
    }

    private fun finishBenchmark() {
        val report = CableBenchmarkScorer.score(benchmarkPoints.toList())
        _benchmarkState.value = BenchmarkUiState(
            isRunning = false,
            elapsedSec = 60,
            sampleCount = report.sampleCount,
            lastReport = report
        )
        viewModelScope.launch {
            val s = settings.value
            val profileId = if (s.activeCableProfileId > 0L) {
                s.activeCableProfileId
            } else {
                val existing = cableProfiles.value.firstOrNull()
                existing?.id ?: repository.addCableProfile("Default USB-C Gear", "Auto Profile")
            }
            val profileName = cableProfiles.value.firstOrNull { it.id == profileId }?.name
                ?: s.activeCableProfileName.ifBlank { "Default USB-C Gear" }
            repository.saveBenchmark(
                BenchmarkResultEntity(
                    cableProfileId = profileId,
                    profileName = profileName,
                    timestampMs = System.currentTimeMillis(),
                    peakWatts = report.peakWatts,
                    sustainedAvgWatts = report.sustainedAvgWatts,
                    voltageSagStdDevMv = report.voltageSagStdDevMv,
                    currentRippleIndex = report.currentRippleIndex,
                    thermalRiseDegPerMin = report.thermalRiseDegPerMin,
                    avgTempC = report.avgTempC,
                    maxTempC = report.maxTempC,
                    score = report.score,
                    gradeLabel = report.grade.label,
                    summary = report.summary
                )
            )
        }
    }

    fun addCableProfile(name: String, adapterSpec: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.addCableProfile(name, adapterSpec.ifBlank { "USB-C PD" })
        }
    }

    fun selectActiveCable(profile: CableProfileEntity) {
        viewModelScope.launch {
            settingsStore.updateActiveCable(profile.id, profile.name)
        }
    }

    fun deleteBenchmark(id: Long) {
        viewModelScope.launch { repository.deleteBenchmark(id) }
    }

    // --- Subsystem Differential Lab ("Drain Detective") ---

    fun tareBaseline() {
        val sample = _liveSample.value
        _drainDetective.value = _drainDetective.value.copy(
            tareBaselineMw = sample.powerMw,
            tareBaselineMa = sample.currentMa
        )
    }

    fun clearTare() {
        _drainDetective.value = _drainDetective.value.copy(
            tareBaselineMw = null,
            tareBaselineMa = null
        )
    }

    fun toggleTorch() {
        val next = !_drainDetective.value.torchEnabled
        val ok = subsystemToggler.setTorchEnabled(next)
        if (ok || !next) {
            _drainDetective.value = _drainDetective.value.copy(torchEnabled = next && ok)
        }
    }

    fun toggleSpeakerTone() {
        val next = !_drainDetective.value.speakerEnabled
        subsystemToggler.setSpeakerToneEnabled(next)
        _drainDetective.value = _drainDetective.value.copy(speakerEnabled = next)
    }

    fun setBrightnessOverride(activity: Activity?, fraction: Float) {
        subsystemToggler.setWindowBrightness(activity, fraction)
        _drainDetective.value = _drainDetective.value.copy(brightnessFraction = fraction)
    }

    fun setRefreshRateOverride(activity: Activity?, hz: Float) {
        subsystemToggler.setPreferredRefreshRate(activity, hz)
        _drainDetective.value = _drainDetective.value.copy(preferredRefreshHz = hz)
    }

    fun releaseLabSubsystems(activity: Activity?) {
        subsystemToggler.releaseAll(activity)
        _drainDetective.value = _drainDetective.value.copy(
            torchEnabled = false,
            speakerEnabled = false,
            brightnessFraction = -1f,
            preferredRefreshHz = 0f
        )
    }

    // --- History X-Ray ---

    fun openSessionXRay(session: ChargeSessionEntity) {
        viewModelScope.launch {
            val points = repository.getSessionPoints(session.id)
            val markers = ThermalCliffDetector.detect(points)
            _selectedXRay.value = SelectedSessionXRay(session, points, markers)
        }
    }

    fun closeSessionXRay() {
        _selectedXRay.value = null
    }

    fun deleteSession(sessionId: Long) {
        viewModelScope.launch {
            repository.deleteChargeSession(sessionId)
            if (_selectedXRay.value?.session?.id == sessionId) {
                _selectedXRay.value = null
            }
        }
    }

    // --- Settings Actions ---

    fun setCellArchitecture(arch: CellArchitecture, customMultiplier: Double? = null) {
        viewModelScope.launch {
            settingsStore.updateCellArchitecture(arch, customMultiplier)
            floatingHud.refreshSettings()
        }
    }

    fun dismissCalibrationWizard() {
        viewModelScope.launch { settingsStore.dismissCalibrationWizard() }
    }

    fun dismissWelcomeGuide() {
        viewModelScope.launch { settingsStore.dismissWelcomeGuide() }
    }

    fun setDesignCapacity(mah: Int) {
        viewModelScope.launch { settingsStore.updateDesignCapacity(mah, confirmed = true) }
    }

    fun setChargeLimit(enabled: Boolean, percent: Int? = null) {
        viewModelScope.launch { settingsStore.updateChargeLimit(enabled, percent) }
    }

    fun setOverheatAlert(enabled: Boolean, thresholdC: Double? = null) {
        viewModelScope.launch { settingsStore.updateOverheatAlert(enabled, thresholdC) }
    }

    fun setTrueSaturationAlert(enabled: Boolean) {
        viewModelScope.launch { settingsStore.updateTrueSaturationAlert(enabled) }
    }

    fun setSuddenUnplugAlert(enabled: Boolean) {
        viewModelScope.launch { settingsStore.updateSuddenUnplugAlert(enabled) }
    }

    fun setLowBatteryAlert(enabled: Boolean, percent: Int? = null) {
        viewModelScope.launch { settingsStore.updateLowBatteryAlert(enabled, percent) }
    }

    fun setProgressiveVolume(enabled: Boolean) {
        viewModelScope.launch { settingsStore.updateProgressiveVolume(enabled) }
    }

    fun setAlarmToneUri(uri: String) {
        viewModelScope.launch { settingsStore.updateAlarmToneUri(uri) }
    }

    fun setFloatingHudEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.updateFloatingHudEnabled(enabled)
            orchestrator.syncFloatingHud(enabled)
        }
    }

    fun healthStatusText(code: Int): String = HardwareTelemetryEngine.healthLabel(code)

    suspend fun generateCsvExport(): String = repository.exportCsv()
    suspend fun generateJsonExport(): String = repository.exportJson()

    override fun onCleared() {
        subsystemToggler.stopTone()
        super.onCleared()
    }
}

private object VoltCraftWidgetProviderHelper {
    fun push(app: VoltCraftApp, snap: WidgetSnapshot) {
        com.voltcraft.lab.power.VoltCraftWidgetProvider.pushSnapshot(app, snap)
    }
}
