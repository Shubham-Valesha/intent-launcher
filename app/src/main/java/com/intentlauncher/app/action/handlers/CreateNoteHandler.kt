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
 * Hands a user-confirmed note preview to the system share chooser via
 * ACTION_SEND text/plain (EXTRA_SUBJECT title, EXTRA_TEXT body). This is the
 * path verified to prefill Google Keep's share receiver; the user still picks
 * the receiving app and saves the note there.
 */
class CreateNoteHandler(
    private val dispatcher: PlatformDispatcher,
) : ActionHandler {

    override val actionId: ActionId = ActionId.CREATE_NOTE

    override fun execute(plan: ActionPlan): ExecutionResult {
        val params = plan.parameters as? ActionParameters.CreateNote
            ?: return ExecutionResult.Failed("Tell me what to write in the note.")
        val title = params.title?.trim()?.takeIf { it.isNotEmpty() }
        val body = params.body?.trim()?.takeIf { it.isNotEmpty() }
        if (title == null && body == null) {
            return ExecutionResult.Failed("Tell me what to write in the note.")
        }

        val outcome = dispatcher.dispatch(
            PlatformRequest.CreateNote(title = title, body = body),
        )
        return when (outcome) {
            HandoffOutcome.Dispatched -> ExecutionResult.HandedOff(
                "Opened share options for your note. Pick an app and save it there to finish.",
            )

            is HandoffOutcome.Unsupported -> ExecutionResult.NotSupported(
                outcome.message,
                offerSearch = true,
                searchQuery = "notes app",
            )

            is HandoffOutcome.NoHandler -> ExecutionResult.Failed(
                message = "No app is available to share this note. Nothing was saved.",
                offerSearch = true,
                searchQuery = "notes app",
            )

            is HandoffOutcome.SecurityDenied -> ExecutionResult.Failed(
                "Android didn't allow opening a share option for this note. Nothing was saved.",
            )

            is HandoffOutcome.Failed -> ExecutionResult.Failed(
                "Couldn't open a share option for this note. Nothing was saved.",
            )
        }
    }
}
