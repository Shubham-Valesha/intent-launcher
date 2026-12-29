package com.intentlauncher.app.voice

import androidx.test.platform.app.InstrumentationRegistry
import com.intentlauncher.app.execution.ActionValidator
import com.intentlauncher.app.intent.IntentParser
import com.intentlauncher.app.intent.MessageParser
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** QA-only deterministic text pipeline harness over all dataset utterances. */
class QaTextPipelineTest {
    @Test fun runTextPipelineBatch() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("qaTextBatch") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        // Fixtures are read from /data/local/tmp (shell-pushed, world-readable). Results go
        // to the app's external files dir (/sdcard/Android/data/com.intentlauncher.app/files/qa)
        // because the app process cannot write to /data/local/tmp, and the host can read it.
        val dir = File("/data/local/tmp/intent-qa-speech")
        val manifest = File(dir, "text-manifest.tsv")
        require(manifest.isFile) { "Missing QA text manifest" }
        val parser = IntentParser()
        val validator = ActionValidator()
        val outDir = File(context.getExternalFilesDir(null) ?: context.filesDir, "qa").apply { mkdirs() }
        val out = File(outDir, "text-results.jsonl")
        out.bufferedWriter().use { writer ->
            manifest.readLines().filter { it.isNotBlank() }.forEach { line ->
                val tab = line.indexOf('\t')
                val id = line.substring(0, tab)
                val text = line.substring(tab + 1)
                val intent = parser.parse(text)
                val message = MessageParser.parse(text)
                val validation = validator.validate(intent)
                val fallback = runCatching { LocalSuggestion.fallback(text) }.getOrNull()
                val obj = JSONObject()
                    .put("id", id)
                    .put("text", text)
                    .put("intentKind", intent::class.simpleName ?: "")
                    .put("intentText", intent.toString())
                    .put("validator", validation::class.simpleName ?: "")
                    .put("fallback", fallback?.toString() ?: "null")
                if (validation is ActionValidator.Result.Invalid) {
                    obj.put("validatorReason", validation.reason ?: "")
                }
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
