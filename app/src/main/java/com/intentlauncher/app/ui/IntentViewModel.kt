package com.intentlauncher.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.intentlauncher.app.apps.AppRepository
import com.intentlauncher.app.apps.InstalledApp
import com.intentlauncher.app.execution.ActionExecutor
import com.intentlauncher.app.execution.ExecutionResult
import com.intentlauncher.app.intent.IntentParser
import com.intentlauncher.app.intent.LauncherIntent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Single source of truth for the launcher screen. Keeps Compose dumb and makes
 * the whole flow (parse -> resolve -> execute -> report) testable and predictable.
 */
class IntentViewModel(application: Application) : AndroidViewModel(application) {

    private val appRepository = AppRepository(application)
    private val actionExecutor = ActionExecutor(application, appRepository)
    private val intentParser = IntentParser()

    private val _state = MutableStateFlow(IntentUiState())
    val state: StateFlow<IntentUiState> = _state.asStateFlow()

    init {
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

    /** Called when the launcher is brought forward with the Home gesture/key. */
    fun resetForNewIntent() {
        _state.update { current ->
            IntentUiState(
                suggestions = current.suggestions,
                focusRequest = current.focusRequest + 1,
            )
        }
    }

    /**
     * Back should clear the current question/result, never leave the user on a
     * blank screen. Returns true when there was something to clear.
     */
    fun clearTransientState(): Boolean {
        val current = _state.value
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

        _state.update { it.copy(query = query, feedback = null, nearbyApps = emptyList()) }
        execute(intentParser.parse(query))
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
            is ExecutionResult.Launched -> _state.update {
                it.copy(
                    query = "",
                    nearbyApps = emptyList(),
                    feedback = Feedback(result.message, FeedbackTone.SUCCESS),
                )
            }

            is ExecutionResult.AppNotFound -> _state.update {
                it.copy(
                    nearbyApps = result.nearbyApps,
                    feedback = Feedback(
                        message = "No app called \"${result.query}\" is installed.",
                        tone = FeedbackTone.ERROR,
                        offerSearch = true,
                        offerPlayStore = true,
                        searchQuery = result.query,
                    ),
                )
            }

            is ExecutionResult.WebSearchFailed -> _state.update {
                it.copy(
                    feedback = Feedback(
                        message = "No browser is available to search for \"${result.query}\".",
                        tone = FeedbackTone.ERROR,
                    )
                )
            }

            is ExecutionResult.Failure -> _state.update {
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

    private fun buildSuggestions(): List<Suggestion> {
        val available = IntentUiState.DEFAULT_SUGGESTIONS.filter { suggestion ->
            suggestion.prefillOnly || when (val parsed = intentParser.parse(suggestion.query)) {
                is LauncherIntent.OpenApplication -> appRepository.resolve(parsed.appQuery) != null
                is LauncherIntent.WebSearch -> true
                LauncherIntent.Unknown -> false
            }
        }

        val appSuggestionCount = available.count { !it.prefillOnly }
        if (appSuggestionCount >= 3) return available

        val extras = appRepository.allApps()
            .take(2)
            .map { Suggestion("Open ${it.label}", "open ${it.label}") }

        return (available + extras).distinctBy { it.label }
    }
}
