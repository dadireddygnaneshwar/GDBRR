package com.voltcraft.lab

import android.app.Application
import com.voltcraft.lab.data.BatteryRepository
import com.voltcraft.lab.data.db.VoltCraftDatabase
import com.voltcraft.lab.data.prefs.SettingsStore
import com.voltcraft.lab.hardware.DesignCapacityResolver
import com.voltcraft.lab.hardware.HardwareTelemetryEngine
import com.voltcraft.lab.hardware.SubsystemToggler
import com.voltcraft.lab.power.FloatingHudOverlay
import com.voltcraft.lab.power.PowerStateOrchestrator
import com.voltcraft.lab.power.SafetyAlarmController
import com.voltcraft.lab.power.ScreenCheckpointManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class VoltCraftApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: VoltCraftDatabase
        private set
    lateinit var settingsStore: SettingsStore
        private set
    lateinit var repository: BatteryRepository
        private set
    lateinit var telemetryEngine: HardwareTelemetryEngine
        private set
    lateinit var subsystemToggler: SubsystemToggler
        private set
    lateinit var alarmController: SafetyAlarmController
        private set
    lateinit var floatingHud: FloatingHudOverlay
        private set
    lateinit var checkpointManager: ScreenCheckpointManager
        private set
    lateinit var orchestrator: PowerStateOrchestrator
        private set

    override fun onCreate() {
        super.onCreate()
        database = VoltCraftDatabase.getInstance(this)
        settingsStore = SettingsStore(this)
        repository = BatteryRepository(database, settingsStore)
        telemetryEngine = HardwareTelemetryEngine(this)
        subsystemToggler = SubsystemToggler(this)
        alarmController = SafetyAlarmController(this)
        floatingHud = FloatingHudOverlay(this, telemetryEngine, settingsStore)
        checkpointManager = ScreenCheckpointManager(this, telemetryEngine, database, settingsStore)
        orchestrator = PowerStateOrchestrator(
            context = this,
            telemetryEngine = telemetryEngine,
            repository = repository,
            checkpointManager = checkpointManager,
            alarmController = alarmController,
            floatingHud = floatingHud
        )

        checkpointManager.register()

        appScope.launch {
            val prefs = settingsStore.getSettings()
            if (!prefs.designCapacityConfirmed) {
                DesignCapacityResolver.resolveDesignCapacityMah(this@VoltCraftApp)?.let { detected ->
                    settingsStore.updateDesignCapacity(detected, confirmed = false)
                }
            }
            if (prefs.floatingHudEnabled) {
                orchestrator.syncFloatingHud(true)
            }
            if (telemetryEngine.isCurrentlyPluggedIn()) {
                orchestrator.startChargingServiceSafely()
            }
        }
    }
}
