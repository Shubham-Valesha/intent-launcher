package com.intentlauncher.app.action.handlers

import com.intentlauncher.app.action.ActionHandler
import com.intentlauncher.app.action.ActionId
import com.intentlauncher.app.action.ActionParameters
import com.intentlauncher.app.action.ActionPlan
import com.intentlauncher.app.execution.ExecutionResult
import com.intentlauncher.app.execution.HandoffOutcome
import com.intentlauncher.app.execution.PlatformDispatcher
import com.intentlauncher.app.execution.PlatformRequest
import com.intentlauncher.app.intent.DurationParser

/** Hands a validated timer request to the user's clock app (never SKIP_UI). */
class SetTimerHandler(
    private val dispatcher: PlatformDispatcher,
) : ActionHandler {

    override val actionId: ActionId = ActionId.SET_TIMER

    override fun execute(plan: ActionPlan): ExecutionResult {
        val params = plan.parameters as? ActionParameters.SetTimer
            ?: return ExecutionResult.Failed("Tell me how long the timer should be.")
        if (params.durationSeconds <= 0) {
            return ExecutionResult.Failed("Duration must be greater than zero.")
        }
        if (params.durationSeconds > DurationParser.MAX_TIMER_SECONDS) {
            return ExecutionResult.Failed("Timers can be at most 24 hours.")
        }

        val label = params.label?.trim()?.takeIf { it.isNotEmpty() }
        val outcome = dispatcher.dispatch(
            PlatformRequest.SetTimer(
                durationSeconds = params.durationSeconds,
                message = label,
            ),
        )
        val durationText = DurationParser.describe(params.durationSeconds)
        return when (outcome) {
            HandoffOutcome.Dispatched -> ExecutionResult.HandedOff(
                "Opened your clock app with a $durationText timer. Confirm it there to start it.",
            )

            is HandoffOutcome.Unsupported -> ExecutionResult.NotSupported(outcome.message)
            is HandoffOutcome.NoHandler -> ExecutionResult.Failed(
                "No clock app is available to set a $durationText timer.",
            )

            is HandoffOutcome.SecurityDenied -> ExecutionResult.Failed(
                "Android didn't allow opening a clock app for the timer. " +
                    "Open your clock app and set it manually.",
            )

            is HandoffOutcome.Failed -> ExecutionResult.Failed(
                "Couldn't open a clock app to set the $durationText timer.",
            )
        }
    }
}
