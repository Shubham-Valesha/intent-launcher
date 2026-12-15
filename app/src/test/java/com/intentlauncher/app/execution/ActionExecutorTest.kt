package com.intentlauncher.app.execution

import com.intentlauncher.app.apps.AppAliases
import com.intentlauncher.app.apps.AppCatalog
import com.intentlauncher.app.apps.AppResolution
import com.intentlauncher.app.apps.AppResolver
import com.intentlauncher.app.apps.InstalledApp
import com.intentlauncher.app.intent.IntentParser
import com.intentlauncher.app.intent.LauncherIntent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActionExecutorTest {

    private class FakeCatalog(
        private val apps: List<InstalledApp>,
    ) : AppCatalog {
        private val resolver = AppResolver()
        override fun allApps(): List<InstalledApp> = apps
        override fun resolve(query: String): AppResolution = resolver.resolve(query, apps)
        override fun findApp(packageName: String): InstalledApp? =
            apps.firstOrNull { it.packageName == packageName }
    }

    private class FakeLauncher : ActionLauncher {
        val launched = mutableListOf<InstalledApp>()
        val urls = mutableListOf<String>()
        val storeQueries = mutableListOf<String>()
        var launchSucceeds = true
        var openUrlSucceeds = true
        var storeSucceeds = true
        var cameraSucceeds = true
        var cameraAttempts = 0

        override fun launchApp(app: InstalledApp): Boolean {
            launched += app
            return launchSucceeds
        }

        override fun openUrl(url: String): Boolean {
            urls += url
            return openUrlSucceeds
        }

        override fun findOnPlayStore(query: String): Boolean {
            storeQueries += query
            return storeSucceeds
        }

        override fun openCamera(): Boolean {
            cameraAttempts++
            return cameraSucceeds
        }
    }

    private fun app(packageName: String, label: String) = InstalledApp(packageName, label)

    private val whatsApp = app("com.whatsapp", "WhatsApp")
    private val youtubeMusic = app("com.google.android.apps.youtube.music", "YouTube Music")
    private val music = app("com.voxtrona.music", "Music")

    private fun executor(
        apps: List<InstalledApp>,
        launcher: FakeLauncher = FakeLauncher(),
    ): Pair<ActionExecutor, FakeLauncher> =
        ActionExecutor(FakeCatalog(apps), launcher) to launcher

    @Test
    fun `exact app match launches successfully`() {
        val (executor, launcher) = executor(listOf(whatsApp))
        val result = executor.execute(LauncherIntent.OpenApplication("WhatsApp"))

        assertTrue(result is ExecutionResult.Success)
        assertEquals(ExecutionStatus.SUCCESS, result.status)
        assertEquals(listOf(whatsApp), launcher.launched)
        val destination = (result as ExecutionResult.Success).destination
        assertEquals(ActionKind.APP, destination?.kind)
        assertEquals("com.whatsapp", destination?.id)
    }

    @Test
    fun `launch failure is reported instead of crashing`() {
        val launcher = FakeLauncher().apply { launchSucceeds = false }
        val (executor, _) = executor(listOf(whatsApp), launcher)
        val result = executor.execute(LauncherIntent.OpenApplication("WhatsApp"))

        assertTrue(result is ExecutionResult.Failed)
        assertEquals(ExecutionStatus.FAILED, result.status)
        assertTrue((result as ExecutionResult.Failed).message.contains("Couldn't open WhatsApp"))
    }

    @Test
    fun `ambiguous request asks the user to choose`() {
        val (executor, launcher) = executor(listOf(youtubeMusic, music))
        val result = executor.execute(LauncherIntent.OpenApplication("music"))

        assertTrue(result is ExecutionResult.NeedsUserSelection)
        assertEquals(ExecutionStatus.NEEDS_USER_SELECTION, result.status)
        assertEquals(2, (result as ExecutionResult.NeedsUserSelection).candidates.size)
        assertTrue(launcher.launched.isEmpty())
    }

    @Test
    fun `missing app returns not found with store recovery`() {
        val (executor, _) = executor(listOf(whatsApp))
        val result = executor.execute(LauncherIntent.OpenApplication("spotify"))

        assertTrue(result is ExecutionResult.NotFound)
        val notFound = result as ExecutionResult.NotFound
        assertEquals(ExecutionStatus.NOT_FOUND, notFound.status)
        assertTrue(notFound.offerPlayStore)
    }

    @Test
    fun `google search url is correctly encoded`() {
        val (executor, launcher) = executor(emptyList())
        val result = executor.execute(LauncherIntent.WebSearch("C++ & Kotlin news"))

        assertTrue(result is ExecutionResult.Success)
        assertEquals(
            "https://www.google.com/search?q=C%2B%2B%20%26%20Kotlin%20news",
            launcher.urls.single(),
        )
        assertEquals(
            ActionKind.WEB_SEARCH,
            (result as ExecutionResult.Success).destination?.kind,
        )
    }

    @Test
    fun `unicode search queries are encoded as utf-8`() {
        val (executor, launcher) = executor(emptyList())
        executor.execute(LauncherIntent.WebSearch("café news"))
        assertEquals("https://www.google.com/search?q=caf%C3%A9%20news", launcher.urls.single())
    }

    @Test
    fun `search failure reports no browser`() {
        val launcher = FakeLauncher().apply { openUrlSucceeds = false }
        val (executor, _) = executor(emptyList(), launcher)
        val result = executor.execute(LauncherIntent.WebSearch("AI news"))

        assertTrue(result is ExecutionResult.Failed)
        assertTrue((result as ExecutionResult.Failed).message.contains("No browser"))
    }

    @Test
    fun `play store search is attempted and can fail`() {
        val (executor, launcher) = executor(emptyList())
        val success = executor.searchPlayStore("spotify")
        assertTrue(success is ExecutionResult.Success)
        assertNull((success as ExecutionResult.Success).destination)
        assertEquals(listOf("spotify"), launcher.storeQueries)

        launcher.storeSucceeds = false
        val failure = executor.searchPlayStore("spotify")
        assertTrue(failure is ExecutionResult.Failed)
        assertEquals("Couldn't open the Play Store.", (failure as ExecutionResult.Failed).message)
    }

    @Test
    fun `camera query falls back to the system camera intent`() {
        val launcher = FakeLauncher().apply { cameraSucceeds = true }
        val (executor, _) = executor(emptyList(), launcher)
        val result = executor.execute(LauncherIntent.OpenApplication("camera"))

        assertTrue(result is ExecutionResult.Success)
        assertEquals(
            ActionKind.CAMERA,
            (result as ExecutionResult.Success).destination?.kind,
        )
    }

    @Test
    fun `camera query without any camera does not offer the play store`() {
        val launcher = FakeLauncher().apply { cameraSucceeds = false }
        val (executor, _) = executor(emptyList(), launcher)
        val result = executor.execute(LauncherIntent.OpenApplication("camera"))

        assertTrue(result is ExecutionResult.NotFound)
        assertTrue(!(result as ExecutionResult.NotFound).offerPlayStore)
    }

    @Test
    fun `unknown intention is never executed`() {
        val (executor, launcher) = executor(listOf(whatsApp))
        val result = executor.execute(LauncherIntent.Unknown)

        assertEquals(ExecutionResult.UnknownIntention, result)
        assertEquals(ExecutionStatus.FAILED, result.status)
        assertTrue(launcher.launched.isEmpty())
    }

    @Test
    fun `blank targets are rejected before execution`() {
        val (executor, launcher) = executor(listOf(whatsApp))

        val app = executor.execute(LauncherIntent.OpenApplication("   "))
        assertTrue(app is ExecutionResult.Failed)
        assertEquals("Tell me which app to open.", (app as ExecutionResult.Failed).message)

        val web = executor.execute(LauncherIntent.WebSearch("  "))
        assertTrue(web is ExecutionResult.Failed)
        assertEquals("Tell me what to search for.", (web as ExecutionResult.Failed).message)

        assertTrue(launcher.launched.isEmpty())
        assertTrue(launcher.urls.isEmpty())
    }

    @Test
    fun `launching a selected suggestion succeeds and reports its destination`() {
        val (executor, launcher) = executor(listOf(whatsApp))
        val result = executor.launchInstalledApp(whatsApp)

        assertTrue(result is ExecutionResult.Success)
        assertEquals(listOf(whatsApp), launcher.launched)
        assertEquals("com.whatsapp", (result as ExecutionResult.Success).destination?.id)
    }

    @Test
    fun `query merely containing camera does not launch the camera`() {
        val launcher = FakeLauncher().apply { cameraSucceeds = true }
        val (executor, _) = executor(emptyList(), launcher)
        val result = executor.execute(LauncherIntent.OpenApplication("camera scanner"))

        assertTrue(result is ExecutionResult.NotFound)
        assertTrue((result as ExecutionResult.NotFound).offerPlayStore)
        assertEquals(0, launcher.cameraAttempts)
    }

    @Test
    fun `photos request never falls back to the camera`() {
        val launcher = FakeLauncher().apply { cameraSucceeds = true }
        val (executor, _) = executor(emptyList(), launcher)
        val result = executor.execute(LauncherIntent.OpenApplication("photos"))

        assertTrue(result is ExecutionResult.NotFound)
        assertTrue((result as ExecutionResult.NotFound).offerPlayStore)
        assertEquals(0, launcher.cameraAttempts)
    }

    @Test
    fun `watched aliases launch Watched while search intents open the browser`() {
        val watched = app("com.watched.mobile", "Watched")
        val parser = IntentParser()
        val known = AppAliases.knownAliases()
        val launcher = FakeLauncher()
        val (executor, _) = executor(listOf(whatsApp, watched), launcher)

        val open = parser.parse("watch movies", known)
        val openResult = executor.execute(open)
        assertTrue(open is LauncherIntent.OpenApplication)
        assertTrue(openResult is ExecutionResult.Success)
        assertEquals(listOf(watched), launcher.launched)
        assertTrue(launcher.urls.isEmpty())

        launcher.launched.clear()
        val searches = listOf(
            "search for movies" to "movies",
            "best TV shows of 2026" to "best TV shows of 2026",
            "search for web series" to "web series",
            "find movies near me" to "movies near me",
        )
        searches.forEach { (input, expectedQuery) ->
            val intent = parser.parse(input, known)
            assertTrue("Expected a web search for $input", intent is LauncherIntent.WebSearch)
            assertEquals(expectedQuery, (intent as LauncherIntent.WebSearch).query)
            assertTrue(executor.execute(intent) is ExecutionResult.Success)
        }
        assertTrue(launcher.launched.isEmpty())
        assertEquals(4, launcher.urls.size)
    }

    @Test
    fun `all execution statuses exist`() {
        val names = ExecutionStatus.values().map { it.name }.toSet()
        assertTrue(
            names.containsAll(
                listOf(
                    "SUCCESS",
                    "NEEDS_USER_SELECTION",
                    "NOT_FOUND",
                    "NEEDS_CONFIRMATION",
                    "NOT_SUPPORTED",
                    "FAILED",
                ),
            ),
        )
    }

    @Test
    fun `calculator executes locally without platform side effects`() {
        val parser = IntentParser()
        val (executor, launcher) = executor(emptyList())

        val gstIntent = parser.parse("Calculate 18% GST on 5000")
        assertTrue(gstIntent is LauncherIntent.Calculate)
        val gst = executor.execute(gstIntent)
        assertTrue(gst is ExecutionResult.Success)
        val gstSuccess = gst as ExecutionResult.Success
        assertNull(gstSuccess.destination)
        val gstResult = gstSuccess.calculation
        assertTrue(gstResult != null)
        assertEquals(
            listOf("Tax (18%)", "Total (incl. GST)"),
            gstResult!!.lines.map { it.label },
        )
        assertEquals(
            "Tax (18%): 900\nTotal (incl. GST): 5900",
            gstResult.copyText,
        )
        assertTrue(gstResult.note.orEmpty().contains("GST exclusive"))

        val percent = executor.execute(parser.parse("What is 18% of 5000?"))
        assertTrue(percent is ExecutionResult.Success)
        assertEquals("900", (percent as ExecutionResult.Success).calculation?.copyText)

        val increase = executor.execute(parser.parse("Add 18% to 5000"))
        assertTrue(increase is ExecutionResult.Success)
        assertEquals("5900", (increase as ExecutionResult.Success).calculation?.copyText)

        assertTrue(launcher.launched.isEmpty())
        assertTrue(launcher.urls.isEmpty())
        assertTrue(launcher.storeQueries.isEmpty())
        assertEquals(0, launcher.cameraAttempts)
    }

    @Test
    fun `calculator failures return safe typed outcomes`() {
        val parser = IntentParser()
        val (executor, launcher) = executor(emptyList())

        val divideByZero = executor.execute(parser.parse("Calculate 1 / 0"))
        assertTrue(divideByZero is ExecutionResult.Failed)
        assertEquals(ExecutionStatus.FAILED, divideByZero.status)
        assertEquals("Cannot divide by zero.", (divideByZero as ExecutionResult.Failed).message)

        val unsupported = executor.execute(parser.parse("sqrt(16)"))
        assertTrue(unsupported is ExecutionResult.NotSupported)
        assertEquals(ExecutionStatus.NOT_SUPPORTED, unsupported.status)
        assertTrue((unsupported as ExecutionResult.NotSupported).message.contains("sqrt"))

        val malformed = executor.execute(parser.parse("Calculate (2 + 3"))
        assertTrue(malformed is ExecutionResult.Failed)
        assertTrue((malformed as ExecutionResult.Failed).message.contains("parentheses"))

        val ambiguousGst = executor.execute(parser.parse("Calculate 18% GST 5000"))
        assertTrue(ambiguousGst is ExecutionResult.Failed)
        assertTrue((ambiguousGst as ExecutionResult.Failed).message.contains("before or after GST"))

        val negativeGst = executor.execute(parser.parse("Calculate 18% GST on -5000"))
        assertTrue(negativeGst is ExecutionResult.Failed)
        assertTrue((negativeGst as ExecutionResult.Failed).message.contains("negative"))

        assertTrue(launcher.launched.isEmpty())
        assertTrue(launcher.urls.isEmpty())
    }

    @Test
    fun `best calculator app remains a web search`() {
        val parser = IntentParser()
        val intent = parser.parse("best calculator app")
        assertTrue(intent is LauncherIntent.WebSearch)
        assertEquals("best calculator app", (intent as LauncherIntent.WebSearch).query)

        val (executor, launcher) = executor(emptyList())
        val result = executor.execute(intent)
        assertTrue(result is ExecutionResult.Success)
        val success = result as ExecutionResult.Success
        assertNull(success.calculation)
        assertEquals(ActionKind.WEB_SEARCH, success.destination?.kind)
        assertEquals(
            "https://www.google.com/search?q=best%20calculator%20app",
            launcher.urls.single(),
        )
    }
}
