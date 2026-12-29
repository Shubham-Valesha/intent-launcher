package com.intentlauncher.app.ui

import android.content.Intent
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.intentlauncher.app.execution.CallShortcuts
import com.intentlauncher.app.intent.ContactCall
import com.intentlauncher.app.intent.Recipient
import com.intentlauncher.app.ui.theme.IntentLauncherTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.UUID

/** No Contacts provider, permission requests or outbound calls. All recipients are fictional. */
class ContactCallTest {
    @get:Rule val compose = createComposeRule()
    private val home = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "qa-" + UUID.randomUUID()).apply { mkdirs() }
    private val store = CallShortcuts(home)
    private val one = Recipient("Maya Patel", "+12025550101")
    private val two = Recipient("Maya Patel", "+12025550102")
    private val intents = mutableListOf<Intent>()
    private var visible by mutableStateOf(true)

    @org.junit.After fun clean() { store.clear(); home.delete() }

    private fun show(alias: String) {
        compose.setContent {
            IntentLauncherTheme {
                if (visible) ContactCallDialog(alias, { visible = false }, store, listOf(one, two)) { intents.add(it) }
            }
        }
    }

    private fun awaitChoice() {
        compose.waitUntil(5000) { compose.onAllNodesWithText(two.number, substring = true).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun chooseDifferentNameAndCallAgain() {
        show(checkNotNull(ContactCall.alias("Call Mom")))
        awaitChoice()
        compose.onNodeWithText("Who is Mom?").assertIsDisplayed()
        compose.onNodeWithText(two.number, substring = true).performClick()
        compose.runOnIdle { assertTrue(intents.isEmpty()); assertNull(store.find("Mom")) }
        compose.onNodeWithText("Remember and call").performClick()
        compose.waitUntil(5000) { !visible }
        compose.waitForIdle()
        assertEquals(two, CallShortcuts(home).find("Mom"))
        assertNull(store.find("Mom work"))
        compose.runOnIdle { visible = true }
        compose.waitUntil(5000) { intents.size == 2 }
        compose.runOnIdle {
            assertEquals(2, intents.size)
            intents.forEach {
                assertEquals(Intent.ACTION_CALL, it.action)
                assertEquals("tel", it.data?.scheme)
                assertEquals(two.number, it.data?.schemeSpecificPart)
            }
        }
    }

    @Test fun changingNumberAndCancelNeverSaves() {
        show("Best friend")
        awaitChoice()
        compose.onNodeWithText(one.number, substring = true).performClick()
        compose.onNodeWithText("Change number").performClick()
        compose.onNodeWithText(two.number, substring = true).performClick()
        compose.onNodeWithText("Cancel").performClick()
        compose.runOnIdle { assertTrue(intents.isEmpty()); assertNull(store.find("Best friend")) }
    }

    @Test fun independentAliasesClearAndInvalidNumbers() {
        store.save("Dad", one)
        store.save("Doctor", two)
        assertEquals(one, store.find("Dad"))
        assertEquals(two, store.find("Doctor"))
        assertTrue(runCatching { store.save("Bad", Recipient("Test", "*123#")) }.isFailure)
        store.clear()
        assertNull(store.find("Dad"))
        assertNull(store.find("Doctor"))
    }
}
