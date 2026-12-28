package com.intentlauncher.app.ui

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.intentlauncher.app.intent.LauncherIntent
import com.intentlauncher.app.intent.MessageDraft
import com.intentlauncher.app.intent.Messenger
import com.intentlauncher.app.intent.Recipient
import com.intentlauncher.app.ui.theme.IntentLauncherTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Synthetic contacts and a recording callback only. No external app or address book access. */
class MessageReviewTest {
    @get:Rule val compose = createComposeRule()
    private val mobile = Recipient("Mom", "+12025550101")
    private val work = Recipient("Mom", "+12025550102")
    private var confirmed: MessageDraft? = null
    private var cancelled = false

    private fun show(app: Messenger? = Messenger.WHATSAPP, matches: List<Recipient> = listOf(mobile, work)) {
        compose.setContent {
            var selection by remember { mutableStateOf<Recipient?>(null) }
            IntentLauncherTheme {
                MessageReview(LauncherIntent.ComposeMessage("Mom", app, "Tea?"),
                    matches, selection, false, "", {}, {}, { selection = it },
                    { confirmed = it }, { cancelled = true })
            }
        }
    }

    @Test fun duplicateNameNeedsNumberAndDraftReview() {
        show()
        compose.onNodeWithText("Which Mom?").assertIsDisplayed()
        compose.onNodeWithText("Open WhatsApp").assertDoesNotExist()
        compose.onNodeWithText(work.number, substring = true).performClick()
        compose.onNodeWithText(work.number).assertIsDisplayed()
        compose.onNodeWithText("Tea?").performTextReplacement("Home at six!")
        compose.runOnIdle { assertNull(confirmed) }
        compose.onNodeWithText("Open WhatsApp").performClick()
        compose.runOnIdle { assertEquals(MessageDraft(work, Messenger.WHATSAPP, "Home at six!"), confirmed) }
    }

    @Test fun missingAppRequiresChoiceAndRecipientCanChange() {
        show(app = null)
        compose.onNodeWithText("Which app?").assertIsDisplayed()
        compose.onNodeWithText("SMS").performClick()
        compose.onNodeWithText(work.number, substring = true).performClick()
        compose.onNodeWithText("Change recipient").performClick()
        compose.onNodeWithText(mobile.number, substring = true).performClick()
        compose.onNodeWithText(mobile.number).assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        compose.runOnIdle { assertTrue(cancelled); assertNull(confirmed) }
    }

    @Test fun numberEntryWorksWithoutPermission() {
        show(matches = emptyList())
        compose.onNodeWithText("Pick one contact").assertIsDisplayed()
        compose.onNodeWithText("Enter number").performClick()
        compose.onNodeWithText("Use number").assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput(work.number)
        compose.onNodeWithText("Use number").performScrollTo().performClick()
        compose.onNodeWithText(work.number).assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        compose.runOnIdle { assertNull(confirmed) }
    }
}
