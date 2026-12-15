package com.intentlauncher.app.intent

import java.time.Year
import java.util.Locale

/**
 * Pure-Kotlin detectors for everyday hand-off actions.
 *
 * Each detector is anchored to an explicit action phrase so a sentence that
 * merely mentions "timer", "alarm", "note", "reminder" or a place never
 * hijacks app launch or web search.
 */
class EverydayActionParser {

    fun parse(text: String): LauncherIntent? {
        if (text.isBlank()) return null
        return parseTimer(text)
            ?: parseAlarm(text)
            ?: parseNavigation(text)
            ?: parseNote(text)
            ?: parseReminder(text)
    }

    private fun parseTimer(text: String): LauncherIntent? {
        TIMER_AFTER_VERB.matchEntire(text)?.let { match ->
            val verb = match.groupValues[1].lowercase(Locale.ROOT)
            val article = match.groupValues[2]
            val remainder = match.groupValues[3].trim()
            // "Start timer" without a duration would otherwise shadow an app
            // called Timer; let the generic open-verb path handle that case.
            if (verb == "start" && article.isBlank() && remainder.isBlank()) return null
            val (duration, label) = extractLabel(remainder)
            return LauncherIntent.SetTimer(
                durationText = cleanDuration(duration),
                label = label,
            )
        }

        TIMER_BEFORE_WORD.matchEntire(text)?.let { match ->
            val duration = match.groupValues[2]
            val remainder = match.groupValues[3]
            val combined = if (remainder.isBlank()) duration else "$duration $remainder"
            val (cleaned, label) = extractLabel(combined)
            return LauncherIntent.SetTimer(
                durationText = cleanDuration(cleaned),
                label = label,
            )
        }

        TIMER_FOR_DURATION.matchEntire(text)?.let { match ->
            val (duration, label) = extractLabel(match.groupValues[1])
            return LauncherIntent.SetTimer(
                durationText = cleanDuration(duration),
                label = label,
            )
        }
        return null
    }

    private fun parseAlarm(text: String): LauncherIntent? {
        val raw = ALARM_SET.matchEntire(text)?.groupValues?.get(2)
            ?: WAKE_ME_UP.matchEntire(text)?.groupValues?.get(1)
            ?: WAKE_ME.matchEntire(text)?.groupValues?.get(1)
            ?: return null
        val (timeText, label) = extractLabel(raw.trim())
        return LauncherIntent.SetAlarm(
            timeText = clean(timeText),
            label = label,
        )
    }

    private fun parseNavigation(text: String): LauncherIntent? {
        val raw = NAVIGATION_PATTERNS.firstNotNullOfOrNull { pattern ->
            pattern.matchEntire(text)?.groupValues?.get(1)
        } ?: return null

        var destination = clean(raw)
        var preferGoogleMaps = false

        // Only an explicit provider request selects the Google-specific URI;
        // a destination that merely happens to be called "Google Maps" does not.
        GOOGLE_PROVIDER_SUFFIX.find(destination)?.let { match ->
            val withoutProvider = destination.substring(0, match.range.first).trim()
            if (withoutProvider.isNotEmpty()) {
                destination = clean(withoutProvider)
                preferGoogleMaps = true
            }
        }

        return LauncherIntent.OpenNavigation(
            destination = destination,
            preferGoogleMaps = preferGoogleMaps,
        )
    }

