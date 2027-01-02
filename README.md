# VoltCraft

**Zero-Drain USB-C Wattage Meter, Cable & Charger Benchmarker, Charge Curve X-Ray, and Battery Intelligence Lab for Android**

[![Platform](https://img.shields.io/badge/Android-10%2B%20(API%2029%E2%80%9335)-00E676?style=flat-square)](https://developer.android.com)
[![Language](https://img.shields.io/badge/Kotlin-2.0.21-536DFE?style=flat-square)](https://kotlinlang.org)
[![UI](https://img.shields.io/badge/Jetpack%20Compose-Material%203-00E5FF?style=flat-square)](https://developer.android.com/compose)
[![Release APK](https://img.shields.io/badge/Release%20APK-2.49%20MiB%20(R8)-00E676?style=flat-square)](https://github.com/dadireddygnaneshwar/GDBRR/releases/tag/v1.1.0)
[![Privacy](https://img.shields.io/badge/INTERNET%20Permission-NONE-FFB300?style=flat-square)](#privacy--permissions-audit)
[![License](https://img.shields.io/badge/License-BSD%203--Clause-8B9BB2?style=flat-square)](LICENSE)

VoltCraft is a **100% offline** Android battery intelligence instrument built with Kotlin, Jetpack Compose, Room (WAL mode), and DataStore Preferences. It pairs an anodized OLED-black hardware-meter UI with an interrupt-driven 4-state power engine designed to avoid background drain while delivering deep USB-C diagnostics.

---

## Download & Quick Install (`v1.1.0`)

- **Release:** [VoltCraft v1.1.0](https://github.com/dadireddygnaneshwar/GDBRR/releases/tag/v1.1.0)
- **Direct APK Download:** [VoltCraft-v1.1.0.apk](https://github.com/dadireddygnaneshwar/GDBRR/raw/main/releases/VoltCraft-v1.1.0.apk)
- **File:** `VoltCraft-v1.1.0.apk` (`2,612,588 bytes` / `2.49 MiB` / `2.61 MB`)
- **SHA-256:** `241d6824caea600d8f69390a307efe916f4163b5ace5d73a4a4212c8d7c96361`
- **Minimum OS:** Android 10 (API 29) · **Target OS:** Android 15 (API 35)
- **Signing:** Signed with the local debug keystore for immediate physical-device sideloading (`APK Signature Scheme v2`). Use your own private release keystore before any store or public distribution.

```bash
# Verify checksum
sha256sum VoltCraft-v1.1.0.apk

# Install onto a connected physical Android device (emulators fake BatteryManager HAL values)
adb install -r VoltCraft-v1.1.0.apk
```

---

## Hard Engineering Budgets (Verified)

| Metric | Target | Verified `v1.1.0` Result |
| --- | --- | --- |
| Release APK Size | 4–7 MB | **`2.49 MiB` (`2.61 MB` / `2,612,588 bytes`)** |
| Debug APK Size | — | `25 MB` |
| Shrinking | R8 full mode + resource shrinking | Enabled (`android.r8.fullMode=true`, `isMinifyEnabled = true`, `isShrinkResources = true`) |
| `INTERNET` / `ACCESS_NETWORK_STATE` | Forbidden | **Absent** (verified in merged manifest & `aapt2 dump permissions`) |
| `WAKE_LOCK` / `PARTIAL_WAKE_LOCK` | Forbidden | **Absent** (verified in merged manifest & source scan) |
| Banned Dependencies | No `material-icons-extended`, Lottie, Firebase, networking, or chart libs | **Zero** — custom in-house `ImageVector` icons & zero-alloc `Canvas` graphs |
| Background Polling (Unplugged + Screen Off) | Zero | **Zero** — interrupt-driven checkpoints only |
| Unit Tests (`testDebugUnitTest`) | 100% pass | **21/21 passing** (`0` failures, `0` skipped) |

---

## Feature Overview

Every screen uses plain-English labels, step-by-step instructions, and an in-app **How VoltCraft Works** guide (`?` button in the top bar) plus a dismissible first-launch welcome card.

### 1. Live — Real-Time Speed, Heat & Finish Times
- **Plain-English Status Banner:** Summarizes what is happening right now (fast charging, warming up, slowing down gently near 100%, or battery usage).
- **Kinetic Arc Wattmeter:** Zero-allocation Compose `Canvas` radial gauge with 54 precomputed tick vectors, interpolated state accent color (`Emerald → Cyan → Indigo → Amber → Crimson`), big tabular monospace `W` readout, `mA (FLOW)` / `mV (VOLT)` / `°C (TEMP)` sub-strip, battery `%`, and Android 11+ OS thermal load (`PowerManager.getThermalHeadroom(10)`).
- **Speed & Heat (Last 60 Seconds):** Rolling `W` + `°C` waveform backed by fixed primitive `FloatRingBuffer`s with zero per-frame allocations.
- **Time to 80% & Time to 100%:** Two-phase CC/CV estimates modeling fast charging (0–80%) plus the gentler top-up (80–100%).
- **Quick Alerts & Overlay Chips:** One-tap **Stop 80%**, **40°C Heat**, and optional **Mini Bubble** with explicit `Alert ON` / `Showing` / `Off` status lines.
- **Guided 2-Cell Fast-Charge Banner:** One-tap prompt for 65W–150W dual-battery phones (OnePlus/Realme/Oppo/Vivo/Xiaomi) whose sensor reports half wattage.

### 2. Test — Test Cable & Find Drain
- **Test Cable (60-Second Speed & Quality Test):**
  - Guided 3-step workflow: name your cable/charger, plug in and run the 60s test, and compare results.
  - Measures **Top / Avg Speed (`W`)**, **Power Drop (`±mV`)**, **Signal Wobble (`%` jitter)**, and **Heat Rise (`°C/min`)**.
  - Scores `0–100` with plain meanings: **`S (Excellent)` / `A (Great)` / `B (Good)` / `C (Fair)` / `Replace`**.
  - Side-by-side saved results leaderboard stored in Room WAL.
- **Find Drain (Subsystem Power Comparison):**
  - Guided 3-step workflow: **Save Starting Point**, toggle one feature ON/OFF, wait 3–5 seconds, and read **Change vs Start** (`±mW`, `±mA`, `%`, and estimated battery-life hours gained/lost).
  - In-app controls for **Screen Brightness** (10%–100%), **Screen Smoothness** (`Auto` / `60 Hz` / `120 Hz`), **Flashlight**, and **Sound Test**, plus quick links to **Wi-Fi**, **5G / Data**, and **Bluetooth**.
  - All overrides reset automatically in `MainActivity.onStop()`.

### 3. Health — Battery Health, Charge Limits & Sleep
- **Battery Health Ring:** Integrates `BATTERY_PROPERTY_CHARGE_COUNTER` (µAh) across uninterrupted charging sessions (`Δlevel >= 20%`) and applies a **MAD-trimmed weighted rolling median** over the last 15 valid sessions, compared against editable **New Battery Size (mAh)** (pre-seeded via safe `PowerProfile` reflection fallback).
- **Android 14+ Cycle Count:** Reads `BatteryManager.EXTRA_CYCLE_COUNT` when available (API 34+).
- **Charge Limit Simulator:** Slider from **60% → 100%** grounded in BU-808 empirical stress knots (`80% ≈ 0.22×` wear vs `100% = 1.00×`), displaying **After 1 Yr**, **After 2 Yr**, and **Charges to 80%**.
- **Overnight & Standby Sleep:** Shows **Resting (`Deep Sleep %`)** vs **Kept Awake (`Wakelock %`)**, drop/hour, power/hour, and a quick rating (`Great rest` / `Okay` / `Check apps`).
- **App Battery Use (Screen On):** Optional one-shot foreground-app attribution computed once when the screen locks.

### 4. History — Charging Speed & Heat Chart
- **Interactive Dual-Axis Chart:** Slide your finger across any saved session to inspect **TIME**, **LEVEL**, **SPEED (`W`)**, **FLOW (`mA`)**, **VOLT (`mV`)**, and **TEMP (`°C`)**.
- **Auto-Pinned Key Moments:** **Fastest Speed**, **Slowed Down (Too Warm)** (`>20%` drop while `>38°C` and `<80%`), **Normal Slowdown Near Full**, and **Actually 100% Full** (`<60 mA` at `>=99%`).
- **Settings Sheet:** Plain-English 1-line explanations under every toggle, slider, and permission row — covering phone type (`Normal 1-Cell` / `Fast 2-Cell` / `Custom`), battery size, Charge Limit (60%–95%), True Full Alert, Overheat Alert (35°C–48°C), Unplugged Early Alert, Low Battery Alert, Fade-In Alert Volume, alert sound picker, Floating Speed Bubble, permission readiness, and offline **Save as CSV / JSON** via Storage Access Framework (`CreateDocument`).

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
├── releases/VoltCraft-v1.1.0.apk     # Verified v1.1.0 release APK (v1.0.0 also kept)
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