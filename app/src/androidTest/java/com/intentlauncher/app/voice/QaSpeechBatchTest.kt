package com.intentlauncher.app.voice

import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import com.intentlauncher.app.intent.IntentParser
import com.intentlauncher.app.intent.MessageParser
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * QA-only offline speech batch harness. It reads synthetic 16 kHz PCM fixtures
 * from the QA fixture directory and never opens the microphone. It writes one JSON line per
 * trial to external app files for host-side evaluation.
 */
class QaSpeechBatchTest {
    @Test fun decodeSpeechBatch() {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("qaSpeechBatch") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        // Fixtures are read from /data/local/tmp (shell-pushed, world-readable). The app
        // process cannot write into /data/local/tmp or have its internal cache read via
        // run-as on this Android 16 device, so results go to the app's external files dir
        // (/sdcard/Android/data/com.intentlauncher.app/files/qa), which the host can read.
        val dir = File("/data/local/tmp/intent-qa-speech")
        val manifest = File(dir, "device-manifest.tsv")
        require(manifest.isFile) { "Missing QA speech manifest" }
        val start = args.getString("qaStart")?.toIntOrNull() ?: 0
        val count = args.getString("qaCount")?.toIntOrNull() ?: Int.MAX_VALUE
        val entries = manifest.readLines().filter { it.isNotBlank() }.drop(start).take(count)
        val parser = IntentParser()
        val outDir = File(context.getExternalFilesDir(null) ?: context.filesDir, "qa").apply { mkdirs() }
        val out = File(outDir, "results-$start.jsonl")
        Model(File(context.noBackupFilesDir, "vosk-model-small-en-us-0.15").path).use { model ->
            out.bufferedWriter().use { writer ->
                entries.forEach { line ->
                    val parts = line.split('\t')
                    val id = parts[0]
                    val file = File(dir, parts[1])
                    val wake = parts.getOrNull(2) == "1"
                    val bytes = file.readBytes()
                    val pcm = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                    val audio = ShortArray(pcm.remaining()).also(pcm::get)
                    val started = SystemClock.elapsedRealtime()
                    val result = if (wake) decodeWake(model, audio) else decodeCommand(model, audio)
                    val elapsed = SystemClock.elapsedRealtime() - started
                    val refined = result.transcript
                    val intent = if (wake || refined.isBlank()) null else parser.parse(refined)
                    val message = if (wake || refined.isBlank()) null else MessageParser.parse(refined)
                    val fallback = if (wake || refined.isBlank()) null else runCatching { LocalSuggestion.fallback(refined) }.getOrNull()
                    val messageValid = message != null && message.recipient.isNotBlank() &&
                        message.body.length <= 1000 && message.body.none { it.isISOControl() && it != '\n' }
                    val obj = JSONObject()
                        .put("id", id)
                        .put("wake", wake)
                        .put("wakeDetected", wake && result.detected)
                        .put("raw", if (wake) "" else result.raw)
                        .put("refined", refined)
                        .put("callAlias", com.intentlauncher.app.intent.ContactCall.alias(refined).orEmpty())
                        .put("decoded", result.detected)
                        .put("used", result.consumed)
                        .put("total", audio.size)
                        .put("decode_ms", elapsed)
                        .put("messageValid", messageValid)
                        .put("negated", if (refined.isBlank()) false else SpokenSettings.negated(refined))
                        .put("fallback", fallback?.toString() ?: "null")
                        .put("intentKind", intent?.let { it::class.simpleName } ?: "")
                        .put("intentText", intent?.toString() ?: "")
                    if (message != null) {
                        obj.put("message", JSONObject()
                            .put("recipient", message.recipient)
                            .put("app", message.app?.name ?: "")
                            .put("body", message.body))
                    }
                    writer.write(obj.toString())
                    writer.newLine()
                }
            }
        }
    }

    private data class Decoded(val transcript: String, val detected: Boolean, val consumed: Int, val raw: String = "")

    /** Returns transcript, endpoint-found flag, and consumed samples. */
    private fun decodeCommand(model: Model, audio: ShortArray): Decoded {
        var used = 0
        val recognizer = Recognizer(model, 16000f)
        try {
            val buffer = ShortArray(1600)
            while (used < audio.size) {
                val count = minOf(buffer.size, audio.size - used)
                audio.copyInto(buffer, 0, used, used + count)
                used += count
                val end = recognizer.acceptWaveForm(buffer, count)
                if (end) {
                    val words = JSONObject(recognizer.result).optString("text")
                    if (words.isNotBlank()) {
                        return Decoded(CommandSpeech.refine(model, audio, used, words), true, used, words)
                    }
                }
            }
            val final = JSONObject(recognizer.finalResult).optString("text")
            return if (final.isBlank()) Decoded("", false, used)
            else Decoded(CommandSpeech.refine(model, audio, used, final), true, used, final)
        } finally {
            recognizer.close()
        }
    }

    private fun decodeWake(model: Model, audio: ShortArray): Decoded {
        var used = 0
        val recognizer = Recognizer(model, 16000f, WakeWord.GRAMMAR)
        try {
            val buffer = ShortArray(1600)
            while (used < audio.size) {
                val count = minOf(buffer.size, audio.size - used)
                audio.copyInto(buffer, 0, used, used + count)
                used += count
                val end = recognizer.acceptWaveForm(buffer, count)
                val words = if (end) JSONObject(recognizer.result).optString("text")
                    else JSONObject(recognizer.partialResult).optString("partial")
                if (end && words.trim().equals("hey intent", ignoreCase = true)) {
                    return Decoded(words, true, used)
                }
            }
            val final = JSONObject(recognizer.finalResult).optString("text")
            return Decoded(final, final.trim().equals("hey intent", ignoreCase = true), used)
        } finally {
            recognizer.close()
        }
    }
}
