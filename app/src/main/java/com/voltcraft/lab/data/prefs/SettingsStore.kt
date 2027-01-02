package com.voltcraft.lab.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.voltcraft.lab.core.CellArchitecture
import com.voltcraft.lab.core.SleepCheckpoint
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.voltCraftDataStore: DataStore<Preferences> by preferencesDataStore(name = "voltcraft_prefs")

data class VoltCraftSettings(
    val cellArchitecture: CellArchitecture = CellArchitecture.SINGLE_CELL_1S,
    val customMultiplier: Double = 1.0,
    val designCapacityMah: Int = 5000,
    val designCapacityConfirmed: Boolean = false,
    val chargeLimitEnabled: Boolean = true,
    val chargeLimitPercent: Int = 80,
    val trueSaturationAlertEnabled: Boolean = true,
    val overheatAlertEnabled: Boolean = true,
    val overheatThresholdC: Double = 40.0,
    val suddenUnplugAlertEnabled: Boolean = false,
    val lowBatteryAlertEnabled: Boolean = false,
    val lowBatteryThresholdPercent: Int = 20,
    val progressiveVolume: Boolean = true,
    val alarmToneUri: String = "",
    val floatingHudEnabled: Boolean = false,
    val activeCableProfileId: Long = -1L,
    val activeCableProfileName: String = "",
    val calibrationWizardDismissed: Boolean = false,
    val welcomeGuideDismissed: Boolean = false,
    val learnedTaperK: Double = 0.085
)

data class WidgetSnapshot(
    val levelPercent: Int = 0,
    val powerWatts: Float = 0f,
    val tempC: Float = 0f,
    val healthPercent: Float = 0f,
    val isCharging: Boolean = false
)

class SettingsStore(private val context: Context) {

    private val ds = context.applicationContext.voltCraftDataStore

    val settingsFlow: Flow<VoltCraftSettings> = ds.data.map { p ->
        val archName = p[Keys.CELL_ARCH] ?: CellArchitecture.SINGLE_CELL_1S.name
        val arch = runCatching { CellArchitecture.valueOf(archName) }.getOrDefault(CellArchitecture.SINGLE_CELL_1S)
        VoltCraftSettings(
            cellArchitecture = arch,
            customMultiplier = p[Keys.CUSTOM_MULTIPLIER] ?: 1.0,
            designCapacityMah = p[Keys.DESIGN_CAPACITY_MAH] ?: 5000,
            designCapacityConfirmed = p[Keys.DESIGN_CAPACITY_CONFIRMED] ?: false,
            chargeLimitEnabled = p[Keys.CHARGE_LIMIT_ENABLED] ?: true,
            chargeLimitPercent = (p[Keys.CHARGE_LIMIT_PERCENT] ?: 80).coerceIn(60, 95),
            trueSaturationAlertEnabled = p[Keys.TRUE_SAT_ALERT] ?: true,
            overheatAlertEnabled = p[Keys.OVERHEAT_ALERT] ?: true,
            overheatThresholdC = (p[Keys.OVERHEAT_THRESHOLD_C] ?: 40.0).coerceIn(34.0, 50.0),
            suddenUnplugAlertEnabled = p[Keys.SUDDEN_UNPLUG_ALERT] ?: false,
            lowBatteryAlertEnabled = p[Keys.LOW_BATTERY_ALERT] ?: false,
            lowBatteryThresholdPercent = (p[Keys.LOW_BATTERY_THRESHOLD] ?: 20).coerceIn(5, 40),
            progressiveVolume = p[Keys.PROGRESSIVE_VOLUME] ?: true,
            alarmToneUri = p[Keys.ALARM_TONE_URI] ?: "",
            floatingHudEnabled = p[Keys.FLOATING_HUD_ENABLED] ?: false,
            activeCableProfileId = p[Keys.ACTIVE_CABLE_ID] ?: -1L,
            activeCableProfileName = p[Keys.ACTIVE_CABLE_NAME] ?: "",
            calibrationWizardDismissed = p[Keys.CALIBRATION_DISMISSED] ?: false,
            welcomeGuideDismissed = p[Keys.WELCOME_GUIDE_DISMISSED] ?: false,
            learnedTaperK = (p[Keys.LEARNED_TAPER_K] ?: 0.085).coerceIn(0.03, 0.22)
        )
    }

    suspend fun getSettings(): VoltCraftSettings = settingsFlow.first()

    suspend fun updateCellArchitecture(arch: CellArchitecture, customMultiplier: Double? = null) {
        ds.edit { p ->
            p[Keys.CELL_ARCH] = arch.name
            if (customMultiplier != null) {
                p[Keys.CUSTOM_MULTIPLIER] = customMultiplier.coerceIn(0.5, 4.0)
            }
            p[Keys.CALIBRATION_DISMISSED] = true
        }
    }

    suspend fun dismissCalibrationWizard() {
        ds.edit { it[Keys.CALIBRATION_DISMISSED] = true }
    }

    suspend fun dismissWelcomeGuide() {
        ds.edit { it[Keys.WELCOME_GUIDE_DISMISSED] = true }
    }

