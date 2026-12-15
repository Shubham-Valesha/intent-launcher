package com.intentlauncher.app.intent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 3.2 parser precedence and extraction tests for everyday hand-off actions. */
class EverydayActionParserTest {

    private val parser = IntentParser()

    @Test
    fun `required precedence cases stay in their intended categories`() {
        assertTrue(parser.parse("Calculate 15 * 20") is LauncherIntent.Calculate)

        val timerSearch = parser.parse("Search for a timer app")
        assertTrue(timerSearch is LauncherIntent.WebSearch)
        assertEquals("a timer app", (timerSearch as LauncherIntent.WebSearch).query)

        val openMaps = parser.parse("Open Google Maps")
        assertTrue(openMaps is LauncherIntent.OpenApplication)
        assertEquals("Google Maps", (openMaps as LauncherIntent.OpenApplication).appQuery)

        val navigateMaps = parser.parse("Navigate to Google Maps")
        assertTrue(navigateMaps is LauncherIntent.OpenNavigation)
        assertEquals("Google Maps", (navigateMaps as LauncherIntent.OpenNavigation).destination)
        assertFalse((navigateMaps as LauncherIntent.OpenNavigation).preferGoogleMaps)

        val note = parser.parse("Save a note about Android development")
        assertTrue(note is LauncherIntent.CreateNote)
        assertNull((note as LauncherIntent.CreateNote).title)
        assertEquals("Android development", note.body)

        val noteSearch = parser.parse("Search for notes apps")
        assertTrue(noteSearch is LauncherIntent.WebSearch)
        assertEquals("notes apps", (noteSearch as LauncherIntent.WebSearch).query)

        val timer = parser.parse("Set a timer for 15 minutes")
        assertTrue(timer is LauncherIntent.SetTimer)
        assertEquals("15 minutes", (timer as LauncherIntent.SetTimer).durationText)
        assertNull(timer.label)

        val alarm = parser.parse("Set an alarm for 7 AM")
        assertTrue(alarm is LauncherIntent.SetAlarm)
        assertEquals("7 AM", (alarm as LauncherIntent.SetAlarm).timeText)
        assertNull(alarm.label)

        val reminder = parser.parse("Remind me to call Mom tomorrow")
        assertTrue(reminder is LauncherIntent.CreateReminder)
        assertEquals("call Mom", (reminder as LauncherIntent.CreateReminder).title)
        assertTrue((reminder as LauncherIntent.CreateReminder).time is ReminderTime.Invalid)

        val remindersApp = parser.parse("Open my reminders app")
        assertTrue(remindersApp is LauncherIntent.OpenApplication)
        assertEquals("reminders", (remindersApp as LauncherIntent.OpenApplication).appQuery)
    }

    @Test
    fun `sentences merely mentioning keywords are not hijacked`() {
        assertTrue(parser.parse("Open the app called Timer") is LauncherIntent.OpenApplication)
        assertTrue(parser.parse("Search for alarm clock reviews") is LauncherIntent.WebSearch)
        assertTrue(parser.parse("Write a poem about rain") is LauncherIntent.WebSearch)
        assertTrue(parser.parse("Directions to the moon") is LauncherIntent.OpenNavigation)
        assertTrue(parser.parse("What is a reminder?") is LauncherIntent.WebSearch)
    }

    @Test
    fun `timer durations and optional labels are extracted`() {
        val before = parser.parse("Set a 15 minute timer") as LauncherIntent.SetTimer
        assertEquals("15 minute", before.durationText)

        val compound = parser.parse("Start a 1 hour and 15 minutes timer") as LauncherIntent.SetTimer
        assertEquals("1 hour and 15 minutes", compound.durationText)

        val labelled = parser.parse("Set a timer for 90 seconds called Tea") as LauncherIntent.SetTimer
        assertEquals("90 seconds", labelled.durationText)
        assertEquals("Tea", labelled.label)
    }

    @Test
    fun `alarm times and optional labels are extracted`() {
        val twelve = parser.parse("Set an alarm for 6:30 pm") as LauncherIntent.SetAlarm
        assertEquals("6:30 pm", twelve.timeText)

        val wake = parser.parse("Wake me up at 9 PM") as LauncherIntent.SetAlarm
        assertEquals("9 PM", wake.timeText)

        val labelled = parser.parse("Set an alarm for 7 am called Work") as LauncherIntent.SetAlarm
        assertEquals("7 am", labelled.timeText)
        assertEquals("Work", labelled.label)
    }

