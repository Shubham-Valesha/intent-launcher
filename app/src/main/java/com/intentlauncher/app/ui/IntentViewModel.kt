package com.intentlauncher.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.intentlauncher.app.intent.MessageDraft
import com.intentlauncher.app.action.ResolutionState
import com.intentlauncher.app.action.ActionId
import com.intentlauncher.app.action.ActionParameters
import com.intentlauncher.app.action.ActionPlan
import com.intentlauncher.app.apps.AppRepository
import com.intentlauncher.app.apps.InstalledApp
import com.intentlauncher.app.execution.ActionExecutor
import com.intentlauncher.app.execution.ActionKind
import com.intentlauncher.app.execution.AndroidActionLauncher
import com.intentlauncher.app.execution.AndroidPlatformDispatcher
import com.intentlauncher.app.execution.ExecutionResult
import com.intentlauncher.app.intent.IntentParser
import com.intentlauncher.app.intent.LauncherIntent
import com.intentlauncher.app.memory.ActionRecord
import com.intentlauncher.app.memory.LauncherMemory
import com.intentlauncher.app.memory.MemoryPolicy
import com.intentlauncher.app.memory.createLauncherMemory
import com.intentlauncher.app.memory.recordIfSuccessful
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Clock

/**
 * Single source of truth for the launcher screen.
 *
 * Parsing is pure, resolution lives in AppRepository/AppResolver, execution in
 * ActionExecutor, and recent/frequent shortcuts in the optional LauncherMemory.
 * The view model only coordinates those parts.
 */