    private fun parseNote(text: String): LauncherIntent? {
        WRITE_THIS_DOWN.matchEntire(text)?.let { match ->
            val body = clean(match.groupValues[1])
            return LauncherIntent.CreateNote(title = null, body = body.takeIf { it.isNotBlank() })
        }

        NOTE_DOWN.matchEntire(text)?.let { match ->
            val body = clean(match.groupValues[1])
            return LauncherIntent.CreateNote(title = null, body = body.takeIf { it.isNotBlank() })
        }

        NOTE_COLON.matchEntire(text)?.let { match ->
            val body = clean(match.groupValues[1])
            return LauncherIntent.CreateNote(title = null, body = body.takeIf { it.isNotBlank() })
        }

        val remainderRaw = NOTE_AFTER_VERB.matchEntire(text)?.groupValues?.get(1)
            ?: return null
        var remainder = remainderRaw.trim().trimStart(':', '-', '–', '—').trim()

        // "Create a note titled X with body Y" / "Save a note titled X: Y"
        TITLED_PREFIX.find(remainder)?.let { titled ->
            val afterTitled = remainder.substring(titled.range.last + 1).trim()
            val bodySplit = TITLED_BODY_SPLIT.find(afterTitled)
            return if (bodySplit != null) {
                val title = clean(afterTitled.substring(0, bodySplit.range.first))
                val body = clean(afterTitled.substring(bodySplit.range.last + 1))
                LauncherIntent.CreateNote(
                    title = title.takeIf { it.isNotBlank() },
                    body = body.takeIf { it.isNotBlank() },
                )
            } else {
                val title = clean(afterTitled)
                LauncherIntent.CreateNote(
                    title = title.takeIf { it.isNotBlank() },
                    body = null,
                )
            }
        }

        remainder = stripBodyPrefix(remainder)
        val body = clean(remainder)
        // Bare "save a note" still produces a typed intent so validation can
        // ask the user what to write instead of guessing something.
        return LauncherIntent.CreateNote(title = null, body = body.takeIf { it.isNotBlank() })
    }

    private fun stripBodyPrefix(raw: String): String {
        var text = raw.trim()
        val lower = text.lowercase(Locale.ROOT)
        val prefixes = listOf(
            "about ",
            "that says ",
            "saying ",
            "with text ",
            "with body ",
            "with the text ",
            "with the body ",
            "containing ",
        )
        for (prefix in prefixes) {
            if (lower.startsWith(prefix)) {
                text = text.substring(prefix.length).trim()
                break
            }
        }
        return text
    }

    private fun parseReminder(text: String): LauncherIntent? {
        val rawRemainder = REMINDER_PREFIX.matchEntire(text)?.groupValues?.get(1)
            ?: return null
        val remainder = rawRemainder.trim().trim(' ', '.', ',', '!', '?', ';', ':')
        if (remainder.isEmpty()) {
            return LauncherIntent.CreateReminder(title = "")
        }

        val (time, withoutTime) = extractReminderTime(remainder)
        val title = cleanTitle(withoutTime)
        return LauncherIntent.CreateReminder(title = title, time = time)
    }

