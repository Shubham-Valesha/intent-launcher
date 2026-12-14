package com.intentlauncher.app.execution

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import com.intentlauncher.app.apps.AppRepository
import com.intentlauncher.app.apps.InstalledApp
import com.intentlauncher.app.intent.IntentParser
import com.intentlauncher.app.intent.LauncherIntent
import com.intentlauncher.app.intent.TextNormalizer

/** Outcome of a single intention execution. */
sealed interface ExecutionResult {

    data class Launched(val message: String) : ExecutionResult

    data class AppNotFound(
        val query: String,
        val nearbyApps: List<InstalledApp>,
    ) : ExecutionResult

    data class WebSearchFailed(val query: String) : ExecutionResult

    data class Failure(val message: String) : ExecutionResult

    data object UnknownIntention : ExecutionResult
}

/**
 * Turns a parsed [LauncherIntent] into a real Android action.
 * All failures are reported as values — the executor never crashes the launcher.
 */
class ActionExecutor(
    context: Context,
    private val appRepository: AppRepository,
) {
    private val appContext: Context = context.applicationContext

    fun execute(intent: LauncherIntent): ExecutionResult = when (intent) {
        is LauncherIntent.OpenApplication -> openApplication(intent.appQuery)
        is LauncherIntent.WebSearch -> searchWeb(intent.query)
        LauncherIntent.Unknown -> ExecutionResult.UnknownIntention
    }

    fun searchWeb(query: String): ExecutionResult {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return ExecutionResult.UnknownIntention

        val uri = Uri.parse(GOOGLE_SEARCH_ENDPOINT)
            .buildUpon()
            .appendQueryParameter("q", trimmed)
            .build()

        val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        return try {
            appContext.startActivity(intent)
            ExecutionResult.Launched("Searching Google for \"$trimmed\"")
        } catch (error: ActivityNotFoundException) {
            // Extremely rare (no browser installed). Try the raw form before failing.
            val fallback = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("$GOOGLE_SEARCH_ENDPOINT?q=${Uri.encode(trimmed)}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { appContext.startActivity(fallback) }.isSuccess) {
                ExecutionResult.Launched("Searching Google for \"$trimmed\"")
            } else {
                ExecutionResult.WebSearchFailed(trimmed)
            }
        } catch (error: Exception) {
            ExecutionResult.Failure("Couldn't open the browser.")
        }
    }

    fun launchInstalledApp(app: InstalledApp): ExecutionResult =
        if (appRepository.launch(app)) {
            ExecutionResult.Launched("Opening ${app.label}")
        } else {
            ExecutionResult.Failure("Couldn't open ${app.label}. The app may be disabled.")
        }

    /**
     * Opens the store listing for an app that isn't installed. Tries the Play
     * Store app first and falls back to the web listing, so the offer still
     * works when the store client is missing.
     */
    fun searchPlayStore(query: String): ExecutionResult {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return ExecutionResult.UnknownIntention

        val encoded = Uri.encode(trimmed)
        val candidates = listOf(
            Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=$encoded&c=apps")),
            Intent(Intent.ACTION_VIEW, Uri.parse("$PLAY_STORE_WEB_SEARCH$encoded&c=apps")),
        )

        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { appContext.startActivity(intent) }.isSuccess) {
                return ExecutionResult.Launched("Looking for \"$trimmed\" on the Play Store")
            }
        }
        return ExecutionResult.Failure("Couldn't open the Play Store.")
    }

    private fun openApplication(query: String): ExecutionResult {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return ExecutionResult.UnknownIntention

        val app = appRepository.resolve(trimmed)
        if (app != null) return launchInstalledApp(app)

        // "Take a photo" should still work even if the camera isn't in the launcher list.
        if (isCameraQuery(trimmed)) {
            if (openCamera()) return ExecutionResult.Launched("Opening camera")
        }

        return ExecutionResult.AppNotFound(
            query = trimmed,
            nearbyApps = appRepository.searchNearby(trimmed),
        )
    }

    private fun isCameraQuery(query: String): Boolean {
        val normalized = TextNormalizer.normalize(query)
        return normalized in CAMERA_QUERIES || normalized.contains("camera")
    }

    private fun openCamera(): Boolean {
        val candidates = listOf(
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
            Intent(MediaStore.ACTION_IMAGE_CAPTURE),
        )
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val resolvable = runCatching {
                appContext.packageManager.resolveActivity(intent, 0) != null
            }.getOrDefault(false)
            if (resolvable && runCatching { appContext.startActivity(intent) }.isSuccess) {
                return true
            }
        }
        return false
    }

    companion object {
        private const val GOOGLE_SEARCH_ENDPOINT = "https://www.google.com/search"
        private const val PLAY_STORE_WEB_SEARCH = "https://play.google.com/store/search?q="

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
