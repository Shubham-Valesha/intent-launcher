package com.intentlauncher.app.apps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppResolverTest {

    private val resolver = AppResolver()

    private fun app(packageName: String, label: String, launchable: Boolean = true) =
        InstalledApp(packageName, label, hasLaunchIntent = launchable)

    private val whatsApp = app("com.whatsapp", "WhatsApp")
    private val whatsAppBusiness = app("com.whatsapp.w4b", "WhatsApp Business")
    private val youtube = app("com.google.android.youtube", "YouTube")
    private val youtubeMusic = app("com.google.android.apps.youtube.music", "YouTube Music")
    private val spotify = app("com.spotify.music", "Spotify")
    private val music = app("com.voxtrona.music", "Music")
    private val chrome = app("com.android.chrome", "Chrome")
    private val maps = app("com.google.android.apps.maps", "Google Maps")
    private val googlePhotos = app("com.google.android.apps.photos", "Photos")
    private val gallery = app("com.android.gallery3d", "Gallery")
    private val googleCalendar = app("com.google.android.calendar", "Calendar")

    private val installed = listOf(
        whatsApp,
        whatsAppBusiness,
        youtube,
        youtubeMusic,
        spotify,
        music,
        chrome,
        maps,
    )

    @Test
    fun `exact label resolves immediately`() {
        val result = resolver.resolve("WhatsApp", installed)
        assertTrue(result is AppResolution.ExactMatch)
        assertEquals(whatsApp, (result as AppResolution.ExactMatch).app)
    }

    @Test
    fun `matching is case insensitive`() {
        val result = resolver.resolve("WHATSAPP", installed)
        assertTrue(result is AppResolution.ExactMatch)
        assertEquals(whatsApp, (result as AppResolution.ExactMatch).app)
    }

    @Test
    fun `alias resolves even when the label differs`() {
        val result = resolver.resolve("yt", installed)
        assertTrue(result is AppResolution.ExactMatch)
        assertEquals(youtube, (result as AppResolution.ExactMatch).app)
    }

    @Test
    fun `alias maps to google maps`() {
        val result = resolver.resolve("maps", installed)
        assertTrue(result is AppResolution.ExactMatch)
        assertEquals(maps, (result as AppResolution.ExactMatch).app)
    }

    @Test
    fun `multi word exact label wins over a shorter app`() {
        val result = resolver.resolve("youtube music", installed)
        assertTrue(result is AppResolution.ExactMatch)
        assertEquals(youtubeMusic, (result as AppResolution.ExactMatch).app)
    }

    @Test
    fun `youtube still wins when youtube music is installed`() {
        val result = resolver.resolve("youtube", installed)
        assertTrue(result is AppResolution.ExactMatch)
        assertEquals(youtube, (result as AppResolution.ExactMatch).app)
    }

    @Test
    fun `similar names do not make an exact request ambiguous`() {
        val result = resolver.resolve("whatsapp", installed)
        assertTrue(result is AppResolution.ExactMatch)
        assertEquals(whatsApp, (result as AppResolution.ExactMatch).app)
    }

    @Test
    fun `generic music request becomes ambiguous`() {
        val result = resolver.resolve("music", installed)
        assertTrue(result is AppResolution.Ambiguous)
        val labels = (result as AppResolution.Ambiguous).candidates.map { it.app.label }
        assertTrue(labels.contains("YouTube Music"))
        assertTrue(labels.contains("Music"))
    }

    @Test
    fun `music with one plausible candidate resolves as a single match`() {
        val result = resolver.resolve("music", listOf(youtubeMusic))
        assertTrue(result is AppResolution.SingleMatch)
        assertEquals(youtubeMusic, (result as AppResolution.SingleMatch).app)
    }

    @Test
    fun `equal score candidates are ambiguous`() {
        val player = app("com.example.player", "Music Player")
        val box = app("com.example.box", "Music Box")
        val result = resolver.resolve("music", listOf(player, box))
        assertTrue(result is AppResolution.Ambiguous)
        assertEquals(2, (result as AppResolution.Ambiguous).candidates.size)
    }

    @Test
    fun `prefix match is reliable when unique`() {
        val result = resolver.resolve("whatsa", listOf(whatsApp))
        assertTrue(result is AppResolution.SingleMatch)
        assertEquals(whatsApp, (result as AppResolution.SingleMatch).app)
    }

    @Test
    fun `weak partial match never launches`() {
        val result = resolver.resolve("tube", listOf(youtube))
        assertTrue(result is AppResolution.NotFound)
        val notFound = result as AppResolution.NotFound
        assertEquals(youtube, notFound.nearby.first())
    }

    @Test
    fun `unrelated request is not found`() {
        val result = resolver.resolve("something useful", installed)
        assertTrue(result is AppResolution.NotFound)
    }

    @Test
    fun `missing app is not found`() {
        val result = resolver.resolve("Spotify", listOf(whatsApp, youtube))
        assertTrue(result is AppResolution.NotFound)
    }

    @Test
    fun `empty requests are not found`() {
        assertTrue(resolver.resolve("", installed) is AppResolution.NotFound)
        assertTrue(resolver.resolve("   ", installed) is AppResolution.NotFound)
        assertTrue(resolver.resolve("?!", installed) is AppResolution.NotFound)
    }

    @Test
    fun `apps without a launch intent are ignored`() {
        val disabled = app("com.spotify.music", "Spotify", launchable = false)
        assertTrue(resolver.resolve("spotify", listOf(disabled)) is AppResolution.NotFound)
    }

    @Test
    fun `duplicate package entries are collapsed`() {
        val duplicated = listOf(whatsApp, whatsApp.copy(label = "WhatsApp duplicate"))
        val result = resolver.resolve("whatsapp", duplicated)
        assertTrue(result is AppResolution.ExactMatch)
        assertEquals(whatsApp.packageName, (result as AppResolution.ExactMatch).app.packageName)
    }

    @Test
    fun `google photos alias resolves the photos app even with a gallery installed`() {
        val result = resolver.resolve("google photos", listOf(googlePhotos, gallery))
        assertTrue(result is AppResolution.ExactMatch)
        val exact = result as AppResolution.ExactMatch
        assertEquals(googlePhotos, exact.app)
        assertEquals(MatchKind.ALIAS, exact.candidate.kind)
    }

    @Test
    fun `photos alias still resolves the photos app when it is the only match`() {
        val result = resolver.resolve("photos", listOf(googlePhotos))
        assertTrue(result is AppResolution.ExactMatch)
        assertEquals(googlePhotos, (result as AppResolution.ExactMatch).app)
    }

    @Test
    fun `photos request is ambiguous when gallery is also installed`() {
        val result = resolver.resolve("photos", listOf(googlePhotos, gallery))
        assertTrue(result is AppResolution.Ambiguous)
        val ambiguous = result as AppResolution.Ambiguous
        assertEquals(
            setOf(googlePhotos, gallery),
            ambiguous.candidates.map { it.app }.toSet(),
        )
    }

    @Test
    fun `google calendar alias resolves the calendar app`() {
        val result = resolver.resolve("google calendar", listOf(googleCalendar))
        assertTrue(result is AppResolution.ExactMatch)
        val exact = result as AppResolution.ExactMatch
        assertEquals(googleCalendar, exact.app)
        assertEquals(MatchKind.ALIAS, exact.candidate.kind)
    }

    @Test
    fun `calendar alias still resolves the calendar app`() {
        val result = resolver.resolve("calendar", listOf(googleCalendar))
        assertTrue(result is AppResolution.ExactMatch)
        assertEquals(googleCalendar, (result as AppResolution.ExactMatch).app)
    }
}
