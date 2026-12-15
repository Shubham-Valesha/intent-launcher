package com.intentlauncher.app.intent

import com.intentlauncher.app.apps.AppAliases
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v0.2 natural-language regressions. The original 0.1 tests are untouched and
 * still live in [IntentParserTest].
 */
class IntentParserV2Test {

    private val parser = IntentParser()

    private fun appQuery(input: String): String {
        val result = parser.parse(input)
        assertTrue("Expected an app intent for: $input", result is LauncherIntent.OpenApplication)
        return (result as LauncherIntent.OpenApplication).appQuery
    }

    private fun webQuery(input: String): String {
        val result = parser.parse(input)
        assertTrue("Expected a web search for: $input", result is LauncherIntent.WebSearch)
        return (result as LauncherIntent.WebSearch).query
    }

    @Test
    fun `polite question still opens the named app`() {
        assertEquals("WhatsApp", appQuery("Can you open WhatsApp?"))
    }

    @Test
    fun `please and trailing punctuation are ignored`() {
        assertEquals("Chrome", appQuery("Please launch Chrome."))
    }

    @Test
    fun `i need without a verb opens the named app`() {
        assertEquals("YouTube", appQuery("I need YouTube."))
    }

    @Test
    fun `i need to open also works`() {
        assertEquals("YouTube", appQuery("I need to open YouTube"))
    }

    @Test
    fun `vague watch target never becomes an app launch`() {
        assertEquals(IntentType.UNKNOWN, parser.parse("I want to watch something.").type)
        assertEquals(IntentType.UNKNOWN, parser.parse("open something").type)
    }

    @Test
    fun `photograph phrasing opens the camera`() {
        assertEquals(IntentParser.CAMERA_TARGET, appQuery("Take a photograph."))
        assertEquals(IntentParser.CAMERA_TARGET, appQuery("take photograph"))
    }

    @Test
    fun `open the camera application opens the camera`() {
        assertEquals(IntentParser.CAMERA_TARGET, appQuery("Open the camera application."))
    }

    @Test
    fun `extra words after open camera are kept as the app name`() {
        assertEquals("camera scanner", appQuery("Open camera scanner"))
        assertEquals(IntentParser.CAMERA_TARGET, appQuery("open camera app"))
        assertEquals(IntentParser.CAMERA_TARGET, appQuery("open the camera app"))
    }

    @Test
    fun `search after politeness keeps the query words`() {
        assertEquals("the latest AI news", webQuery("Search for the latest AI news."))
    }

    @Test
    fun `find tutorials remains a web search`() {
        assertEquals("Android development tutorials", webQuery("Find Android development tutorials."))
    }

    @Test
    fun `app name inside a search stays a search`() {
        assertEquals("Spotify alternatives", webQuery("Search for Spotify alternatives"))
    }

    @Test
    fun `named app with open verb stays an app launch`() {
        assertEquals("Spotify", appQuery("Open Spotify"))
    }

    @Test
    fun `bare app name remains an app launch`() {
        assertEquals("Spotify", appQuery("Spotify"))
    }

    @Test
    fun `multi word app names are preserved`() {
        assertEquals("youtube music", appQuery("open youtube music"))
        assertEquals("google maps", appQuery("launch google maps"))
    }

    @Test
    fun `empty and filler input never executes anything`() {
        assertEquals(IntentType.UNKNOWN, parser.parse("").type)
        assertEquals(IntentType.UNKNOWN, parser.parse("   ").type)
        assertEquals(IntentType.UNKNOWN, parser.parse("please").type)
        assertEquals(IntentType.UNKNOWN, parser.parse("?!").type)
        assertEquals(IntentType.UNKNOWN, parser.parse("###").type)
        assertEquals(IntentType.UNKNOWN, parser.parse("😀").type)
    }

    @Test
    fun `bare known multi word app names open the app instead of searching`() {
        val maps = parser.parse("Google Maps", knownAppPhrases = setOf("google maps"))
        assertTrue(maps is LauncherIntent.OpenApplication)
        assertEquals("Google Maps", (maps as LauncherIntent.OpenApplication).appQuery)

        val music = parser.parse("YouTube Music", knownAppPhrases = setOf("youtube music"))
        assertTrue(music is LauncherIntent.OpenApplication)
        assertEquals("YouTube Music", (music as LauncherIntent.OpenApplication).appQuery)

        // Unknown sentences still stay unknown.
        assertEquals(
            IntentType.UNKNOWN,
            parser.parse("Do something cool", knownAppPhrases = setOf("google maps")).type,
        )
    }

    @Test
    fun `open photos reaches the resolver instead of being rewritten to camera`() {
        assertEquals("photos", appQuery("open photos"))
        assertEquals("photos", appQuery("photos"))
        assertEquals("Google Photos", appQuery("open Google Photos"))
        assertEquals("gallery", appQuery("open gallery"))
    }

    @Test
    fun `watch movie phrasing keeps the movie target for the resolver`() {
        assertEquals("movies", appQuery("watch movies"))
        assertEquals("movie", appQuery("watch a movie"))
        assertEquals("tv shows", appQuery("watch tv shows"))
    }

    @Test
    fun `watched aliases do not override explicit web searches`() {
        val aliases = AppAliases.knownAliases()

        assertEquals(
            "Watched",
            (parser.parse("open Watched", aliases) as LauncherIntent.OpenApplication).appQuery,
        )
        assertEquals(
            "movies",
            (parser.parse("watch movies", aliases) as LauncherIntent.OpenApplication).appQuery,
        )

        assertEquals(
            "movies",
            (parser.parse("search for movies", aliases) as LauncherIntent.WebSearch).query,
        )
        assertEquals(
            "best TV shows of 2026",
            (parser.parse("best TV shows of 2026", aliases) as LauncherIntent.WebSearch).query,
        )
        assertEquals(
            "web series",
            (parser.parse("search for web series", aliases) as LauncherIntent.WebSearch).query,
        )
        assertEquals(
            "movies near me",
            (parser.parse("find movies near me", aliases) as LauncherIntent.WebSearch).query,
        )
    }
}
