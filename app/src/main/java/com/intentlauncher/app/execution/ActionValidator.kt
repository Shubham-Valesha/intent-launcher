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

        is LauncherIntent.Calculate -> Result.Valid(intent)

        LauncherIntent.Unknown -> Result.Invalid(null)
    }
}
