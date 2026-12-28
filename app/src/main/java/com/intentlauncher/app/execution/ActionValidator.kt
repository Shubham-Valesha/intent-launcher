package com.intentlauncher.app.execution

import com.intentlauncher.app.intent.LauncherIntent
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/** Builders for the URLs the launcher hands to other apps. Pure and testable. */
object ActionUrls {

    private const val GOOGLE_SEARCH = "https://www.google.com/search"
    private const val PLAY_STORE_SEARCH = "https://play.google.com/store/search"
    private const val PLAY_STORE_MARKET = "market://search"

    /** Spaces become %20 (not '+') so the URL is a valid Google query URL. */
    fun encode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")

    fun googleSearch(query: String): String = "$GOOGLE_SEARCH?q=${encode(query)}"

    /** Documented maps search URI; Intent Launcher never fabricates coordinates. */
    fun geoMap(destination: String): String = "geo:0,0?q=${encode(destination)}"

    /** Used only after the user explicitly asks for Google Maps. */
    fun googleNavigation(destination: String): String =
        "google.navigation:q=${encode(destination)}"

    fun playStoreApp(query: String): String = "$PLAY_STORE_MARKET?q=${encode(query)}&c=apps"

    fun playStoreWeb(query: String): String = "$PLAY_STORE_SEARCH?q=${encode(query)}&c=apps"
}

/** Validates a parsed intention before anything is executed. Pure Kotlin. */
class ActionValidator {

    sealed interface Result {
        data class Valid(val intent: LauncherIntent) : Result
        data class Invalid(val reason: String?) : Result
    }

    fun validate(intent: LauncherIntent): Result = when (intent) {
        is LauncherIntent.OpenApplication ->
            if (intent.appQuery.isBlank()) {
                Result.Invalid("Tell me which app to open.")
            } else {
                Result.Valid(intent)
            }

        is LauncherIntent.WebSearch ->
            if (intent.query.isBlank()) {
                Result.Invalid("Tell me what to search for.")
            } else {
                Result.Valid(intent)
            }

        is LauncherIntent.ComposeMessage -> when {
            intent.recipient.isBlank() || intent.recipient.length > 80 ->
                Result.Invalid("Choose one recipient and one app. Try “Message Mom on WhatsApp”.")
            intent.body.length > 1000 || intent.body.any { it.isISOControl() && it != '\n' } ->
                Result.Invalid("Use a message of up to 1,000 characters.")
            else -> Result.Valid(intent)
        }

        is LauncherIntent.Calculate -> Result.Valid(intent)

        is LauncherIntent.SetTimer -> Result.Valid(intent)

        is LauncherIntent.SetAlarm -> Result.Valid(intent)

        is LauncherIntent.OpenNavigation -> when {
            intent.destination.isBlank() ->
                Result.Invalid("Tell me where to navigate.")
            !intent.destination.any { it.isLetterOrDigit() } ->
                Result.Invalid("That destination isn't valid. Tell me a place to look up.")
            else -> Result.Valid(intent)
        }

        is LauncherIntent.CreateNote ->
            if (intent.title.isNullOrBlank() && intent.body.isNullOrBlank()) {
                Result.Invalid("Tell me what to write in the note.")
            } else {
                Result.Valid(intent)
            }

        is LauncherIntent.CreateReminder ->
            if (intent.title.isBlank()) {
                Result.Invalid("Tell me what to remind you about.")
            } else {
                Result.Valid(intent)
            }

        LauncherIntent.Unknown -> Result.Invalid(null)
    }
}
