package com.intentlauncher.app.execution

import com.intentlauncher.app.apps.AppCandidate
import com.intentlauncher.app.apps.InstalledApp
import com.intentlauncher.app.intent.LauncherIntent

/** What kind of thing a successful intention ended up pointing at. */
enum class ActionKind {
    APP,
    WEB_SEARCH,
    CAMERA,
}

/**
 * A successfully reached destination. Deliberately contains no user text: local
 * memory can record this without ever storing what the user typed.
 */
data class ActionDestination(
    val kind: ActionKind,
    val id: String,
    val label: String,
)

/** The outcome categories the UI understands. */
enum class ExecutionStatus {
    SUCCESS,
    NEEDS_USER_SELECTION,
    NOT_FOUND,
    NEEDS_CONFIRMATION,
    FAILED,
}

/**
 * Typed result of executing an intention. Every failure is a value, so the
 * launcher never crashes and the UI can always offer a next step.
 */
sealed interface ExecutionResult {
    val status: ExecutionStatus

    data class Success(
        val message: String,
        /** Null when the action should not become a remembered shortcut. */
        val destination: ActionDestination? = null,
    ) : ExecutionResult {
        override val status: ExecutionStatus get() = ExecutionStatus.SUCCESS
    }

    data class NeedsUserSelection(
        val query: String,
        val candidates: List<AppCandidate>,
    ) : ExecutionResult {
        override val status: ExecutionStatus get() = ExecutionStatus.NEEDS_USER_SELECTION
    }

    data class NotFound(
        val query: String,
        val nearbyApps: List<InstalledApp> = emptyList(),
        val offerPlayStore: Boolean = true,
    ) : ExecutionResult {
        override val status: ExecutionStatus get() = ExecutionStatus.NOT_FOUND
    }

    /**
     * Reserved for future destructive or paid actions. v0.2 never emits it, but
     * the contract exists so new action types need no result refactor.
     */
    data class NeedsConfirmation(
        val message: String,
        val intent: LauncherIntent,
    ) : ExecutionResult {
        override val status: ExecutionStatus get() = ExecutionStatus.NEEDS_CONFIRMATION
    }

    data class Failed(val message: String) : ExecutionResult {
        override val status: ExecutionStatus get() = ExecutionStatus.FAILED
    }

    /** A blank or genuinely unclear request. Kept distinct for friendlier copy. */
    data object UnknownIntention : ExecutionResult {
        override val status: ExecutionStatus get() = ExecutionStatus.FAILED
    }
}