    /**
     * Finds a time or date expression in the reminder text and removes it from
     * the title. Ambiguous wording returns [ReminderTime.Invalid] so the planner
     * can ask a clarifying question rather than invent a date.
     */
    private fun extractReminderTime(rawRemainder: String): Pair<ReminderTime, String> {
        // Absolute calendar date + explicit time:
        // "on 25 December at 9 AM", "on 25/12/2026 at 18:30".
        findDateMatch(rawRemainder)?.let { dateMatch ->
            val withoutDate = rawRemainder.removeRange(dateMatch.range)
            val timeMatch = AT_TIME.find(withoutDate)
            val leftover = if (timeMatch == null) {
                withoutDate
            } else {
                withoutDate.removeRange(timeMatch.range)
            }
            val dateError = dateValidationError(dateMatch)
            if (dateError != null) {
                return ReminderTime.Invalid(dateError) to leftover
            }
            if (timeMatch == null) {
                val display = dateDisplay(dateMatch)
                return ReminderTime.Invalid(
                    "What time on $display should I set the reminder for? " +
                        "Try \"$display at 9 AM\" or \"$display at 18:30\".",
                ) to leftover
            }
            val timeResult = TimeOfDayParser.parse(timeMatch.groupValues[1])
            return when (timeResult) {
                is TimeOfDayParseResult.Valid -> ReminderTime.OnDate(
                    year = dateMatch.year,
                    month = dateMatch.month,
                    day = dateMatch.day,
                    hour = timeResult.hour24,
                    minute = timeResult.minute,
                ) to leftover

                is TimeOfDayParseResult.Invalid ->
                    ReminderTime.Invalid(timeResult.message) to leftover
            }
        }

        // Slash dates with a malformed year (e.g. 25/12/26) are not guessed.
        INVALID_NUMERIC_DATE.find(rawRemainder)?.let { match ->
            return ReminderTime.Invalid(
                "Use DD/MM for dates or DD/MM/YYYY with a four-digit year, like 25/12/2026.",
            ) to rawRemainder.removeRange(match.range)
        }

        // Leading relative day + time: "tomorrow at 5 PM to call Mom"
        RELATIVE_DAY_TIME.find(rawRemainder)?.let { match ->
            if (match.range.first == 0) {
                val day = match.groupValues[1].lowercase(Locale.ROOT)
                val timeResult = TimeOfDayParser.parse(match.groupValues[2])
                val leftover = rawRemainder.substring(match.range.last + 1)
                return when (timeResult) {
                    is TimeOfDayParseResult.Valid -> ReminderTime.At(
                        dayOffset = if (day == "tomorrow") 1 else 0,
                        hour = timeResult.hour24,
                        minute = timeResult.minute,
                    ) to leftover
                    is TimeOfDayParseResult.Invalid -> ReminderTime.Invalid(timeResult.message) to leftover
                }
            }
        }

        // Trailing relative day + time: "to call Mom tomorrow at 5 PM"
        RELATIVE_DAY_TIME.findAll(rawRemainder).lastOrNull()?.let { match ->
            val day = match.groupValues[1].lowercase(Locale.ROOT)
            val timeResult = TimeOfDayParser.parse(match.groupValues[2])
            val leftover = rawRemainder.substring(0, match.range.first) +
                rawRemainder.substring(match.range.last + 1)
            return when (timeResult) {
                is TimeOfDayParseResult.Valid -> ReminderTime.At(
                    dayOffset = if (day == "tomorrow") 1 else 0,
                    hour = timeResult.hour24,
                    minute = timeResult.minute,
                ) to leftover
                is TimeOfDayParseResult.Invalid -> ReminderTime.Invalid(timeResult.message) to leftover
            }
        }

        // Time before relative day: "at 5 PM tomorrow"
        TIME_THEN_DAY.find(rawRemainder)?.let { match ->
            val day = match.groupValues[2].lowercase(Locale.ROOT)
            val timeResult = TimeOfDayParser.parse(match.groupValues[1])
            val leftover = rawRemainder.removeRange(match.range)
            return when (timeResult) {
                is TimeOfDayParseResult.Valid -> ReminderTime.At(
                    dayOffset = if (day == "tomorrow") 1 else 0,
                    hour = timeResult.hour24,
                    minute = timeResult.minute,
                ) to leftover
                is TimeOfDayParseResult.Invalid -> ReminderTime.Invalid(timeResult.message) to leftover
            }
        }

        // Relative duration anywhere: "in 30 minutes"
        IN_DURATION.findAll(rawRemainder).lastOrNull()?.let { match ->
            val durationText = match.groupValues[1]
            val leftover = rawRemainder.removeRange(match.range)
            return when (val parsed = DurationParser.parseReminder(durationText)) {
                is DurationParseResult.Valid -> ReminderTime.AfterSeconds(parsed.totalSeconds.toLong()) to leftover
                is DurationParseResult.Invalid -> ReminderTime.Invalid(parsed.message) to leftover
            }
        }

        // Bare relative day without a clock time: "tomorrow" -> ambiguous time.
        RELATIVE_DAY_ONLY.find(rawRemainder)?.let { match ->
            val day = match.groupValues[1].lowercase(Locale.ROOT)
            val leftover = rawRemainder.removeRange(match.range)
            val question = if (day == "tomorrow") {
                "What time tomorrow should I set the reminder for? Try \"tomorrow at 9 AM\"."
            } else {
                "What time today should I set the reminder for? Try \"today at 6 PM\"."
            }
            return ReminderTime.Invalid(question) to leftover
        }

        // Bare clock time without a day: "at 5 PM" -> ask today or tomorrow.
        BARE_TIME.findAll(rawRemainder).lastOrNull()?.let { match ->
            val timeResult = TimeOfDayParser.parse(match.groupValues[1])
            val leftover = rawRemainder.removeRange(match.range)
            val message = when (timeResult) {
                is TimeOfDayParseResult.Valid ->
                    "Do you mean today or tomorrow at " +
                        TimeOfDayParser.format12(timeResult.hour24, timeResult.minute) +
                        "? Include \"today\" or \"tomorrow\" so I don't guess."
                is TimeOfDayParseResult.Invalid -> timeResult.message
            }
            return ReminderTime.Invalid(message) to leftover
        }

        // Relative calendar wording we cannot resolve confidently.
        AMBIGUOUS_DATE.find(rawRemainder)?.let { match ->
            return ReminderTime.Invalid(
                "I can't reliably set weekdays or vague calendar dates. " +
                    "Try \"tomorrow at 5 PM\", \"25 December at 9 AM\", or \"in 30 minutes\".",
            ) to rawRemainder.removeRange(match.range)
        }

        return ReminderTime.None to rawRemainder
    }

