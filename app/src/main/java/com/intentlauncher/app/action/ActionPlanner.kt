package com.intentlauncher.app.action

import com.intentlauncher.app.calculator.CalculationPreparation
import com.intentlauncher.app.calculator.CalculatorEngine
import com.intentlauncher.app.calculator.CalculatorErrorKind
import com.intentlauncher.app.execution.ActionValidator
import com.intentlauncher.app.execution.PlatformCapabilities
import com.intentlauncher.app.intent.DurationParseResult
import com.intentlauncher.app.intent.DurationParser
import com.intentlauncher.app.intent.LauncherIntent
import com.intentlauncher.app.intent.ReminderTime
import com.intentlauncher.app.intent.TimeOfDayParseResult
import com.intentlauncher.app.intent.TimeOfDayParser
import java.time.Clock
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/**
 * Turns an interpreted [LauncherIntent] into a validated [ActionPlan].
 *
 * Interpretation, parameter validation, destination resolution, and execution
 * stay separate: the planner never touches Android APIs or a handler directly.
 */
class ActionPlanner(
    private val validator: ActionValidator = ActionValidator(),
    private val calculator: CalculatorEngine = CalculatorEngine,
    private val clock: Clock = Clock.systemDefaultZone(),
    private val zoneId: ZoneId = clock.zone,
    private val capabilities: PlatformCapabilities = PlatformCapabilities(),
) {

    fun plan(intent: LauncherIntent): ActionPlanResult {
        val validated = when (val validation = validator.validate(intent)) {
            is ActionValidator.Result.Invalid -> return ActionPlanResult.Rejected(
                kind = if (validation.reason == null) {
                    PlanRejectionKind.UNKNOWN
                } else {
                    PlanRejectionKind.INVALID
                },
                message = validation.reason,
            )

            is ActionValidator.Result.Valid -> validation.intent
        }

        return when (validated) {
            is LauncherIntent.OpenApplication -> ActionPlanResult.Planned(
                ActionPlan(
                    actionId = ActionId.OPEN_APPLICATION,
                    parameters = ActionParameters.OpenApplication(validated.appQuery.trim()),
                    confidence = ActionConfidence.HIGH,
                    resolution = ResolutionState.UNRESOLVED,
                    policy = ExecutionPolicy.HAND_OFF,
                ),
            )

            is LauncherIntent.WebSearch -> ActionPlanResult.Planned(
                ActionPlan(
                    actionId = ActionId.WEB_SEARCH,
                    parameters = ActionParameters.WebSearch(validated.query.trim()),
                    confidence = ActionConfidence.HIGH,
                    resolution = ResolutionState.RESOLVED,
                    policy = ExecutionPolicy.HAND_OFF,
                ),
            )

            is LauncherIntent.ComposeMessage -> ActionPlanResult.Planned(
                ActionPlan(
                    actionId = ActionId.COMPOSE_MESSAGE,
                    parameters = ActionParameters.ComposeMessage(validated),
                    confidence = ActionConfidence.HIGH,
                    resolution = ResolutionState.UNRESOLVED,
                    policy = ExecutionPolicy.REQUIRES_CONFIRMATION,
                ),
            )

            is LauncherIntent.Calculate -> when (val prepared = calculator.prepare(validated.request)) {
                is CalculationPreparation.Ready -> ActionPlanResult.Planned(
                    ActionPlan(
                        actionId = ActionId.CALCULATE,
                        parameters = ActionParameters.Calculate(prepared.problem, validated.copyStep),
                        confidence = ActionConfidence.HIGH,
                        resolution = ResolutionState.RESOLVED,
                        policy = ExecutionPolicy.AUTOMATIC,
                    ),
                )

                is CalculationPreparation.Rejected -> ActionPlanResult.Rejected(
                    kind = if (prepared.kind == CalculatorErrorKind.UNSUPPORTED) {
                        PlanRejectionKind.NOT_SUPPORTED
                    } else {
                        PlanRejectionKind.INVALID
                    },
                    message = prepared.message,
                )
            }

            is LauncherIntent.SetTimer -> when (val duration = DurationParser.parseTimer(validated.durationText)) {
                is DurationParseResult.Valid -> ActionPlanResult.Planned(
                    ActionPlan(
                        actionId = ActionId.SET_TIMER,
                        parameters = ActionParameters.SetTimer(
                            durationSeconds = duration.totalSeconds,
                            label = validated.label?.trim()?.takeIf { it.isNotEmpty() },
                        ),
                        confidence = ActionConfidence.HIGH,
                        resolution = ResolutionState.RESOLVED,
                        policy = ExecutionPolicy.HAND_OFF,
                    ),
                )

                is DurationParseResult.Invalid -> ActionPlanResult.Rejected(
                    kind = PlanRejectionKind.INVALID,
                    message = duration.message,
                )
            }

            is LauncherIntent.SetAlarm -> when (val time = TimeOfDayParser.parse(validated.timeText)) {
                is TimeOfDayParseResult.Valid -> ActionPlanResult.Planned(
                    ActionPlan(
                        actionId = ActionId.SET_ALARM,
                        parameters = ActionParameters.SetAlarm(
                            hour = time.hour24,
                            minute = time.minute,
                            label = validated.label?.trim()?.takeIf { it.isNotEmpty() },
                        ),
                        confidence = ActionConfidence.HIGH,
                        resolution = ResolutionState.RESOLVED,
                        policy = ExecutionPolicy.HAND_OFF,
                    ),
                )

                is TimeOfDayParseResult.Invalid -> ActionPlanResult.Rejected(
                    kind = PlanRejectionKind.INVALID,
                    message = time.message,
                )
            }

            is LauncherIntent.OpenNavigation -> ActionPlanResult.Planned(
                ActionPlan(
                    actionId = ActionId.OPEN_NAVIGATION,
                    parameters = ActionParameters.OpenNavigation(
                        destination = validated.destination.trim(),
                        preferGoogleMaps = validated.preferGoogleMaps,
                    ),
                    confidence = ActionConfidence.HIGH,
                    resolution = ResolutionState.RESOLVED,
                    policy = ExecutionPolicy.HAND_OFF,
                ),
            )

            is LauncherIntent.CreateNote -> ActionPlanResult.Planned(
                ActionPlan(
                    actionId = ActionId.CREATE_NOTE,
                    parameters = ActionParameters.CreateNote(
                        title = validated.title?.trim()?.takeIf { it.isNotEmpty() },
                        body = validated.body?.trim()?.takeIf { it.isNotEmpty() },
                    ),
                    confidence = ActionConfidence.HIGH,
                    resolution = ResolutionState.RESOLVED,
                    policy = ExecutionPolicy.REQUIRES_CONFIRMATION,
                ),
            )

            is LauncherIntent.CreateReminder -> planReminder(validated)

            LauncherIntent.Unknown -> ActionPlanResult.Rejected(
                kind = PlanRejectionKind.UNKNOWN,
                message = null,
            )
        }
    }

    private fun planReminder(intent: LauncherIntent.CreateReminder): ActionPlanResult {
        if (capabilities.apiLevel < PlatformCapabilities.REMINDER_MIN_API) {
            return ActionPlanResult.Rejected(
                kind = PlanRejectionKind.NOT_SUPPORTED,
                message = "Reminders require Android 11 (API 30) or newer. " +
                    "Your reminder wasn't sent anywhere. You can use your reminders app instead.",
            )
        }
        val title = intent.title.trim()
        val resolvedTime: ReminderTime.Resolved? = when (val time = intent.time) {
            is ReminderTime.Invalid -> return ActionPlanResult.Rejected(
                kind = PlanRejectionKind.INVALID,
                message = time.reason,
            )

            ReminderTime.None -> null

            is ReminderTime.Resolved -> time

            is ReminderTime.AfterSeconds -> {
                if (time.seconds <= 0L) {
                    return ActionPlanResult.Rejected(
                        kind = PlanRejectionKind.INVALID,
                        message = "Duration must be greater than zero.",
                    )
                }
                if (time.seconds > DurationParser.MAX_REMINDER_SECONDS) {
                    return ActionPlanResult.Rejected(
                        kind = PlanRejectionKind.INVALID,
                        message = "Reminders can be at most 365 days ahead.",
                    )
                }
                val now = clock.millis()
                val millis = now + time.seconds * 1_000L
                ReminderTime.Resolved(
                    timeMillis = millis,
                    label = "In ${DurationParser.describe(time.seconds.toInt())}",
                )
            }

            is ReminderTime.At -> {
                if (time.dayOffset !in 0..1 || time.hour !in 0..23 || time.minute !in 0..59) {
                    return ActionPlanResult.Rejected(
                        kind = PlanRejectionKind.INVALID,
                        message = "That time isn't valid. Use a time like 7 AM or 6:30 PM.",
                    )
                }
                val now = clock.millis()
                val zone = zoneId
                val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
                val target = today.plusDays(time.dayOffset.toLong())
                    .atTime(time.hour, time.minute)
                    .atZone(zone)
                val millis = target.toInstant().toEpochMilli()
                if (millis <= now) {
                    return ActionPlanResult.Rejected(
                        kind = PlanRejectionKind.INVALID,
                        message = "That time has already passed today. Try tomorrow at " +
                            TimeOfDayParser.format12(time.hour, time.minute) + ".",
                    )
                }
                val dayWord = if (time.dayOffset == 0) "Today" else "Tomorrow"
                ReminderTime.Resolved(
                    timeMillis = millis,
                    label = "$dayWord at ${TimeOfDayParser.format12(time.hour, time.minute)}",
                )
            }

            is ReminderTime.OnDate -> when (
                val resolution = resolveCalendarDate(time, clock.millis(), zoneId)
            ) {
                is DateResolution.Rejected -> return ActionPlanResult.Rejected(
                    kind = PlanRejectionKind.INVALID,
                    message = resolution.message,
                )
                is DateResolution.Resolved -> resolution.resolved
            }
        }

        return ActionPlanResult.Planned(
            ActionPlan(
                actionId = ActionId.CREATE_REMINDER,
                parameters = ActionParameters.CreateReminder(
                    title = title,
                    text = null,
                    timeMillis = resolvedTime?.timeMillis,
                    timeLabel = resolvedTime?.label,
                ),
                confidence = ActionConfidence.HIGH,
                resolution = ResolutionState.RESOLVED,
                policy = ExecutionPolicy.REQUIRES_CONFIRMATION,
            ),
        )
    }

    private sealed interface DateResolution {
        data class Resolved(val resolved: ReminderTime.Resolved) : DateResolution
        data class Rejected(val message: String) : DateResolution
    }

    private fun resolveCalendarDate(
        time: ReminderTime.OnDate,
        now: Long,
        zone: ZoneId,
    ): DateResolution {
        if (time.hour !in 0..23 || time.minute !in 0..59) {
            return DateResolution.Rejected(
                "That time isn't valid. Use a time like 7 AM or 6:30 PM.",
            )
        }
        if (time.month !in 1..12 || time.day !in 1..31) {
            return DateResolution.Rejected(
                "That date isn't valid. Use a day and month like 25 December or 25/12.",
            )
        }

        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val requestedYear = time.year
        val initialYear = requestedYear ?: today.year
        val initialDate = try {
            LocalDate.of(initialYear, time.month, time.day)
        } catch (e: DateTimeException) {
            val hint = if (time.month == 2 && time.day == 29) {
                if (requestedYear == null) {
                    "Include a year, for example 29 February 2028."
                } else {
                    "${time.year} isn't a leap year."
                }
            } else {
                "Check the day and month."
            }
            return DateResolution.Rejected("That date isn't valid. $hint")
        }

        val initialMillis = initialDate
            .atTime(time.hour, time.minute)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()

        fun resolved(date: LocalDate, millis: Long): DateResolution =
            DateResolution.Resolved(
                ReminderTime.Resolved(millis, formatDateLabel(date, time.hour, time.minute)),
            )

        if (requestedYear != null) {
            if (initialMillis <= now) {
                return DateResolution.Rejected(
                    "That date and time has already passed. Choose a future date and time.",
                )
            }
            return resolved(initialDate, initialMillis)
        }

        if (initialMillis > now) {
            return resolved(initialDate, initialMillis)
        }

        if (initialDate == today) {
            return DateResolution.Rejected(
                "That time has already passed today. Choose a later time or another date.",
            )
        }

        // A yearless date that already passed this year means its next
        // occurrence, which also handles month/year rollover (e.g. 2 January).
        val nextYearDate = try {
            LocalDate.of(initialYear + 1, time.month, time.day)
        } catch (e: DateTimeException) {
            return DateResolution.Rejected(
                "That date has already passed this year. Choose a future date.",
            )
        }
        val nextMillis = nextYearDate
            .atTime(time.hour, time.minute)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()
        if (nextMillis <= now) {
            return DateResolution.Rejected(
                "That date has already passed. Choose a future date and time.",
            )
        }
        return resolved(nextYearDate, nextMillis)
    }

    private fun formatDateLabel(date: LocalDate, hour: Int, minute: Int): String {
        val month = date.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
        return "${date.dayOfMonth} $month ${date.year} at " +
            TimeOfDayParser.format12(hour, minute)
    }
}
