# VoltCraft

**Zero-Drain USB-C Wattage Meter, Cable & Charger Benchmarker, Charge Curve X-Ray, and Battery Intelligence Lab for Android**

[![Platform](https://img.shields.io/badge/Android-10%2B%20(API%2029%E2%80%9335)-00E676?style=flat-square)](https://developer.android.com)
[![Language](https://img.shields.io/badge/Kotlin-2.0.21-536DFE?style=flat-square)](https://kotlinlang.org)
[![UI](https://img.shields.io/badge/Jetpack%20Compose-Material%203-00E5FF?style=flat-square)](https://developer.android.com/compose)
[![Release APK](https://img.shields.io/badge/Release%20APK-2.46%20MiB%20(R8)-00E676?style=flat-square)](https://github.com/dadireddygnaneshwar/GDBRR/releases/tag/v1.0.0)
[![Privacy](https://img.shields.io/badge/INTERNET%20Permission-NONE-FFB300?style=flat-square)](#privacy--permissions-audit)
[![License](https://img.shields.io/badge/License-BSD%203--Clause-8B9BB2?style=flat-square)](LICENSE)

VoltCraft is a **100% offline** Android battery intelligence instrument built with Kotlin, Jetpack Compose, Room (WAL mode), and DataStore Preferences. It pairs an anodized OLED-black hardware-meter UI with an interrupt-driven 4-state power engine designed to avoid background drain while delivering deep USB-C diagnostics.

---

## Download & Quick Install (`v1.0.0`)

- **Release:** [VoltCraft v1.0.0](https://github.com/dadireddygnaneshwar/GDBRR/releases/tag/v1.0.0)
- **Direct APK Download:** [VoltCraft-v1.0.0.apk](https://github.com/dadireddygnaneshwar/GDBRR/raw/main/releases/VoltCraft-v1.0.0.apk)
- **File:** `VoltCraft-v1.0.0.apk` (`2,579,820 bytes` / `2.46 MiB` / `2.58 MB`)
- **SHA-256:** `efff0ae51a35530e9aadb2f6156a67becd1ab28dc537f00eef099f97bb90278f`
- **Minimum OS:** Android 10 (API 29) · **Target OS:** Android 15 (API 35)
- **Signing:** Signed with the local debug keystore for immediate physical-device sideloading (`APK Signature Scheme v2`). Use your own private release keystore before any store or public distribution.

```bash
# Verify checksum
sha256sum VoltCraft-v1.0.0.apk

# Install onto a connected physical Android device (emulators fake BatteryManager HAL values)
adb install -r VoltCraft-v1.0.0.apk
```

---

## Hard Engineering Budgets (Verified)

| Metric | Target | Verified `v1.0.0` Result |
| --- | --- | --- |
| Release APK Size | 4–7 MB | **`2.46 MiB` (`2.58 MB` / `2,579,820 bytes`)** |
| Debug APK Size | — | `25 MB` |
| Shrinking | R8 full mode + resource shrinking | Enabled (`android.r8.fullMode=true`, `isMinifyEnabled = true`, `isShrinkResources = true`) |
| `INTERNET` / `ACCESS_NETWORK_STATE` | Forbidden | **Absent** (verified in merged manifest & `aapt2 dump permissions`) |
| `WAKE_LOCK` / `PARTIAL_WAKE_LOCK` | Forbidden | **Absent** (verified in merged manifest & source scan) |
| Banned Dependencies | No `material-icons-extended`, Lottie, Firebase, networking, or chart libs | **Zero** — custom in-house `ImageVector` icons & zero-alloc `Canvas` graphs |
| Background Polling (Unplugged + Screen Off) | Zero | **Zero** — interrupt-driven checkpoints only |
| Unit Tests (`testDebugUnitTest`) | 100% pass | **21/21 passing** (`0` failures, `0` skipped) |

---

## Feature Overview

### 1. Pulse — Live Telemetry Cockpit
- **Kinetic Arc Wattmeter:** Zero-allocation Compose `Canvas` radial gauge with 54 precomputed tick vectors, interpolated state accent color (`Emerald → Cyan → Indigo → Amber → Crimson`), big tabular monospace `W` readout, `mA` / `mV` / `°C` sub-strip, battery `%`, and Android 11+ OS thermal headroom (`PowerManager.getThermalHeadroom(10)`).
- **Live 60-Second Dual Sparkline:** Rolling `W` + `°C` waveform backed by fixed primitive `FloatRingBuffer`s with zero per-frame allocations.
- **Two-Phase CC/CV ETA Predictor:** Separate estimates for **Time to 80% Sweet Spot** and **True 100% Full**, modeling Constant Current (0–80%) plus exponential Constant Voltage taper (80–100%).
- **Quick Action Chips:** One-tap **Charge Limit**, **Thermal Guard**, and optional **Floating Live Pill**.
- **Guided Dual-Cell (`2S`) Banner:** One-tap prompt for 65W–150W dual-cell phones (OnePlus/Realme/Oppo/Vivo/Xiaomi SuperVOOC/HyperCharge) whose HAL reports half voltage.

### 2. Lab — USB-C Cable Benchmarker & Drain Detective
- **Cable & Charger Fingerprinter + 60-Second Benchmarker:**
  - Create named profiles for cables and bricks (e.g., *"Stock 67W + Original Cable"*, *"2m Braided Cable"*, *"Car Charger"*).
  - Measures **Peak W**, **Sustained Avg W**, **Voltage Sag Std-Dev (`mV`)**, **Current Ripple / Jitter Index (`%`)**, and **Thermal Rise Rate (`°C/min`)**.
  - Scores `0–100` with letter grades: **`S` / `A` / `B` / `C` / `Replace Cable`**.
  - Side-by-side **Gear Leaderboard** stored in Room WAL.
- **Subsystem Milliwatt Differential Lab ("Drain Detective"):**
  - Tap **Zero / Tare Baseline** to lock idle draw (`mA` / `mW`).
  - Adjust in-app **Display Brightness** (10%–100%), **Refresh Rate Target** (`Auto` / `60 Hz` / `120 Hz`), **Flashlight Torch**, and **Speaker Test Tone**, or open Android quick panels for **Wi-Fi**, **5G / Cellular**, and **Bluetooth**.
  - Shows live **`ΔmW` / `ΔmA` / `%` delta** and estimated battery-life hours gained/lost.
  - All overrides (torch, tone, brightness, refresh rate) are automatically released in `MainActivity.onStop()`.

### 3. Health — True Capacity, Wear Simulator & Sleep Analytics
- **True Hardware Capacity Ring:** Integrates `BATTERY_PROPERTY_CHARGE_COUNTER` (µAh) across uninterrupted charging sessions (`Δlevel >= 20%`) and applies a **MAD-trimmed weighted rolling median** over the last 15 valid sessions, compared against editable **Design Capacity (mAh)** (pre-seeded via safe `PowerProfile` reflection fallback).
- **Android 14+ Cycle Count:** Reads `BatteryManager.EXTRA_CYCLE_COUNT` when available (API 34+).
- **Interactive Li-Ion Wear Simulator:** Slider from **60% → 100%** grounded in BU-808 empirical stress knots (`80% ≈ 0.22 cycles` vs `100% = 1.00 cycle`), displaying energy-normalized **1-year** and **2-year** projected health and full-equivalent charge lifespan.
- **Zero-Drain Deep Sleep & Screen-On Analytics:** Displays **Deep Sleep %** vs **Wakelock Awake %**, screen-off `%/hr` & `mAh/hr`, screen-on `%/hr` & `mAh/hr`, and optional per-app discharge attribution.

### 4. History — Charge Curve X-Ray & Settings
- **Interactive Dual-Axis Charge Curve X-Ray:** Touch-drag crosshair overlaying **Wattage (`W`)** and **Temperature (`°C`)** with live readout strip (`TIME`, `SOC`, `PWR`, `CUR`, `VOLT`, `TEMP`).
- **Auto-Pinned Diagnostic Markers:**
  - **Peak Power Point**
  - **Thermal Throttle Cliff** (`>20%` wattage drop while `>38°C` and `<80%` SoC)
  - **CC-to-CV Taper Knee**
  - **True Saturation Point** (`<60 mA` at `>=99%` SoC)
- **Settings Sheet:** Cell architecture (`1S` / `2S` / `Custom 0.5–4.0×`), Design Capacity editor, Charge Limit (60%–95%), True Saturation alert, Overheat Guard (35°C–48°C), Sudden Unplug alert, Low Battery alert, Progressive Volume ramp, system Alarm Tone picker, Floating Pill toggle, Permission & Battery Optimization shortcuts, and offline **CSV / JSON export** via Storage Access Framework (`CreateDocument`).

### Home Screen Widget
- Lightweight zero-drain `AppWidgetProvider` (`android:updatePeriodMillis="0"`) displaying `%`, `W`, `°C`, and `Health %`, updated strictly on charging telemetry, power events, or foreground snapshots.

---

## Zero-Drain 4-State Power Architecture

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for full state-machine diagrams, telemetry math, database schema, and OEM normalization details.

```text
State A — Unplugged & Screen Off : 0.0% CPU, no service, no timers, no wakelocks
                                   SleepCheckpoint saved on ACTION_SCREEN_OFF;
                                   Deep Sleep % & drain computed instantaneously on ACTION_SCREEN_ON.

State B — Unplugged & Screen On  : No continuous polling. ScreenOnCheckpoint saved at wake;
          (App Closed)             one-shot UsageStatsManager query ONLY on ACTION_SCREEN_OFF
                                   if optional Usage Access is granted.
                                   Optional Floating Pill runs strictly while screen is ON.

State C — Plugged In             : ChargingMonitorService (foregroundServiceType="specialUse")
                                   samples at 1 Hz into a ring buffer, flushes Room WAL every 15s,
                                   fires safety alarms, and stops immediately on ACTION_POWER_DISCONNECTED.

State D — App Open (Foreground)  : ViewModel loop scoped strictly to repeatOnLifecycle(STARTED)
                                   (1 Hz normal, 2 Hz during active Cable Benchmark or Drain Detective).
```

> **Android 12+ note:** The OS Cached App Freezer can pause dynamic `ACTION_SCREEN_OFF` / `ACTION_SCREEN_ON` broadcasts while the app is closed and unplugged until thawed. `SleepDeltaCalculator` safely rejects reboot clock resets, tiny windows, and charging gaps. Setting VoltCraft to **Unrestricted** in Battery Optimization settings ensures reliable background `ChargingMonitorService` startup and safety alarms.

---

## Privacy & Permissions Audit

Verified against the merged release `AndroidManifest.xml` and `aapt2 dump permissions`:

| Permission | Purpose | Required? |
| --- | --- | --- |
| `FOREGROUND_SERVICE` | Run charging monitor strictly while plugged in | Yes |
| `FOREGROUND_SERVICE_SPECIAL_USE` | Android 14+ `specialUse` subtype (`charging_telemetry_and_safety_alarm`) | Yes |
| `POST_NOTIFICATIONS` | Ongoing charging telemetry & safety alarm notifications | Optional (Android 13+) |
| `VIBRATE` | Safety alarm vibration waveforms | Yes |
| `RECEIVE_BOOT_COMPLETED` | One-shot plug-in check on boot (never starts service if unplugged) | Yes |
| `SYSTEM_ALERT_WINDOW` | Optional Floating Watt/Temp Pill (OFF by default) | Optional |
| `PACKAGE_USAGE_STATS` | One-shot screen-off per-app drain attribution | Optional |
| `INTERNET` | **NOT DECLARED** | — |
| `ACCESS_NETWORK_STATE` | **NOT DECLARED** | — |
| `WAKE_LOCK` | **NOT DECLARED** | — |

`android:allowBackup="false"` keeps all battery history strictly on-device.

---

## Project Structure

```text
.
├── gradle.properties                 # RAM-safe caps & R8 full mode
├── settings.gradle.kts               # Repositories (Google, Google MC mirror, Maven Central)
├── gradle/libs.versions.toml         # Minimal version catalog (zero banned deps)
├── app/
│   ├── build.gradle.kts              # minSdk 29, targetSdk 35, R8 + shrinkResources
│   ├── proguard-rules.pro            # Minimal R8 keep rules
│   ├── schemas/                      # Exported Room schema JSON
│   └── src/
│       ├── main/java/com/voltcraft/lab/
│       │   ├── core/                 # Pure-Kotlin engines (100% JVM-testable)
│       │   ├── data/                 # Room WAL DB, DataStore prefs, CSV/JSON exporter
│       │   ├── hardware/             # BatteryManager HAL, PowerProfile, UsageStats, SubsystemToggler
│       │   ├── power/                # 4-state orchestrator, FGS, alarms, HUD, widget
│       │   └── ui/                   # OLED Compose theme, custom icons, zero-alloc Canvas & 4 screens
│       └── test/java/com/voltcraft/lab/core/  # 21 JVM unit tests
├── docs/ARCHITECTURE.md              # Engineering architecture, formulas & compliance notes
├── releases/VoltCraft-v1.0.0.apk     # Verified release APK (when hosted via repo releases/)
└── CHANGELOG.md
```

---

## Building from Source (RAM-Safe Local Workflow)

Prerequisites: JDK 17+ (verified with OpenJDK 21), Android SDK with `platforms;android-35` and `build-tools;35.0.0`.

```bash
# Run JVM unit tests
./gradlew testDebugUnitTest --console=plain

# Build debug APK
./gradlew assembleDebug --console=plain

# Build R8-shrunk release APK
./gradlew assembleRelease --console=plain

# Optional: inspect permissions & signature
$ANDROID_HOME/build-tools/35.0.0/aapt2 dump permissions app/build/outputs/apk/release/app-release.apk
$ANDROID_HOME/build-tools/35.0.0/apksigner verify --verbose app/build/outputs/apk/release/app-release.apk

# Free RAM after building
./gradlew --stop
```

`gradle.properties` enforces sequential, low-memory builds:
- `org.gradle.jvmargs=-Xmx2048m -XX:MaxMetaspaceSize=512m -XX:+UseG1GC`
- `org.gradle.parallel=false`
- `org.gradle.workers.max=2`
- `org.gradle.caching=true`
- `kotlin.daemon.jvmargs=-Xmx1024m`
- `android.nonTransitiveRClass=true`
- `android.r8.fullMode=true`

---

## License

Licensed under the [BSD 3-Clause License](LICENSE). Copyright © 2027 dadireddygnaneshwar.