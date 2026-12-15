package com.intentlauncher.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.intentlauncher.app.apps.AppRepository
import com.intentlauncher.app.apps.InstalledApp
import com.intentlauncher.app.execution.ActionExecutor
import com.intentlauncher.app.execution.ActionKind
import com.intentlauncher.app.execution.AndroidActionLauncher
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

/**
 * Single source of truth for the launcher screen.
 *
 * Parsing is pure, resolution lives in AppRepository/AppResolver, execution in
 * ActionExecutor, and recent/frequent shortcuts in the optional LauncherMemory.
 * The view model only coordinates those parts.
 */
class IntentViewModel(application: Application) : AndroidViewModel(application) {

    private val appRepository = AppRepository(application)
    private val actionExecutor = ActionExecutor(
        catalog = appRepository,
        launcher = AndroidActionLauncher(application, appRepository),
    )
    private val intentParser = IntentParser()
    private val memory: LauncherMemory = createLauncherMemory(application)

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
        _state.update {
            it.copy(query = value, feedback = null, nearbyApps = emptyList())
        }
    }

    fun onSubmit() {
        submit(_state.value.query)
    }

    fun onSuggestionClick(suggestion: Suggestion) {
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
        handle(actionExecutor.launchInstalledApp(app))
    }

    /** Tapping a recent/frequent shortcut. */
    fun onRecentActionClick(record: ActionRecord) {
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
        handle(actionExecutor.launchInstalledApp(app))
    }

    fun onSearchInstead() {
        val feedback = _state.value.feedback
        val query = (feedback?.searchQuery ?: "").ifBlank { _state.value.query }.trim()
        if (query.isEmpty()) return
        handle(actionExecutor.searchWeb(query))
    }

    /** "Get it on Play Store" for an app that isn't installed. */
    fun onOpenPlayStore() {
        val feedback = _state.value.feedback
        val query = (feedback?.searchQuery ?: "").ifBlank { _state.value.query }.trim()
        if (query.isEmpty()) return
        handle(actionExecutor.searchPlayStore(query))
    }

    fun onOpenSettings() {
        _state.update { it.copy(settingsOpen = true, feedback = null) }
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
            _state.update {
                it.copy(settingsOpen = false, focusRequest = it.focusRequest + 1)
            }
            return true
        }

        val hasState = current.query.isNotEmpty() ||
            current.feedback != null ||
            current.nearbyApps.isNotEmpty()
        if (!hasState) return false

        _state.update {
            it.copy(query = "", feedback = null, nearbyApps = emptyList())
        }
        return true
    }

    private fun submit(rawQuery: String) {
        val query = rawQuery.trim()
        if (query.isEmpty()) return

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

            is ExecutionResult.NeedsConfirmation -> _state.update {
                it.copy(feedback = Feedback(result.message, FeedbackTone.INFO))
            }

            is ExecutionResult.NotSupported -> _state.update {
                it.copy(feedback = Feedback(result.message, FeedbackTone.ERROR))
            }

            is ExecutionResult.Failed -> _state.update {
                it.copy(feedback = Feedback(result.message, FeedbackTone.ERROR))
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

    private fun buildSuggestions(): List<Suggestion> = SuggestionBuilder.build(
        defaults = IntentUiState.DEFAULT_SUGGESTIONS,
        parser = intentParser,
        catalog = appRepository,
    )
}
