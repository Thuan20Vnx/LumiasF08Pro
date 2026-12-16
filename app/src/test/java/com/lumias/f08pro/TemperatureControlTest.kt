package com.lumias.f08pro

import com.lumias.f08pro.data.TempComfortSensitivity
import com.lumias.f08pro.data.TempRangeRule
import com.lumias.f08pro.network.TemperatureService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TemperatureControlTest {

    @Test
    fun customRanges_detectsAndResolvesAllOverlapTypesWithoutConflict() {
        val base = TempRangeRule.defaultRanges()
        // Default: [<25->1, 25..28->2, 28..30->3, 30..32->5, >=32->7]

        // 1. Overlaps 25..28 and 28..30
        val incoming = TempRangeRule(id = "custom_a", minTempC = 26, maxTempC = 29, fanLevel = 4)
        val conflicts = TemperatureService.findRangeConflicts(incoming, base)
        assertEquals(2, conflicts.size)

        val resolved = TemperatureService.upsertRangeResolvingConflicts(incoming, base)
        assertNoOverlaps(resolved)

        // Verify expected boundaries: <25(1), 25..26(2), 26..29(4), 29..30(3), 30..32(5), >=32(7)
        assertEquals(6, resolved.size)
        assertEquals(4, TemperatureService.evaluateTargetFanState(27.5, false, false, resolved).targetLevel)
        assertEquals(2, TemperatureService.evaluateTargetFanState(25.5, false, false, resolved).targetLevel)
        assertEquals(3, TemperatureService.evaluateTargetFanState(29.5, false, false, resolved).targetLevel)

        // 2. Completely wraps an inner range (25..31 covers 25..26, 26..29, 29..30 and trims 30..32)
        val wide = TempRangeRule(id = "custom_wide", minTempC = 25, maxTempC = 31, fanLevel = 2)
        val resolvedWide = TemperatureService.upsertRangeResolvingConflicts(wide, resolved)
        assertNoOverlaps(resolvedWide)
        assertEquals(4, resolvedWide.size) // <25(1), 25..31(2), 31..32(5), >=32(7)
        assertEquals(2, TemperatureService.evaluateTargetFanState(28.0, false, false, resolvedWide).targetLevel)
        assertEquals(5, TemperatureService.evaluateTargetFanState(31.5, false, false, resolvedWide).targetLevel)
    }

    @Test
    fun customRanges_splittingWrappedRangeCreatesTwoCleanSides() {
        val single = listOf(TempRangeRule(id = "all", minTempC = 20, maxTempC = 35, fanLevel = 3))
        val middle = TempRangeRule(id = "mid", minTempC = 26, maxTempC = 29, fanLevel = 2)
        val resolved = TemperatureService.upsertRangeResolvingConflicts(middle, single)
        assertNoOverlaps(resolved)
        assertEquals(3, resolved.size)
        assertEquals(20, resolved[0].minTempC)
        assertEquals(26, resolved[0].maxTempC)
        assertEquals(26, resolved[1].minTempC)
        assertEquals(29, resolved[1].maxTempC)
        assertEquals(29, resolved[2].minTempC)
        assertEquals(35, resolved[2].maxTempC)
    }

    @Test
    fun customRanges_gapDetectionAndAutoOffAndHysteresis() {
        val rules = listOf(
            TempRangeRule("r1", TempRangeRule.OPEN_MIN, 25, 0), // <25 -> OFF
            TempRangeRule("r2", 25, 28, 2),
            TempRangeRule("r3", 30, TempRangeRule.OPEN_MAX, 5)
        )
        // Gap 28..30 detected
        val gaps = TemperatureService.findRangeGaps(rules)
        assertEquals(listOf(28 to 30), gaps)

        // Suggestion fills the gap first
        val suggested = TemperatureService.suggestNewRange(rules)
        assertEquals(28, suggested.minTempC)
        assertEquals(30, suggested.maxTempC)

        // Below 25 -> Auto OFF
        val cold = TemperatureService.evaluateTargetFanState(24.0, false, false, rules)
        assertFalse(cold.shouldBeOn)

        // Inside gap (29.0°C) -> safely keeps current state
        val inGap = TemperatureService.evaluateTargetFanState(
            tempC = 29.0,
            autoOffBelowMin = false,
            smartCurve = false,
            customRanges = rules,
            currentPower = true,
            currentLevel = 3
        )
        assertTrue(inGap.keepCurrent)

        // Hysteresis: fan at Level 2 (from 25..28), temp barely crosses below 25.0 to 24.85 -> stays ON at Level 2
        val hystStay = TemperatureService.evaluateTargetFanState(
            tempC = 24.85,
            autoOffBelowMin = false,
            smartCurve = false,
            customRanges = rules,
            currentPower = true,
            currentLevel = 2,
            useHysteresis = true
        )
        assertTrue(hystStay.shouldBeOn)
        assertEquals(2, hystStay.targetLevel)
    }

    @Test
    fun smartLearning_coldSensitiveUserAdjustsFrom5To2_learnsImmediatelyAndNeverJumpsBack() {
        val now = 1_750_000_000_000L
        val roomTemp = 30.3
        val humidity = 75.8
        val hour = 16 // afternoon

        // Before learning (BALANCED), 30.3°C + 75.8% RH predicts ~Level 5
        val before = TemperatureService.evaluateTargetFanState(
            tempC = roomTemp,
            autoOffBelowMin = false,
            smartCurve = true,
            sensitivity = TempComfortSensitivity.BALANCED,
            smartSamples = emptyList(),
            humidityPct = humidity,
            hourOfDay = hour,
            nowMs = now
        )
        assertTrue("Expected baseline >= 5 at 30.3°C 76% RH, got ${before.targetLevel}", before.targetLevel >= 5)

        // User manually swipes down: 5 -> 4 -> 3 -> 2 within 10 seconds
        var samples = TemperatureService.recordSmartSample(emptyList(), roomTemp, humidity, 4, hour, now)
        samples = TemperatureService.recordSmartSample(samples, roomTemp, humidity, 3, hour, now + 2_000L)
        samples = TemperatureService.recordSmartSample(samples, roomTemp, humidity, 2, hour, now + 5_000L)
        // Rapid swipe debounce should keep only 1 consolidated sample at Level 2!
        assertEquals(1, samples.size)
        assertEquals(2, samples.first().level)

        // Immediately afterwards at 30.3°C: predicted level MUST be 2 (NOT jumping back to 5!)
        val afterSameTemp = TemperatureService.evaluateTargetFanState(
            tempC = roomTemp,
            autoOffBelowMin = false,
            smartCurve = true,
            sensitivity = TempComfortSensitivity.BALANCED,
            smartSamples = samples,
            humidityPct = humidity,
            hourOfDay = hour,
            nowMs = now + 60_000L
        )
        assertEquals(2, afterSameTemp.targetLevel)

        // If room heats up +2.2°C to 32.5°C, gently increases to 3-4 (respecting user's cold-sensitive profile)
        val hotter = TemperatureService.evaluateTargetFanState(
            tempC = 32.5,
            autoOffBelowMin = false,
            smartCurve = true,
            sensitivity = TempComfortSensitivity.BALANCED,
            smartSamples = samples,
            humidityPct = humidity,
            hourOfDay = hour,
            nowMs = now + 600_000L
        )
        assertTrue("Expected gentle rise to 3..4 at 32.5°C, got ${hotter.targetLevel}", hotter.targetLevel in 3..4)

        // If room cools to 27.0°C, drops smoothly to Level 1
        val cooler = TemperatureService.evaluateTargetFanState(
            tempC = 27.0,
            autoOffBelowMin = false,
            smartCurve = true,
            sensitivity = TempComfortSensitivity.BALANCED,
            smartSamples = samples,
            humidityPct = humidity,
            hourOfDay = hour,
            nowMs = now + 600_000L
        )
        assertEquals(1, cooler.targetLevel)
    }

    @Test
    fun smartComfortPreset_gentleRunsLowerThanBalancedAndStrong() {
        val gentle = TemperatureService.evaluateTargetFanState(
            tempC = 29.0, autoOffBelowMin = false, smartCurve = true,
            sensitivity = TempComfortSensitivity.GENTLE, hourOfDay = 15
        ).targetLevel
        val balanced = TemperatureService.evaluateTargetFanState(
            tempC = 29.0, autoOffBelowMin = false, smartCurve = true,
            sensitivity = TempComfortSensitivity.BALANCED, hourOfDay = 15
        ).targetLevel
        val strong = TemperatureService.evaluateTargetFanState(
            tempC = 29.0, autoOffBelowMin = false, smartCurve = true,
            sensitivity = TempComfortSensitivity.STRONG, hourOfDay = 15
        ).targetLevel

        assertTrue("Expected gentle ($gentle) < balanced ($balanced) < strong ($strong)", gentle < balanced && balanced < strong)
    }

    @Test
    fun smartAutoOff_usesActualRoomTempNotNightEffectiveTemp() {
        // Room is 29.8°C at 23:00 with GENTLE (off threshold = 24°C) -> MUST stay ON!
        val room298 = TemperatureService.evaluateTargetFanState(
            tempC = 29.8,
            autoOffBelowMin = true,
            smartCurve = true,
            sensitivity = TempComfortSensitivity.GENTLE,
            hourOfDay = 23
        )
        assertTrue(room298.shouldBeOn)

        // Room is 24.5°C at 23:00 (effectiveTemp would be 23.3°C, but actual temp 24.5 >= 24.0) -> MUST stay ON!
        val room245 = TemperatureService.evaluateTargetFanState(
            tempC = 24.5,
            autoOffBelowMin = true,
            smartCurve = true,
            sensitivity = TempComfortSensitivity.GENTLE,
            hourOfDay = 23
        )
        assertTrue(room245.shouldBeOn)

        // Room actually cools below 24.0°C (23.7°C) -> turns OFF!
        val room237 = TemperatureService.evaluateTargetFanState(
            tempC = 23.7,
            autoOffBelowMin = true,
            smartCurve = true,
            autoOffThresholdC = 24,
            sensitivity = TempComfortSensitivity.GENTLE,
            hourOfDay = 23
        )
        assertFalse(room237.shouldBeOn)

        // User customizes auto-off threshold to 26°C -> turns OFF at 25.5°C, stays ON at 26.2°C
        val customOff255 = TemperatureService.evaluateTargetFanState(
            tempC = 25.5,
            autoOffBelowMin = true,
            smartCurve = true,
            autoOffThresholdC = 26,
            sensitivity = TempComfortSensitivity.BALANCED,
            hourOfDay = 2
        )
        assertFalse(customOff255.shouldBeOn)

        val customStay262 = TemperatureService.evaluateTargetFanState(
            tempC = 26.2,
            autoOffBelowMin = true,
            smartCurve = true,
            autoOffThresholdC = 26,
            sensitivity = TempComfortSensitivity.BALANCED,
            hourOfDay = 2
        )
        assertTrue(customStay262.shouldBeOn)
    }

    private fun assertNoOverlaps(rules: List<TempRangeRule>) {
        val sorted = rules.sortedBy { it.minTempC }
        for (i in 0 until sorted.size - 1) {
            assertFalse(
                "Overlap found between ${sorted[i]} and ${sorted[i + 1]}",
                sorted[i].overlaps(sorted[i + 1])
            )
            assertTrue(sorted[i].maxTempC <= sorted[i + 1].minTempC)
        }
    }
}
