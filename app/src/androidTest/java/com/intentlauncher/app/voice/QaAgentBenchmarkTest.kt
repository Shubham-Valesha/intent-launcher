package com.intentlauncher.app.voice

import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * QA-only Qwen3 0.6B benchmark over supplied prompts. It previews/validates
 * proposals only; it never executes a command, panel, or setting change.
 */
class QaAgentBenchmarkTest {
    @Test fun runAgentBenchmark() {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("qaAgentBatch") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        // Fixtures are read from /data/local/tmp (shell-pushed, world-readable). Results go
        // to the app's external files dir (/sdcard/Android/data/com.intentlauncher.app/files/qa)
        // because the app process cannot write to /data/local/tmp, and the host can read it.
        val dir = File("/data/local/tmp/intent-qa-agent")
        val manifest = File(dir, "agent-manifest.tsv")
        require(manifest.isFile) { "Missing QA agent manifest" }
        require(LocalAgent.installed(context)) { "Qwen3 0.6B model is not installed" }
        val start = args.getString("qaStart")?.toIntOrNull() ?: 0
        val count = args.getString("qaCount")?.toIntOrNull() ?: Int.MAX_VALUE
        val entries = manifest.readLines().filter { it.isNotBlank() }.drop(start).take(count)
        val outDir = File(context.getExternalFilesDir(null) ?: context.filesDir, "qa").apply { mkdirs() }
        val out = File(outDir, "agent-results-$start.jsonl")
        out.bufferedWriter().use { writer ->
            entries.forEach { line ->
                val tab = line.indexOf('\t')
                val id = line.substring(0, tab)
                val prompt = line.substring(tab + 1)
                var error = ""
                var raw: AgentCommand? = null
                val started = SystemClock.elapsedRealtime()
                try {
                    raw = LocalAgent.suggest(context, prompt)
                } catch (e: Exception) {
                    error = e.javaClass.simpleName + ": " + (e.message ?: "")
                }
                val elapsed = SystemClock.elapsedRealtime() - started
                val fallback = runCatching { LocalSuggestion.fallback(prompt) }.getOrNull()
                val reviewed = raw ?: fallback
                val obj = JSONObject()
                    .put("id", id)
                    .put("ms", elapsed)
                    .put("raw", raw?.toString() ?: "null")
                    .put("fallback", fallback?.toString() ?: "null")
                    .put("reviewed", reviewed?.toString() ?: "null")
                    .put("error", error)
                writer.write(obj.toString())
                writer.newLine()
                writer.flush()
            }
        }
    }
}
