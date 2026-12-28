package com.intentlauncher.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.intentlauncher.app.apps.AppCandidate
import com.intentlauncher.app.apps.InstalledApp
import com.intentlauncher.app.apps.MatchKind
import com.intentlauncher.app.calculator.CalculationLine
import com.intentlauncher.app.calculator.CalculationResult
import com.intentlauncher.app.execution.ActionDestination
import com.intentlauncher.app.execution.ActionKind
import com.intentlauncher.app.memory.ActionRecord
import com.intentlauncher.app.ui.theme.IntentLauncherTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * On-device checks for the Compose screen: main state, ambiguity selection,
 * empty history and the memory-off state. These complement the JVM tests, which
 * cover every rule behind the state.
 */
@RunWith(AndroidJUnit4::class)
class IntentScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private var selectedPackage: String? = null
    private var settingsRequested = false

    private fun render(
        state: IntentUiState,
        liveState: MutableState<IntentUiState>? = null,
        onQueryChange: (String) -> Unit = {},
        onSubmit: () -> Unit = {},
        onSuggestionClick: (Suggestion) -> Unit = {},
        onCandidateSelected: (InstalledApp) -> Unit = {},
        onOpenSettings: () -> Unit = {},
        onClearAll: () -> Unit = {},
    ) {
        compose.setContent {
            IntentLauncherTheme {
                IntentScreen(
                    state = liveState?.value ?: state,
                    isDefaultLauncher = true,
                    roleNotice = null,
                    onQueryChange = onQueryChange,
                    onSubmit = onSubmit,
                    onSuggestionClick = onSuggestionClick,
                    onRecentActionClick = {},
                    onCandidateSelected = onCandidateSelected,
                    onNearbyAppClick = {},
                    onSearchInstead = {},
                    onOpenPlayStore = {},
                    onOpenSettings = onOpenSettings,
                    onCloseSettings = {},
                    onMemoryToggle = {},
                    onClearRecent = {},
                    onClearAll = onClearAll,
                    onSetDefaultClick = {},
                    onOpenHomeSettings = {},
                    onDismissRoleNotice = {},
                )
            }
        }
    }

    @Test
    fun mainScreenRenders() {
        render(IntentUiState())

        compose.onNodeWithText("What's your intention?").assertIsDisplayed()
        compose.onNodeWithText("What did you unlock your phone to do?").assertIsDisplayed()
        compose.onNodeWithText("e.g. Open YouTube").assertIsDisplayed()
        compose.onNodeWithText("Continue").assertIsDisplayed()
        compose.onNodeWithText("SUGGESTED").assertIsDisplayed()
    }

    @Test
    fun localCommandRunsWithoutReviewDialog() {
        var submitted = 0
        val liveState = mutableStateOf(IntentUiState(query = "open camera"))
        render(
            state = IntentUiState(query = "open camera"),
            liveState = liveState,
            onQueryChange = { liveState.value = liveState.value.copy(query = it) },
            onSubmit = { submitted++ },
        )
        compose.onNodeWithText("Run local command").performScrollTo().performClick()
        compose.waitUntil(timeoutMillis = 20_000) { submitted == 1 }
        compose.onNodeWithText("Review action").assertDoesNotExist()
        compose.runOnIdle { assertTrue(liveState.value.query.isNotBlank()) }
    }

    @Test
    fun ambiguousCandidatesAreSelectable() {
        val candidates = listOf(
            AppCandidate(
                app = InstalledApp("com.google.android.apps.youtube.music", "YouTube Music"),
                score = 580,
                kind = MatchKind.TOKEN,
                matchedTerm = "music",
            ),
            AppCandidate(
                app = InstalledApp("com.voxtrona.music", "Music"),
                score = 900,
                kind = MatchKind.EXACT_LABEL,
                matchedTerm = "music",
            ),
        )
        render(
            state = IntentUiState(
                query = "open music",
                feedback = Feedback(
                    message = "More than one app matches \"music\". Which one did you mean?",
                    tone = FeedbackTone.INFO,
                    searchQuery = "music",
                    candidates = candidates,
                ),
            ),
            onCandidateSelected = { selectedPackage = it.packageName },
        )

        compose.onNodeWithText("YouTube Music").assertIsDisplayed()
        compose.onNodeWithText("Music").assertIsDisplayed()
        compose.onNodeWithText("YouTube Music").performClick()

        compose.runOnIdle {
            assertEquals("com.google.android.apps.youtube.music", selectedPackage)
        }
    }

    @Test
    fun emptyHistoryRendersWithoutExtraSections() {
        render(IntentUiState(memoryEnabled = true))

        compose.onNodeWithText("SUGGESTED").assertIsDisplayed()
        compose.onNodeWithText("RECENT").assertDoesNotExist()
        compose.onNodeWithText("FREQUENT").assertDoesNotExist()
    }

    @Test
    fun memoryDisabledHidesRecordedShortcuts() {
        val record = ActionRecord(
            destination = ActionDestination(
                ActionKind.APP,
                "com.google.android.youtube",
                "YouTube",
            ),
            lastUsedAt = 1,
            count = 3,
        )
        render(
            IntentUiState(
                memoryEnabled = false,
                recentActions = listOf(record),
                frequentActions = listOf(record),
                hasStoredHistory = true,
            ),
        )

        compose.onNodeWithText("RECENT").assertDoesNotExist()
        compose.onNodeWithText("FREQUENT").assertDoesNotExist()
    }

    @Test
    fun memoryEnabledShowsRecentShortcuts() {
        val record = ActionRecord(
            destination = ActionDestination(
                ActionKind.APP,
                "com.google.android.youtube",
                "YouTube",
            ),
            lastUsedAt = 1,
            count = 1,
        )
        render(
            IntentUiState(
                memoryEnabled = true,
                recentActions = listOf(record),
                hasStoredHistory = true,
            ),
        )

        compose.onNodeWithText("RECENT").assertIsDisplayed()
        compose.onNodeWithText("YouTube").assertIsDisplayed()
    }

    @Test
    fun settingsEntryOpensSettings() {
        render(IntentUiState(), onOpenSettings = { settingsRequested = true })

        compose.onNodeWithText("Settings").performClick()

        compose.runOnIdle { assertTrue(settingsRequested) }
    }

    @Test
    fun settingsScreenRendersMemoryControls() {
        render(IntentUiState(settingsOpen = true, memoryEnabled = false))

        compose.onNodeWithText("Settings").assertIsDisplayed()
        compose.onNodeWithText("Remember recent actions").assertIsDisplayed()
        compose.onNodeWithText("Clear all stored history").assertIsDisplayed()
        compose.onNodeWithText("Done").assertIsDisplayed()
    }

    private fun storedHistoryRecord() = ActionRecord(
        destination = ActionDestination(
            ActionKind.APP,
            "com.google.android.youtube",
            "YouTube",
        ),
        lastUsedAt = 1,
        count = 1,
    )

    @Test
    fun clearAllStoredHistoryAsksForConfirmation() {
        var clearAllCalls = 0
        render(
            IntentUiState(
                settingsOpen = true,
                memoryEnabled = true,
                recentActions = listOf(storedHistoryRecord()),
                hasStoredHistory = true,
            ),
            onClearAll = { clearAllCalls++ },
        )

        compose.onNodeWithText("Clear all stored history").performClick()

        compose.onNodeWithText("Clear all stored history?").assertIsDisplayed()
        compose.onNodeWithText(
            "This permanently removes every recent and frequent shortcut stored on this " +
                "device. This cannot be undone."
        ).assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, clearAllCalls) }
    }

    @Test
    fun cancellingClearAllKeepsHistory() {
        var clearAllCalls = 0
        render(
            IntentUiState(
                settingsOpen = true,
                memoryEnabled = true,
                recentActions = listOf(storedHistoryRecord()),
                hasStoredHistory = true,
            ),
            onClearAll = { clearAllCalls++ },
        )

        compose.onNodeWithText("Clear all stored history").performClick()
        compose.onNodeWithText("Cancel").performClick()

        compose.onNodeWithText("Clear all stored history?").assertDoesNotExist()
        compose.runOnIdle { assertEquals(0, clearAllCalls) }
    }

    @Test
    fun confirmingClearAllInvokesTheCallback() {
        var clearAllCalls = 0
        render(
            IntentUiState(
                settingsOpen = true,
                memoryEnabled = true,
                recentActions = listOf(storedHistoryRecord()),
                hasStoredHistory = true,
            ),
            onClearAll = { clearAllCalls++ },
        )

        compose.onNodeWithText("Clear all stored history").performClick()
        compose.onNodeWithText("Clear all").performClick()

        compose.runOnIdle { assertEquals(1, clearAllCalls) }
    }

    @Test
    fun tappingSearchGooglePrefillsAndTypingAppendsToTheQuery() {
        val liveState = mutableStateOf(IntentUiState())
        render(
            state = IntentUiState(),
            liveState = liveState,
            onQueryChange = { text ->
                liveState.value = liveState.value.copy(query = text)
            },
            onSuggestionClick = { suggestion ->
                if (suggestion.prefillOnly) {
                    liveState.value = liveState.value.copy(
                        query = suggestion.query,
                        focusRequest = liveState.value.focusRequest + 1,
                    )
                }
            },
        )

        compose.onNodeWithText("Search Google").performScrollTo().performClick()
        compose.waitForIdle()

        // The caret must land after the prefilled "Search " so typing builds
        // "Search news", not "newsSearch ".
        compose.onNode(hasSetTextAction()).performTextInput("news")

        compose.runOnIdle {
            assertEquals("Search news", liveState.value.query)
        }
    }

    private fun gstResult() = CalculationResult(
        expression = "18% GST on 5,000",
        headline = "5,900",
        lines = listOf(
            CalculationLine("Tax (18%)", "900"),
            CalculationLine("Total (incl. GST)", "5,900"),
        ),
        note = "Assuming 5,000 is before tax (GST exclusive).",
        copyText = "Tax (18%): 900\nTotal (incl. GST): 5900",
    )

    @Test
    fun calculationResultCardShowsValueBreakdownAndAssumption() {
        render(
            IntentUiState(
                feedback = Feedback(
                    message = "Calculated 18% GST on 5000",
                    tone = FeedbackTone.SUCCESS,
                    calculation = gstResult(),
                ),
            ),
        )

        compose.onNodeWithText("18% GST on 5,000").assertIsDisplayed()
        compose.onAllNodesWithText("5,900").assertCountEquals(2)
        compose.onNodeWithText("Tax (18%)").assertIsDisplayed()
        compose.onNodeWithText("900").assertIsDisplayed()
        compose.onNodeWithText("Total (incl. GST)").assertIsDisplayed()
        compose.onNodeWithText(
            "Assuming 5,000 is before tax (GST exclusive).",
        ).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Copy result").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun copyResultCopiesTextAndConfirms() {
        val calculation = gstResult()
        render(
            IntentUiState(
                feedback = Feedback(
                    message = "Calculated 18% GST on 5000",
                    tone = FeedbackTone.SUCCESS,
                    calculation = calculation,
                ),
            ),
        )

        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val clipboard = instrumentation.targetContext
            .getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        instrumentation.runOnMainSync {
            clipboard.setPrimaryClip(ClipData.newPlainText("test", "sentinel"))
        }

        compose.onNodeWithText("Copy result").performScrollTo().performClick()
        compose.onNodeWithText("Copied").performScrollTo().assertIsDisplayed()

        var copiedText: String? = null
        instrumentation.runOnMainSync {
            copiedText = clipboard.primaryClip?.getItemAt(0)?.text?.toString()
        }
        assertEquals(calculation.copyText, copiedText)
    }

    @Test
    fun calculationFailureUsesErrorPanelWithoutCopyAction() {
        render(
            IntentUiState(
                query = "Calculate 1 / 0",
                feedback = Feedback(
                    message = "Cannot divide by zero.",
                    tone = FeedbackTone.ERROR,
                ),
            ),
        )

        compose.onNodeWithText("Cannot divide by zero.").assertIsDisplayed()
        compose.onNodeWithText("Copy result").assertDoesNotExist()
    }
}
