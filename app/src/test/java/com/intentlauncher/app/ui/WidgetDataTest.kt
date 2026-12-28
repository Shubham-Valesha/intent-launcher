package com.intentlauncher.app.ui

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WidgetDataTest {
    @Test
    fun batteryScalesAndRoundsNativeReadings() {
        assertEquals(0, batteryPercent(0, 100))
        assertEquals(67, batteryPercent(2, 3))
        assertEquals(100, batteryPercent(255, 255))
    }

    @Test
    fun missingOrInvalidReadingsDoNotShowFakeCharge() {
        assertNull(batteryPercent(-1, 100))
        assertNull(batteryPercent(0, 0))
        assertNull(batteryPercent(101, 100))
    }

    @Test
    fun midnightResetsTheGridAtNewYear() {
        val last = YearProgress(LocalDate.of(2027, 12, 31))
        assertEquals(364, last.elapsed)
        assertEquals(1, last.remaining)
        val first = YearProgress(last.date.plusDays(1))
        assertEquals(0, first.elapsed)
        assertEquals(366, first.remaining)
    }

    @Test
    fun leapDayConsumesOneDotJustLikeAnyOtherDay() {
        val leap = YearProgress(LocalDate.of(2028, 2, 29))
        assertEquals(59, leap.elapsed)
        assertEquals(307, leap.remaining)
        assertEquals(306, YearProgress(leap.date.plusDays(1)).remaining)
        assertEquals(306, YearProgress(LocalDate.of(2027, 3, 1)).remaining)
    }
}
