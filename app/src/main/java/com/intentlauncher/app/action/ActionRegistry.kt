package com.intentlauncher.app.action

import com.intentlauncher.app.execution.ExecutionResult

/**
 * Maps supported [ActionId]s to independent handlers and enforces execution
 * policy before any platform side effect can happen.
 */
class ActionRegistry(handlers: List<ActionHandler>) {

    private val handlersById: Map<ActionId, ActionHandler> =
        handlers.associateBy { it.actionId }

    fun supports(actionId: ActionId): Boolean = actionId in handlersById

    fun execute(plan: ActionPlan): ExecutionResult {
        if (plan.policy == ExecutionPolicy.REQUIRES_CONFIRMATION) {
            return ExecutionResult.NeedsConfirmation(
                message = "This action needs your confirmation before it can run.",
                plan = plan,
            )
        }

        val handler = handlersById[plan.actionId]
            ?: return ExecutionResult.NotSupported("That action isn't supported yet.")
        return handler.execute(plan)
    }

    /**
     * Runs a plan after the user explicitly confirmed it in the UI. Still
     * requires a registered handler and typed parameters, but skips the
     * confirmation gate.
     */
    fun executeConfirmed(plan: ActionPlan): ExecutionResult {
        val handler = handlersById[plan.actionId]
            ?: return ExecutionResult.NotSupported("That action isn't supported yet.")
        return handler.execute(plan)
    }
}
