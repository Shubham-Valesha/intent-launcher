package com.intentlauncher.app.intent

import java.util.Locale

/**
 * Text helpers shared by the intent parser and application matching.
 *
 * Kept free of Android dependencies so the whole engine can be exercised by
 * plain JVM unit tests.
 */
object TextNormalizer {

    private val NON_ALPHANUMERIC = Regex("[^a-z0-9]+")
    private val WHITESPACE = Regex("\\s+")
    private val EDGE_PUNCTUATION = charArrayOf(' ', '.', ',', '!', '?', ';', ':', '"', '\'', '`')

    /** Polite openers people type without meaning them literally. */
    private val POLITE_PREFIXES = listOf(
        "i would like to",
        "i'd like to",
        "i want to",
        "i wanna",
        "i need to",
        "i want",
        "i need",
        "can you",
        "could you",
        "would you",
        "will you",
        "let me",
        "let's",
        "please",
        "kindly",
        "hey",
        "hi",
        "okay",
        "ok",
    ).sortedByDescending { it.length }

    private val POLITE_PREFIX_PATTERN = Regex(
        "^(?:" + POLITE_PREFIXES.joinToString("|") { Regex.escape(it) } + ")(?:[\\s,;:.!?]+|$)",
        RegexOption.IGNORE_CASE,
    )

    /**
     * Lower-cased, punctuation-free, single-spaced form used for comparisons.
     * "Google Maps" -> "google maps", "X (Twitter)" -> "x twitter".
     */
    fun normalize(value: String): String = value
        .lowercase(Locale.ROOT)
        .replace(NON_ALPHANUMERIC, " ")
        .replace(WHITESPACE, " ")
        .trim()

    /** Trims edge punctuation and strips leading politeness ("please open YouTube"). */
    fun stripPoliteness(input: String): String {
        var text = input
            .replace(WHITESPACE, " ")
            .trim(*EDGE_PUNCTUATION)

        var guard = 0
        while (guard++ < 8) {
            val match = POLITE_PREFIX_PATTERN.find(text) ?: break
            text = text.substring(match.range.last + 1).trim(*EDGE_PUNCTUATION)
        }
        return text
    }

    /** Removes leading articles so "open the camera" becomes "camera". */
    fun stripLeadingArticles(input: String): String {
        var text = input.trim(*EDGE_PUNCTUATION)
        var stripped = true
        while (stripped) {
            stripped = false
            val lower = text.lowercase(Locale.ROOT)
            for (article in listOf("the ", "my ", "a ", "an ")) {
                if (lower.startsWith(article) && text.length > article.length) {
                    text = text.substring(article.length).trim(*EDGE_PUNCTUATION)
                    stripped = true
                    break
                }
            }
        }
        return text
    }

    /** Removes a trailing "app"/"application" so "whatsapp app" becomes "whatsapp". */
    fun stripTrailingAppWord(input: String): String {
        val words = input.split(' ').filter { it.isNotBlank() }.toMutableList()
        if (words.size > 1) {
            val last = words.last().lowercase(Locale.ROOT)
            if (last == "app" || last == "application") words.removeAt(words.lastIndex)
        }
        return words.joinToString(" ")
    }
}
