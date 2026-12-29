package com.intentlauncher.app.voice

import android.os.SystemClock
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assume.assumeTrue
import org.junit.Test

/** An empty foreground activity gives AudioRecord foreground access without a launcher action. */
class QaLiveMicrophoneTest {
    @Test fun liveWakeAndCommand() {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("qaLiveMic") == "true")
        val token = requireNotNull(args.getString("qaToken"))
        require(token.matches(Regex("[a-f0-9]{12}")))
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(WakeWord.permitted(context) && WakeWord.installed(context) && WakeWord.unlocked(context))
        fun event(value: String) { Log.i("QALiveMic", "$token $value") }
        ActivityScenario.launch(ComponentActivity::class.java).use {
            // The production loop is synchronous. Check time in its active callback.
            val deadline = SystemClock.elapsedRealtime() + 12000
            val wake = WakeWord.awaitPhrase(context, { SystemClock.elapsedRealtime() < deadline }) {
                event("WAKE_READY")
            }
            event("wakeDetected=$wake")
            if (wake) {
                val end = SystemClock.elapsedRealtime() + 12500
                val command = WakeWord.command(context, { SystemClock.elapsedRealtime() < end }) {
                    event("COMMAND_READY")
                }
                // Keep unrelated microphone input out of logs.
                val verdict = when (command?.lowercase()) {
                    "open bluetooth settings" -> "match"
                    null, "" -> "empty"
                    else -> "mismatch"
                }
                event("command=$verdict")
            }
        }
    }
}
