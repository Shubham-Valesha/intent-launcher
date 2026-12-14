package com.intentlauncher.app.ui

import com.intentlauncher.app.apps.AppCatalog
import com.intentlauncher.app.apps.AppResolution
import com.intentlauncher.app.apps.AppResolver
import com.intentlauncher.app.apps.InstalledApp
import com.intentlauncher.app.intent.IntentParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SuggestionBuilderTest {

    private class FakeCatalog(private val apps: List<InstalledApp>) : AppCatalog {
        private val resolver = AppResolver()
        override fun allApps(): List<InstalledApp> = apps
        override fun resolve(query: String): AppResolution = resolver.resolve(query, apps)
        override fun findApp(packageName: String): InstalledApp? =
            apps.firstOrNull { it.packageName == packageName }
    }

    private val parser = IntentParser()
    private val whatsApp = InstalledApp("com.whatsapp", "WhatsApp")
    private val youtube = InstalledApp("com.google.android.youtube", "YouTube")
    private val chrome = InstalledApp("com.android.chrome", "Chrome")
    private val maps = InstalledApp("com.google.android.apps.maps", "Google Maps")

    private fun suggestions(apps: List<InstalledApp>): List<Suggestion> =
        SuggestionBuilder.build(IntentUiState.DEFAULT_SUGGESTIONS, parser, FakeCatalog(apps))

    @Test
    fun `installed defaults keep their real icon package`() {
        val result = suggestions(listOf(whatsApp, youtube))

        assertEquals(
            "com.whatsapp",
            result.first { it.label == "Open WhatsApp" }.iconPackage,
        )
        assertEquals(
            "com.google.android.youtube",
            result.first { it.label == "Open YouTube" }.iconPackage,
        )
    }

    @Test
    fun `suggestions for missing apps disappear`() {
        val labels = suggestions(listOf(chrome, maps)).map { it.label }
        assertFalse(labels.contains("Open WhatsApp"))
        assertFalse(labels.contains("Open YouTube"))
    }

    @Test
    fun `camera suggestion survives without a camera in the launcher list`() {
        val result = suggestions(emptyList())
        val camera = result.first { it.label == "Take a photo" }
        assertNull(camera.iconPackage)
    }

    @Test
    fun `search suggestion is always available and prefill only`() {
        val search = suggestions(emptyList()).first { it.label == "Search Google" }
        assertTrue(search.prefillOnly)
    }

    @Test
    fun `fallback app chips fill a sparse suggestion row`() {
        val labels = suggestions(listOf(chrome, maps)).map { it.label }
        assertTrue(labels.contains("Open Chrome"))
        assertTrue(labels.contains("Open Google Maps"))
    }

    @Test
    fun `empty device still renders useful chips`() {
        val result = suggestions(emptyList())
        assertEquals(listOf("Take a photo", "Search Google"), result.map { it.label })
    }
}