    @Test
    fun `navigation destinations are extracted without coordinates`() {
        fun destination(input: String): LauncherIntent.OpenNavigation {
            val result = parser.parse(input)
            assertTrue("Expected navigation for: $input", result is LauncherIntent.OpenNavigation)
            return result as LauncherIntent.OpenNavigation
        }

        assertEquals("Surat railway station", destination("Navigate to Surat railway station").destination)
        assertEquals("Cafe Coffee Day", destination("Show directions to Cafe Coffee Day").destination)
        assertEquals("Mumbai airport", destination("Find directions to Mumbai airport").destination)
        assertEquals("Eiffel Tower", destination("Open the map for Eiffel Tower").destination)

        val explicit = destination("Navigate to Surat in Google Maps")
        assertEquals("Surat", explicit.destination)
        assertTrue(explicit.preferGoogleMaps)
    }

    @Test
    fun `note body and title are extracted`() {
        val colon = parser.parse("Save a note: Buy groceries") as LauncherIntent.CreateNote
        assertNull(colon.title)
        assertEquals("Buy groceries", colon.body)

        val titled = parser.parse(
            "Create a note titled Groceries with body milk and eggs",
        ) as LauncherIntent.CreateNote
        assertEquals("Groceries", titled.title)
        assertEquals("milk and eggs", titled.body)

        val hyphenTitle = parser.parse("Create a note titled To-do list") as LauncherIntent.CreateNote
        assertEquals("To-do list", hyphenTitle.title)
        assertNull(hyphenTitle.body)

        val colonTitle = parser.parse("Create a note titled Idea: test") as LauncherIntent.CreateNote
        assertEquals("Idea", colonTitle.title)
        assertEquals("test", colonTitle.body)

        val writeDown = parser.parse("Write this down: Call the plumber") as LauncherIntent.CreateNote
        assertEquals("Call the plumber", writeDown.body)
        assertNull(writeDown.title)
    }

    @Test
    fun `reminder text and confident times are extracted`() {
        val plain = parser.parse("Remind me to call Mom") as LauncherIntent.CreateReminder
        assertEquals("call Mom", plain.title)
        assertEquals(ReminderTime.None, plain.time)

        val inDuration = parser.parse("Remind me to call Mom in 30 minutes") as LauncherIntent.CreateReminder
        assertEquals("call Mom", inDuration.title)
        assertEquals(ReminderTime.AfterSeconds(1800), inDuration.time)

        val tomorrow = parser.parse(
            "Remind me to call Mom tomorrow at 5 PM",
        ) as LauncherIntent.CreateReminder
        assertEquals("call Mom", tomorrow.title)
        assertEquals(ReminderTime.At(1, 17, 0), tomorrow.time)

        val leading = parser.parse(
            "Remind me tomorrow at 5 PM to call Mom",
        ) as LauncherIntent.CreateReminder
        assertEquals("call Mom", leading.title)
        assertEquals(ReminderTime.At(1, 17, 0), leading.time)
    }

    @Test
    fun `reminder calendar dates and 24-hour times are extracted deterministically`() {
        val monthName = parser.parse(
            "Remind me to call Mom on 25 December at 18:30",
        ) as LauncherIntent.CreateReminder
        assertEquals("call Mom", monthName.title)
        assertEquals(ReminderTime.OnDate(null, 12, 25, 18, 30), monthName.time)

        val monthNameWithYear = parser.parse(
            "Remind me to call Mom 25 December 2026 at 18:30",
        ) as LauncherIntent.CreateReminder
        assertEquals("call Mom", monthNameWithYear.title)
        assertEquals(ReminderTime.OnDate(2026, 12, 25, 18, 30), monthNameWithYear.time)

        val numeric = parser.parse(
            "Remind me to call Mom on 25/12 at 18:30",
        ) as LauncherIntent.CreateReminder
        assertEquals("call Mom", numeric.title)
        assertEquals(ReminderTime.OnDate(null, 12, 25, 18, 30), numeric.time)

        val numericWithYear = parser.parse(
            "Remind me 25/12/2028 at 09:15 to call Mom",
        ) as LauncherIntent.CreateReminder
        assertEquals("call Mom", numericWithYear.title)
        assertEquals(ReminderTime.OnDate(2028, 12, 25, 9, 15), numericWithYear.time)

        val monthFirst = parser.parse(
            "Remind me to call Mom December 25, 2026 at 6:30 PM",
        ) as LauncherIntent.CreateReminder
        assertEquals("call Mom", monthFirst.title)
        assertEquals(ReminderTime.OnDate(2026, 12, 25, 18, 30), monthFirst.time)

        val tomorrow24h = parser.parse(
            "Remind me to call Mom tomorrow at 18:30",
        ) as LauncherIntent.CreateReminder
        assertEquals("call Mom", tomorrow24h.title)
        assertEquals(ReminderTime.At(1, 18, 30), tomorrow24h.time)
    }

