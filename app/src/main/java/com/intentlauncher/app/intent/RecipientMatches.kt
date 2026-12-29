package com.intentlauncher.app.intent

/** Keep all matching numbers, including several numbers under the same display name. */
object RecipientMatches {
    private val punctuation = Regex("""[^\p{L}\p{M}\p{N}]+""")
    private fun words(name: String) = name.lowercase().replace(punctuation, " ").trim()

    fun matching(query: String, rows: List<Recipient>): List<Recipient> {
        val name = words(query)
        if (name.isBlank()) return emptyList()
        return rows.asSequence().filter { it.valid }.groupBy { it.number }.values
            .filter { group -> group.any { (" " + words(it.name) + " ").contains(" $name ") } }
            .map { group -> group.sortedWith(compareByDescending<Recipient> { it.name.trim().length }.thenBy { it.name }).first() }
            .sortedWith(compareBy<Recipient> { words(it.name) != name }.thenBy { it.name }.thenBy { it.number })

    }

    fun international(input: String): String? {
        val number = input.replace(Regex("""[ ()\-.]"""), "")
        return number.takeIf { it.matches(Regex("""\+[1-9][0-9]{6,14}""")) }
    }
}