    private data class DateMatch(
        val range: IntRange,
        val year: Int?,
        val month: Int,
        val day: Int,
    )

    private fun findDateMatch(text: String): DateMatch? {
        DAY_MONTH_YEAR.find(text)?.let { match ->
            val month = monthNumber(match.groupValues[2]) ?: return@let
            val day = match.groupValues[1].toIntOrNull() ?: return@let
            val year = match.groupValues[3].takeIf { it.isNotEmpty() }?.toIntOrNull()
            return DateMatch(match.range, year, month, day)
        }
        MONTH_DAY_YEAR.find(text)?.let { match ->
            val month = monthNumber(match.groupValues[1]) ?: return@let
            val day = match.groupValues[2].toIntOrNull() ?: return@let
            val year = match.groupValues[3].takeIf { it.isNotEmpty() }?.toIntOrNull()
            return DateMatch(match.range, year, month, day)
        }
        ISO_DATE.find(text)?.let { match ->
            val year = match.groupValues[1].toIntOrNull() ?: return@let
            val month = match.groupValues[2].toIntOrNull() ?: return@let
            val day = match.groupValues[3].toIntOrNull() ?: return@let
            return DateMatch(match.range, year, month, day)
        }
        NUMERIC_DATE.find(text)?.let { match ->
            val day = match.groupValues[1].toIntOrNull() ?: return@let
            val month = match.groupValues[2].toIntOrNull() ?: return@let
            val year = match.groupValues[3].takeIf { it.isNotEmpty() }?.toIntOrNull()
            return DateMatch(match.range, year, month, day)
        }
        return null
    }

    private fun monthNumber(name: String): Int? {
        val prefix = name.lowercase(Locale.ROOT).take(3)
        val index = MONTH_NAMES.indexOfFirst { it.startsWith(prefix) }
        return if (index >= 0) index + 1 else null
    }

    private fun dateValidationError(date: DateMatch): String? {
        if (date.month !in 1..12) {
            return "That date isn't valid. Numeric dates use DD/MM, for example 25/12."
        }
        if (date.day !in 1..31) {
            return "That date isn't valid. Check the day of the month."
        }
        val maxDay = when (date.month) {
            2 -> if (date.year == null || Year.isLeap(date.year.toLong())) 29 else 28
            4, 6, 9, 11 -> 30
            else -> 31
        }
        if (date.day > maxDay) {
            return "That date isn't valid. Check the day and month."
        }
        return null
    }

    private fun dateDisplay(date: DateMatch): String = buildString {
        append(date.day)
        append(' ')
        val monthName = MONTH_NAMES[(date.month - 1).coerceIn(0, 11)]
        append(monthName.replaceFirstChar { it.uppercase(Locale.ROOT) })
        date.year?.let { append(' ').append(it) }
    }

    private fun cleanTitle(raw: String): String {
        var text = raw.trim().trim(' ', '.', ',', '!', '?', ';', ':', '-', '–', '—')
        // Remove dangling "at"/"on"/"by" left behind by time removal and a
        // leading "to" from "remind me to ...".
        text = text.replace(Regex("\\s+")) { " " }.trim()
        text = text.replace(Regex("\\s+(?:at|on|by)$", RegexOption.IGNORE_CASE), "").trim()
        val lower = text.lowercase(Locale.ROOT)
        for (connector in listOf("at", "on", "by")) {
            if (lower == connector) return ""
            if (lower.startsWith("$connector ")) {
                text = text.substring(connector.length).trim()
                break
            }
        }
        val lower2 = text.lowercase(Locale.ROOT)
        if (lower2.startsWith("to ")) {
            text = text.substring(3).trim()
        }
        // Remove leading filler "about".
        val lower3 = text.lowercase(Locale.ROOT)
        if (lower3.startsWith("about ")) {
            text = text.substring(6).trim()
        }
        return clean(text)
    }

