package com.intentlauncher.app.intent

enum class Messenger(val label: String, val packageName: String?) {
    WHATSAPP("WhatsApp", "com.whatsapp"),
    BUSINESS("WhatsApp Business", "com.whatsapp.w4b"),
    SMS("SMS", null),
}

/** A phone number, not just a display name, must be selected before hand-off. */
data class Recipient(val name: String, val number: String) {
    val valid get() = name.isNotBlank() && number.matches(Regex("""\+[1-9][0-9]{6,14}"""))
}

data class MessageDraft(val recipient: Recipient, val app: Messenger, val body: String) {
    val valid get() = recipient.valid && body.length <= 1000 && body.none { it.isISOControl() && it != '\n' }
}

/** Keep the body verbatim. Only the command prefix and recipient are normalized. */
object MessageParser {
    // The small Vosk English model has no "WhatsApp" token. Depending on the
    // voice it writes the app as "whats app", "what's up", "what sir",
    // "what surf" or "what's that". These are channel spellings, never contacts.
    private const val WA = """what['’]?\s*s\s*(?:app|ap|up|ir|urf|that)(?:\s+business)?"""
    private const val APP = "(?:$WA|sms)"
    private val start = Regex(
        """^(?:(?:please|hey intent|can you|could you|i want to|kindly)[,\s]+)*(?:(?:open\s+($WA)\s+(?:so i can|and|to)\s+)?(?:send\s+(?:a\s+)?(?:message|text)\s+to|message|text)\b|(?:send\s+(?:a\s+)?)?(whatsapp(?:\s+business)?)\s+(?:message\s+)?(?:to\s+)?)""",
        RegexOption.IGNORE_CASE,
    )
    private val separator = Regex("""\s*:\s*|\s+(?:saying|that says|that)\s+""", RegexOption.IGNORE_CASE)
    private val channel = Regex(
        """(?:^|\s+)(?:(?:on|via|using|in)\s+($APP)|(?:and|or)\s+($WA))$""",
        RegexOption.IGNORE_CASE,
    )
    private val strayChannel = Regex("""(?:^|\s+)($WA)$""", RegexOption.IGNORE_CASE)
    private val ambiguous = Regex("""\b(?:and|or|then|on|via|using|instead|not|cancel)\b|[,;&]""", RegexOption.IGNORE_CASE)
    private val negative = Regex("""^(?:please\s+)?(?:do not|don['’]?t|never|cancel|stop|no)\s+""", RegexOption.IGNORE_CASE)

    fun parse(input: String): LauncherIntent.ComposeMessage? {
        val raw = input.trim()
        if (raw.lowercase() in setOf("whatsapp business", "whatsapp messenger", "text editor")) return null
        val text = raw.replaceFirst(negative, "")
        val prefix = start.find(text) ?: return null
        val invalid = LauncherIntent.ComposeMessage("")
        if (text != raw || raw.length > 1200) return invalid
        val rest = text.drop(prefix.value.length).trim()
        val split = separator.find(rest)
        val head = (split?.let { rest.take(it.range.first) } ?: rest).trimEnd('.', '!', '?').trim()
        val body = split?.let { rest.drop(it.range.last + 1).trim() }.orEmpty()
        val suffix = channel.find(head)
        val explicit = prefix.groupValues.drop(1).firstOrNull { it.isNotBlank() }
        if (explicit != null && suffix != null) return invalid
        val spokenChannel = suffix?.groupValues?.let { if (it[1].isNotBlank()) it[1] else it[2] }
        val app = when (val channelName = explicit ?: spokenChannel) {
            null -> null
            else -> when {
                channelName.equals("sms", true) -> Messenger.SMS
                channelName.endsWith("business", true) -> Messenger.BUSINESS
                else -> Messenger.WHATSAPP
            }
        }
        val name = (suffix?.let { head.take(it.range.first) } ?: head).trim()
        if (ambiguous.containsMatchIn(name) || name.none { it.isLetterOrDigit() } ||
            name.any { it.isISOControl() || it.category == CharCategory.FORMAT }) return invalid
        // "mom on" can merge into "moment" in speech. Reject that as a channel
        // confusion instead of turning leftover words into a recipient or
        // guessing a contact.
        if (app == null && strayChannel.containsMatchIn(name)) return invalid
        return LauncherIntent.ComposeMessage(name, app, body)
    }
}
