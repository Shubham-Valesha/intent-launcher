package com.intentlauncher.app.action.handlers

import com.intentlauncher.app.action.ActionHandler
import com.intentlauncher.app.action.ActionId
import com.intentlauncher.app.action.ActionParameters
import com.intentlauncher.app.action.ActionPlan
import com.intentlauncher.app.execution.ExecutionResult
import com.intentlauncher.app.execution.HandoffOutcome
import com.intentlauncher.app.execution.PlatformDispatcher
import com.intentlauncher.app.execution.PlatformRequest
import com.intentlauncher.app.intent.TimeOfDayParser

/** Hands a validated alarm time to the user's clock app (never SKIP_UI). */
class SetAlarmHandler(
    private val dispatcher: PlatformDispatcher,
) : ActionHandler {

    override val actionId: ActionId = ActionId.SET_ALARM

    override fun execute(plan: ActionPlan): ExecutionResult {
        val params = plan.parameters as? ActionParameters.SetAlarm
            ?: return ExecutionResult.Failed("Tell me what time the alarm should be set for.")
        if (params.hour !in 0..23 || params.minute !in 0..59) {
            return ExecutionResult.Failed("That alarm time isn't valid.")
        }

        val label = params.label?.trim()?.takeIf { it.isNotEmpty() }
        val outcome = dispatcher.dispatch(
            PlatformRequest.SetAlarm(
                hour = params.hour,
                minute = params.minute,
                message = label,
            ),
        )
        val timeText = TimeOfDayParser.format12(params.hour, params.minute)
        return when (outcome) {
            HandoffOutcome.Dispatched -> ExecutionResult.HandedOff(
                "Opened your clock app with a $timeText alarm. Confirm it there to save it.",
            )

            is HandoffOutcome.Unsupported -> ExecutionResult.NotSupported(outcome.message)
            is HandoffOutcome.NoHandler -> ExecutionResult.Failed(
                "No clock app is available to set a $timeText alarm.",
            )

            is HandoffOutcome.SecurityDenied -> ExecutionResult.Failed(
                "Android didn't allow opening a clock app for the alarm. " +
                    "Open your clock app and set it manually.",
            )

            is HandoffOutcome.Failed -> ExecutionResult.Failed(
                "Couldn't open a clock app to set the $timeText alarm.",
            )
        }
    }
}
