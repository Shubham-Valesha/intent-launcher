package com.intentlauncher.app.action.handlers

import com.intentlauncher.app.action.*
import com.intentlauncher.app.execution.*

class ComposeMessageHandler(private val dispatcher: PlatformDispatcher) : ActionHandler {
    override val actionId = ActionId.COMPOSE_MESSAGE

    override fun execute(plan: ActionPlan): ExecutionResult {
        val params = plan.parameters as? ActionParameters.ComposeMessage
        val draft = params?.draft
        if (draft == null || !draft.valid || plan.resolution != ResolutionState.RESOLVED ||
            plan.policy != ExecutionPolicy.REQUIRES_CONFIRMATION ||
            (params.request.app != null && params.request.app != draft.app)) {
            return ExecutionResult.Failed("Choose a recipient and review the message first.")
        }
        val app = draft.app.label
        return when (dispatcher.dispatch(PlatformRequest.ComposeMessage(draft))) {
            HandoffOutcome.Dispatched -> ExecutionResult.HandedOff("Opened $app. Check the chat and tap Send there.")
            is HandoffOutcome.NoHandler -> ExecutionResult.Failed("$app is unavailable. Nothing was sent.")
            else -> ExecutionResult.Failed("Couldn’t open $app. Nothing was sent.")
        }
    }
}