    @Test
    fun `invalid, ambiguous, and malformed reminder dates are rejected`() {
        val invalidDay = parser.parse(
            "Remind me to call Mom 31/02/2026 at 9 AM",
        ) as LauncherIntent.CreateReminder
        assertEquals("call Mom", invalidDay.title)
        assertTrue((invalidDay.time as ReminderTime.Invalid).reason.contains("isn't valid"))

        val monthOutOfRange = parser.parse(
            "Remind me to call Mom 25/13 at 9 AM",
        ) as LauncherIntent.CreateReminder
        assertTrue((monthOutOfRange.time as ReminderTime.Invalid).reason.contains("DD/MM"))

        val malformedYear = parser.parse(
            "Remind me to call Mom 25/12/26 at 9 AM",
        ) as LauncherIntent.CreateReminder
        assertTrue((malformedYear.time as ReminderTime.Invalid).reason.contains("four-digit year"))

        val missingTime = parser.parse(
            "Remind me to call Mom on 25 December",
        ) as LauncherIntent.CreateReminder
        assertEquals("call Mom", missingTime.title)
        assertTrue((missingTime.time as ReminderTime.Invalid).reason.contains("What time on 25 December"))

        val bareTimeOnDate = parser.parse(
            "Remind me to call Mom on 25 December at 9",
        ) as LauncherIntent.CreateReminder
        assertTrue((bareTimeOnDate.time as ReminderTime.Invalid).reason.contains("AM or PM"))

        val impossibleDate = parser.parse(
            "Remind me to call Mom February 29 2026 at 9 AM",
        ) as LauncherIntent.CreateReminder
        assertTrue((impossibleDate.time as ReminderTime.Invalid).reason.contains("isn't valid"))
    }

    @Test
    fun `ambiguous reminder dates ask for clarification instead of guessing`() {
        val timeOnly = parser.parse("Remind me to call Mom at 5 PM") as LauncherIntent.CreateReminder
        assertEquals("call Mom", timeOnly.title)
        val timeInvalid = timeOnly.time as ReminderTime.Invalid
        assertTrue(timeInvalid.reason.contains("today or tomorrow"))

        val dayOnly = parser.parse("Remind me to call Mom tomorrow") as LauncherIntent.CreateReminder
        assertEquals("call Mom", dayOnly.title)
        val dayInvalid = dayOnly.time as ReminderTime.Invalid
        assertTrue(dayInvalid.reason.contains("What time tomorrow"))

        val weekday = parser.parse("Remind me next Friday to call Mom") as LauncherIntent.CreateReminder
        val weekdayInvalid = weekday.time as ReminderTime.Invalid
        assertTrue(weekdayInvalid.reason.contains("calendar dates"))
    }

    @Test
    fun `timer and alarm without parameters still parse for validation feedback`() {
        val timer = parser.parse("Set a timer") as LauncherIntent.SetTimer
        assertEquals("", timer.durationText)

        val alarm = parser.parse("Set an alarm") as LauncherIntent.SetAlarm
        assertEquals("", alarm.timeText)

        val note = parser.parse("Save a note") as LauncherIntent.CreateNote
        assertNull(note.title)
        assertNull(note.body)

        val reminder = parser.parse("Remind me") as LauncherIntent.CreateReminder
        assertEquals("", reminder.title)
    }
}
