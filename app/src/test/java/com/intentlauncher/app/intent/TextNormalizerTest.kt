package com.intentlauncher.app.intent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextNormalizerTest {

    @Test
    fun `normalize lowercases and strips punctuation`() {
        assertEquals("google maps", TextNormalizer.normalize("Google Maps"))
        assertEquals("whatsapp", TextNormalizer.normalize("  WhatsApp!! "))
        assertEquals("x twitter", TextNormalizer.normalize("X (Twitter)"))
    }

    @Test
    fun `politeness is stripped`() {
        assertEquals("open YouTube", TextNormalizer.stripPoliteness("Please open YouTube"))
        assertEquals("open youtube", TextNormalizer.stripPoliteness("hey, open youtube!"))
        assertEquals("open YouTube", TextNormalizer.stripPoliteness("Hi! open YouTube"))
        assertEquals("", TextNormalizer.stripPoliteness("please"))
    }

    @Test
    fun `articles and trailing app word are stripped`() {
        assertEquals("camera", TextNormalizer.stripLeadingArticles("the camera"))
        assertEquals("whatsapp", TextNormalizer.stripTrailingAppWord("whatsapp app"))
        assertEquals("youtube", TextNormalizer.stripTrailingAppWord("youtube"))
    }

    @Test
    fun `normalization of indian language labels keeps words intact`() {
        assertTrue(TextNormalizer.normalize("JioTV").contains("jiotv"))
    }
}