    suspend fun updateDesignCapacity(mah: Int, confirmed: Boolean = true) {
        ds.edit {
            it[Keys.DESIGN_CAPACITY_MAH] = mah.coerceIn(1500, 15000)
            it[Keys.DESIGN_CAPACITY_CONFIRMED] = confirmed
        }
    }

    suspend fun updateChargeLimit(enabled: Boolean, percent: Int? = null) {
        ds.edit {
            it[Keys.CHARGE_LIMIT_ENABLED] = enabled
            if (percent != null) it[Keys.CHARGE_LIMIT_PERCENT] = percent.coerceIn(60, 95)
        }
    }

    suspend fun updateOverheatAlert(enabled: Boolean, thresholdC: Double? = null) {
        ds.edit {
            it[Keys.OVERHEAT_ALERT] = enabled
            if (thresholdC != null) it[Keys.OVERHEAT_THRESHOLD_C] = thresholdC.coerceIn(34.0, 50.0)
        }
    }

    suspend fun updateTrueSaturationAlert(enabled: Boolean) {
        ds.edit { it[Keys.TRUE_SAT_ALERT] = enabled }
    }

    suspend fun updateSuddenUnplugAlert(enabled: Boolean) {
        ds.edit { it[Keys.SUDDEN_UNPLUG_ALERT] = enabled }
    }

    suspend fun updateLowBatteryAlert(enabled: Boolean, thresholdPercent: Int? = null) {
        ds.edit {
            it[Keys.LOW_BATTERY_ALERT] = enabled
            if (thresholdPercent != null) it[Keys.LOW_BATTERY_THRESHOLD] = thresholdPercent.coerceIn(5, 40)
        }
    }

    suspend fun updateProgressiveVolume(enabled: Boolean) {
        ds.edit { it[Keys.PROGRESSIVE_VOLUME] = enabled }
    }

    suspend fun updateAlarmToneUri(uri: String) {
        ds.edit { it[Keys.ALARM_TONE_URI] = uri }
    }

    suspend fun updateFloatingHudEnabled(enabled: Boolean) {
        ds.edit { it[Keys.FLOATING_HUD_ENABLED] = enabled }
    }

    suspend fun updateActiveCable(id: Long, name: String) {
        ds.edit {
            it[Keys.ACTIVE_CABLE_ID] = id
            it[Keys.ACTIVE_CABLE_NAME] = name
        }
    }

    suspend fun updateLearnedTaperK(k: Double) {
        ds.edit { it[Keys.LEARNED_TAPER_K] = k.coerceIn(0.03, 0.22) }
    }

    // Checkpoints persisted with zero background services
    suspend fun saveSleepCheckpoint(cp: SleepCheckpoint?) {
        ds.edit { p ->
            if (cp == null) {
                p.remove(Keys.SLEEP_WALL)
            } else {
                p[Keys.SLEEP_WALL] = cp.wallTimeMs
                p[Keys.SLEEP_ELAPSED] = cp.elapsedRealtimeMs
                p[Keys.SLEEP_UPTIME] = cp.uptimeMillis
                p[Keys.SLEEP_COUNTER] = cp.chargeCounterUah
                p[Keys.SLEEP_LEVEL] = cp.batteryLevel
                p[Keys.SLEEP_VOLTAGE] = cp.voltageMv
                p[Keys.SLEEP_TEMP] = cp.tempDeciC
            }
        }
    }

    suspend fun loadSleepCheckpoint(): SleepCheckpoint? {
        val p = ds.data.first()
        val wall = p[Keys.SLEEP_WALL] ?: return null
        return SleepCheckpoint(
            wallTimeMs = wall,
            elapsedRealtimeMs = p[Keys.SLEEP_ELAPSED] ?: return null,
            uptimeMillis = p[Keys.SLEEP_UPTIME] ?: return null,
            chargeCounterUah = p[Keys.SLEEP_COUNTER] ?: -1,
            batteryLevel = p[Keys.SLEEP_LEVEL] ?: 0,
            voltageMv = p[Keys.SLEEP_VOLTAGE] ?: 0,
            tempDeciC = p[Keys.SLEEP_TEMP] ?: 0
        )
    }

    suspend fun saveScreenOnCheckpoint(cp: SleepCheckpoint?) {
        ds.edit { p ->
            if (cp == null) {
                p.remove(Keys.SCREEN_WALL)
            } else {
                p[Keys.SCREEN_WALL] = cp.wallTimeMs
                p[Keys.SCREEN_ELAPSED] = cp.elapsedRealtimeMs
                p[Keys.SCREEN_UPTIME] = cp.uptimeMillis
                p[Keys.SCREEN_COUNTER] = cp.chargeCounterUah
                p[Keys.SCREEN_LEVEL] = cp.batteryLevel
                p[Keys.SCREEN_VOLTAGE] = cp.voltageMv
                p[Keys.SCREEN_TEMP] = cp.tempDeciC
            }
        }
    }