    private fun extractLabel(raw: String): Pair<String, String?> {
        val match = LABEL_SUFFIX.find(raw.trim())
        if (match != null && match.range.first >= 0) {
            val before = raw.substring(0, match.range.first).trim()
            val label = clean(match.groupValues[1])
            return before to label.takeIf { it.isNotEmpty() }
        }
        return raw to null
    }

    private fun cleanDuration(raw: String): String =
        raw.trim().trim(' ', '.', ',', '!', '?', ';', ':')

    private fun clean(raw: String): String =
        raw.trim().trim(' ', '.', ',', '!', '?', ';', ':', '"', '\'')

    private companion object {
        val TIMER_AFTER_VERB = Regex(
            "^(set|start|create|begin)\\s+(?:(a|an|the)\\s+)?timer(?:\\s+(?:for\\s+)?(.*))?$",
            RegexOption.IGNORE_CASE,
        )
        val TIMER_BEFORE_WORD = Regex(
            "^(set|start|create|begin)\\s+(?:(?:a|an|the)\\s+)?(.+?)\\s+timer(?:\\s+(?:for\\s+)?(.*))?$",
            RegexOption.IGNORE_CASE,
        )
        val TIMER_FOR_DURATION = Regex(
            "^(?:a\\s+)?timer\\s+for\\s+(.+)$",
            RegexOption.IGNORE_CASE,
        )
        val ALARM_SET = Regex(
            "^(set|create|make)\\s+(?:an?\\s+|the\\s+)?alarm(?:\\s+(?:for\\s+|at\\s+)?(.*))?$",
            RegexOption.IGNORE_CASE,
        )
        val WAKE_ME_UP = Regex(
            "^wake\\s+me\\s+up(?:\\s+(?:at\\s+|by\\s+))?(.*)$",
            RegexOption.IGNORE_CASE,
        )
        val WAKE_ME = Regex(
            "^wake\\s+me(?:\\s+(?:at\\s+|by\\s+))?(.*)$",
            RegexOption.IGNORE_CASE,
        )

        val NAVIGATION_PATTERNS = listOf(
            Regex("^navigate\\s+to(?:\\s+(.*))?$", RegexOption.IGNORE_CASE),
            Regex("^navigation\\s+to(?:\\s+(.*))?$", RegexOption.IGNORE_CASE),
            Regex("^directions\\s+to(?:\\s+(.*))?$", RegexOption.IGNORE_CASE),
            Regex(
                "^(?:show|get|give|find|open|pull\\s+up)\\s+(?:me\\s+)?directions\\s+(?:to|for)(?:\\s+(.*))?$",
                RegexOption.IGNORE_CASE,
            ),
            Regex("^take\\s+me\\s+to(?:\\s+(.*))?$", RegexOption.IGNORE_CASE),
            Regex("^route\\s+(?:to|for)(?:\\s+(.*))?$", RegexOption.IGNORE_CASE),
            Regex(
                "^open\\s+(?:the\\s+)?maps?\\s+(?:for|to)(?:\\s+(.*))?$",
                RegexOption.IGNORE_CASE,
            ),
        )
        val GOOGLE_PROVIDER_SUFFIX = Regex(
            "\\s+(?:in|using|with|via|on)\\s+google\\s+maps$",
            RegexOption.IGNORE_CASE,
        )

        val WRITE_THIS_DOWN = Regex(
            "^write\\s+this\\s+down(?:\\s*[:\\-–—]\\s*|\\s+)(.+)$",
            RegexOption.IGNORE_CASE,
        )
        val NOTE_DOWN = Regex(
            "^note\\s+down(?:\\s*[:\\-–—]\\s*|\\s+)(.+)$",
            RegexOption.IGNORE_CASE,
        )
        val NOTE_COLON = Regex(
            "^note\\s*[:\\-–—]\\s*(.+)$",
            RegexOption.IGNORE_CASE,
        )
        val NOTE_AFTER_VERB = Regex(
            "^(?:save|create|add|make|write|take)\\s+(?:a|an|the)?\\s*note(?:(?:\\s*[:\\-–—]\\s*|\\s+)(.*))?$",
            RegexOption.IGNORE_CASE,
        )
        val TITLED_PREFIX = Regex(
            "^(?:titled|named|called)\\s+",
            RegexOption.IGNORE_CASE,
        )
        val TITLED_BODY_SPLIT = Regex(
            "(?:\\s+with\\s+(?:body|text)\\s+|\\s*:\\s*|\\s+[-–—]\\s+|\\s+saying\\s+)",
            RegexOption.IGNORE_CASE,
        )

        val REMINDER_PREFIX = Regex(
            "^(?:remind\\s+me(?:\\s+to|\\s+about)?|(?:(?:set|create|add|make)\\s+)?(?:a\\s+)?reminder\\s+(?:to|for|about)?)(?:\\s+(.*))?$",
            RegexOption.IGNORE_CASE,
        )
        private const val TIME_TOKEN =
            "(\\d{1,2}(?::\\d{2})?(?:\\s*(?:a\\.?m\\.?|p\\.?m\\.?))?)"
        private const val MONTH_PATTERN =
            "jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|" +
                "jul(?:y)?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|" +
                "nov(?:ember)?|dec(?:ember)?"
        val MONTH_NAMES = listOf(
            "january", "february", "march", "april", "may", "june",
            "july", "august", "september", "october", "november", "december",
        )
        val DAY_MONTH_YEAR = Regex(
            "\\b(?:on\\s+)?(\\d{1,2})(?:st|nd|rd|th)?\\s+($MONTH_PATTERN)\\b" +
                "(?:\\s*,?\\s*(\\d{4}))?(?!\\d)",
            RegexOption.IGNORE_CASE,
        )
        val MONTH_DAY_YEAR = Regex(
            "\\b(?:on\\s+)?($MONTH_PATTERN)\\s+(\\d{1,2})(?:st|nd|rd|th)?\\b" +
                "(?:\\s*,?\\s*(\\d{4}))?(?!\\d)",
            RegexOption.IGNORE_CASE,
        )
        val ISO_DATE = Regex(
            "(?<![\\d-])(?:on\\s+)?(\\d{4})-(\\d{1,2})-(\\d{1,2})(?![\\d-])",
            RegexOption.IGNORE_CASE,
        )
        val NUMERIC_DATE = Regex(
            "(?<![\\d/])(?:on\\s+)?(\\d{1,2})/(\\d{1,2})(?:/(\\d{4}))?(?![\\d/])",
            RegexOption.IGNORE_CASE,
        )
        val INVALID_NUMERIC_DATE = Regex(
            "(?<![\\d/])(?:on\\s+)?\\d{1,2}/\\d{1,2}/\\d+(?![\\d/])",
            RegexOption.IGNORE_CASE,
        )
        val AT_TIME = Regex(
            "\\bat\\s+$TIME_TOKEN(?!\\w)",
            RegexOption.IGNORE_CASE,
        )
        val RELATIVE_DAY_TIME = Regex(
            "\\b(tomorrow|today)\\s+at\\s+$TIME_TOKEN(?!\\w)",
            RegexOption.IGNORE_CASE,
        )
        val TIME_THEN_DAY = Regex(
            "\\bat\\s+$TIME_TOKEN\\s+(tomorrow|today)\\b",
            RegexOption.IGNORE_CASE,
        )
        val IN_DURATION = Regex(
            "\\bin\\s+((?:\\d+\\s*(?:hours?|hrs?|hr|h|minutes?|mins?|min|m|seconds?|secs?|sec|s)\\b(?:\\s*(?:and\\s+)?)?)+)",
            RegexOption.IGNORE_CASE,
        )
        val RELATIVE_DAY_ONLY = Regex(
            "\\b(tomorrow|today)\\b",
            RegexOption.IGNORE_CASE,
        )
        val BARE_TIME = Regex(
            "\\bat\\s+$TIME_TOKEN(?!\\w)",
            RegexOption.IGNORE_CASE,
        )
        val AMBIGUOUS_DATE = Regex(
            "\\b(?:(?:next|this|coming|on)\\s+(?:monday|tuesday|wednesday|thursday|friday|saturday|sunday|weekend|week|month)|(?:monday|tuesday|wednesday|thursday|friday|saturday|sunday))\\b",
            RegexOption.IGNORE_CASE,
        )
        val LABEL_SUFFIX = Regex(
            "\\s+(?:called|named|labeled|labelled|with\\s+label)\\s+(.+)$",
            RegexOption.IGNORE_CASE,
        )
    }
}
