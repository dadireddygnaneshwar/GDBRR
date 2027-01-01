package com.voltcraft.lab.data.export

import com.voltcraft.lab.data.db.BenchmarkResultEntity
import com.voltcraft.lab.data.db.ChargePointEntity
import com.voltcraft.lab.data.db.ChargeSessionEntity
import com.voltcraft.lab.data.db.SleepSessionEntity
import org.json.JSONArray
import org.json.JSONObject

/**
 * Generates portable CSV and JSON diagnostics reports for Storage Access Framework export.
 * Uses Android's built-in org.json to avoid adding Gson/Moshi/kotlinx-serialization APK bloat.
 */
object DiagnosticsExporter {

    fun toCsv(
        sessions: List<ChargeSessionEntity>,
        pointsBySession: Map<Long, List<ChargePointEntity>>,
        benchmarks: List<BenchmarkResultEntity>,
        sleepSessions: List<SleepSessionEntity>
    ): String {
        val sb = StringBuilder(4096)
        sb.appendLine("# VoltCraft Diagnostics Export")
        sb.appendLine()
        sb.appendLine("[CHARGE_SESSIONS]")
        sb.appendLine("id,startWallMs,endWallMs,startLevel,endLevel,peakWatts,avgWatts,maxTempC,avgTempC,source,cable,estCapacityMah,interrupted,trueSaturated,taperK")
        for (s in sessions) {
            sb.append(s.id).append(',')
                .append(s.startWallMs).append(',')
                .append(s.endWallMs).append(',')
                .append("%.1f".format(s.startLevel)).append(',')
                .append("%.1f".format(s.endLevel)).append(',')
                .append("%.2f".format(s.peakWatts)).append(',')
                .append("%.2f".format(s.avgWatts)).append(',')
                .append("%.1f".format(s.maxTempC)).append(',')
                .append("%.1f".format(s.avgTempC)).append(',')
                .append(escapeCsv(s.pluggedSource)).append(',')
                .append(escapeCsv(s.cableProfileName)).append(',')
                .append(s.estimatedCapacityMah?.let { "%.0f".format(it) } ?: "").append(',')
                .append(s.wasInterrupted).append(',')
                .append(s.isTrueSaturated).append(',')
                .append("%.4f".format(s.taperDecayK))
                .appendLine()
        }

        sb.appendLine()
        sb.appendLine("[CHARGE_CURVE_POINTS]")
        sb.appendLine("sessionId,elapsedSec,levelPct,powerWatts,currentMa,voltageMv,tempC")
        for (s in sessions) {
            val pts = pointsBySession[s.id].orEmpty()
            for (p in pts) {
                sb.append(p.sessionId).append(',')
                    .append(p.elapsedSec).append(',')
                    .append("%.1f".format(p.levelPercent)).append(',')
                    .append("%.2f".format(p.powerWatts)).append(',')
                    .append("%.1f".format(p.currentMa)).append(',')
                    .append(p.voltageMv).append(',')
                    .append("%.1f".format(p.tempC))
                    .appendLine()
            }
        }

        sb.appendLine()
        sb.appendLine("[CABLE_BENCHMARKS]")
        sb.appendLine("id,profile,timestampMs,peakW,sustainedW,voltageSagStdMv,ripplePct,tempRiseDegPerMin,score,grade")
        for (b in benchmarks) {
            sb.append(b.id).append(',')
                .append(escapeCsv(b.profileName)).append(',')
                .append(b.timestampMs).append(',')
                .append("%.2f".format(b.peakWatts)).append(',')
                .append("%.2f".format(b.sustainedAvgWatts)).append(',')
                .append("%.1f".format(b.voltageSagStdDevMv)).append(',')
                .append("%.2f".format(b.currentRippleIndex)).append(',')
                .append("%.2f".format(b.thermalRiseDegPerMin)).append(',')
                .append(b.score).append(',')
                .append(escapeCsv(b.gradeLabel))
                .appendLine()
        }

        sb.appendLine()
        sb.appendLine("[DEEP_SLEEP_SESSIONS]")
        sb.appendLine("id,startWallMs,endWallMs,totalOffMs,awakeMs,deepSleepMs,deepSleepPct,drainMah,drainPct,mahPerHr,pctPerHr")
        for (sl in sleepSessions) {
            sb.append(sl.id).append(',')
                .append(sl.startWallMs).append(',')
                .append(sl.endWallMs).append(',')
                .append(sl.totalOffMs).append(',')
                .append(sl.awakeMs).append(',')
                .append(sl.deepSleepMs).append(',')
                .append("%.1f".format(sl.deepSleepPercent)).append(',')
                .append("%.1f".format(sl.drainMah)).append(',')
                .append("%.1f".format(sl.drainPercent)).append(',')
                .append("%.1f".format(sl.mahPerHour)).append(',')
                .append("%.2f".format(sl.percentPerHour))
                .appendLine()
        }

        return sb.toString()
    }

