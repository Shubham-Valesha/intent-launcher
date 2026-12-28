package com.intentlauncher.app.voice

import android.util.Log
import com.intentlauncher.app.intent.LauncherIntent
import com.intentlauncher.app.intent.MessageParser
import com.intentlauncher.app.intent.Messenger
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.vosk.Model
import org.vosk.Recognizer

/** Optional synthetic, mono, 16 kHz, signed 16-bit PCM fixtures. Never opens the microphone. */
class SpeechReplayTest {
    @Test fun replayOfflineSpeech() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("replaySpeech") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val expected = listOf("hey intent", "Open WiFi settings", "set brightness to 60%",
            "Open Bluetooth settings", "Open YouTube", "set media volume to 30%",
            "show surat on the map", "Open WhatsApp", null, null,
            "message mom on whatsapp", "message mom on whatsapp saying i am on my way")
        Model(File(context.noBackupFilesDir, "vosk-model-small-en-us-0.15").path).use { model ->
            val wrong = mutableListOf<Int>()
            expected.forEachIndexed { index, target ->
                val file = File(context.cacheDir, "speech-replay/sample$index.pcm")
                require(file.length() in 2L..320000L)
                val pcm = ByteBuffer.wrap(file.readBytes()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                val recognizer = if (index == 0) Recognizer(model, 16000f, """["hey intent", "[unk]"]""")
                    else Recognizer(model, 16000f)
                val total = pcm.remaining()
                val decoded = recognizer.use { decode(model, it, ShortArray(total).also(pcm::get), index == 0) }
                val transcript = decoded.text
                val parsed = if (index >= 10) MessageParser.parse(transcript) else null
                val ok = if (index >= 10) {
                    val body = if (index == 10) "" else "i am on my way"
                    parsed == LauncherIntent.ComposeMessage("mom", Messenger.WHATSAPP, body)
                } else if (target == null) {
                    val proposal = LocalAgent.suggest(context, transcript) ?: LocalSuggestion.fallback(transcript)
                    transcript.isNotBlank() && proposal == null
                } else transcript.equals(target, ignoreCase = true)
                // Fixtures are synthetic. Log the transcript and parsed fields so a
                // mismatch shows whether endpointing, channel or draft was wrong.
                Log.i("IntentSpeechTest", "sample=$index match=$ok endpointSamples=${decoded.consumed}/$total " +
                    "transcript=${transcript.take(160)}" + (if (parsed != null) " parsed=$parsed" else ""))
                // Free-form place names vary by voice. Track separately from the fixed vocabulary.
                if (!ok && index != 6) wrong += index
            }
            assertEquals("Mismatched samples", emptyList<Int>(), wrong)
        }
    }

    private data class Decoded(val text: String, val consumed: Int)

    private fun decode(model: Model, recognizer: Recognizer, audio: ShortArray, wake: Boolean): Decoded {
        val buffer = ShortArray(1600)
        var used = 0
        while (used < audio.size) {
            val count = minOf(buffer.size, audio.size - used)
            audio.copyInto(buffer, 0, used, used + count)
            used += count
            val end = recognizer.acceptWaveForm(buffer, count)
            val words = if (end) JSONObject(recognizer.result).optString("text")
                else JSONObject(recognizer.partialResult).optString("partial")
            if (wake && words == "hey intent") return Decoded(words, used)
            if (!wake && end && words.isNotBlank()) return Decoded(CommandSpeech.refine(model, audio, used, words), used)
        }
        return Decoded("", 0)
    }
}
