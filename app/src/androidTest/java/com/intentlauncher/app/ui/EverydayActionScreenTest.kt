package com.intentlauncher.app.ui

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.intentlauncher.app.action.ActionId
import com.intentlauncher.app.ui.theme.IntentLauncherTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/** On-device Compose checks for 3.2 previews, hand-off feedback, and recovery. */
@RunWith(AndroidJUnit4::class)
class EverydayActionScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private fun render(
        state: IntentUiState,
        onConfirmAction: () -> Unit = {},
        onCancelAction: () -> Unit = {},
        onSearchInstead: () -> Unit = {},
    ) {
        compose.setContent {
            IntentLauncherTheme {
                IntentScreen(
                    state = state,
                    isDefaultLauncher = true,
                    roleNotice = null,
                    onQueryChange = {},
                    onSubmit = {},
                    onSuggestionClick = {},
                    onRecentActionClick = {},
                    onCandidateSelected = {},
                    onNearbyAppClick = {},
                    onSearchInstead = onSearchInstead,
                    onOpenPlayStore = {},
                    onOpenSettings = {},
                    onCloseSettings = {},
                    onMemoryToggle = {},
                    onClearRecent = {},
                    onClearAll = {},
                    onSetDefaultClick = {},
                    onOpenHomeSettings = {},
                    onDismissRoleNotice = {},
                    onConfirmAction = onConfirmAction,
                    onCancelAction = onCancelAction,
                )
            }
        }
    }

    private fun noteConfirmation() = ConfirmationDetails(
        actionId = ActionId.CREATE_NOTE,
        confirmLabel = "Share note",
        title = "Groceries",
        body = "Milk and eggs",
    )

    private fun reminderConfirmation() = ConfirmationDetails(
        actionId = ActionId.CREATE_REMINDER,
        confirmLabel = "Open in reminders app",
        reminderTitle = "call Mom",
        reminderTime = "Tomorrow at 5:00 PM",
    )

    @Test
    fun timerHandoffFeedbackRendersHonestWording() {
        render(
            IntentUiState(
                feedback = Feedback(
                    message = "Opened your clock app with a 15-minute timer. Confirm it there to start it.",
                    tone = FeedbackTone.SUCCESS,
                ),
            ),
        )

        compose.onNodeWithText(
            "Opened your clock app with a 15-minute timer. Confirm it there to start it.",
        ).assertIsDisplayed()
        compose.onNodeWithText("Share note").assertDoesNotExist()
    }

    @Test
    fun alarmHandoffFeedbackRendersHonestWording() {
        render(
            IntentUiState(
                feedback = Feedback(
                    message = "Opened your clock app with a 7:00 AM alarm. Confirm it there to save it.",
                    tone = FeedbackTone.SUCCESS,
                ),
            ),
        )

        compose.onNodeWithText(
            "Opened your clock app with a 7:00 AM alarm. Confirm it there to save it.",
        ).assertIsDisplayed()
    }

    @Test
    fun mapsHandoffFeedbackDoesNotClaimNavigationStarted() {
        render(
            IntentUiState(
                feedback = Feedback(
                    message = "Opening Surat railway station in Maps.",
                    tone = FeedbackTone.SUCCESS,
                ),
            ),
        )

        compose.onNodeWithText("Opening Surat railway station in Maps.").assertIsDisplayed()
    }

    @Test
    fun notePreviewShowsContentAndRequiresExplicitConfirmation() {
        var confirmed = 0
        var cancelled = 0
        render(
            IntentUiState(
                query = "Save a note: Milk and eggs",
                feedback = Feedback(
                    message = "Review this note before choosing an app to share it with.",
                    tone = FeedbackTone.INFO,
                    confirmation = noteConfirmation(),
                ),
            ),
            onConfirmAction = { confirmed++ },
            onCancelAction = { cancelled++ },
        )

        compose.onNodeWithText("NOTE PREVIEW").assertIsDisplayed()
        compose.onNodeWithText("Groceries").assertIsDisplayed()
        compose.onNodeWithText("Milk and eggs").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(0, confirmed)
            assertEquals(0, cancelled)
        }

        compose.onNodeWithText("Share note").performClick()
        compose.runOnIdle { assertEquals(1, confirmed) }
        compose.onNodeWithText("Cancel").performClick()
        compose.runOnIdle { assertEquals(1, cancelled) }
    }

    @Test
    fun reminderPreviewShowsDetailsAndTimeBeforeHandoff() {
        var confirmed = 0
        var cancelled = 0
        render(
            IntentUiState(
                query = "Remind me to call Mom tomorrow at 5 PM",
                feedback = Feedback(
                    message = "Review this reminder before sending it to your reminders app.",
                    tone = FeedbackTone.INFO,
                    confirmation = reminderConfirmation(),
                ),
            ),
            onConfirmAction = { confirmed++ },
            onCancelAction = { cancelled++ },
        )

        compose.onNodeWithText("REMINDER DETAILS").assertIsDisplayed()
        compose.onNodeWithText("call Mom").assertIsDisplayed()
        compose.onNodeWithText("When: Tomorrow at 5:00 PM").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(0, confirmed)
            assertEquals(0, cancelled)
        }

        compose.onNodeWithText("Open in reminders app").performClick()
        compose.runOnIdle { assertEquals(1, confirmed) }

        compose.onNodeWithText("Cancel").performClick()
        compose.runOnIdle { assertEquals(1, cancelled) }
    }

    @Test
    fun reminderPreviewShowsNoTimeSetAsUnset() {
        render(
            IntentUiState(
                feedback = Feedback(
                    message = "Review this reminder before sending it to your reminders app.",
                    tone = FeedbackTone.INFO,
                    confirmation = reminderConfirmation().copy(reminderTime = null),
                ),
            ),
        )

        compose.onNodeWithText(
            "When: No time set",
        ).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(
            "Confirm the time in your reminders app if needed.",
        ).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun noteShareFailureShowsExplanationAndSearchRecovery() {
        var searchClicks = 0
        render(
            IntentUiState(
                query = "Save a note about Android development",
                feedback = Feedback(
                    message = "No app is available to share this note. Nothing was saved.",
                    tone = FeedbackTone.ERROR,
                    offerSearch = true,
                    searchQuery = "notes app",
                ),
            ),
            onSearchInstead = { searchClicks++ },
        )

        compose.onNodeWithText(
            "No app is available to share this note. Nothing was saved.",
        ).assertIsDisplayed()
        compose.onNodeWithText("Search Google instead").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, searchClicks) }
    }

    @Test
    fun cancelledConfirmationRendersNothingWasSentMessage() {
        render(
            IntentUiState(
                query = "Save a note: test",
                feedback = Feedback(
                    message = "Cancelled. Nothing was sent or saved.",
                    tone = FeedbackTone.INFO,
                ),
            ),
        )

        compose.onNodeWithText("Cancelled. Nothing was sent or saved.").assertIsDisplayed()
        compose.onNodeWithText("NOTE PREVIEW").assertDoesNotExist()
    }
}

