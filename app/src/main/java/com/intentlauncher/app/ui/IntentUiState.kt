package com.intentlauncher.app.ui

import com.intentlauncher.app.action.ActionId
import com.intentlauncher.app.apps.AppCandidate
import com.intentlauncher.app.apps.InstalledApp
import com.intentlauncher.app.calculator.CalculationResult
import com.intentlauncher.app.memory.ActionRecord

/** A compact chip under the input field. */
data class Suggestion(
    val label: String,
    val query: String,
    /** When true the chip only pre-fills the input (used for "Search Google"). */
    val prefillOnly: Boolean = false,
    /** Package whose real icon should be shown, when the chip is an app. */
    val iconPackage: String? = null,
)

enum class FeedbackTone { SUCCESS, ERROR, INFO }

/** User-visible outcome of the last intention. */
data class Feedback(
    val message: String,
    val tone: FeedbackTone,
    val offerSearch: Boolean = false,
    /** The request was for an app that isn't installed, so offer the store. */
    val offerPlayStore: Boolean = false,
    val searchQuery: String = "",
    /** Non-empty when the request matched several apps and the user must choose. */
    val candidates: List<AppCandidate> = emptyList(),
    /** Present when a built-in calculation succeeded; renders the result card. */
    val calculation: CalculationResult? = null,
    /** Present when the action needs an explicit preview/confirmation step. */
    val confirmation: ConfirmationDetails? = null,
    val messageRequest: com.intentlauncher.app.intent.LauncherIntent.ComposeMessage? = null,
)

/** User-facing preview shown before a note or reminder is handed off. */
data class ConfirmationDetails(
    val actionId: ActionId,
    val confirmLabel: String,
    val title: String? = null,
    val body: String? = null,
    val reminderTitle: String? = null,
    val reminderTime: String? = null,
)

data class IntentUiState(
    val query: String = "",
    val feedback: Feedback? = null,
    val nearbyApps: List<InstalledApp> = emptyList(),
    val suggestions: List<Suggestion> = DEFAULT_SUGGESTIONS,
    /** Incremented when the UI should focus the input again. */
    val focusRequest: Int = 0,
    /** Recent destinations, only populated while memory is enabled. */
    val recentActions: List<ActionRecord> = emptyList(),
    /** Frequently opened destinations, only populated while memory is enabled. */
    val frequentActions: List<ActionRecord> = emptyList(),
    val memoryEnabled: Boolean = false,
    /** True when records exist even though they may be hidden (memory off). */
    val hasStoredHistory: Boolean = false,
    val settingsOpen: Boolean = false,
) {
    companion object {
        val DEFAULT_SUGGESTIONS: List<Suggestion> = listOf(
            Suggestion("Open WhatsApp", "open whatsapp"),
            Suggestion("Take a photo", "take a photo"),
            Suggestion("Search Google", "Search ", prefillOnly = true),
            Suggestion("Open YouTube", "open youtube"),
        )
    }
}
