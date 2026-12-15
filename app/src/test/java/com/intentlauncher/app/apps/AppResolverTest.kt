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
    fun `photos resolves google photos directly even when gallery is installed`() {
        val result = resolver.resolve("photos", listOf(googlePhotos, gallery))
        assertTrue(result is AppResolution.ExactMatch)
        val exact = result as AppResolution.ExactMatch
        assertEquals(googlePhotos, exact.app)
        assertEquals(MatchKind.ALIAS, exact.candidate.kind)
    }

    @Test
    fun `gallery resolves nothing gallery directly even when photos is installed`() {
        val result = resolver.resolve("gallery", listOf(googlePhotos, gallery))
        assertTrue(result is AppResolution.ExactMatch)
        val exact = result as AppResolution.ExactMatch
        assertEquals(gallery, exact.app)
        assertEquals(MatchKind.ALIAS, exact.candidate.kind)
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

    @Test
    fun `longer missing app name never launches a shorter installed app`() {
        val phone = app("com.google.android.dialer", "Phone")
        val result = resolver.resolve("phonepe", listOf(phone))
        assertTrue(result is AppResolution.NotFound)
    }

    @Test
    fun `google pay is not satisfied by the google app`() {
        val google = app("com.google.android.googlequicksearchbox", "Google")
        val result = resolver.resolve("google pay", listOf(google))
        assertTrue(result is AppResolution.NotFound)
    }

    @Test
    fun `package alias resolves an app whose label differs`() {
        val localizedMusic = app("com.google.android.apps.youtube.music", "YT Music")
        val result = resolver.resolve("youtube music", listOf(youtube, localizedMusic))
        assertTrue(result is AppResolution.ExactMatch)
        val exact = result as AppResolution.ExactMatch
        assertEquals(localizedMusic, exact.app)
        assertEquals(MatchKind.ALIAS, exact.candidate.kind)
    }

    @Test
    fun `exact package name resolves the app`() {
        val result = resolver.resolve("com.whatsapp", listOf(whatsApp))
        assertTrue(result is AppResolution.ExactMatch)
        val exact = result as AppResolution.ExactMatch
        assertEquals(whatsApp, exact.app)
        assertEquals(MatchKind.EXACT_PACKAGE, exact.candidate.kind)
    }

    @Test
    fun `movie and tv phrases resolve the Watched app`() {
        val watched = app("com.watched.mobile", "Watched")
        listOf(
            "watched",
            "movie",
            "movies",
            "tv shows",
            "web series",
        ).forEach { query ->
            val result = resolver.resolve(query, listOf(whatsApp, youtube, watched))
            assertTrue("Expected Watched for $query", result is AppResolution.ExactMatch)
            assertEquals(watched, (result as AppResolution.ExactMatch).app)
        }
    }

    @Test
    fun `browser resolves to the preferred default browser`() {
        val aerium = app("com.aeriumbrowser.android", "Aerium")
        val result = resolver.resolve(
            "browser",
            listOf(chrome, aerium),
            preferredBrowserPackage = aerium.packageName,
        )
        assertTrue(result is AppResolution.ExactMatch)
        assertEquals(aerium, (result as AppResolution.ExactMatch).app)
    }

    @Test
    fun `browser falls back to the alias when no preference is available`() {
        val result = resolver.resolve("browser", listOf(chrome))
        assertTrue(result is AppResolution.ExactMatch)
        assertEquals(chrome, (result as AppResolution.ExactMatch).app)
    }

    @Test
    fun `browser resolves chrome when chrome is the system default`() {
        val aerium = app("com.aeriumbrowser.android", "Aerium")
        val result = resolver.resolve(
            "browser",
            listOf(chrome, aerium),
            preferredBrowserPackage = chrome.packageName,
            browserPackages = listOf(chrome.packageName, aerium.packageName),
        )
        assertTrue(result is AppResolution.ExactMatch)
        assertEquals(chrome, (result as AppResolution.ExactMatch).app)
    }

    @Test
    fun `browser resolves the only installed handler when no default is set`() {
        val aerium = app("com.aeriumbrowser.android", "Aerium")
        val result = resolver.resolve(
            "browser",
            listOf(chrome, aerium),
            preferredBrowserPackage = null,
            browserPackages = listOf(aerium.packageName),
        )
        assertTrue(result is AppResolution.ExactMatch)
        assertEquals(aerium, (result as AppResolution.ExactMatch).app)
    }

    @Test
    fun `browser asks when several handlers exist and no explicit default is set`() {
        val aerium = app("com.aeriumbrowser.android", "Aerium")
        val result = resolver.resolve(
            "web browser",
            listOf(chrome, aerium),
            preferredBrowserPackage = null,
            browserPackages = listOf(chrome.packageName, aerium.packageName),
        )
        assertTrue(result is AppResolution.Ambiguous)
        val ambiguous = result as AppResolution.Ambiguous
        assertEquals(setOf(chrome, aerium), ambiguous.candidates.map { it.app }.toSet())
    }

    @Test
    fun `a resolver activity package is not mistaken for a browser default`() {
        val aerium = app("com.aeriumbrowser.android", "Aerium")
        val result = resolver.resolve(
            "default browser",
            listOf(chrome, aerium),
            preferredBrowserPackage = "android",
            browserPackages = listOf(chrome.packageName, aerium.packageName),
        )
        assertTrue(result is AppResolution.Ambiguous)
        assertEquals(
            setOf(chrome, aerium),
            (result as AppResolution.Ambiguous).candidates.map { it.app }.toSet(),
        )
    }

    @Test
    fun `google resolves the google app even when chrome is also installed`() {
        val google = app("com.google.android.googlequicksearchbox", "Google")
        val result = resolver.resolve("google", listOf(google, chrome))
        assertTrue(result is AppResolution.ExactMatch)
        assertEquals(google, (result as AppResolution.ExactMatch).app)
    }

    @Test
    fun `jio resolves myjio rather than the carrier sim toolkit`() {
        val simToolkit = app("com.android.stk", "JIO")
        val myJio = app("com.jio.myjio", "MyJio")
        listOf("jio", "myjio", "my jio").forEach { query ->
            val result = resolver.resolve(query, listOf(simToolkit, myJio))
            assertTrue("Expected MyJio for $query", result is AppResolution.ExactMatch)
            assertEquals(myJio, (result as AppResolution.ExactMatch).app)
        }
    }

    @Test
    fun `aliases for apps installed on the device resolve their intended packages`() {
        val health = app("com.fitbit.FitbitMobile", "Health")
        val famApp = app("com.fampay.in", "FamApp")
        val findHub = app("com.google.android.apps.adm", "Find Hub")
        val notebook = app("com.google.android.apps.labs.language.tailwind", "Notebook")
        val flow = app("com.google.android.apps.labs.whisk", "Flow")
        val googleTv = app("com.google.android.videos", "Google TV")
        val pocketPal = app("com.pocketpalai", "PocketPal")
        val exteraGram = app("com.exteragram.messenger", "exteraGram")
        val aaBrowser = app("com.kododake.aabrowser.aaad_203824", "AABrowser")
        val breezy = app("org.breezyweather", "Weather")
        val nothingWeather = app("com.nothing.weather", "Weather")
        val installedHere = listOf(
            health, famApp, findHub, notebook, flow, googleTv, pocketPal,
            exteraGram, aaBrowser, breezy, nothingWeather,
        )

        val expected = mapOf(
            "fitbit" to health,
            "fampay" to famApp,
            "find my device" to findHub,
            "notebooklm" to notebook,
            "notebook lm" to notebook,
            "whisk" to flow,
            "google tv" to googleTv,
            "pocket pal" to pocketPal,
            "extera gram" to exteraGram,
            "aa browser" to aaBrowser,
            "breezy" to breezy,
            "breezy weather" to breezy,
            "nothing weather" to nothingWeather,
        )
        expected.forEach { (query, app) ->
            val result = resolver.resolve(query, installedHere, preferredBrowserPackage = null)
            assertTrue("Expected ${app.label} for $query, got $result", result is AppResolution.ExactMatch)
            assertEquals(app, (result as AppResolution.ExactMatch).app)
        }
    }

    @Test
    fun `two apps with the same weather label are ambiguous unless disambiguated`() {
        val breezy = app("org.breezyweather", "Weather")
        val nothingWeather = app("com.nothing.weather", "Weather")
        val result = resolver.resolve("weather", listOf(breezy, nothingWeather))
        assertTrue(result is AppResolution.Ambiguous)
        assertEquals(
            setOf(breezy, nothingWeather),
            (result as AppResolution.Ambiguous).candidates.map { it.app }.toSet(),
        )
    }

    @Test
    fun `youtube and netflix still resolve when car variants are installed`() {
        val youtubeCar = app("com.google.android.youtube.car", "YouTube (Car)")
        val netflix = app("com.netflix.mediaclient", "Netflix")
        val netflixCar = app("com.netflix.mediaclient.car", "Netflix (Car)")
        val installedHere = listOf(youtube, youtubeCar, netflix, netflixCar)

        val ytResult = resolver.resolve("youtube", installedHere)
        assertTrue(ytResult is AppResolution.ExactMatch)
        assertEquals(youtube, (ytResult as AppResolution.ExactMatch).app)

        val nfResult = resolver.resolve("netflix", installedHere)
        assertTrue(nfResult is AppResolution.ExactMatch)
        assertEquals(netflix, (nfResult as AppResolution.ExactMatch).app)
    }
}
