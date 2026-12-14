package com.intentlauncher.app.execution

import com.intentlauncher.app.apps.AppCatalog
import com.intentlauncher.app.apps.AppResolution
import com.intentlauncher.app.apps.InstalledApp
import com.intentlauncher.app.intent.IntentParser
import com.intentlauncher.app.intent.LauncherIntent
import com.intentlauncher.app.intent.TextNormalizer

/**
 * Platform side effects, isolated behind an interface so [ActionExecutor] stays
 * pure Kotlin and can be tested without a device.
 */
interface ActionLauncher {
    fun launchApp(app: InstalledApp): Boolean
    fun openUrl(url: String): Boolean
    fun findOnPlayStore(query: String): Boolean
    fun openCamera(): Boolean
}

/**
 * Turns a validated [LauncherIntent] into an action and a typed result.
 *
 * Responsibilities kept separate from parsing (IntentParser), resolution
 * (AppResolver) and validation (ActionValidator).
 */
class ActionExecutor(
    private val catalog: AppCatalog,
    private val launcher: ActionLauncher,
    private val validator: ActionValidator = ActionValidator(),
) {

    fun execute(intent: LauncherIntent): ExecutionResult =
        when (val validation = validator.validate(intent)) {
            is ActionValidator.Result.Invalid ->
                if (validation.reason == null) {
                    ExecutionResult.UnknownIntention
                } else {
                    ExecutionResult.Failed(validation.reason)
                }

            is ActionValidator.Result.Valid -> when (val validated = validation.intent) {
                is LauncherIntent.OpenApplication -> openApplication(validated.appQuery)
                is LauncherIntent.WebSearch -> searchWeb(validated.query)
                LauncherIntent.Unknown -> ExecutionResult.UnknownIntention
            }
        }

    /** Used by suggestion/shortcut taps that already picked a concrete app. */
    fun launchInstalledApp(app: InstalledApp): ExecutionResult =
        if (launcher.launchApp(app)) {
            ExecutionResult.Success(
                message = "Opening ${app.label}",
                destination = ActionDestination(ActionKind.APP, app.packageName, app.label),
            )
        } else {
            ExecutionResult.Failed("Couldn't open ${app.label}. The app may be disabled.")
        }

    fun searchWeb(query: String): ExecutionResult {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return ExecutionResult.UnknownIntention

        val url = ActionUrls.googleSearch(trimmed)
        return if (launcher.openUrl(url)) {
            ExecutionResult.Success(
                message = "Searching Google for \"$trimmed\"",
                destination = ActionDestination(ActionKind.WEB_SEARCH, WEB_SEARCH_ID, WEB_SEARCH_LABEL),
            )
        } else {
            ExecutionResult.Failed("No browser is available to search for \"$trimmed\".")
        }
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

    private fun openApplication(query: String): ExecutionResult {
        val trimmed = query.trim()

        return when (val resolution = catalog.resolve(trimmed)) {
            is AppResolution.ExactMatch -> launchInstalledApp(resolution.app)
            is AppResolution.SingleMatch -> launchInstalledApp(resolution.app)
            is AppResolution.Ambiguous ->
                ExecutionResult.NeedsUserSelection(trimmed, resolution.candidates)

            is AppResolution.NotFound -> {
                // Camera is often launchable through the system intent even when it
                // isn't exposed as a normal launcher activity.
                if (isCameraQuery(trimmed) && launcher.openCamera()) {
                    ExecutionResult.Success(
                        message = "Opening camera",
                        destination = ActionDestination(ActionKind.CAMERA, CAMERA_ID, CAMERA_LABEL),
                    )
                } else {
                    ExecutionResult.NotFound(
                        query = trimmed,
                        nearbyApps = resolution.nearby,
                        offerPlayStore = !isCameraQuery(trimmed),
                    )
                }
            }
        }
    }

    private fun isCameraQuery(query: String): Boolean {
        val normalized = TextNormalizer.normalize(query)
        return normalized in CAMERA_QUERIES || normalized.contains("camera")
    }

    companion object {
        const val WEB_SEARCH_ID = "google_search"
        const val WEB_SEARCH_LABEL = "Google Search"
        const val CAMERA_ID = "system_camera"
        const val CAMERA_LABEL = "Camera"

        private val CAMERA_QUERIES = setOf(
            "camera",
            "camera app",
            "photo",
            "photos",
            "picture",
            "pictures",
            "selfie",
            TextNormalizer.normalize(IntentParser.CAMERA_TARGET),
        )
    }
}
