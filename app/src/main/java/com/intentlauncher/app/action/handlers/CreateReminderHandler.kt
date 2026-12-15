package com.intentlauncher.app.action.handlers

import com.intentlauncher.app.action.ActionHandler
import com.intentlauncher.app.action.ActionId
import com.intentlauncher.app.action.ActionParameters
import com.intentlauncher.app.action.ActionPlan
import com.intentlauncher.app.execution.ExecutionResult
import com.intentlauncher.app.execution.HandoffOutcome
import com.intentlauncher.app.execution.PlatformDispatcher
import com.intentlauncher.app.execution.PlatformRequest

/**
 * Hands a user-confirmed reminder to a reminders app that supports
 * ACTION_CREATE_REMINDER (Android 11 / API 30+). Intent Launcher has no
 * background scheduler and never claims the reminder is already scheduled.
 */
class CreateReminderHandler(
    private val dispatcher: PlatformDispatcher,
) : ActionHandler {

    override val actionId: ActionId = ActionId.CREATE_REMINDER

    override fun execute(plan: ActionPlan): ExecutionResult {
        val params = plan.parameters as? ActionParameters.CreateReminder
            ?: return ExecutionResult.Failed("Tell me what to remind you about.")
        val title = params.title.trim()
        if (title.isEmpty()) {
            return ExecutionResult.Failed("Tell me what to remind you about.")
        }

        val outcome = dispatcher.dispatch(
            PlatformRequest.CreateReminder(
                title = title,
                text = params.text?.trim()?.takeIf { it.isNotEmpty() },
                timeMillis = params.timeMillis,
            ),
        )
        return when (outcome) {
            HandoffOutcome.Dispatched -> ExecutionResult.HandedOff(
                "Opened your reminders app with the reminder. Save it there to finish.",
            )

            is HandoffOutcome.Unsupported -> ExecutionResult.NotSupported(
                outcome.message,
                offerSearch = true,
                searchQuery = "reminders app",
            )

            is HandoffOutcome.NoHandler -> ExecutionResult.Failed(
                message = "No reminders app is available to create this reminder. Nothing was scheduled.",
                offerSearch = true,
                searchQuery = "reminders app",
            )

            is HandoffOutcome.SecurityDenied -> ExecutionResult.Failed(
                "Android didn't allow opening a reminders app. Nothing was scheduled.",
            )

            is HandoffOutcome.Failed -> ExecutionResult.Failed(
                "Couldn't open a reminders app. Nothing was scheduled.",
            )
        }
    }
}
