# Changelog

All notable changes to VoltCraft are documented in this file.

## [v1.1.0] — 2027-01-02

### Improved (Understandability & Plain-English UX)
- **In-App Help Guide (`?` button) & Welcome Card:**
  - Added [`GuideSheet`](app/src/main/java/com/voltcraft/lab/ui/screens/GuideSheet.kt) explaining all 4 tabs, every technical term (`Watts`, `mA`, `mV`, `Deep Sleep`, `Kept Awake`, `True Full`, `Power Wobble`, `2-Cell Mode`), and offline/zero-drain behavior.
  - Added a custom `Help` vector icon in `VoltIcons` and a dismissible first-launch welcome card on the Live tab (persisted via `welcomeGuideDismissed` in `SettingsStore`).
- **Clearer Navigation & Labels Across Every Screen:**
  - Bottom tabs renamed from `Pulse` / `Lab` → **`Live`**, **`Test`**, **`Health`**, **`History`**; top badge changed to **`1-Cell · Offline`** / **`2-Cell · Offline`**.
  - **Live (`PulseScreen`):** Plain-English live status banner, readable status labels (`Fast Charging`, `Gentle Top-Up`, `Finishing 100%`), `FLOW` / `VOLT` / `TEMP` captions inside the radial wattmeter, `Battery % · Heat %`, `Time to 80% / 100%` hints, `Alert ON` / `Showing` / `Off` quick chips, and clearer 2-Cell fast-charge tip.
  - **Test (`LabScreen`):** Modes renamed to **`Test Cable`** and **`Find Drain`** with numbered 3-step guides, plain metric hints (`Drop`, `Wobble`, `Lower=better`), grade meanings (`Excellent / Great / Good / Fair / Replace`), and a human-readable battery-life delta sentence.
  - **Health (`HealthScreen`):** Plain 1-line subtitle under every card, simplified labels (`Condition`, `Measured`, `New Size`, `Resting`, `Kept Awake`, `Drop / Hr`, `Charges to 80%`), and a quick standby rest rating (`Great rest` / `Okay` / `Check apps`).
  - **History (`HistoryXRayScreen` & `ChargeCurveXRayCanvas`):** Renamed readout cells to `TIME` / `LEVEL` / `SPEED` / `FLOW` / `VOLT` / `TEMP`, legend to `SPEED (W)` / `SLIDE TO INSPECT` / `TEMP (°C)`, and diagnostic pins to `Fastest Speed`, `Slowed Down (Too Warm)`, `Normal Slowdown Near Full`, and `Actually 100% Full` with 1-line explanations.
  - **Settings & Notifications (`SettingsSheet`, `SafetyAlarmController`, `ChargingMonitorService`):** Added a 1-line plain description beneath every toggle, slider, and permission row, and simplified alarm/ongoing notification wording.
- Bumped app version to `versionCode = 2`, `versionName = "1.1.0"`.

### Verification (`v1.1.0`)
- 21/21 JVM unit tests passed (`./gradlew testDebugUnitTest`).
- R8 full-mode release APK built cleanly: `2,612,588 bytes` (`2.49 MiB` / `2.61 MB`).
- SHA-256: `241d6824caea600d8f69390a307efe916f4163b5ace5d73a4a4212c8d7c96361`.
- Verified zero `INTERNET`, `ACCESS_NETWORK_STATE`, and `WAKE_LOCK` permissions via `aapt2 dump permissions`.
- Verified APK Signature Scheme v2 via `apksigner verify`.

---

## [v1.0.0] — 2027-01-01

### Added
- **Zero-Drain 4-State Power Architecture (`PowerStateOrchestrator`)**
  - State A (Unplugged & Screen Off): zero service, zero timers, zero polling; checkpoint-based exact Deep Sleep % & wakelock awake % calculation.
  - State B (Unplugged & Screen On, app closed): screen-on checkpoints + optional one-shot `UsageStatsManager` per-app drain attribution on `ACTION_SCREEN_OFF`; optional screen-on-only `FloatingHudOverlay` (OFF by default).
  - State C (Plugged In): `ChargingMonitorService` (`foregroundServiceType="specialUse"`, subtype `charging_telemetry_and_safety_alarm`) with `ForegroundServiceStartNotAllowedException` fallback, 1 Hz primitive ring buffer, 15s Room WAL flush, adaptive compression, and immediate teardown on `ACTION_POWER_DISCONNECTED`.
  - State D (App Open): `ViewModel` polling strictly scoped to `repeatOnLifecycle(Lifecycle.State.STARTED)` (1 Hz standard / 2 Hz lab mode).
