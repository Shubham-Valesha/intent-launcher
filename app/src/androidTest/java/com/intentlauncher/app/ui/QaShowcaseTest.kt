package com.intentlauncher.app.ui

import android.graphics.Bitmap
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.intentlauncher.app.execution.CallShortcuts
import com.intentlauncher.app.intent.*
import com.intentlauncher.app.ui.theme.IntentLauncherTheme
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Opt-in documentation captures. Uses fictional numbers, no address book or external activity. */
class QaShowcaseTest {
    @get:Rule val compose = createComposeRule()

    @Test fun capture() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("qaShowcase") == "true")
        val inst = InstrumentationRegistry.getInstrumentation()
        val dir = File(inst.targetContext.getExternalFilesDir(null), "qa-showcase").apply { mkdirs() }
        val store = CallShortcuts(File(inst.targetContext.cacheDir, "demo-only").apply { mkdirs() })
        store.clear()
        val person = Recipient("Maya Patel", "+12025550101")
        val other = Recipient("Maya Patel", "+12025550102")
        var phase by mutableIntStateOf(0)
        var selection by mutableStateOf<Recipient?>(null)
        compose.setContent {
            IntentLauncherTheme {
                val query = when (phase) {
                    0 -> ""
                    1, 2 -> "Call Mom"
                    else -> "Message Maya on WhatsApp saying I am on my way"
                }
                IntentScreen(IntentUiState(query = query), true, null, {}, {}, {}, {}, {}, {}, {},
                    {}, {}, {}, {}, {}, {}, {}, {}, {})
                if (phase == 2) ContactCallDialog("Mom", {}, store, listOf(person, other)) { error("Unexpected call") }
                if (phase == 4) MessageReview(LauncherIntent.ComposeMessage("Maya", Messenger.WHATSAPP, "I am on my way"),
                    listOf(person, other), selection, false, "", {}, {}, { selection = it }, { error("Unexpected draft") }, {})
            }
        }
        fun shot(name: String) {
            compose.waitForIdle()
            Thread.sleep(650)
            File(dir, "$name.png").outputStream().use {
                check(inst.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        }
        shot("home")
        compose.runOnIdle { phase = 1 }
        shot("call")
        compose.runOnIdle { phase = 2 }
        compose.waitUntil(5000) { compose.onAllNodesWithText(person.number, substring = true).fetchSemanticsNodes().isNotEmpty() }
        shot("pick")
        compose.onNodeWithText(person.number, substring = true).performClick()
        shot("remember")
        compose.runOnIdle { phase = 3 }
        shot("message")
        compose.runOnIdle { phase = 4 }
        shot("recipient")
        compose.onNodeWithText(person.number, substring = true).performClick()
        shot("review")
    }
}
