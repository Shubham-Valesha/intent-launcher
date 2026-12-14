package com.intentlauncher.app.intent

/** The three intention categories supported by Intent Launcher 0.1. */
enum class IntentType {
    OPEN_APPLICATION,
    WEB_SEARCH,
    UNKNOWN,
}

/**
 * Result of parsing a natural-language intention.
 * Pure Kotlin: no Android types leak into the intent engine.
 */
sealed interface LauncherIntent {
    val type: IntentType

    /** "Open WhatsApp" / "Launch YouTube" -> the raw target ("WhatsApp", "YouTube"). */
    data class OpenApplication(val appQuery: String) : LauncherIntent {
        override val type: IntentType get() = IntentType.OPEN_APPLICATION
    }

    /** "Search for AI news" -> the extracted query ("AI news"). */
    data class WebSearch(val query: String) : LauncherIntent {
        override val type: IntentType get() = IntentType.WEB_SEARCH
    }

    data object Unknown : LauncherIntent {
        override val type: IntentType get() = IntentType.UNKNOWN
    }
}
