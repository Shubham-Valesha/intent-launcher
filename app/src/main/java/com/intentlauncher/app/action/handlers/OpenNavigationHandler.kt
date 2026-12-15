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
 * Opens a maps search for the destination text. It never fabricates
 * coordinates and never claims navigation has started: the receiving maps app
 * still shows its own search/route UI.
 */
class OpenNavigationHandler(
    private val dispatcher: PlatformDispatcher,
) : ActionHandler {

    override val actionId: ActionId = ActionId.OPEN_NAVIGATION

    override fun execute(plan: ActionPlan): ExecutionResult {
        val params = plan.parameters as? ActionParameters.OpenNavigation
            ?: return ExecutionResult.Failed("Tell me where to navigate.")
        val destination = params.destination.trim()
        if (destination.isEmpty() || destination.none { it.isLetterOrDigit() }) {
            return ExecutionResult.Failed("Tell me a valid place to look up.")
        }

        val outcome = dispatcher.dispatch(
            PlatformRequest.OpenNavigation(
                destination = destination,
                preferGoogleMaps = params.preferGoogleMaps,
            ),
        )
        return when (outcome) {
            HandoffOutcome.Dispatched -> ExecutionResult.HandedOff(
                "Opening $destination in Maps.",
            )

            is HandoffOutcome.Unsupported -> ExecutionResult.NotSupported(outcome.message)
            is HandoffOutcome.NoHandler -> ExecutionResult.Failed(
                message = "No maps app is available to look up \"$destination\".",
                offerSearch = true,
                searchQuery = destination,
            )

            is HandoffOutcome.SecurityDenied -> ExecutionResult.Failed(
                "Android didn't allow opening a maps app.",
            )

            is HandoffOutcome.Failed -> ExecutionResult.Failed(
                "Couldn't open a maps app for \"$destination\".",
            )
        }
    }
}
