package com.intentlauncher.app.intent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for the deterministic intent engine.
 * These run on the plain JVM (no device, no Robolectric).
 */
class IntentParserTest {

    private val parser = IntentParser()

    @Test
    fun `open whatsapp is an application intent`() {
        val result = parser.parse("Open WhatsApp")
        assertTrue(result is LauncherIntent.OpenApplication)
        assertEquals(IntentType.OPEN_APPLICATION, result.type)
        assertEquals("WhatsApp", (result as LauncherIntent.OpenApplication).appQuery)
    }

    @Test
    fun `launch youtube is an application intent`() {
        val result = parser.parse("Launch YouTube")
        assertTrue(result is LauncherIntent.OpenApplication)
        assertEquals("YouTube", (result as LauncherIntent.OpenApplication).appQuery)
    }

    @Test
    fun `open chrome is an application intent`() {
        val result = parser.parse("Open Chrome")
        assertTrue(result is LauncherIntent.OpenApplication)
        assertEquals("Chrome", (result as LauncherIntent.OpenApplication).appQuery)
    }

    @Test
    fun `open camera is normalised to the camera target`() {
        val result = parser.parse("Open Camera")
        assertTrue(result is LauncherIntent.OpenApplication)
        assertEquals(IntentParser.CAMERA_TARGET, (result as LauncherIntent.OpenApplication).appQuery)
    }

    @Test
    fun `take a photo is an application intent for the camera`() {
        val result = parser.parse("Take a photo")
        assertTrue(result is LauncherIntent.OpenApplication)
        assertEquals(IntentParser.CAMERA_TARGET, (result as LauncherIntent.OpenApplication).appQuery)
    }

    @Test
    fun `search for ai news extracts the query`() {
        val result = parser.parse("Search for AI news")
        assertTrue(result is LauncherIntent.WebSearch)
        assertEquals(IntentType.WEB_SEARCH, result.type)
        assertEquals("AI news", (result as LauncherIntent.WebSearch).query)
    }

    @Test
    fun `google best restaurants in surat extracts the query`() {
        val result = parser.parse("Google best restaurants in Surat")
        assertTrue(result is LauncherIntent.WebSearch)
        assertEquals("best restaurants in Surat", (result as LauncherIntent.WebSearch).query)
    }

    @Test
    fun `find android development tutorials extracts the query`() {
        val result = parser.parse("Find Android development tutorials")
        assertTrue(result is LauncherIntent.WebSearch)
        assertEquals("Android development tutorials", (result as LauncherIntent.WebSearch).query)
    }

    @Test
    fun `parsing is case insensitive`() {
        val result = parser.parse("OPEN WHATSAPP")
        assertTrue(result is LauncherIntent.OpenApplication)
        assertEquals("WHATSAPP", (result as LauncherIntent.OpenApplication).appQuery)
    }

    @Test
    fun `polite filler words are ignored`() {
        val result = parser.parse("Please can you open YouTube")
        assertTrue(result is LauncherIntent.OpenApplication)
        assertEquals("YouTube", (result as LauncherIntent.OpenApplication).appQuery)
    }

    @Test
    fun `leading article is ignored`() {
        val result = parser.parse("open the camera")
        assertTrue(result is LauncherIntent.OpenApplication)
        assertEquals(IntentParser.CAMERA_TARGET, (result as LauncherIntent.OpenApplication).appQuery)
    }

    @Test
    fun `natural phrasing maps to an application intent`() {
        val result = parser.parse("I want to watch YouTube")
        assertTrue(result is LauncherIntent.OpenApplication)
        assertEquals("YouTube", (result as LauncherIntent.OpenApplication).appQuery)
    }

    @Test
    fun `search keeps special characters in the query`() {
        val result = parser.parse("Search for C++ and Kotlin?")
        assertTrue(result is LauncherIntent.WebSearch)
        assertEquals("C++ and Kotlin", (result as LauncherIntent.WebSearch).query)
    }

    @Test
    fun `a clear request with no local handler becomes a search`() {
        val result = parser.parse("Write a poem about the rain")
        assertTrue(result is LauncherIntent.WebSearch)
        assertEquals("Write a poem about the rain", (result as LauncherIntent.WebSearch).query)
    }

    @Test
    fun `questions become a search for the exact words`() {
        val question = parser.parse("What is a black hole?")
        assertTrue(question is LauncherIntent.WebSearch)
        assertEquals("What is a black hole", (question as LauncherIntent.WebSearch).query)

        val howTo = parser.parse("how do i learn kotlin")
        assertTrue(howTo is LauncherIntent.WebSearch)
        assertEquals("how do i learn kotlin", (howTo as LauncherIntent.WebSearch).query)
    }

    @Test
    fun `research phrases become a search`() {
        val result = parser.parse("Best restaurants in Surat")
        assertTrue(result is LauncherIntent.WebSearch)
        assertEquals("Best restaurants in Surat", (result as LauncherIntent.WebSearch).query)
    }

    @Test
    fun `open verbs still win over the web request tier`() {
        val result = parser.parse("Watch YouTube")
        assertTrue(result is LauncherIntent.OpenApplication)
        assertEquals("YouTube", (result as LauncherIntent.OpenApplication).appQuery)
    }

    @Test
    fun `bare words are still treated as app names, not searches`() {
        val result = parser.parse("weather")
        assertTrue(result is LauncherIntent.OpenApplication)
        assertEquals("weather", (result as LauncherIntent.OpenApplication).appQuery)
    }

    @Test
    fun `unknown sentence returns unknown`() {
        val result = parser.parse("Do something cool")
        assertEquals(IntentType.UNKNOWN, result.type)
        assertEquals(LauncherIntent.Unknown, result)
    }

    @Test
    fun `search verb without a query returns unknown`() {
        val result = parser.parse("Search for")
        assertEquals(IntentType.UNKNOWN, result.type)
    }

    @Test
    fun `open verb without a target returns unknown`() {
        val result = parser.parse("Open")
        assertEquals(IntentType.UNKNOWN, result.type)
    }

    @Test
    fun `blank input returns unknown`() {
        assertEquals(IntentType.UNKNOWN, parser.parse("").type)
        assertEquals(IntentType.UNKNOWN, parser.parse("   ").type)
        assertEquals(IntentType.UNKNOWN, parser.parse("please").type)
    }

    @Test
    fun `bare app name is treated as an application`() {
        val result = parser.parse("YouTube")
        assertTrue(result is LauncherIntent.OpenApplication)
        assertEquals("YouTube", (result as LauncherIntent.OpenApplication).appQuery)
    }
}
