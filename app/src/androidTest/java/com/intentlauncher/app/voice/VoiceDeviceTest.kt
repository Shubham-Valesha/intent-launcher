package com.intentlauncher.app.voice

import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.vosk.Model
import org.vosk.Recognizer

class VoiceDeviceTest {
    @Test fun wakeModelLoadsAndSilenceDoesNotTriggerIt() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        // Network download is opt-in for test devices. No microphone permission is needed.
        if (InstrumentationRegistry.getArguments().getString("testWakeModel") == "true") {
            WakeWord.install(context) { true }
        }
        assumeTrue(WakeWord.installed(context))
        Model(File(context.noBackupFilesDir, "vosk-model-small-en-us-0.15").path).use { model ->
            Recognizer(model, 16000f, """["hey intent", "[unk]"]""").use { recognizer ->
                val silence = ShortArray(1600)
                repeat(12) { recognizer.acceptWaveForm(silence, silence.size) }
                assertEquals("", JSONObject(recognizer.finalResult).optString("text"))
            }
        }
    }

    @Test fun settingsPreviewsDoNotRequireSystemWriteAccess() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        CommandProtocol.panels.forEach { name ->
            val panel = AgentCommand.Panel(name)
            assertTrue(PhoneActions.describe(panel).contains(name))
            assertTrue(!PhoneActions.needsAccess(context, panel))
        }
    }
}
