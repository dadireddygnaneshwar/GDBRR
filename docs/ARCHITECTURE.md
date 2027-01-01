# VoltCraft Architecture & Engineering Notes

## 1. Interrupt-Driven 4-State Power Machine

```mermaid
flowchart TD
    A["State A: Unplugged & Screen Off\n(0.0% CPU · No Service · No Timers)"]
    B["State B: Unplugged & Screen On (App Closed)\n(ScreenOnCheckpoint · Optional Screen-On Pill)"]
    C["State C: Plugged In\n(ChargingMonitorService · specialUse FGS · 1 Hz Ring Buffer)"]
    D["State D: App Open in Foreground\n(ViewModel · repeatOnLifecycle(STARTED) · 1–2 Hz)"]

    A -- "ACTION_SCREEN_ON\n(Compute Deep Sleep & Drain Δ)" --> B
    B -- "ACTION_SCREEN_OFF\n(Save SleepCheckpoint + 1-shot UsageStats)" --> A
    A -- "ACTION_POWER_CONNECTED" --> C
    B -- "ACTION_POWER_CONNECTED" --> C
    C -- "ACTION_POWER_DISCONNECTED\n(Finalize DB · stopForeground · stopSelf)" --> B
    B -- "Activity STARTED" --> D
    D -- "Activity STOPPED\n(Release Lab Torch/Tone/Brightness)" --> B
```

### Android 12–16 Foreground Service Safety
- `PowerStateOrchestrator.startChargingServiceSafely()` wraps `ContextCompat.startForegroundService()` against `ForegroundServiceStartNotAllowedException` (guarded with `Build.VERSION.SDK_INT >= Build.VERSION_CODES.S`), `IllegalStateException`, and `SecurityException`.
- If the OS denies background FGS startup (e.g., battery optimization restricted), VoltCraft surfaces a non-crashing notification and an in-app advisory chip rather than crashing.

### Android Cached App Freezer Note
- Dynamic `ACTION_SCREEN_OFF` / `ACTION_SCREEN_ON` receivers registered in `VoltCraftApp.onCreate()` require zero services and zero wakelocks. On Android 12+ devices with aggressive Cached App Freezer policies, broadcasts arriving while unplugged and screen-off may be deferred until the process thaws. `SleepDeltaCalculator` validates monotonic `elapsedRealtimeMs` and `uptimeMillis`, rejects windows `< 10s`, reboot resets, and charging counter jumps `> 15 mAh`.

---

## 2. Core Telemetry Formulas

### Auto-Scaling & Polarity (`TelemetryNormalizer`)
- **µA vs mA:** If `max(|rawNow|, |rawAvg|) > 15,000`, latch `stickyMicroAmps = true` and divide by `1000.0`. Hysteresis prevents trickle readings (e.g., `12,000 µA = 12 mA`) near 100% from jumping to `12,000 mA`.
- **Polarity:** Uses `EXTRA_STATUS == CHARGING` (`+mA/+W`) vs `DISCHARGING` (`-mA/-W`) as ground truth while recording `stickyInvertedPolarity` for `FULL` / `NOT_CHARGING` / `UNKNOWN` states.
- **Dual-Cell (`2S`) Power:**
  $$P = \frac{V_{\text{mV}}}{1000} \cdot \frac{I_{\text{mA}}}{1000} \cdot M_{\text{cell}}$$
  where $M_{\text{cell}} \in \{1.0\text{ (1S)},\ 2.0\text{ (2S)},\ [0.5, 4.0]\text{ (Custom)}\}$.

### True Capacity Estimation (`CapacityHealthEstimator`)
- For each uninterrupted session with $\Delta\text{Level} \ge 20\%$:
  $$C_{\text{est}} = \frac{\Delta \text{ChargeCounter}_{\mu\text{Ah}} / 1000}{\Delta\text{Level} / 100}$$
- Keeps valid estimates in `[500, 20000] mAh`, takes up to the last `15` sessions, rejects outliers using MAD (`±3.5 × 1.4826 × MAD`, with trimmed-ends fallback), and computes a weighted median weighted by $\Delta\text{Level}$.

