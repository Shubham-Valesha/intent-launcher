package com.intentlauncher.app.voice

/** Only normalize a single explicit English percentage on a display or volume request. */
object SpokenSettings {
    private val units = "zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen".split(" ")
    private val tens = "twenty thirty forty fifty sixty seventy eighty ninety".split(" ")
    private val settings = Regex("""^(?:please )?(?:set |change |adjust )?(?:the )?(?:screen brightness|brightness|media volume|volume)(?: to)? (.+) (?:percent|per cent)$""")

    private val negative = Regex("""\b(?:no|not|never|don['’]?t|do n['’]?t|cancel|stop|avoid|instead)\b""", RegexOption.IGNORE_CASE)
    fun negated(text: String) = negative.containsMatchIn(text)

    /** Only whole supported commands can replace a free-form transcript. */
    fun select(free: String, constrained: String): String {
        if (negated(free)) return free
        if (negated(constrained)) return constrained
        val candidate = when (constrained) {
            "open wi fi settings", "open wireless settings" -> "Open WiFi settings"
            "open blue tooth settings", "open bluetooth settings" -> "Open Bluetooth settings"
            "open youtube", "open you tube" -> "Open YouTube"
            "open whats app" -> "Open WhatsApp"
            "open maps", "open camera", "turn on auto rotation", "turn off auto rotation" -> constrained
            else -> normalize(constrained).takeIf { it != constrained }
        }
        return candidate ?: normalize(free)
    }

    fun normalize(transcript: String): String {
        val match = settings.matchEntire(transcript) ?: return transcript
        val words = match.groupValues[1]
        val parts = words.split(" ")
        val value = when {
            words == "one hundred" -> 100
            words in units -> units.indexOf(words)
            parts.first() in tens -> {
                val extra = if (parts.size == 1) 0 else units.indexOf(parts[1])
                if (parts.size > 2 || extra !in 0..9) return transcript
                (tens.indexOf(parts.first()) + 2) * 10 + extra
            }
            else -> return transcript
        }
        return transcript.substring(0, match.groups[1]!!.range.first) + "$value%"
    }
}
