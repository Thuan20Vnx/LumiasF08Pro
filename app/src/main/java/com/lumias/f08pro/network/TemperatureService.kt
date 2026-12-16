package com.lumias.f08pro.network

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import com.lumias.f08pro.data.SmartTempSample
import com.lumias.f08pro.data.TempComfortSensitivity
import com.lumias.f08pro.data.TempRangeRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt

data class CityCoord(
    val name: String,
    val lat: Double,
    val lon: Double
)

data class TempReading(
    val tempC: Double,
    val sourceLabel: String,
    val fetchedAtMs: Long = System.currentTimeMillis()
)

data class TempTargetResult(
    val shouldBeOn: Boolean,
    val targetLevel: Int,
    val matchedRuleId: String? = null,
    val keepCurrent: Boolean = false
)

data class SmartLearningSummary(
    val sampleCount: Int,
    val avgOffsetLevels: Double,
    val trendLabel: String
)

object TemperatureService {

    private const val MAX_SMART_SAMPLES = 30
    private const val CUSTOM_RANGE_HYSTERESIS_C = 0.3
    private const val SMART_LEVEL_HYSTERESIS = 0.65

    val VN_CITIES: List<CityCoord> = listOf(
        CityCoord("TP. Hồ Chí Minh", 10.8231, 106.6297),
        CityCoord("Hà Nội", 21.0285, 105.8542),
        CityCoord("Đà Nẵng", 16.0544, 108.2022),
        CityCoord("Hải Phòng", 20.8449, 106.6881),
        CityCoord("Cần Thơ", 10.0452, 105.7469),
        CityCoord("Nha Trang", 12.2388, 109.1967),
        CityCoord("Đà Lạt", 11.9404, 108.4583),
        CityCoord("Huế", 16.4637, 107.5909),
        CityCoord("Vũng Tàu", 10.3460, 107.0843),
        CityCoord("Biên Hòa", 10.9574, 106.8427)
    )

    suspend fun fetchCurrentTemperature(
        context: Context,
        useGps: Boolean,
        fallbackLat: Double,
        fallbackLon: Double,
        fallbackCity: String
    ): TempReading? = withContext(Dispatchers.IO) {
        var lat = fallbackLat
        var lon = fallbackLon
        var source = fallbackCity

        if (useGps) {
            val loc = getLastKnownLocationSafe(context)
            if (loc != null) {
                lat = loc.latitude
                lon = loc.longitude
                source = "Vị trí GPS"
            }
        }

        val urlStr = "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&current=temperature_2m&timezone=auto"
            .format(java.util.Locale.US, lat, lon)

        var conn: HttpURLConnection? = null
        try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("User-Agent", "LumiasF08Pro/1.0")
            }
            if (conn.responseCode != 200) return@withContext null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val current = JSONObject(body).optJSONObject("current") ?: return@withContext null
            if (!current.has("temperature_2m")) return@withContext null
            val tempC = current.getDouble("temperature_2m")
            TempReading(tempC = tempC, sourceLabel = source)
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    // -------------------------------------------------------------------------
    // SMART AUTO + ADAPTIVE THERMAL LEARNING ENGINE
    // -------------------------------------------------------------------------

    fun computeEffectiveTemp(
        tempC: Double,
        humidityPct: Double? = null,
        hourOfDay: Int = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    ): Pair<Double, Boolean> {
        val isNight = hourOfDay >= 22 || hourOfDay < 6
        val humAdj = when {
            humidityPct != null && humidityPct >= 75.0 && tempC >= 26.0 -> 0.8
            humidityPct != null && humidityPct < 50.0 -> -0.4
            else -> 0.0
        }
        val nightAdj = if (isNight) -1.2 else 0.0
        return (tempC + humAdj + nightAdj) to isNight
    }

    internal fun baseSmartLevel(effectiveTemp: Double, sensitivity: TempComfortSensitivity): Double {
        val raw = 1.0 + (effectiveTemp - 23.0) * 0.55 + sensitivity.levelBias
        return raw.coerceIn(1.0, 7.0)
    }

    fun predictSmartLevelFloat(
        effectiveTemp: Double,
        isNight: Boolean,
        sensitivity: TempComfortSensitivity,
        samples: List<SmartTempSample>,
        nowMs: Long = System.currentTimeMillis()
    ): Double {
        val base = baseSmartLevel(effectiveTemp, sensitivity)
        if (samples.isEmpty()) return base

        var sumW = 0.0
        var sumWR = 0.0
        for (s in samples) {
            val sampleBase = baseSmartLevel(s.effectiveTempC, sensitivity)
            val residual = s.level.toDouble() - sampleBase
            val dT = effectiveTemp - s.effectiveTempC
            val wLocal = exp(-((dT / 2.4) * (dT / 2.4)))
            val wGlobal = 0.32
            val wTime = if (s.isNight == isNight) 1.0 else 0.55
            val ageDays = (nowMs - s.timestampMs).coerceAtLeast(0L).toDouble() / 86_400_000.0
            val wRecency = 0.5.pow(ageDays / 14.0)
            val w = (wLocal + wGlobal) * wTime * wRecency
            sumW += w
            sumWR += w * residual
        }
        val priorWeight = 0.18
        val learnedOffset = sumWR / (sumW + priorWeight)
        return (base + learnedOffset).coerceIn(1.0, 7.0)
    }

