package com.intentlauncher.app.action

import com.intentlauncher.app.calculator.CalculationPreparation
import com.intentlauncher.app.calculator.CalculatorEngine
import com.intentlauncher.app.calculator.CalculatorErrorKind
import com.intentlauncher.app.execution.ActionValidator
import com.intentlauncher.app.intent.LauncherIntent

/**
 * Turns an interpreted [LauncherIntent] into a validated [ActionPlan].
 *
 * Interpretation, parameter validation, destination resolution, and execution
 * stay separate: the planner never touches Android APIs or a handler directly.
 */
class ActionPlanner(
    private val validator: ActionValidator = ActionValidator(),
    private val calculator: CalculatorEngine = CalculatorEngine,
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

            is LauncherIntent.Calculate -> when (val prepared = calculator.prepare(validated.request)) {
                is CalculationPreparation.Ready -> ActionPlanResult.Planned(
                    ActionPlan(
                        actionId = ActionId.CALCULATE,
                        parameters = ActionParameters.Calculate(prepared.problem),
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

            LauncherIntent.Unknown -> ActionPlanResult.Rejected(
                kind = PlanRejectionKind.UNKNOWN,
                message = null,
            )
        }
    }
}