    suspend fun loadScreenOnCheckpoint(): SleepCheckpoint? {
        val p = ds.data.first()
        val wall = p[Keys.SCREEN_WALL] ?: return null
        return SleepCheckpoint(
            wallTimeMs = wall,
            elapsedRealtimeMs = p[Keys.SCREEN_ELAPSED] ?: return null,
            uptimeMillis = p[Keys.SCREEN_UPTIME] ?: return null,
            chargeCounterUah = p[Keys.SCREEN_COUNTER] ?: -1,
            batteryLevel = p[Keys.SCREEN_LEVEL] ?: 0,
            voltageMv = p[Keys.SCREEN_VOLTAGE] ?: 0,
            tempDeciC = p[Keys.SCREEN_TEMP] ?: 0
        )
    }

    suspend fun saveWidgetSnapshot(snap: WidgetSnapshot) {
        ds.edit { p ->
            p[Keys.WIDGET_LEVEL] = snap.levelPercent
            p[Keys.WIDGET_WATTS] = snap.powerWatts
            p[Keys.WIDGET_TEMP] = snap.tempC
            p[Keys.WIDGET_HEALTH] = snap.healthPercent
            p[Keys.WIDGET_CHARGING] = snap.isCharging
        }
    }

    suspend fun loadWidgetSnapshot(): WidgetSnapshot {
        val p = ds.data.first()
        return WidgetSnapshot(
            levelPercent = p[Keys.WIDGET_LEVEL] ?: 0,
            powerWatts = p[Keys.WIDGET_WATTS] ?: 0f,
            tempC = p[Keys.WIDGET_TEMP] ?: 0f,
            healthPercent = p[Keys.WIDGET_HEALTH] ?: 0f,
            isCharging = p[Keys.WIDGET_CHARGING] ?: false
        )
    }

    private object Keys {
        val CELL_ARCH = stringPreferencesKey("cell_arch")
        val CUSTOM_MULTIPLIER = doublePreferencesKey("custom_multiplier")
        val DESIGN_CAPACITY_MAH = intPreferencesKey("design_cap_mah")
        val DESIGN_CAPACITY_CONFIRMED = booleanPreferencesKey("design_cap_confirmed")
        val CHARGE_LIMIT_ENABLED = booleanPreferencesKey("charge_limit_enabled")
        val CHARGE_LIMIT_PERCENT = intPreferencesKey("charge_limit_percent")
        val TRUE_SAT_ALERT = booleanPreferencesKey("true_sat_alert")
        val OVERHEAT_ALERT = booleanPreferencesKey("overheat_alert")
        val OVERHEAT_THRESHOLD_C = doublePreferencesKey("overheat_threshold_c")
        val SUDDEN_UNPLUG_ALERT = booleanPreferencesKey("sudden_unplug_alert")
        val LOW_BATTERY_ALERT = booleanPreferencesKey("low_battery_alert")
        val LOW_BATTERY_THRESHOLD = intPreferencesKey("low_battery_threshold")
        val PROGRESSIVE_VOLUME = booleanPreferencesKey("progressive_volume")
        val ALARM_TONE_URI = stringPreferencesKey("alarm_tone_uri")
        val FLOATING_HUD_ENABLED = booleanPreferencesKey("floating_hud_enabled")
        val ACTIVE_CABLE_ID = longPreferencesKey("active_cable_id")
        val ACTIVE_CABLE_NAME = stringPreferencesKey("active_cable_name")
        val CALIBRATION_DISMISSED = booleanPreferencesKey("calibration_dismissed")
        val WELCOME_GUIDE_DISMISSED = booleanPreferencesKey("welcome_guide_dismissed")
        val LEARNED_TAPER_K = doublePreferencesKey("learned_taper_k")

        val SLEEP_WALL = longPreferencesKey("sleep_wall")
        val SLEEP_ELAPSED = longPreferencesKey("sleep_elapsed")
        val SLEEP_UPTIME = longPreferencesKey("sleep_uptime")
        val SLEEP_COUNTER = intPreferencesKey("sleep_counter")
        val SLEEP_LEVEL = intPreferencesKey("sleep_level")
        val SLEEP_VOLTAGE = intPreferencesKey("sleep_voltage")
        val SLEEP_TEMP = intPreferencesKey("sleep_temp")

        val SCREEN_WALL = longPreferencesKey("screen_wall")
        val SCREEN_ELAPSED = longPreferencesKey("screen_elapsed")
        val SCREEN_UPTIME = longPreferencesKey("screen_uptime")
        val SCREEN_COUNTER = intPreferencesKey("screen_counter")
        val SCREEN_LEVEL = intPreferencesKey("screen_level")
        val SCREEN_VOLTAGE = intPreferencesKey("screen_voltage")
        val SCREEN_TEMP = intPreferencesKey("screen_temp")

        val WIDGET_LEVEL = intPreferencesKey("widget_level")
        val WIDGET_WATTS = floatPreferencesKey("widget_watts")
        val WIDGET_TEMP = floatPreferencesKey("widget_temp")
        val WIDGET_HEALTH = floatPreferencesKey("widget_health")
        val WIDGET_CHARGING = booleanPreferencesKey("widget_charging")
    }
}