class IntentViewModel(
    application: Application,
    clock: Clock,
) : AndroidViewModel(application) {

    /** Factory-friendly constructor used by the Activity and default ViewModel factory. */
    constructor(application: Application) : this(application, Clock.systemDefaultZone())

    private val appRepository = AppRepository(application)
    private val actionExecutor = ActionExecutor(
        catalog = appRepository,
        launcher = AndroidActionLauncher(application, appRepository),
        platformDispatcher = AndroidPlatformDispatcher(application),
        clock = clock,
    )
    private val intentParser = IntentParser()
    private val memory: LauncherMemory = createLauncherMemory(application)

    /** Plan held between preview/confirmation and explicit user confirmation. */
    private var pendingPlan: ActionPlan? = null

    private val _state = MutableStateFlow(IntentUiState())
    val state: StateFlow<IntentUiState> = _state.asStateFlow()

    init {
        refreshApps()
        viewModelScope.launch {
            memory.state.collect { remembered ->
                _state.update { current ->
                    current.copy(
                        memoryEnabled = remembered.enabled,
                        recentActions = MemoryPolicy.recent(remembered),
                        frequentActions = MemoryPolicy.frequent(remembered),
                        hasStoredHistory = remembered.records.isNotEmpty(),
                    )
                }
            }
        }
    }

    /** Re-reads installed apps so newly installed or removed apps are reflected. */
    fun refreshApps() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { appRepository.loadLaunchableApps() }
            _state.update { it.copy(suggestions = buildSuggestions()) }
        }
    }

    fun onQueryChange(value: String) {
        pendingPlan = null
        _state.update {
            it.copy(query = value, feedback = null, nearbyApps = emptyList())
        }
    }

    fun onSubmit() {
        submit(_state.value.query)
    }

    fun onSuggestionClick(suggestion: Suggestion) {
        pendingPlan = null
        if (suggestion.prefillOnly) {
            _state.update {
                it.copy(
                    query = suggestion.query,
                    feedback = null,
                    nearbyApps = emptyList(),
                    focusRequest = it.focusRequest + 1,
                )
            }
            return
        }
        submit(suggestion.query)
    }

    /** The user picked one of several plausible apps. */
    fun onCandidateSelected(app: InstalledApp) {
        pendingPlan = null
        handle(actionExecutor.launchInstalledApp(app))
    }

    /** Tapping a recent/frequent shortcut. */
    fun onRecentActionClick(record: ActionRecord) {
        pendingPlan = null
        when (record.destination.kind) {
            ActionKind.APP -> {
                val app = appRepository.findApp(record.destination.id)
                if (app != null) {
                    handle(actionExecutor.launchInstalledApp(app))
                } else {
                    // Uninstalled since it was remembered.
                    handle(
                        ExecutionResult.NotFound(
                            query = record.destination.label,
                            offerPlayStore = true,
                        )
                    )
                }
            }

            ActionKind.WEB_SEARCH -> _state.update {
                it.copy(
                    query = "Search ",
                    feedback = null,
                    nearbyApps = emptyList(),
                    focusRequest = it.focusRequest + 1,
                )
            }

            ActionKind.CAMERA -> submit("take a photo")
        }
    }

    fun onNearbyAppClick(app: InstalledApp) {
        pendingPlan = null
        handle(actionExecutor.launchInstalledApp(app))
    }

    fun onSearchInstead() {
        pendingPlan = null
        val feedback = _state.value.feedback
        val query = (feedback?.searchQuery ?: "").ifBlank { _state.value.query }.trim()
        if (query.isEmpty()) return
        handle(actionExecutor.searchWeb(query))
    }

    /** "Get it on Play Store" for an app that isn't installed. */
    fun onOpenPlayStore() {
        pendingPlan = null
        val feedback = _state.value.feedback
        val query = (feedback?.searchQuery ?: "").ifBlank { _state.value.query }.trim()
        if (query.isEmpty()) return
        handle(actionExecutor.searchPlayStore(query))
    }

    fun onOpenSettings() {
        pendingPlan = null
        _state.update { it.copy(settingsOpen = true, feedback = null) }
    }

    /**
     * Explicit confirmation for a previewed note or reminder hand-off.
     *
     * The executor revalidates a reminder's timestamp against the current
     * clock. If it expired, nothing is dispatched and the original query text
     * is deliberately left in the input field so the user can edit the time.
     */
    fun onConfirmAction() {
        if (pendingPlan?.actionId == ActionId.COMPOSE_MESSAGE) return
        val plan = pendingPlan ?: return
        pendingPlan = null
        handle(actionExecutor.executeConfirmed(plan))
    }

    fun onConfirmMessage(draft: MessageDraft) {
        val plan = pendingPlan ?: return
        val params = plan.parameters as? ActionParameters.ComposeMessage ?: return
        if (_state.value.feedback?.messageRequest != params.request) return
        pendingPlan = null
        handle(actionExecutor.executeConfirmed(plan.copy(
            parameters = params.copy(draft = draft),
            resolution = ResolutionState.RESOLVED,
        )))
    }

    /** User backed out of a preview; nothing is sent or saved. */
    fun onCancelAction() {
        pendingPlan = null
        _state.update {
            it.copy(
                feedback = Feedback(
                    message = "Cancelled. Nothing was sent or saved.",
                    tone = FeedbackTone.INFO,
                ),
            )
        }
    }

    fun onCloseSettings() {
        _state.update {
            it.copy(settingsOpen = false, focusRequest = it.focusRequest + 1)
        }
    }

    fun onMemoryToggle(enabled: Boolean) {
        viewModelScope.launch { memory.setEnabled(enabled) }
    }

    fun onClearRecent() {
        viewModelScope.launch { memory.clearRecent() }
    }

    fun onClearAll() {
        viewModelScope.launch { memory.clearAll() }
    }

    /** Called when the launcher is brought forward with the Home gesture/key. */
    fun resetForNewIntent() {
        pendingPlan = null
        _state.update { current ->
            IntentUiState(
                suggestions = current.suggestions,
                focusRequest = current.focusRequest + 1,
                recentActions = current.recentActions,
                frequentActions = current.frequentActions,
                memoryEnabled = current.memoryEnabled,
                hasStoredHistory = current.hasStoredHistory,
            )
        }
    }

    /**
     * Back closes settings or clears the current question/result. It never leaves
     * the user on a blank screen. Returns true when there was something to clear.
     */
    fun clearTransientState(): Boolean {
        val current = _state.value
        if (current.settingsOpen) {
            pendingPlan = null
            _state.update {
                it.copy(settingsOpen = false, focusRequest = it.focusRequest + 1)
            }
            return true
        }

        val hasState = current.query.isNotEmpty() ||
            current.feedback != null ||
            current.nearbyApps.isNotEmpty() ||
            pendingPlan != null
        if (!hasState) return false

        pendingPlan = null
        _state.update {
            it.copy(query = "", feedback = null, nearbyApps = emptyList())
        }
        return true
    }

    private fun submit(rawQuery: String) {
        val query = rawQuery.trim()
        if (query.isEmpty()) return

        pendingPlan = null
        _state.update {
            it.copy(query = query, feedback = null, nearbyApps = emptyList())
        }
        execute(intentParser.parse(query, appRepository.knownAppPhrases()))
    }

    private fun execute(intent: LauncherIntent) {
        if (intent is LauncherIntent.OpenApplication && !appRepository.isLoaded()) {
            viewModelScope.launch {
                withContext(Dispatchers.IO) { appRepository.loadLaunchableApps() }
                _state.update { it.copy(suggestions = buildSuggestions()) }
                handle(actionExecutor.execute(intent))
            }
            return
        }
        handle(actionExecutor.execute(intent))
    }

    private fun handle(result: ExecutionResult) {
        when (result) {
            is ExecutionResult.Success -> {
                _state.update {
                    it.copy(
                        query = "",
                        nearbyApps = emptyList(),
                        feedback = Feedback(
                            message = result.message,
                            tone = FeedbackTone.SUCCESS,
                            calculation = result.calculation,
                        ),
                    )
                }
                // Only successful destinations, and only while memory is enabled.
                viewModelScope.launch { memory.recordIfSuccessful(result) }
            }

            is ExecutionResult.NeedsUserSelection -> _state.update {
                it.copy(
                    nearbyApps = emptyList(),
                    feedback = Feedback(
                        message = "More than one app matches \"${result.query}\". " +
                            "Which one did you mean?",
                        tone = FeedbackTone.INFO,
                        searchQuery = result.query,
                        candidates = result.candidates,
                    ),
                )
            }

            is ExecutionResult.NotFound -> _state.update {
                it.copy(
                    nearbyApps = result.nearbyApps,
                    feedback = Feedback(
                        message = "No app called \"${result.query}\" is installed.",
                        tone = FeedbackTone.ERROR,
                        offerSearch = true,
                        offerPlayStore = result.offerPlayStore,
                        searchQuery = result.query,
                    ),
                )
            }

            is ExecutionResult.HandedOff -> _state.update {
                it.copy(
                    query = "",
                    nearbyApps = emptyList(),
                    feedback = Feedback(result.message, FeedbackTone.SUCCESS),
                )
            }

            is ExecutionResult.NeedsConfirmation -> {
                pendingPlan = result.plan
                val confirmation = confirmationFor(result.plan)
                _state.update {
                    it.copy(
                        feedback = Feedback(
                            message = confirmation?.let { details ->
                                when (details.actionId) {
                                    ActionId.CREATE_NOTE ->
                                        "Review this note before choosing an app to share it with."
                                    ActionId.CREATE_REMINDER ->
                                        "Review this reminder before sending it to your reminders app."
                                    else -> result.message
                                }
                            } ?: result.message,
                            tone = FeedbackTone.INFO,
                            confirmation = confirmation,
                            messageRequest = (result.plan.parameters as? ActionParameters.ComposeMessage)?.request,
                        ),
                    )
                }
            }

            is ExecutionResult.NotSupported -> _state.update {
                it.copy(
                    feedback = Feedback(
                        message = result.message,
                        tone = FeedbackTone.ERROR,
                        offerSearch = result.offerSearch,
                        searchQuery = result.searchQuery,
                    ),
                )
            }

            is ExecutionResult.Failed -> _state.update {
                it.copy(
                    feedback = Feedback(
                        message = result.message,
                        tone = FeedbackTone.ERROR,
                        offerSearch = result.offerSearch,
                        searchQuery = result.searchQuery,
                    ),
                )
            }

            ExecutionResult.UnknownIntention -> {
                // Never guess an app for an unclear request, but do offer to
                // search for the exact words the user typed.
                val query = _state.value.query.trim()
                _state.update {
                    it.copy(
                        feedback = Feedback(
                            message = "I couldn't match that to an app.",
                            tone = FeedbackTone.INFO,
                            offerSearch = query.isNotEmpty(),
                            searchQuery = query,
                        )
                    )
                }
            }
        }
    }

    private fun confirmationFor(plan: ActionPlan): ConfirmationDetails? =
        when (val params = plan.parameters) {
            is ActionParameters.CreateNote -> ConfirmationDetails(
                actionId = ActionId.CREATE_NOTE,
                confirmLabel = "Share note",
                title = params.title,
                body = params.body,
            )

            is ActionParameters.CreateReminder -> ConfirmationDetails(
                actionId = ActionId.CREATE_REMINDER,
                confirmLabel = "Open in reminders app",
                reminderTitle = params.title,
                reminderTime = params.timeLabel,
            )

            else -> null
        }

    private fun buildSuggestions(): List<Suggestion> = SuggestionBuilder.build(
        defaults = IntentUiState.DEFAULT_SUGGESTIONS,
        parser = intentParser,
        catalog = appRepository,
    )
}
