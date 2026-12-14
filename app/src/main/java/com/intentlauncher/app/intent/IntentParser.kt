package com.intentlauncher.app.intent

import java.util.Locale

/**
 * Deterministic, fully local intention parser.
 *
 * Version 0.1 deliberately uses ordered keyword rules instead of an AI model:
 * it is instant, offline, predictable and easy to unit test. The parser only
 * turns text into a typed intention — it never touches Android APIs, the UI or
 * installed applications. Resolution happens later in [com.intentlauncher.app.apps.AppRepository].
 */
class IntentParser {

    fun parse(rawInput: String): LauncherIntent {
        val text = TextNormalizer.stripPoliteness(rawInput)
        if (text.isBlank()) return LauncherIntent.Unknown

        val lower = text.lowercase(Locale.ROOT)

        // "Take a photo", "snap a picture", "selfie" -> camera.
        if (matchesCameraRequest(lower)) {
            return LauncherIntent.OpenApplication(CAMERA_TARGET)
        }

        consumeVerb(lower, OPEN_VERBS)?.let { verb ->
            val rawTarget = text.substring(verb.length).trim()
            var target = TextNormalizer.stripLeadingArticles(rawTarget)
            target = TextNormalizer.stripTrailingAppWord(target).trim()
            if (target.isBlank()) return LauncherIntent.Unknown

            val normalizedTarget = TextNormalizer.normalize(target)
            if (normalizedTarget in CAMERA_TARGETS) {
                return LauncherIntent.OpenApplication(CAMERA_TARGET)
            }
            // "open google" is ambiguous, but as an app request Chrome is the best local guess.
            return LauncherIntent.OpenApplication(target)
        }

        consumeVerb(lower, SEARCH_VERBS)?.let { verb ->
            val query = cleanSearchQuery(text.substring(verb.length))
            return if (query.isBlank()) LauncherIntent.Unknown else LauncherIntent.WebSearch(query)
        }

        // A single bare word is almost always an app name ("YouTube").
        // Longer phrases without an action word are ambiguous -> UNKNOWN.
        val singleWord = text.trim()
        return if (singleWord.split(' ').size == 1 && !isVerbOrCameraWord(singleWord)) {
            LauncherIntent.OpenApplication(singleWord)
        } else {
            LauncherIntent.Unknown
        }
    }

    private fun isVerbOrCameraWord(word: String): Boolean {
        val normalized = TextNormalizer.normalize(word)
        return normalized in OPEN_VERBS ||
            normalized in SEARCH_VERBS ||
            normalized in CAMERA_TARGETS ||
            CAMERA_PHRASES.any { it == normalized }
    }

    /**
     * Returns the length of the matched verb phrase (longest match first) when it
     * is followed by a space, or null. Verbs are matched on word boundaries so
     * "open" never matches inside "opensource".
     */
    private fun consumeVerb(lower: String, verbs: List<String>): String? =
        verbs.sortedByDescending { it.length }
            .firstOrNull { lower.startsWith("$it ") }

    private fun cleanSearchQuery(raw: String): String {
        var text = raw.trim().trim(' ', '.', ',', '!', '?', ';', ':', '"', '\'')
        val fillers = listOf("the web for", "the web", "for", "about")
        var changed = true
        while (changed && text.isNotBlank()) {
            changed = false
            val lower = text.lowercase(Locale.ROOT)
            for (filler in fillers) {
                if (lower == filler) return ""
                if (lower.startsWith("$filler ")) {
                    text = text.substring(filler.length).trim()
                    changed = true
                    break
                }
            }
        }
        return text.trim(' ', '.', ',', '!', '?', ';', ':', '"', '\'')
    }

    private fun matchesCameraRequest(lower: String): Boolean =
        CAMERA_PHRASES.any { phrase -> lower == phrase || lower.startsWith("$phrase ") }

    companion object {
        const val CAMERA_TARGET = "camera"

        private val CAMERA_PHRASES = listOf(
            "take a photo",
            "take photo",
            "take photos",
            "take a picture",
            "take picture",
            "take pictures",
            "take a pic",
            "take pic",
            "snap a photo",
            "snap a picture",
            "snap photo",
            "click a photo",
            "click a picture",
            "click photo",
            "shoot a photo",
            "take a selfie",
            "take selfie",
            "open the camera",
            "open camera",
            "open camera app",
        )

        private val CAMERA_TARGETS = setOf(
            "camera", "camera app", "photos", "photo", "picture", "pictures",
            "selfie", "photograph", "dslr",
        )

        /** Verbs that mean "bring an installed app to the foreground". */
        private val OPEN_VERBS = listOf(
            "open",
            "launch",
            "start",
            "run",
            "fire up",
            "pull up",
            "bring up",
            "go to",
            "switch to",
            "watch",
            "use",
        )

        /** Verbs that mean "search the web". */
        private val SEARCH_VERBS = listOf(
            "search the web for",
            "search the web",
            "search google for",
            "google search for",
            "search for",
            "look up",
            "look for",
            "browse for",
            "web search for",
            "web search",
            "search",
            "google",
            "find",
            "browse",
        )
    }
}
