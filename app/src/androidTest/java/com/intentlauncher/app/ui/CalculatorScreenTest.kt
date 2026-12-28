package com.intentlauncher.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.intentlauncher.app.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end on-device coverage for the calculator built-in action: result
 * presentation, keyboard dismissal, Back/Home recovery, and retry after error.
 */
@RunWith(AndroidJUnit4::class)
class CalculatorScreenTest {

    @get:Rule
    val compose = AndroidComposeTestRule(
        activityRule = ActivityScenarioRule<MainActivity>(homeIntent()),
        activityProvider = { rule ->
            var activity: MainActivity? = null
            rule.scenario.onActivity { activity = it }
            checkNotNull(activity)
        },
    )

    private fun homeIntent(): Intent =
        Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .setClass(
                InstrumentationRegistry.getInstrumentation().targetContext,
                MainActivity::class.java,
            )

    private fun field() = compose.onNode(hasSetTextAction())

    private fun waitForText(text: String, substring: Boolean = false) {
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText(text, substring = substring)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
    }

    private fun submit(query: String) {
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty()
        }
        field().performScrollTo().performClick()
        field().performTextInput(query)
        compose.onNodeWithText("Continue").performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun replaceQuery(query: String) {
        field().performScrollTo().performClick()
        field().performTextClearance()
        field().performTextInput(query)
        compose.onNodeWithText("Continue").performScrollTo().performClick()
        compose.waitForIdle()
    }

    @Test
    fun percentageResultRendersAndClearsInput() {
        submit("What is 18% of 5000?")

        // Wait for the result animation and keyboard dismissal without scrolling the test UI.
        compose.waitUntil(timeoutMillis = 5_000) { compose.onNodeWithText("900").isDisplayed() }
        compose.onNodeWithText("18% of", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Copy result").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("e.g. Open YouTube").assertExists()
    }

    @Test
    fun gstResultShowsTaxTotalAndStatedAssumption() {
        submit("Calculate 18% GST on 5000")

        waitForText("Tax (18%)")
        compose.onNodeWithText("Tax (18%)").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("900").assertExists()
        compose.onNodeWithText("Total (incl. GST)").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("GST exclusive", substring = true)
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun gstTotalIsCopiedOnlyAfterConfirmation() {
        val clipboard = checkNotNull(compose.activity.getSystemService(ClipboardManager::class.java))
        compose.runOnIdle {
            clipboard.setPrimaryClip(ClipData.newPlainText("Test", "unchanged"))
        }
        submit("Calculate 18% GST on 5000 and copy the total.")
        waitForText("Copy total (5900)")
        compose.runOnIdle {
            assertEquals("unchanged", clipboard.primaryClip?.getItemAt(0)?.text?.toString())
        }
        compose.onNodeWithText("Copy total (5900)").performScrollTo().performClick()
        waitForText("Copied")
        compose.runOnIdle {
            assertEquals("5900", clipboard.primaryClip?.getItemAt(0)?.text?.toString())
        }
    }

    @Test
    fun submittingCalculationHidesKeyboard() {
        submit("What is 18% of 5000?")
        waitForText("900")

        compose.waitUntil(timeoutMillis = 5_000) {
            val insets = ViewCompat.getRootWindowInsets(compose.activity.window.decorView)
            insets == null || !insets.isVisible(WindowInsetsCompat.Type.ime())
        }
    }

    @Test
    fun backClearsResultWithoutLeavingLauncher() {
        submit("What is 18% of 5000?")
        waitForText("900")

        compose.activityRule.scenario.onActivity { activity ->
            activity.onBackPressedDispatcher.onBackPressed()
        }
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText("900").fetchSemanticsNodes().isEmpty()
        }

        compose.onNodeWithText("What's your intention?").assertIsDisplayed()
        assertFalse(compose.activity.isFinishing)
    }

    @Test
    fun homeResetClearsResult() {
        submit("What is 18% of 5000?")
        waitForText("900")

        compose.activityRule.scenario.onActivity { activity ->
            activity.startActivity(
                Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_HOME)
                    .setClass(activity, MainActivity::class.java),
            )
        }
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText("900").fetchSemanticsNodes().isEmpty()
        }

        compose.onNodeWithText("What's your intention?").assertIsDisplayed()
    }

    @Test
    fun invalidExpressionShowsFriendlyErrorAndRetryWorks() {
        submit("Calculate 1 / 0")
        waitForText("Cannot divide by zero.")
        compose.onNodeWithText("Cannot divide by zero.").assertIsDisplayed()

        replaceQuery("Calculate 2 + 2")
        waitForText("4")
        compose.onNodeWithText("2 + 2").assertIsDisplayed()
        compose.onNodeWithText("4").assertIsDisplayed()
    }
}
