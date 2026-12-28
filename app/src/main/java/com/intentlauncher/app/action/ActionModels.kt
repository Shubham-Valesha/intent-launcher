package com.intentlauncher.app.action

import com.intentlauncher.app.calculator.CalculationProblem
import com.intentlauncher.app.calculator.CopyStep
import com.intentlauncher.app.intent.LauncherIntent
import com.intentlauncher.app.intent.MessageDraft

/** Stable identifiers for every executable capability. */
enum class ActionId {
    OPEN_APPLICATION,
    WEB_SEARCH,
    CALCULATE,
    SET_TIMER,
    SET_ALARM,
    OPEN_NAVIGATION,
    COMPOSE_MESSAGE,
    CREATE_NOTE,
    CREATE_REMINDER,
}

/** How certain the interpreter is about the classified action. */
enum class ActionConfidence {
    HIGH,
    MEDIUM,
    LOW,
}

/** Whether destinations/parameters are resolved before the handler runs. */
enum class ResolutionState {
    RESOLVED,
    UNRESOLVED,
}

/** Policy enforced by the registry before a handler may execute. */
enum class ExecutionPolicy {
    AUTOMATIC,
    HAND_OFF,
    REQUIRES_CONFIRMATION,
}

/** Validated, typed parameters for a single action. */
sealed interface ActionParameters {
    data class OpenApplication(val appQuery: String) : ActionParameters
    data class WebSearch(val query: String) : ActionParameters
    data class Calculate(
        val problem: CalculationProblem,
        val copyStep: CopyStep? = null,
    ) : ActionParameters
    data class SetTimer(
        val durationSeconds: Int,
        val label: String? = null,
    ) : ActionParameters

    data class SetAlarm(
        val hour: Int,
        val minute: Int,
        val label: String? = null,
    ) : ActionParameters

    data class OpenNavigation(
        val destination: String,
        val preferGoogleMaps: Boolean = false,
    ) : ActionParameters

    data class ComposeMessage(
        val request: LauncherIntent.ComposeMessage,
        val draft: MessageDraft? = null,
    ) : ActionParameters

    data class CreateNote(
        val title: String? = null,
        val body: String? = null,
    ) : ActionParameters

    data class CreateReminder(
        val title: String,
        val text: String? = null,
        val timeMillis: Long? = null,
        val timeLabel: String? = null,
    ) : ActionParameters
}

/**
 * A validated, explainable plan. Only [ActionRegistry] receives this type, so an
 * unclear or unvalidated parse can never call a handler directly.
 */
data class ActionPlan(
    val actionId: ActionId,
    val parameters: ActionParameters,
    val confidence: ActionConfidence,
    val resolution: ResolutionState,
    val policy: ExecutionPolicy,
)

enum class PlanRejectionKind {
    UNKNOWN,
    INVALID,
    NOT_SUPPORTED,
}

sealed interface ActionPlanResult {
    data class Planned(val plan: ActionPlan) : ActionPlanResult
    data class Rejected(
        val kind: PlanRejectionKind,
        val message: String?,
    ) : ActionPlanResult
}
