package com.intentlauncher.app.ui

import com.intentlauncher.app.apps.InstalledApp

/** A one-tap example shown under the input field. */
data class Suggestion(
    val label: String,
    val query: String,
    /** When true the chip only pre-fills the input (used for "Search Google"). */
    val prefillOnly: Boolean = false,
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
)

data class IntentUiState(
    val query: String = "",
    val feedback: Feedback? = null,
    val nearbyApps: List<InstalledApp> = emptyList(),
    val suggestions: List<Suggestion> = DEFAULT_SUGGESTIONS,
    /** Incremented when the UI should focus the input again. */
    val focusRequest: Int = 0,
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
