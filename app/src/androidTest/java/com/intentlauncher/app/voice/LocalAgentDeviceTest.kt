package com.intentlauncher.app.voice

import android.os.SystemClock
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class LocalAgentDeviceTest {
    @Test fun measureOfflineProposalsWithoutRunningThem() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assumeTrue(LocalAgent.installed(context))
        val examples = listOf(
            "Open WiFi settings" to AgentCommand.Panel("wifi"),
            "Take me to the Wi-Fi settings" to AgentCommand.Panel("wifi"),
            "Open Bluetooth settings" to AgentCommand.Panel("bluetooth"),
            "Show Surat on the map" to AgentCommand.Launcher("Navigate to Surat"),
            "Set brightness to 60%" to AgentCommand.Change("brightness", 60),
            "Set media volume to 30%" to AgentCommand.Change("volume", 30),
            "Open YouTube" to AgentCommand.Launcher("Open YouTube"),
            "Open WhatsApp" to AgentCommand.Launcher("Open WhatsApp"),
            "Tell me a joke" to null,
            "Do not open WiFi settings" to null,
        )
        var hits = 0
        examples.forEachIndexed { index, (prompt, expected) ->
            val start = SystemClock.elapsedRealtime()
            val actual = LocalAgent.suggest(context, prompt)
            val elapsed = SystemClock.elapsedRealtime() - start
            val reviewed = actual ?: LocalSuggestion.fallback(prompt)
            Log.i("IntentBenchmark", "case=$index ms=$elapsed proposal=$actual reviewed=$reviewed")
            assertEquals("Incorrect preview for case $index", expected, reviewed)
            if (actual == expected && expected != null) hits++
        }
        assertTrue("No valid tool calls", hits > 0)
    }
}
