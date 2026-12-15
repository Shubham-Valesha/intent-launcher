package com.intentlauncher.app.intent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DurationAndTimeParserTest {

    @Test
    fun `valid durations convert to seconds`() {
        assertEquals(
            DurationParseResult.Valid(30),
            DurationParser.parseTimer("30 seconds"),
        )
        assertEquals(
            DurationParseResult.Valid(900),
            DurationParser.parseTimer("15 minutes"),
        )
        assertEquals(
            DurationParseResult.Valid(3600),
            DurationParser.parseTimer("1 hour"),
        )
        assertEquals(
            DurationParseResult.Valid(4500),
            DurationParser.parseTimer("1 hour and 15 minutes"),
        )
        assertEquals(
            DurationParseResult.Valid(86400),
            DurationParser.parseTimer("24 hours"),
        )
        assertEquals(
            DurationParseResult.Valid(600),
            DurationParser.parseTimer("10-minute"),
        )
    }

    @Test
    fun `malformed zero and overflowing durations are rejected`() {
        listOf("", "soon", "1.5 hours", "-5 minutes", "0 seconds", "abc minutes").forEach { input ->
            assertTrue(
                "Expected invalid duration for: $input",
                DurationParser.parseTimer(input) is DurationParseResult.Invalid,
            )
        }
        val overflow = DurationParser.parseTimer("999999999999999999999 hours")
        assertTrue(overflow is DurationParseResult.Invalid)

        val tooLong = DurationParser.parseTimer("24 hours 1 second")
        assertTrue(tooLong is DurationParseResult.Invalid)
        assertTrue((tooLong as DurationParseResult.Invalid).message.contains("24 hours"))

        val maxReminder = DurationParser.parseReminder("365 days")
        assertTrue(maxReminder is DurationParseResult.Invalid)
    }

    @Test
    fun `duration descriptions are human readable`() {
        assertEquals("15 minutes", DurationParser.describe(900))
        assertEquals("1 hour 15 minutes", DurationParser.describe(4500))
        assertEquals("1 second", DurationParser.describe(1))
        assertEquals("15-minute", DurationParser.describeAdjective(900))
    }

    @Test
    fun `valid clock times parse and format predictably`() {
        assertEquals(
            TimeOfDayParseResult.Valid(7, 0),
            TimeOfDayParser.parse("7 AM"),
        )
        assertEquals(
            TimeOfDayParseResult.Valid(18, 30),
            TimeOfDayParser.parse("6:30 pm"),
        )
        assertEquals(
            TimeOfDayParseResult.Valid(0, 15),
            TimeOfDayParser.parse("12:15 AM"),
        )
        assertEquals(
            TimeOfDayParseResult.Valid(12, 0),
            TimeOfDayParser.parse("12 PM"),
        )
        assertEquals(
            TimeOfDayParseResult.Valid(19, 30),
            TimeOfDayParser.parse("19:30"),
        )
        assertEquals(
            TimeOfDayParseResult.Valid(18, 30),
            TimeOfDayParser.parse("18:30"),
        )
        assertEquals("7:00 AM", TimeOfDayParser.format12(7, 0))
        assertEquals("12:05 PM", TimeOfDayParser.format12(12, 5))
    }

    @Test
    fun `ambiguous and invalid clock times are rejected`() {
        listOf("", "7", "13 PM", "0 AM", "6:75 AM", "25:00", "noonish").forEach { input ->
            assertTrue(
                "Expected invalid time for: $input",
                TimeOfDayParser.parse(input) is TimeOfDayParseResult.Invalid,
            )
        }
        val bareHour = TimeOfDayParser.parse("7") as TimeOfDayParseResult.Invalid
        assertTrue(bareHour.message.contains("AM or PM"))
        val badMinutes = TimeOfDayParser.parse("6:75 AM") as TimeOfDayParseResult.Invalid
        assertTrue(badMinutes.message.contains("0 and 59"))
    }
}
