package com.intentlauncher.app.intent

import com.intentlauncher.app.voice.SpokenSettings
import java.text.Normalizer
import java.util.Locale

/** Only a whole user utterance can initiate a call. Never accept an agent-generated target. */
object ContactCall {
    private val prefix = Regex("""^(?:(?:can|could|would) you )?(?:please )?call\b""", RegexOption.IGNORE_CASE)
    private val unsafe = Regex("""\b(?:and|or|then|but|wait|actually|except|call|dial|send|text|message|whatsapp|via|using|maybe|later|tomorrow|tonight|back|scratch|forget|nevermind)\b""")
    private val name = Regex("""[\p{L}\p{M}][\p{L}\p{M}\p{N}'’ .-]{0,79}""")
    private fun normalize(input: String) = Normalizer.normalize(input.trim(), Normalizer.Form.NFKC)
        .lowercase(Locale.ROOT).replace(Regex(" +"), " ")
    fun handles(input: String) = prefix.containsMatchIn(normalize(input))
    fun alias(input: String): String? {
        val text = normalize(input)
        if (!handles(text) || input.any { it.isISOControl() } || SpokenSettings.negated(text)) return null
        val who = text.replaceFirst(prefix, "").trim().trimEnd('.', '!', '?').removeSuffix(" please").removePrefix("my ").trim()
        if (!name.matches(who) || unsafe.containsMatchIn(who)) return null
        return who.replaceFirstChar { it.titlecase(Locale.ROOT) }
    }
}
