package com.intentlauncher.app.voice

import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer

/** A second, constrained Vosk pass for common homophones. Audio is never written to disk. */
object CommandSpeech {
    private const val GRAMMAR = """[
        "open wi fi settings","open wireless settings","open blue tooth settings","open bluetooth settings",
        "open youtube","open you tube","open whats app","open maps","open camera",
        "turn on auto rotation","turn off auto rotation","please set the screen brightness to",
        "set media volume to","one hundred percent","zero one two three four five six seven eight nine ten
        eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen twenty thirty forty fifty
        sixty seventy eighty ninety","do not open","never","don't","cancel","[unk]"
    ]"""
    private val grammar = GRAMMAR.replace(Regex("\\s+"), " ")

    fun refine(model: Model, samples: ShortArray, length: Int, free: String): String {
        if (com.intentlauncher.app.intent.ContactCall.handles(free) || SpokenSettings.negated(free) || com.intentlauncher.app.intent.MessageParser.parse(free) != null) return free
        val constrained = Recognizer(model, 16000f, grammar).use {
            it.acceptWaveForm(samples, length)
            JSONObject(it.finalResult).optString("text").trim()
        }
        return SpokenSettings.select(free, constrained)
    }
}
