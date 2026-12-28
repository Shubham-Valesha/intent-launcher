package com.intentlauncher.app.execution

import com.intentlauncher.app.action.ActionId
import com.intentlauncher.app.action.ActionParameters
import com.intentlauncher.app.action.ActionPlan
import com.intentlauncher.app.action.ActionPlanResult
import com.intentlauncher.app.action.ActionPlanner
import com.intentlauncher.app.action.ActionRegistry
import com.intentlauncher.app.action.CalculatorHandler
import com.intentlauncher.app.action.OpenApplicationHandler
import com.intentlauncher.app.action.PlanRejectionKind
import com.intentlauncher.app.action.WebSearchHandler
import com.intentlauncher.app.action.handlers.ComposeMessageHandler
import com.intentlauncher.app.action.handlers.CreateNoteHandler
import com.intentlauncher.app.action.handlers.CreateReminderHandler
import com.intentlauncher.app.action.handlers.OpenNavigationHandler
import com.intentlauncher.app.action.handlers.SetAlarmHandler
import com.intentlauncher.app.action.handlers.SetTimerHandler
import com.intentlauncher.app.apps.AppCatalog
import com.intentlauncher.app.apps.InstalledApp
import com.intentlauncher.app.intent.LauncherIntent
import java.time.Clock

/**
 * Platform side effects, isolated behind an interface so the action engine
 * stays pure Kotlin and can be tested without a device.
 */
interface ActionLauncher {
    fun launchApp(app: InstalledApp): Boolean
    fun openUrl(url: String): Boolean
    fun findOnPlayStore(query: String): Boolean
    fun openCamera(): Boolean
}

/**
 * Entry point for interpreting intents into validated action plans and running
 * them through the [ActionRegistry].
 *
 * Parsing, planning/validation, app resolution, and execution each live in
 * separate components; this class only coordinates those boundaries.
 */
class ActionExecutor(
    catalog: AppCatalog,
    private val launcher: ActionLauncher,
    private val platformDispatcher: PlatformDispatcher = UnavailablePlatformDispatcher,
    private val clock: Clock = Clock.systemDefaultZone(),
    private val planner: ActionPlanner = ActionPlanner(
        clock = clock,
        capabilities = platformDispatcher.capabilities,
    ),
) {

    private val openApplicationHandler = OpenApplicationHandler(catalog, launcher)
    private val registry = ActionRegistry(
        listOf(
            openApplicationHandler,
            WebSearchHandler(launcher),
            CalculatorHandler(),
            SetTimerHandler(platformDispatcher),
            SetAlarmHandler(platformDispatcher),
            OpenNavigationHandler(platformDispatcher),
            ComposeMessageHandler(platformDispatcher),
            CreateNoteHandler(platformDispatcher),
            CreateReminderHandler(platformDispatcher),
        ),
    )

    fun execute(intent: LauncherIntent): ExecutionResult =
        when (val planned = planner.plan(intent)) {
            is ActionPlanResult.Planned -> registry.execute(planned.plan)

            is ActionPlanResult.Rejected -> when (planned.kind) {
                PlanRejectionKind.UNKNOWN -> ExecutionResult.UnknownIntention
                PlanRejectionKind.INVALID -> ExecutionResult.Failed(
                    planned.message ?: "That request couldn't be completed.",
                )

                PlanRejectionKind.NOT_SUPPORTED -> {
                    val message = planned.message ?: "That action isn't supported yet."
                    when (intent) {
                        is LauncherIntent.CreateNote -> ExecutionResult.NotSupported(
                            message = message,
                            offerSearch = true,
                            searchQuery = "notes app",
                        )

                        is LauncherIntent.CreateReminder -> ExecutionResult.NotSupported(
                            message = message,
                            offerSearch = true,
                            searchQuery = "reminders app",
                        )

                        else -> ExecutionResult.NotSupported(message)
                    }
                }
            }
        }

    /**
     * Runs a plan the user explicitly confirmed (notes and reminders).
     *
     * A reminder preview carries the timestamp resolved when it was created.
     * If that time has passed by the time the user confirms, nothing is
     * dispatched: the user is asked to choose a new time while the original
     * reminder text stays in the input field.
     */
    fun executeConfirmed(plan: ActionPlan): ExecutionResult {
        if (plan.actionId == ActionId.CREATE_REMINDER) {
            val params = plan.parameters as? ActionParameters.CreateReminder
            val timeMillis = params?.timeMillis
            if (timeMillis != null && timeMillis <= clock.millis()) {
                return ExecutionResult.Failed(
                    message = "That reminder time has passed. Nothing was sent. " +
                        "Choose a new time; your reminder text is still in the input field.",
                )
            }
        }
        return registry.executeConfirmed(plan)
    }

    /** Used by suggestion/shortcut taps that already picked a concrete app. */
    fun launchInstalledApp(app: InstalledApp): ExecutionResult =
        openApplicationHandler.launch(app)

    fun searchWeb(query: String): ExecutionResult {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return ExecutionResult.UnknownIntention
        return execute(LauncherIntent.WebSearch(trimmed))
    }

    /**
     * Opens the store listing for an app that isn't installed: Play Store app
     * first, web listing as fallback. Not remembered as a destination.
     */
    fun searchPlayStore(query: String): ExecutionResult {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return ExecutionResult.UnknownIntention

        return if (launcher.findOnPlayStore(trimmed)) {
            ExecutionResult.Success("Looking for \"$trimmed\" on the Play Store")
        } else {
            ExecutionResult.Failed("Couldn't open the Play Store.")
        }
    }

    companion object {
        const val WEB_SEARCH_ID = ActionDestinations.WEB_SEARCH_ID
        const val WEB_SEARCH_LABEL = ActionDestinations.WEB_SEARCH_LABEL
        const val CAMERA_ID = ActionDestinations.CAMERA_ID
        const val CAMERA_LABEL = ActionDestinations.CAMERA_LABEL

        /** Kept for callers that inspect supported actions without executing. */
        fun defaultActionIds(): Set<ActionId> = setOf(
            ActionId.OPEN_APPLICATION,
            ActionId.WEB_SEARCH,
            ActionId.CALCULATE,
            ActionId.SET_TIMER,
            ActionId.SET_ALARM,
            ActionId.OPEN_NAVIGATION,
            ActionId.CREATE_NOTE,
            ActionId.CREATE_REMINDER,
            ActionId.COMPOSE_MESSAGE,
        )
    }
}
