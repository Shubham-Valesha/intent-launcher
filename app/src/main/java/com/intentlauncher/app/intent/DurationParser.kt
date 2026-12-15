package com.intentlauncher.app.intent

import java.util.Locale

/** Result of parsing a human duration such as "1 hour and 15 minutes". */
sealed interface DurationParseResult {
    data class Valid(val totalSeconds: Int) : DurationParseResult
    data class Invalid(val message: String) : DurationParseResult
}

/**
 * Deterministic parser for timer and reminder durations.
 *
 * Only seconds, minutes and hours are accepted. The input must be fully
 * consumed, so malformed or partially understood durations are rejected rather
 * than silently coerced.
 */
object DurationParser {

    /** Android's documented ACTION_SET_TIMER range is 1..86400 seconds. */
    const val MAX_TIMER_SECONDS = 86_400

    /** Reminders may be scheduled farther ahead than a timer. */
    const val MAX_REMINDER_SECONDS = 365 * 24 * 60 * 60

    private const val MAX_INPUT_LENGTH = 120

    private val TOKEN = Regex(
        "^(\\d+)\\s*(?:-\\s*)?(hours?|hrs?|hr|h|minutes?|mins?|min|m|seconds?|secs?|sec|s)\\b",
        RegexOption.IGNORE_CASE,
    )

    fun parseTimer(raw: String): DurationParseResult =
        parse(raw, MAX_TIMER_SECONDS.toLong(), "Timers can be at most 24 hours.")

    fun parseReminder(raw: String): DurationParseResult =
        parse(raw, MAX_REMINDER_SECONDS.toLong(), "Reminders can be at most 365 days ahead.")

    private fun parse(
        raw: String,
        maxSeconds: Long,
        maxMessage: String,
    ): DurationParseResult {
        val input = raw.trim().trim(' ', '.', ',', '!', '?', ';', ':')
        if (input.isEmpty()) {
            return DurationParseResult.Invalid("Tell me how long that should be.")
        }
        if (input.length > MAX_INPUT_LENGTH) {
            return DurationParseResult.Invalid("That duration is too long to read.")
        }

        var rest = input.lowercase(Locale.ROOT)
        var total = 0L
        var matchedAny = false

        while (rest.isNotBlank()) {
            rest = rest.trimStart(' ', ',', ';')
            if (rest.startsWith("and ")) {
                rest = rest.substring(4).trimStart()
                continue
            }
            val match = TOKEN.find(rest)
            if (match == null || match.range.first != 0) {
                return DurationParseResult.Invalid(
                    "I couldn't understand that duration. Use seconds, minutes, or hours, " +
                        "like \"15 minutes\" or \"1 hour and 15 minutes\".",
                )
            }

            val valueText = match.groupValues[1]
            if (valueText.length > 12) {
                return DurationParseResult.Invalid("That duration is too large.")
            }
            val value = valueText.toLongOrNull()
                ?: return DurationParseResult.Invalid("That duration is too large.")
            val unit = match.groupValues[2]
            val multiplier = when {
                unit.startsWith("h") -> 3_600L
                unit.startsWith("m") -> 60L
                else -> 1L
            }
            if (value > Long.MAX_VALUE / multiplier) {
                return DurationParseResult.Invalid("That duration is too large.")
            }
            val seconds = value * multiplier
            if (total > Long.MAX_VALUE - seconds) {
                return DurationParseResult.Invalid("That duration is too large.")
            }
            total += seconds
            matchedAny = true
            if (total > maxSeconds) {
                return DurationParseResult.Invalid(maxMessage)
            }
            rest = rest.substring(match.range.last + 1).trimStart(' ', ',', ';')
        }

        if (!matchedAny) {
            return DurationParseResult.Invalid(
                "I couldn't understand that duration. Use seconds, minutes, or hours, " +
                    "like \"15 minutes\" or \"1 hour and 15 minutes\".",
            )
        }
        if (total <= 0L) {
            return DurationParseResult.Invalid("Duration must be greater than zero.")
        }
        return DurationParseResult.Valid(total.toInt())
    }

    /** "15 minutes", "1 hour", "1 hour 15 minutes" (never includes zero parts). */
    fun describe(totalSeconds: Int): String {
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        val parts = buildList {
            if (hours > 0) add(if (hours == 1) "1 hour" else "$hours hours")
            if (minutes > 0) add(if (minutes == 1) "1 minute" else "$minutes minutes")
            if (seconds > 0) add(if (seconds == 1) "1 second" else "$seconds seconds")
        }
        return if (parts.isEmpty()) "0 seconds" else parts.joinToString(" ")
    }

    /** "15-minute", "1-hour 15-minute" for compact hand-off copy. */
    fun describeAdjective(totalSeconds: Int): String {
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        val parts = buildList {
            if (hours > 0) add("$hours-hour")
            if (minutes > 0) add("$minutes-minute")
            if (seconds > 0) add("$seconds-second")
        }
        return if (parts.isEmpty()) "0-second" else parts.joinToString(" ")
    }
}