- **Hardware Telemetry & OEM Calibration (`core/` + `hardware/`)**
  - `TelemetryNormalizer`: sticky µA/mA auto-scaling (prevents trickle misreads near 100%), ground-truth polarity normalization via `EXTRA_STATUS`, and `1S` / `2S` / `Custom (0.5–4.0×)` dual-cell wattage multiplier.
  - `CapacityHealthEstimator`: coulomb-counter session integration (`Δlevel >= 20%`), MAD-trimmed weighted rolling median over the last 15 sessions, Android 14+ `EXTRA_CYCLE_COUNT`, `PowerProfile` reflection design-capacity fallback, and BU-808 empirical Li-ion wear cycle simulator.
  - `CcCvEtaPredictor`: two-phase CC linear + exponential CV taper decay predictor with historical `k` fitting, outputting separate ETAs for 80% and true 100%.
  - `CableBenchmarkScorer`: peak/sustained wattage, voltage sag std-dev (`mV`), high-frequency adjacent-diff RMS current ripple jitter (`%`), linear-regression thermal rise (`°C/min`), 0–100 score, and `S / A / B / C / Replace Cable` grading.
  - `ThermalCliffDetector`: auto-pins Peak Power, Thermal Throttle Cliffs (`>20%` drop at `>38°C` below `80%` SoC), CC-to-CV Taper Knees, and True Saturation (`<60 mA` at `>=99%` SoC).
  - `SleepDeltaCalculator`: exact Deep Sleep %, awake/wakelock %, `mAh/hr`, `%/hr`, reboot/charging guards, and proportional foreground-app attribution.
- **Safety & Longevity Alarms (`SafetyAlarmController`)**
  - Configurable Charge Limit (60%–95%, default 80%), True Saturation (`<60 mA` at `>=99.5%` for 2 min), Thermal Overheat Guard (35°C–48°C), Sudden Unplug alert, Low Battery alert, progressive volume ramp, vibration patterns, and system alarm tone picker.
- **Persistence & Export (`data/`)**
  - Room database (`WRITE_AHEAD_LOGGING`) with automatic pruning (90 charge sessions, 120 sleep sessions, 120 screen sessions, 100 benchmarks).
  - DataStore Preferences storing config, checkpoints, learned taper `k`, and widget cache.
  - Zero-dependency CSV and JSON export (`org.json`) via Storage Access Framework (`CreateDocument`).
- **Kinetic OLED UI (`ui/`)**
  - True OLED black (`#05070A`) slate instrument interface with tabular monospace digits and static top-lit metallic borders (no `RenderEffect` blur).
  - Custom in-house `ImageVector` icon set (zero `material-icons-extended`).
  - Zero-allocation `Canvas` components: `KineticArcWattmeter`, `HealthRingGauge`, `LiveDualSparkline`, and interactive touch-crosshair `ChargeCurveXRayCanvas`.
  - 4 screens (`Pulse`, `Lab`, `Health`, `History`) plus `SettingsSheet` and non-root `SubsystemToggler` (window brightness, refresh rate target, camera torch, `AudioTrack` test tone, and system radio panels).
- **Glanceable Home Screen Widget (`VoltCraftWidgetProvider`)**
  - Zero-polling `AppWidgetProvider` (`android:updatePeriodMillis="0"`) displaying `%`, `W`, `°C`, and `Health %`.

### Verification (`v1.0.0`)
- 21/21 JVM unit tests passed (`./gradlew testDebugUnitTest`).
- R8 full-mode release APK built cleanly: `2,579,820 bytes` (`2.46 MiB` / `2.58 MB`).
- Verified zero `INTERNET`, `ACCESS_NETWORK_STATE`, and `WAKE_LOCK` permissions in merged manifest and APK via `aapt2 dump permissions`.
- Verified APK Signature Scheme v2 via `apksigner verify`.
