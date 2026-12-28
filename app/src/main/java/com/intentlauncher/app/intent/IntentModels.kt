package com.intentlauncher.app.intent

import com.intentlauncher.app.calculator.CopyStep
import com.intentlauncher.app.calculator.CalculationRequest

/** Intention categories supported by the deterministic interpreter. */
enum class IntentType {
    OPEN_APPLICATION,
    WEB_SEARCH,
    CALCULATE,
    SET_TIMER,
    SET_ALARM,
    OPEN_NAVIGATION,
    COMPOSE_MESSAGE,
    CREATE_NOTE,
    CREATE_REMINDER,
    UNKNOWN,
}

/** Optional time attached to a reminder request. */
sealed interface ReminderTime {
    data object None : ReminderTime
    data class AfterSeconds(val seconds: Long) : ReminderTime
    data class At(val dayOffset: Int, val hour: Int, val minute: Int) : ReminderTime

    /**
     * An explicit calendar date. [year] is null when the user omitted it; the
     * planner resolves that to the upcoming occurrence and shows the full date
     * in the preview before confirmation.
     */
    data class OnDate(
        val year: Int?,
        val month: Int,
        val day: Int,
        val hour: Int,
        val minute: Int,
    ) : ReminderTime

    data class Invalid(val reason: String) : ReminderTime

    /** Planner-computed epoch millis plus the display copy shown for confirmation. */
    data class Resolved(val timeMillis: Long, val label: String) : ReminderTime
}

/**
 * Result of parsing a natural-language intention.
 * Pure Kotlin: no Android types leak into the intent engine.
 */
sealed interface LauncherIntent {
    val type: IntentType

    data class ComposeMessage(
        val recipient: String,
        val app: Messenger? = null,
        val body: String = "",
    ) : LauncherIntent {
        override val type get() = IntentType.COMPOSE_MESSAGE
    }

    /** "Open WhatsApp" / "Launch YouTube" -> the raw target ("WhatsApp", "YouTube"). */
    data class OpenApplication(val appQuery: String) : LauncherIntent {
        override val type: IntentType get() = IntentType.OPEN_APPLICATION
    }

    /** "Search for AI news" -> the extracted query ("AI news"). */
    data class WebSearch(val query: String) : LauncherIntent {
        override val type: IntentType get() = IntentType.WEB_SEARCH
    }

    /**
     * "What is 18% of 5000?" -> typed calculation parameters extracted locally,
     * not yet validated or evaluated.
     */
    data class Calculate(
        val request: CalculationRequest,
        val copyStep: CopyStep? = null,
    ) : LauncherIntent {
        override val type: IntentType get() = IntentType.CALCULATE
    }

    /** "Set a timer for 15 minutes." -> raw duration text validated by the planner. */
    data class SetTimer(
        val durationText: String,
        val label: String? = null,
    ) : LauncherIntent {
        override val type: IntentType get() = IntentType.SET_TIMER
    }

    /** "Set an alarm for 7 AM." -> raw time text validated by the planner. */
    data class SetAlarm(
        val timeText: String,
        val label: String? = null,
    ) : LauncherIntent {
        override val type: IntentType get() = IntentType.SET_ALARM
    }

    /** "Navigate to Surat railway station." -> destination text, never coordinates. */
    data class OpenNavigation(
        val destination: String,
        val preferGoogleMaps: Boolean = false,
    ) : LauncherIntent {
        override val type: IntentType get() = IntentType.OPEN_NAVIGATION
    }

    /** "Save a note: Buy groceries." -> user-requested note fields. */
    data class CreateNote(
        val title: String? = null,
        val body: String? = null,
    ) : LauncherIntent {
        override val type: IntentType get() = IntentType.CREATE_NOTE
    }

    /** "Remind me to call Dad." -> reminder text plus optional parsed time. */
    data class CreateReminder(
        val title: String,
        val time: ReminderTime = ReminderTime.None,
    ) : LauncherIntent {
        override val type: IntentType get() = IntentType.CREATE_REMINDER
    }

    data object Unknown : LauncherIntent {
        override val type: IntentType get() = IntentType.UNKNOWN
    }
}