    fun recordSmartSample(
        existing: List<SmartTempSample>,
        tempC: Double,
        humidityPct: Double?,
        level: Int,
        hourOfDay: Int = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY),
        nowMs: Long = System.currentTimeMillis()
    ): List<SmartTempSample> {
        val clampedLevel = level.coerceIn(1, 7)
        val (effTemp, isNight) = computeEffectiveTemp(tempC, humidityPct, hourOfDay)
        val newSample = SmartTempSample(
            effectiveTempC = effTemp,
            rawTempC = tempC,
            level = clampedLevel,
            isNight = isNight,
            timestampMs = nowMs
        )
        val mutable = existing.toMutableList()
        // If user adjusted again within 45s at roughly the same temperature, replace that fresh entry
        val recentIdx = mutable.indexOfLast {
            abs(nowMs - it.timestampMs) <= 45_000L && abs(it.effectiveTempC - effTemp) <= 0.6
        }
        if (recentIdx >= 0) {
            mutable[recentIdx] = newSample
        } else {
            // If we already have a very close older point in the same day/night regime (>2 samples there), keep freshest
            val closeIndices = mutable.indices.filter { idx ->
                val s = mutable[idx]
                s.isNight == isNight && abs(s.effectiveTempC - effTemp) <= 0.45
            }
            if (closeIndices.size >= 2) {
                mutable.removeAt(closeIndices.first())
            }
            mutable.add(newSample)
        }
        return if (mutable.size > MAX_SMART_SAMPLES) {
            mutable.takeLast(MAX_SMART_SAMPLES)
        } else {
            mutable
        }
    }

    fun computeLearningSummary(
        sensitivity: TempComfortSensitivity,
        samples: List<SmartTempSample>,
        nowMs: Long = System.currentTimeMillis()
    ): SmartLearningSummary {
        if (samples.isEmpty()) {
            return SmartLearningSummary(
                sampleCount = 0,
                avgOffsetLevels = 0.0,
                trendLabel = "Chưa có dữ liệu học"
            )
        }
        var sumW = 0.0
        var sumWR = 0.0
        for (s in samples) {
            val res = s.level.toDouble() - baseSmartLevel(s.effectiveTempC, sensitivity)
            val ageDays = (nowMs - s.timestampMs).coerceAtLeast(0L).toDouble() / 86_400_000.0
            val w = 0.5.pow(ageDays / 14.0)
            sumW += w
            sumWR += w * res
        }
        val avg = if (sumW > 0.0) sumWR / sumW else 0.0
        val trend = when {
            avg <= -0.5 -> String.format(java.util.Locale.US, "Ưa gió dịu (%.1f cấp)", avg)
            avg >= 0.5 -> String.format(java.util.Locale.US, "Ưa gió mạnh (+%.1f cấp)", avg)
            else -> "Khớp mức cân bằng"
        }
        return SmartLearningSummary(
            sampleCount = samples.size,
            avgOffsetLevels = avg,
            trendLabel = trend
        )
    }

    // -------------------------------------------------------------------------
    // CUSTOM TEMPERATURE RANGE CONFLICT ENGINE
    // -------------------------------------------------------------------------

    /**
     * Returns all existing rules (excluding candidate.id) whose temperature interval overlaps candidate.
     */
    fun findRangeConflicts(
        candidate: TempRangeRule,
        existing: List<TempRangeRule>
    ): List<TempRangeRule> = existing
        .filter { it.id != candidate.id && candidate.overlaps(it) }
        .sortedBy { it.minTempC }

    /**
     * Inserts or updates [candidate] into [existing] while automatically trimming or splitting
     * any conflicting intervals so the resulting list is guaranteed sorted & 100% overlap-free.
     */
    fun upsertRangeResolvingConflicts(
        candidate: TempRangeRule,
        existing: List<TempRangeRule>
    ): List<TempRangeRule> {
        if (candidate.minTempC >= candidate.maxTempC) return existing.sortedBy { it.minTempC }
        val result = mutableListOf<TempRangeRule>()
        for (other in existing) {
            if (other.id == candidate.id) continue
            if (!candidate.overlaps(other)) {
                result.add(other)
                continue
            }
            // other completely covered by candidate -> dropped
            if (other.minTempC >= candidate.minTempC && other.maxTempC <= candidate.maxTempC) {
                continue
            }
            // other strictly wraps candidate -> split into left & right non-overlapping pieces
            if (other.minTempC < candidate.minTempC && other.maxTempC > candidate.maxTempC) {
                result.add(other.copy(maxTempC = candidate.minTempC))
                result.add(
                    other.copy(
                        id = "${other.id}_r_${UUID.randomUUID().toString().take(4)}",
                        minTempC = candidate.maxTempC
                    )
                )
                continue
            }
            // other overlaps on the left side -> trim other's upper bound
            if (other.minTempC < candidate.minTempC && other.maxTempC > candidate.minTempC) {
                result.add(other.copy(maxTempC = candidate.minTempC))
                continue
            }
            // other overlaps on the right side -> trim other's lower bound
            if (other.minTempC < candidate.maxTempC && other.maxTempC > candidate.maxTempC) {
                result.add(other.copy(minTempC = candidate.maxTempC))
            }
        }
        result.add(candidate)
        return result.filter { it.minTempC < it.maxTempC }.sortedBy { it.minTempC }
    }

    /**
     * Finds uncovered temperature gaps between consecutive custom ranges.
     */
    fun findRangeGaps(rules: List<TempRangeRule>): List<Pair<Int, Int>> {
        val sorted = rules.sortedBy { it.minTempC }
        val gaps = mutableListOf<Pair<Int, Int>>()
        for (i in 0 until sorted.size - 1) {
            val cur = sorted[i]
            val next = sorted[i + 1]
            if (!cur.isUpperOpen && !next.isLowerOpen && cur.maxTempC < next.minTempC) {
                gaps.add(cur.maxTempC to next.minTempC)
            }
        }
        return gaps
    }

    /**
     * Proposes a clean non-overlapping new range (filling an existing gap first, or splitting the widest band).
     */
    fun suggestNewRange(existing: List<TempRangeRule>): TempRangeRule {
        val newId = "band_${UUID.randomUUID().toString().take(6)}"
        val sorted = existing.sortedBy { it.minTempC }
        if (sorted.isEmpty()) {
            return TempRangeRule(id = newId, minTempC = 25, maxTempC = 28, fanLevel = 2)
        }
        val gaps = findRangeGaps(sorted)
        if (gaps.isNotEmpty()) {
            val (gMin, gMax) = gaps.first()
            return TempRangeRule(id = newId, minTempC = gMin, maxTempC = gMax, fanLevel = 2)
        }
        // Check if we can add below the first bounded band or above the last bounded band
        val first = sorted.first()
        if (!first.isLowerOpen && first.minTempC > 18) {
            return TempRangeRule(
                id = newId,
                minTempC = TempRangeRule.OPEN_MIN,
                maxTempC = first.minTempC,
                fanLevel = (first.fanLevel - 1).coerceAtLeast(0)
            )
        }
        val last = sorted.last()
        if (!last.isUpperOpen && last.maxTempC < 40) {
            return TempRangeRule(
                id = newId,
                minTempC = last.maxTempC,
                maxTempC = TempRangeRule.OPEN_MAX,
                fanLevel = (last.fanLevel + 1).coerceAtMost(7)
            )
        }
        // Otherwise pick the widest bounded band (width >= 2) and propose its upper half
        val widest = sorted
            .filter { !it.isLowerOpen && !it.isUpperOpen && (it.maxTempC - it.minTempC) >= 2 }
            .maxByOrNull { it.maxTempC - it.minTempC }
        if (widest != null) {
            val mid = (widest.minTempC + widest.maxTempC) / 2
            return TempRangeRule(
                id = newId,
                minTempC = mid,
                maxTempC = widest.maxTempC,
                fanLevel = (widest.fanLevel + 1).coerceIn(1, 7)
            )
        }
        // Fallback: split open upper band
        val openHigh = sorted.firstOrNull { it.isUpperOpen && !it.isLowerOpen && it.minTempC < 38 }
        if (openHigh != null) {
            val splitAt = (openHigh.minTempC + 2).coerceAtMost(40)
            return TempRangeRule(
                id = newId,
                minTempC = splitAt,
                maxTempC = TempRangeRule.OPEN_MAX,
                fanLevel = (openHigh.fanLevel + 1).coerceIn(1, 7)
            )
        }
        return TempRangeRule(id = newId, minTempC = 28, maxTempC = 30, fanLevel = 3)
    }

    // -------------------------------------------------------------------------
    // UNIFIED TARGET COMPUTATION
    // -------------------------------------------------------------------------

    fun evaluateTargetFanState(
        tempC: Double,
        autoOffBelowMin: Boolean,
        smartCurve: Boolean,
        customRanges: List<TempRangeRule> = TempRangeRule.defaultRanges(),
        sensitivity: TempComfortSensitivity = TempComfortSensitivity.BALANCED,
        smartSamples: List<SmartTempSample> = emptyList(),
        humidityPct: Double? = null,
        hourOfDay: Int = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY),
        currentPower: Boolean? = null,
        currentLevel: Int? = null,
        useHysteresis: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ): TempTargetResult {
        if (smartCurve) {
            val (effectiveTemp, isNight) = computeEffectiveTemp(tempC, humidityPct, hourOfDay)
            val offThreshold = when (sensitivity) {
                TempComfortSensitivity.GENTLE -> 24.0
                TempComfortSensitivity.BALANCED -> 23.0
                TempComfortSensitivity.STRONG -> 22.0
            }
            // Compare actual measured room temperature against the displayed off-threshold
            // so night offset (-1.2°C) never falsely turns off the fan above the user's chosen °C.
            if (autoOffBelowMin && tempC < offThreshold) {
                return TempTargetResult(shouldBeOn = false, targetLevel = 1)
            }
            val predictedFloat = predictSmartLevelFloat(
                effectiveTemp = effectiveTemp,
                isNight = isNight,
                sensitivity = sensitivity,
                samples = smartSamples,
                nowMs = nowMs
            )
            if (useHysteresis && currentPower == true && currentLevel != null) {
                if (abs(predictedFloat - currentLevel.toDouble()) < SMART_LEVEL_HYSTERESIS) {
                    return TempTargetResult(shouldBeOn = true, targetLevel = currentLevel)
                }
            }
            val targetLvl = predictedFloat.roundToInt().coerceIn(1, 7)
            return TempTargetResult(shouldBeOn = true, targetLevel = targetLvl)
        }

        // Custom Temperature Ranges mode (guaranteed non-overlapping)
        val sorted = customRanges.sortedBy { it.minTempC }
        if (sorted.isEmpty()) {
            return TempTargetResult(
                shouldBeOn = currentPower ?: true,
                targetLevel = (currentLevel ?: 2).coerceIn(1, 7),
                keepCurrent = true
            )
        }

        val matched = sorted.firstOrNull { it.matches(tempC) }
            ?: return TempTargetResult(
                shouldBeOn = currentPower ?: true,
                targetLevel = (currentLevel ?: 2).coerceIn(1, 7),
                keepCurrent = true
            )

        // Apply ±0.3°C boundary hysteresis when fan is already in an adjacent range's level
        if (useHysteresis && currentPower != null && currentLevel != null) {
            val curStateMatchesAdjacent = sorted.any { r ->
                r.id != matched.id &&
                    ((r.fanLevel == 0 && !currentPower) || (r.fanLevel > 0 && currentPower && r.fanLevel == currentLevel)) &&
                    (
                        (!r.isUpperOpen && abs(tempC - r.maxTempC.toDouble()) < CUSTOM_RANGE_HYSTERESIS_C) ||
                            (!r.isLowerOpen && abs(tempC - r.minTempC.toDouble()) < CUSTOM_RANGE_HYSTERESIS_C)
                        )
            }
            if (curStateMatchesAdjacent) {
                return TempTargetResult(
                    shouldBeOn = currentPower,
                    targetLevel = currentLevel,
                    matchedRuleId = matched.id,
                    keepCurrent = true
                )
            }
        }

        return TempTargetResult(
            shouldBeOn = matched.fanLevel > 0,
            targetLevel = matched.fanLevel.coerceIn(1, 7),
            matchedRuleId = matched.id
        )
    }

    /**
     * Backward-compatible helper for simple callers / previews.
     */
    fun computeTargetFanState(
        tempC: Double,
        minTempC: Int,
        maxTempC: Int,
        autoOffBelowMin: Boolean,
        smartCurve: Boolean = false,
        humidityPct: Double? = null,
        hourOfDay: Int = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    ): Pair<Boolean, Int> {
        val res = evaluateTargetFanState(
            tempC = tempC,
            autoOffBelowMin = autoOffBelowMin,
            smartCurve = smartCurve,
            humidityPct = humidityPct,
            hourOfDay = hourOfDay
        )
        return res.shouldBeOn to res.targetLevel
    }

    @SuppressLint("MissingPermission")
    private fun getLastKnownLocationSafe(context: Context): Location? {
        val hasFine = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasFine && !hasCoarse) return null

        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val providers = listOf(
            LocationManager.FUSED_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.GPS_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )
        var best: Location? = null
        for (p in providers) {
            val loc = runCatching { lm.getLastKnownLocation(p) }.getOrNull() ?: continue
            if (best == null || loc.time > best.time) {
                best = loc
            }
        }
        return best
    }
}
