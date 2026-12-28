package com.intentlauncher.app.intent

import com.intentlauncher.app.calculator.CalculatorInterpreter
import com.intentlauncher.app.calculator.CopyStep
import java.util.Locale

/**
 * Deterministic, fully local intention parser.
 *
 * Version 0.1 deliberately uses ordered keyword rules instead of an AI model:
 * it is instant, offline, predictable and easy to unit test. The parser only
 * turns text into a typed intention — it never touches Android APIs, the UI or
 * installed applications. Resolution happens later in [com.intentlauncher.app.apps.AppRepository].
 */
class IntentParser(
    private val calculatorInterpreter: CalculatorInterpreter = CalculatorInterpreter(),
    private val everydayActions: EverydayActionParser = EverydayActionParser(),
) {

    /**
     * @param knownAppPhrases normalized installed app labels and known app
     * aliases. Supplying them lets bare multi-word app names such as
     * "Google Maps" or "YouTube Music" open the app instead of being mistaken
     * for a search or an unclear request.
     */
    fun parse(rawInput: String, knownAppPhrases: Set<String> = emptySet()): LauncherIntent {
        MessageParser.parse(rawInput)?.let { return it }
        val text = TextNormalizer.stripPoliteness(rawInput)
        if (text.isBlank()) return LauncherIntent.Unknown

        val lower = text.lowercase(Locale.ROOT)

        // Specific everyday action phrases ("set a timer for 15 minutes",
        // "wake me up at 6:30 AM") run before generic open/search verbs but are
        // anchored tightly enough that "open timer" or "search for a timer app"
        // still keeps its original app/search behavior.
        everydayActions.parse(text)?.let { return it }

        consumeVerb(lower, OPEN_VERBS)?.let { verb ->
            val rawTarget = text.substring(verb.length).trim()
            val target = TextNormalizer.stripTrailingAppWord(
                TextNormalizer.stripLeadingArticles(rawTarget)
            ).trim()
            if (target.isBlank()) return LauncherIntent.Unknown

            val normalizedTarget = TextNormalizer.normalize(target)
            // "I want to watch something" names no app. Guessing here would
            // launch an unrelated app, so stay honest and ask instead.
            if (normalizedTarget in VAGUE_TARGETS) return LauncherIntent.Unknown
            // "Open camera" / "open the camera app" normalise to the camera
            // target. Longer names such as "camera scanner" stay intact so an
            // installed app can match instead of the system camera.
            if (normalizedTarget == CAMERA_TARGET) {
                return LauncherIntent.OpenApplication(CAMERA_TARGET)
            }
            // Aliases such as "photos" must reach the resolver so an installed
            // Photos/Gallery app wins over the camera fallback.
            return LauncherIntent.OpenApplication(target)
        }

        // "Take a photo", "snap a picture", "selfie" -> camera.
        if (matchesCameraRequest(lower)) {
            return LauncherIntent.OpenApplication(CAMERA_TARGET)
        }

        // A bare multi-word known app name ("Google Maps", "YouTube Music",
        // "Play Store") is an app request, even when its first word is also a
        // search verb. Single words are handled by the rule below.
        val normalizedWhole = TextNormalizer.normalize(text)
        if (normalizedWhole.contains(' ') &&
            normalizedWhole in knownAppPhrases
        ) {
            return LauncherIntent.OpenApplication(text)
        }

        consumeVerb(lower, SEARCH_VERBS)?.let { verb ->
            val query = cleanSearchQuery(text.substring(verb.length))
            return if (query.isBlank()) LauncherIntent.Unknown else LauncherIntent.WebSearch(query)
        }

        // Calculator phrases are handled by their own interpreter. This runs
        // after open/search verbs and known app names, so "open calculator",
        // "search for 2+2", and "best calculator app" keep their original
        // application/search behavior.
        val suffix = COPY_SUFFIX.find(text)
        val expression = suffix?.let { text.take(it.range.first) } ?: text
        calculatorInterpreter.interpret(expression)?.let { request ->
            val copyStep = suffix?.let {
                if (it.groupValues[1].equals("total", ignoreCase = true)) CopyStep.TOTAL else CopyStep.RESULT
            }
            return LauncherIntent.Calculate(request, copyStep)
        }

        // A clear request that no installed app can perform ("write a poem about
        // rain", "what is a black hole"). The intention is not unclear, so the
        // honest action is a search for exactly those words instead of claiming
        // the request was not understood.
        if (matchesWebRequest(lower)) {
            return LauncherIntent.WebSearch(tidyWebQuery(text))
        }

        // A single bare word is almost always an app name ("YouTube").
        // Longer phrases without an action word are ambiguous -> UNKNOWN.
        val singleWord = text.trim()
        val normalizedSingle = TextNormalizer.normalize(singleWord)
        return if (singleWord.split(' ').size == 1 &&
            normalizedSingle.isNotEmpty() &&
            !isVerbOrCameraWord(singleWord)
        ) {
            LauncherIntent.OpenApplication(singleWord)
        } else {
            LauncherIntent.Unknown
        }
    }

    private fun isVerbOrCameraWord(word: String): Boolean {
        val normalized = TextNormalizer.normalize(word)
        return normalized in OPEN_VERBS ||
            normalized in SEARCH_VERBS ||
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
        val fillers = listOf("the web for", "the web", "for", "about", "me")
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

    private fun matchesWebRequest(lower: String): Boolean =
        WEB_REQUEST_PHRASES.any { phrase -> lower == phrase || lower.startsWith("$phrase ") }

    /** Keeps the words the user chose; only drops dangling punctuation. */
    private fun tidyWebQuery(raw: String): String =
        raw.trim().trim(' ', ',', ';', ':', '.', '!', '?', '"', '\'')

    companion object {
        private val COPY_SUFFIX = Regex(
            """,? (?:and then|and|then) copy (?:the )?(total|result)$""",
            RegexOption.IGNORE_CASE,
        )

        const val CAMERA_TARGET = "camera"

        private val CAMERA_PHRASES = listOf(
            "take a photo",
            "take photo",
            "take photos",
            "take a photograph",
            "take photograph",
            "take photographs",
            "take a picture",
            "take picture",
            "take pictures",
            "take a pic",
            "take pic",
            "snap a photo",
            "snap a picture",
            "snap photo",
            "click a photo",
            "click a photograph",
            "click a picture",
            "click photo",
            "shoot a photo",
            "take a selfie",
            "take selfie",
            "open the camera",
            "open camera",
            "open camera app",
            "open the camera app",
        )

        /** Placeholder words that name no app. Never resolve these to a launch. */
        private val VAGUE_TARGETS = setOf(
            "something",
            "anything",
            "everything",
            "nothing",
            "stuff",
            "whatever",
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

        /**
         * Phrasings that ask for something only the web can do on-device: answer a
         * question, write or explain text, look up a price/place/recipe. No app
         * launch can satisfy them, and they are not ambiguous — so they become a
         * search for the user's exact words. Matched as whole-word prefixes only.
         */
        private val WEB_REQUEST_PHRASES = listOf(
            // Questions
            "what is",
            "what are",
            "what's",
            "whats",
            "who is",
            "who was",
            "when is",
            "when did",
            "where is",
            "where can i",
            "why is",
            "why do",
            "why does",
            "how do i",
            "how can i",
            "how does",
            "how to",
            "how much",
            "how many",
            "is it",
            "is there",
            "can you",
            "could you",
            "should i",
            "do i need",
            "difference between",
            // Writing, explaining, planning
            "write",
            "draft",
            "compose",
            "rewrite",
            "summarize",
            "summarise",
            "explain",
            "define",
            "describe",
            "translate",
            "calculate",
            "convert",
            "solve",
            "tell me",
            "show me",
            "teach me",
            "help me",
            "give me",
            "suggest",
            "recommend",
            "compare",
            "plan",
            "remind me",
            // Looking things up
            "best",
            "cheap",
            "top",
            "near me",
            "nearby",
            "directions to",
            "recipe for",
            "meaning of",
            "lyrics of",
            "price of",
            "news about",
            "latest",
            "weather in",
            "weather for",
            "weather forecast",
        )
    }
}
