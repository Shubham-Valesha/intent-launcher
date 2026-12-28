package com.intentlauncher.app.ui

import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.platform.app.InstrumentationRegistry
import com.intentlauncher.app.ui.theme.IntentLauncherTheme
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test

class HomeWidgetsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun showsCurrentSystemBatteryAndLocalYear() {
        compose.setContent { IntentLauncherTheme { HomeWidgets() } }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val reading = checkNotNull(context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)))
        val charge = checkNotNull(batteryPercent(
            reading.getIntExtra(BatteryManager.EXTRA_LEVEL, -1),
            reading.getIntExtra(BatteryManager.EXTRA_SCALE, -1),
        ))
        compose.onNodeWithContentDescription(", $charge%", substring = true).assertIsDisplayed()
        val today = LocalDate.now()
        val days = today.lengthOfYear() - today.dayOfYear + 1
        val label = if (days == 1) "1 day" else "$days days"
        compose.onNodeWithContentDescription("$label left in ${today.year}, including today").assertIsDisplayed()
    }
}
