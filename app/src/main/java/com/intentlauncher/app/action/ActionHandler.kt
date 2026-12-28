package com.intentlauncher.app.action

import com.intentlauncher.app.apps.AppCandidate
import com.intentlauncher.app.apps.AppCatalog
import com.intentlauncher.app.apps.AppResolution
import com.intentlauncher.app.apps.InstalledApp
import com.intentlauncher.app.calculator.CalculationOutcome
import com.intentlauncher.app.calculator.CalculatorEngine
import com.intentlauncher.app.calculator.CalculatorErrorKind
import com.intentlauncher.app.execution.ActionDestinations
import com.intentlauncher.app.execution.ActionDestination
import com.intentlauncher.app.execution.ActionKind
import com.intentlauncher.app.execution.ActionLauncher
import com.intentlauncher.app.execution.ActionUrls
import com.intentlauncher.app.execution.ExecutionResult
import com.intentlauncher.app.intent.IntentParser
import com.intentlauncher.app.intent.TextNormalizer

/** One bounded capability. Each action type has its own independent handler. */
interface ActionHandler {
    val actionId: ActionId
    fun execute(plan: ActionPlan): ExecutionResult
}

/**
 * Pure destination resolution for application requests. It tells the handler
 * whether an app is ready to launch, needs a choice, or should fall back to
 * the system camera, without performing any platform side effect itself.
 */
class ApplicationDestinationResolver(
    private val catalog: AppCatalog,
) {

    sealed interface Resolution {
        data class Launch(val app: InstalledApp) : Resolution
        data class Ambiguous(val query: String, val candidates: List<AppCandidate>) : Resolution
        data class CameraFallback(
            val query: String,
            val nearbyApps: List<InstalledApp>,
        ) : Resolution

        data class NotFound(
            val query: String,
            val nearbyApps: List<InstalledApp>,
        ) : Resolution
    }

    fun resolve(query: String): Resolution {
        val trimmed = query.trim()
        return when (val resolution = catalog.resolve(trimmed)) {
            is AppResolution.ExactMatch -> Resolution.Launch(resolution.app)
            is AppResolution.SingleMatch -> Resolution.Launch(resolution.app)
            is AppResolution.Ambiguous ->
                Resolution.Ambiguous(trimmed, resolution.candidates)

            is AppResolution.NotFound -> if (isCameraQuery(trimmed)) {
                // Camera is often launchable through the system intent even
                // when it isn't exposed as a normal launcher activity.
                Resolution.CameraFallback(trimmed, resolution.nearby)
            } else {
                Resolution.NotFound(trimmed, resolution.nearby)
            }
        }
    }

    private fun isCameraQuery(query: String): Boolean =
        TextNormalizer.normalize(query) in CAMERA_QUERIES

    private companion object {
        val CAMERA_QUERIES = setOf(
            "camera",
            "camera app",
            "photo",
            "picture",
            "pictures",
            "selfie",
            "photograph",
            "photographs",
            "dslr",
            TextNormalizer.normalize(IntentParser.CAMERA_TARGET),
        )
    }
}

/** Launches an installed app, or resolves an ambiguous/missing app safely. */
class OpenApplicationHandler(
    catalog: AppCatalog,
    private val launcher: ActionLauncher,
) : ActionHandler {

    private val resolver = ApplicationDestinationResolver(catalog)

    override val actionId: ActionId = ActionId.OPEN_APPLICATION

    override fun execute(plan: ActionPlan): ExecutionResult {
        val params = plan.parameters as? ActionParameters.OpenApplication
            ?: return ExecutionResult.Failed("Tell me which app to open.")
        val query = params.appQuery.trim()
        return when (val resolution = resolver.resolve(query)) {
            is ApplicationDestinationResolver.Resolution.Launch ->
                launch(resolution.app)

            is ApplicationDestinationResolver.Resolution.Ambiguous ->
                ExecutionResult.NeedsUserSelection(resolution.query, resolution.candidates)

            is ApplicationDestinationResolver.Resolution.CameraFallback ->
                if (launcher.openCamera()) {
                    ExecutionResult.Success(
                        message = "Opening camera",
                        destination = ActionDestination(
                            ActionKind.CAMERA,
                            ActionDestinations.CAMERA_ID,
                            ActionDestinations.CAMERA_LABEL,
                        ),
                    )
                } else {
                    ExecutionResult.NotFound(
                        query = resolution.query,
                        nearbyApps = resolution.nearbyApps,
                        offerPlayStore = false,
                    )
                }

            is ApplicationDestinationResolver.Resolution.NotFound ->
                ExecutionResult.NotFound(
                    query = resolution.query,
                    nearbyApps = resolution.nearbyApps,
                    offerPlayStore = true,
                )
        }
    }

    /** Used by suggestion/shortcut taps that already picked a concrete app. */
    fun launch(app: InstalledApp): ExecutionResult =
        if (launcher.launchApp(app)) {
            ExecutionResult.Success(
                message = "Opening ${app.label}",
                destination = ActionDestination(ActionKind.APP, app.packageName, app.label),
            )
        } else {
            ExecutionResult.Failed("Couldn't open ${app.label}. The app may be disabled.")
        }
}

/** Opens an encoded Google search in the system's default browser. */
class WebSearchHandler(
    private val launcher: ActionLauncher,
) : ActionHandler {

    override val actionId: ActionId = ActionId.WEB_SEARCH

    override fun execute(plan: ActionPlan): ExecutionResult {
        val params = plan.parameters as? ActionParameters.WebSearch
            ?: return ExecutionResult.Failed("Tell me what to search for.")
        val query = params.query.trim()
        if (query.isEmpty()) return ExecutionResult.UnknownIntention

        val url = ActionUrls.googleSearch(query)
        return if (launcher.openUrl(url)) {
            ExecutionResult.Success(
                message = "Searching Google for \"$query\"",
                destination = ActionDestination(
                    ActionKind.WEB_SEARCH,
                    ActionDestinations.WEB_SEARCH_ID,
                    ActionDestinations.WEB_SEARCH_LABEL,
                ),
            )
        } else {
            ExecutionResult.Failed("No browser is available to search for \"$query\".")
        }
    }
}

/** Evaluates a validated calculator problem locally and returns display data. */
class CalculatorHandler(
    private val engine: CalculatorEngine = CalculatorEngine,
) : ActionHandler {

    override val actionId: ActionId = ActionId.CALCULATE

    override fun execute(plan: ActionPlan): ExecutionResult {
        val params = plan.parameters as? ActionParameters.Calculate
            ?: return ExecutionResult.Failed("Invalid calculation request.")
        return when (val outcome = engine.evaluate(params.problem)) {
            is CalculationOutcome.Success -> ExecutionResult.Success(
                message = "Calculated ${outcome.result.expression} = ${outcome.result.headline}",
                destination = null,
                calculation = outcome.result.copy(copyStep = params.copyStep),
            )

            is CalculationOutcome.Failure -> when (outcome.kind) {
                CalculatorErrorKind.UNSUPPORTED -> ExecutionResult.NotSupported(outcome.message)
                else -> ExecutionResult.Failed(outcome.message)
            }
        }
    }
}