/** Back/Home lifecycle checks against the real ViewModel without launching other apps. */
@RunWith(AndroidJUnit4::class)
class EverydayActionViewModelTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    private class MutableClock(
        var instant: Instant,
        private val zone: ZoneId,
    ) : Clock() {
        override fun getZone(): ZoneId = zone
        override fun withZone(zone: ZoneId): Clock = MutableClock(instant, zone)
        override fun instant(): Instant = instant
    }

    private fun newViewModel(clock: Clock? = null): IntentViewModel {
        val application = instrumentation.targetContext.applicationContext as Application
        var viewModel: IntentViewModel? = null
        instrumentation.runOnMainSync {
            viewModel = if (clock == null) {
                IntentViewModel(application)
            } else {
                IntentViewModel(application, clock)
            }
        }
        return viewModel!!
    }

    private fun onMain(block: () -> Unit) {
        instrumentation.runOnMainSync(block)
    }

    @Test
    fun messagePlansAreClearedOnCancelEditAndHome() {
        val vm = newViewModel()
        onMain {
            fun preview() {
                vm.onQueryChange("Message Mom on WhatsApp: Test draft")
                vm.onSubmit()
                val message = vm.state.value.feedback?.messageRequest
                assertEquals("Mom", message?.recipient)
                assertEquals("Test draft", message?.body)
                assertTrue(vm.state.value.feedback?.offerSearch == false)
            }
            preview()
            vm.onCancelAction()
            assertTrue(vm.state.value.feedback?.messageRequest == null)
            preview()
            vm.onQueryChange("Open camera")
            assertTrue(vm.state.value.feedback == null)
            preview()
            vm.resetForNewIntent()
            assertTrue(vm.state.value.feedback == null)
            assertEquals("", vm.state.value.query)
        }
    }

    @Test
    fun noteConfirmationIsClearedByBackBeforeAnyHandoff() {
        val viewModel = newViewModel()
        onMain {
            viewModel.onQueryChange("Save a note: Buy milk")
            viewModel.onSubmit()
        }
        val preview = viewModel.state.value.feedback
        assertTrue(preview?.confirmation?.actionId == ActionId.CREATE_NOTE)
        assertEquals("Buy milk", preview?.confirmation?.body)

        var cleared = false
        onMain { cleared = viewModel.clearTransientState() }
        assertTrue(cleared)
        assertNull(viewModel.state.value.feedback)
        assertEquals("", viewModel.state.value.query)

        // Back cleared the pending plan: confirming afterwards cannot hand off.
        onMain { viewModel.onConfirmAction() }
        assertNull(viewModel.state.value.feedback)
    }

    @Test
    fun reminderConfirmationIsClearedByHomeReset() {
        val viewModel = newViewModel()
        onMain {
            viewModel.onQueryChange("Remind me to call Mom tomorrow at 5 PM")
            viewModel.onSubmit()
        }
        val preview = viewModel.state.value.feedback?.confirmation
        assertTrue(preview?.actionId == ActionId.CREATE_REMINDER)
        assertEquals("call Mom", preview?.reminderTitle)
        assertEquals("Tomorrow at 5:00 PM", preview?.reminderTime)

        val focusBefore = viewModel.state.value.focusRequest
        onMain { viewModel.resetForNewIntent() }
        val state = viewModel.state.value
        assertNull(state.feedback)
        assertEquals("", state.query)
        assertTrue(state.focusRequest > focusBefore)
        assertFalse(state.feedback?.confirmation != null)

        onMain { viewModel.onConfirmAction() }
        assertNull(viewModel.state.value.feedback)
    }

    @Test
    fun cancellingReminderPreviewShowsNoHandoffMessage() {
        val viewModel = newViewModel()
        onMain {
            viewModel.onQueryChange("Remind me to call Mom")
            viewModel.onSubmit()
        }
        assertTrue(viewModel.state.value.feedback?.confirmation != null)

        onMain { viewModel.onCancelAction() }
        val cancelled = viewModel.state.value.feedback
        assertEquals("Cancelled. Nothing was sent or saved.", cancelled?.message)
        assertNull(cancelled?.confirmation)

        onMain { viewModel.onConfirmAction() }
        assertEquals(
            "Cancelled. Nothing was sent or saved.",
            viewModel.state.value.feedback?.message,
        )
    }

    @Test
    fun expiredReminderPreviewAsksForNewTimeAndPreservesInput() {
        val clock = MutableClock(Instant.parse("2026-01-01T10:40:00Z"), ZoneId.of("UTC"))
        val viewModel = newViewModel(clock)
        val originalQuery = "Remind me to call Mom in 1 minute"
        onMain {
            viewModel.onQueryChange(originalQuery)
            viewModel.onSubmit()
        }
        val preview = viewModel.state.value.feedback?.confirmation
        assertTrue(preview?.actionId == ActionId.CREATE_REMINDER)
        assertEquals("call Mom", preview?.reminderTitle)

        // Let the previewed one-minute timestamp pass, then confirm.
        clock.instant = Instant.parse("2026-01-01T10:41:00Z")
        onMain { viewModel.onConfirmAction() }
        val state = viewModel.state.value
        assertNull(state.feedback?.confirmation)
        assertEquals(FeedbackTone.ERROR, state.feedback?.tone)
        assertTrue(state.feedback?.message.orEmpty().contains("has passed"))
        assertTrue(state.feedback?.message.orEmpty().contains("Choose a new time"))
        assertEquals(originalQuery, state.query)

        // Confirming again cannot dispatch the expired plan.
        val message = state.feedback?.message
        onMain { viewModel.onConfirmAction() }
        assertEquals(message, viewModel.state.value.feedback?.message)
        assertEquals(originalQuery, viewModel.state.value.query)
    }
}