### Li-Ion Voltage-Stress Wear Model (`CapacityHealthEstimator.simulateWear`)
- Exponential interpolation between empirical BU-808 stress knots:
  - `60% → 0.07`, `65% → 0.09`, `70% → 0.12`, `75% → 0.16`, `80% → 0.22`, `85% → 0.33`, `90% → 0.48`, `95% → 0.72`, `100% → 1.00` equivalent cycles per charge.
- Adjusts daily plug-in count for reduced usable SoC window relative to `10%–100%` (`usableSpan = (target - 10) / 90`) and assumes ~20% capacity degradation per 800 equivalent full cycles.

### CC/CV Taper-Aware ETA (`CcCvEtaPredictor`)
- **CC Phase (`0–80%`):** Linear integration using 10-sample rolling current × `0.94` charge efficiency.
- **CV Taper (`80–100%`):** Models $I(s) = I_{80} e^{-k(s - 80)}$ (default `k = 0.085`, fitted via ordinary least-squares on $\ln(I)$ vs $(s - 80)$ from real sessions clamped to `[0.03, 0.22]`):
  $$t_{\text{hours}} = \frac{C_{\text{mAh}}}{100 \cdot I_{80} \cdot k}\left(e^{k(s_2 - 80)} - e^{k(s_1 - 80)}\right)$$

### Cable & Charger Benchmark Scoring (`CableBenchmarkScorer`)
- Weights (0–100):
  - **Power Delivery (40 pts):** sustained avg wattage vs 30 W baseline (30 pts) + sustained/peak ratio (10 pts).
  - **Voltage Stability (25 pts):** population std-dev of `voltageMv` after 3s handshake ramp.
  - **Current Ripple / Jitter (20 pts):** high-frequency adjacent-sample RMS difference normalized by mean current (`%`), catching noisy adapters and flaky USB-C pins without penalizing gradual CC taper.
  - **Thermal Discipline (15 pts):** linear-regression slope of battery temperature (`°C/min`).
- Grade thresholds: `S >= 86`, `A >= 74`, `B >= 58`, `C >= 42`, `Replace Cable < 42` (`peakWatts < 2 W` scores `15`).

### Thermal Throttle Cliff Detection (`ThermalCliffDetector`)
- Uses a 3-sample smoothed power window to pin:
  - **Peak Power Point**
  - **Thermal Throttle Cliff:** smoothed wattage drops `> 20%` below prior baseline (`>= 4 W`) while `tempC > 38.0°C` and `levelPercent < 80.0%`
  - **CC-to-CV Taper Knee:** first sustained drop below `85%` of peak CC power between `68%` and `94%` SoC
  - **True Saturation:** `levelPercent >= 99.0%` with `|currentMa| < 60 mA`

---

## 3. Room WAL Persistence Schema

Database file: `voltcraft.db` (`JournalMode.WRITE_AHEAD_LOGGING`). Auto-pruned on session finalization:

| Table | Purpose | Retention |
| --- | --- | --- |
| `charge_sessions` | Session metadata, peak/avg W & °C, capacity estimate, taper `k` | Last 90 |
| `charge_points` | Compressed time-series curve (3s early, 10s after 10 min) | Cascade with session |
| `sleep_sessions` | Screen-off duration, awake/deep-sleep ms & %, drain rate | Last 120 |
| `screen_sessions` | Screen-on window duration & drain rate | Last 120 |
| `app_drains` | Proportional foreground-app drain per screen session | Cascade with session |
| `cable_profiles` | User-named cables/chargers | Persistent |
| `benchmark_results` | 60s benchmark reports & leaderboard grades | Last 100 |

---

## 4. Zero-Allocation Compose Canvas Audit

- `KineticArcWattmeter`: `cosTable`, `sinTable`, and all `Stroke` objects created once via `remember`; text rendered as standard Compose `Text`.
- `HealthRingGauge`: `Stroke` objects and `Brush.sweepGradient` cached via `remember`.
- `LiveDualSparkline`: 3 `Path` and 2 `Stroke` objects reused; `version: Int` read inside the `Canvas` draw block so strong skipping never freezes updates after the ring buffer fills to 60.
- `ChargeCurveXRayCanvas`: 3 `Path`, 2 `Stroke`, `PathEffect`, and `Brush` cached via `remember`; live crosshair readout strip is a Compose `Row` overlay (zero Android `Paint` allocations inside `onDraw`).
