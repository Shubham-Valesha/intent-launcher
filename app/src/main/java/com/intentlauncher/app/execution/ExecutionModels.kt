package com.intentlauncher.app.execution

import com.intentlauncher.app.action.ActionPlan
import com.intentlauncher.app.apps.AppCandidate
import com.intentlauncher.app.apps.InstalledApp
import com.intentlauncher.app.calculator.CalculationResult

/** What kind of thing a successful intention ended up pointing at. */
enum class ActionKind {
    APP,
    WEB_SEARCH,
    CAMERA,
}

/** Stable destination ids/labels shared by handlers and result mapping. */
object ActionDestinations {
    const val WEB_SEARCH_ID = "google_search"
    const val WEB_SEARCH_LABEL = "Google Search"
    const val CAMERA_ID = "system_camera"
    const val CAMERA_LABEL = "Camera"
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
    HANDED_OFF,
    NEEDS_USER_SELECTION,
    NOT_FOUND,
    NEEDS_CONFIRMATION,
    NOT_SUPPORTED,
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
        /** Present for built-in calculations so the UI can show the result card. */
        val calculation: CalculationResult? = null,
    ) : ExecutionResult {
        override val status: ExecutionStatus get() = ExecutionStatus.SUCCESS
    }

    /**
     * An external Android app accepted the hand-off. This is deliberately
     * distinct from confirmed execution: the receiving app may still ask the
     * user to confirm or save the action. Never remembered in local memory.
     */
    data class HandedOff(val message: String) : ExecutionResult {
        override val status: ExecutionStatus get() = ExecutionStatus.HANDED_OFF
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
     * Emitted by the action registry before a handler runs when its execution
     * policy requires explicit confirmation.
     */
    data class NeedsConfirmation(
        val message: String,
        val plan: ActionPlan,
    ) : ExecutionResult {
        override val status: ExecutionStatus get() = ExecutionStatus.NEEDS_CONFIRMATION
    }

    /** A recognized action/operator that this version/device cannot perform. */
    data class NotSupported(
        val message: String,
        val offerSearch: Boolean = false,
        val searchQuery: String = "",
    ) : ExecutionResult {
        override val status: ExecutionStatus get() = ExecutionStatus.NOT_SUPPORTED
    }

    data class Failed(
        val message: String,
        val offerSearch: Boolean = false,
        val searchQuery: String = "",
    ) : ExecutionResult {
        override val status: ExecutionStatus get() = ExecutionStatus.FAILED
    }

    /** A blank or genuinely unclear request. Kept distinct for friendlier copy. */
    data object UnknownIntention : ExecutionResult {
        override val status: ExecutionStatus get() = ExecutionStatus.FAILED
    }
}
