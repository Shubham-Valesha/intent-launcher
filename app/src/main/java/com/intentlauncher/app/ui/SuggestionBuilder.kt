package com.intentlauncher.app.ui

import com.intentlauncher.app.apps.AppCatalog
import com.intentlauncher.app.apps.resolvedAppOrNull
import com.intentlauncher.app.intent.IntentParser
import com.intentlauncher.app.intent.LauncherIntent

/**
 * Builds the static shortcut chips shown on the home screen.
 *
 * Default suggestions are kept only when they can actually succeed on this
 * device, and app chips get the real package name so the UI can show the icon.
 * Pure Kotlin, so the filtering rules are unit-tested.
 */
object SuggestionBuilder {

    fun build(
        defaults: List<Suggestion>,
        parser: IntentParser,
        catalog: AppCatalog,
        fallbackAppCount: Int = 2,
    ): List<Suggestion> {
        val available = defaults
            .filter { suggestion -> isAvailable(suggestion, parser, catalog) }
            .map { suggestion -> withIcon(suggestion, parser, catalog) }

        val appChipCount = available.count { !it.prefillOnly }
        if (appChipCount >= 3) return available

        val existingLabels = available.mapTo(HashSet()) { it.label }
        val fallbacks = catalog.allApps()
            .filter { it.hasLaunchIntent }
            .take(fallbackAppCount)
            .map { app ->
                Suggestion(
                    label = "Open ${app.label}",
                    query = "open ${app.label}",
                    iconPackage = app.packageName,
                )
            }
            .filterNot { it.label in existingLabels }

        return (available + fallbacks).distinctBy { it.label }
    }

    private fun isAvailable(
        suggestion: Suggestion,
        parser: IntentParser,
        catalog: AppCatalog,
    ): Boolean {
        if (suggestion.prefillOnly) return true
        return when (val parsed = parser.parse(suggestion.query)) {
            is LauncherIntent.OpenApplication ->
                parsed.appQuery == IntentParser.CAMERA_TARGET ||
                    catalog.resolve(parsed.appQuery).resolvedAppOrNull() != null

            is LauncherIntent.WebSearch -> true
            is LauncherIntent.ComposeMessage -> true
            is LauncherIntent.Calculate -> true
            is LauncherIntent.SetTimer -> true
            is LauncherIntent.SetAlarm -> true
            is LauncherIntent.OpenNavigation -> true
            is LauncherIntent.CreateNote -> true
            is LauncherIntent.CreateReminder -> true
            LauncherIntent.Unknown -> false
        }
    }

    private fun withIcon(
        suggestion: Suggestion,
        parser: IntentParser,
        catalog: AppCatalog,
    ): Suggestion {
        if (suggestion.prefillOnly || suggestion.iconPackage != null) return suggestion
        val parsed = parser.parse(suggestion.query) as? LauncherIntent.OpenApplication ?: return suggestion
        val app = catalog.resolve(parsed.appQuery).resolvedAppOrNull() ?: return suggestion
        return suggestion.copy(iconPackage = app.packageName)
    }
}
