package com.intentlauncher.app.intent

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
    }
}
