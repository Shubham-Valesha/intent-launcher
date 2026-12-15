package com.intentlauncher.app.intent

import com.intentlauncher.app.calculator.CalculationRequest

/** Intention categories supported by the deterministic interpreter. */
enum class IntentType {
    OPEN_APPLICATION,
    WEB_SEARCH,
    CALCULATE,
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

    /**
     * "What is 18% of 5000?" -> typed calculation parameters extracted locally,
     * not yet validated or evaluated.
     */
    data class Calculate(val request: CalculationRequest) : LauncherIntent {
        override val type: IntentType get() = IntentType.CALCULATE
    }

    data object Unknown : LauncherIntent {
        override val type: IntentType get() = IntentType.UNKNOWN
    }
}