    fun toJson(
        designCapacityMah: Int,
        estimatedCapacityMah: Double?,
        healthPercent: Double?,
        sessions: List<ChargeSessionEntity>,
        pointsBySession: Map<Long, List<ChargePointEntity>>,
        benchmarks: List<BenchmarkResultEntity>,
        sleepSessions: List<SleepSessionEntity>
    ): String {
        val root = JSONObject()
        root.put("exportedAtMs", System.currentTimeMillis())
        root.put("designCapacityMah", designCapacityMah)
        root.put("estimatedCapacityMah", estimatedCapacityMah ?: JSONObject.NULL)
        root.put("healthPercent", healthPercent ?: JSONObject.NULL)

        val sessionsArr = JSONArray()
        for (s in sessions) {
            val obj = JSONObject()
            obj.put("id", s.id)
            obj.put("startWallMs", s.startWallMs)
            obj.put("endWallMs", s.endWallMs)
            obj.put("startLevel", s.startLevel)
            obj.put("endLevel", s.endLevel)
            obj.put("peakWatts", s.peakWatts)
            obj.put("avgWatts", s.avgWatts)
            obj.put("maxTempC", s.maxTempC)
            obj.put("pluggedSource", s.pluggedSource)
            obj.put("cableProfileName", s.cableProfileName)
            obj.put("estimatedCapacityMah", s.estimatedCapacityMah ?: JSONObject.NULL)
            obj.put("isTrueSaturated", s.isTrueSaturated)
            obj.put("taperDecayK", s.taperDecayK)
            val ptsArr = JSONArray()
            for (p in pointsBySession[s.id].orEmpty()) {
                val po = JSONObject()
                po.put("t", p.elapsedSec)
                po.put("lvl", p.levelPercent)
                po.put("w", p.powerWatts)
                po.put("ma", p.currentMa)
                po.put("mv", p.voltageMv)
                po.put("c", p.tempC)
                ptsArr.put(po)
            }
            obj.put("points", ptsArr)
            sessionsArr.put(obj)
        }
        root.put("chargeSessions", sessionsArr)

        val benchArr = JSONArray()
        for (b in benchmarks) {
            benchArr.put(
                JSONObject()
                    .put("id", b.id)
                    .put("profile", b.profileName)
                    .put("timestampMs", b.timestampMs)
                    .put("peakWatts", b.peakWatts)
                    .put("sustainedAvgWatts", b.sustainedAvgWatts)
                    .put("voltageSagStdDevMv", b.voltageSagStdDevMv)
                    .put("currentRippleIndex", b.currentRippleIndex)
                    .put("thermalRiseDegPerMin", b.thermalRiseDegPerMin)
                    .put("score", b.score)
                    .put("grade", b.gradeLabel)
            )
        }
        root.put("benchmarks", benchArr)

        val sleepArr = JSONArray()
        for (sl in sleepSessions) {
            sleepArr.put(
                JSONObject()
                    .put("startWallMs", sl.startWallMs)
                    .put("endWallMs", sl.endWallMs)
                    .put("deepSleepPercent", sl.deepSleepPercent)
                    .put("drainMah", sl.drainMah)
                    .put("mahPerHour", sl.mahPerHour)
                    .put("percentPerHour", sl.percentPerHour)
            )
        }
        root.put("sleepSessions", sleepArr)

        return root.toString(2)
    }

    private fun escapeCsv(value: String): String {
        val clean = value.replace("\"", "\"\"")
        return if (clean.contains(',') || clean.contains('"') || clean.contains('\n')) {
            "\"$clean\""
        } else {
            clean
        }
    }
}
