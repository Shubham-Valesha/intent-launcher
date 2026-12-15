package com.intentlauncher.app.intent

import java.util.Locale

sealed interface TimeOfDayParseResult {
    data class Valid(val hour24: Int, val minute: Int) : TimeOfDayParseResult
    data class Invalid(val message: String) : TimeOfDayParseResult
}

/**
 * Parses explicit clock times ("7 AM", "6:30 pm", "19:30").
 *
 * A bare hour without AM/PM and without a colon is rejected as ambiguous.
 * 24-hour times require a colon so "7" can never silently become 07:00.
 */
object TimeOfDayParser {

    private val TIME_PATTERN = Regex(
        "^(\\d{1,2})(?::(\\d{2}))?\\s*(a\\.?m\\.?|p\\.?m\\.?)?$",
        RegexOption.IGNORE_CASE,
    )

    fun parse(raw: String): TimeOfDayParseResult {
        val input = raw.trim().trim(' ', '.', ',', '!', '?', ';', ':')
        if (input.isEmpty()) {
            return TimeOfDayParseResult.Invalid("Tell me what time you mean, like 7 AM or 6:30 PM.")
        }
        val match = TIME_PATTERN.matchEntire(input)
            ?: return TimeOfDayParseResult.Invalid(
                "I couldn't read that time. Use a time like 7 AM, 6:30 PM, or 19:30.",
            )

        val hourText = match.groupValues[1]
        val minuteText = match.groupValues[2]
        val period = match.groupValues[3].lowercase(Locale.ROOT).replace(".", "")
        val hour = hourText.toIntOrNull()
            ?: return TimeOfDayParseResult.Invalid("That hour isn't valid.")
        val minute = if (minuteText.isEmpty()) 0 else minuteText.toIntOrNull()
            ?: return TimeOfDayParseResult.Invalid("That minute isn't valid.")

        if (minute !in 0..59) {
            return TimeOfDayParseResult.Invalid("Minutes must be between 0 and 59.")
        }
        if (period.isEmpty()) {
            if (minuteText.isEmpty()) {
                return TimeOfDayParseResult.Invalid(
                    "Tell me AM or PM for that time, like ${hourText} AM or ${hourText} PM.",
                )
            }
            if (hour !in 0..23) {
                return TimeOfDayParseResult.Invalid("Hour must be between 0 and 23 for a 24-hour time.")
            }
            return TimeOfDayParseResult.Valid(hour, minute)
        }

        if (hour !in 1..12) {
            return TimeOfDayParseResult.Invalid("Hour must be between 1 and 12 when using AM or PM.")
        }
        val hour24 = when (period) {
            "am" -> if (hour == 12) 0 else hour
            "pm" -> if (hour == 12) 12 else hour + 12
            else -> return TimeOfDayParseResult.Invalid("Tell me AM or PM for that time.")
        }
        return TimeOfDayParseResult.Valid(hour24, minute)
    }

    /** "7:00 AM", "6:30 PM" — deterministic English display copy. */
    fun format12(hour24: Int, minute: Int): String {
        val normalized = ((hour24 % 24) + 24) % 24
        val period = if (normalized < 12) "AM" else "PM"
        val hour12 = when (val h = normalized % 12) {
            0 -> 12
            else -> h
        }
        return String.format(Locale.US, "%d:%02d %s", hour12, minute, period)
    }
}
