package com.intentlauncher.app.execution

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.intentlauncher.app.action.ActionId
import com.intentlauncher.app.action.ActionPlanner
import com.intentlauncher.app.apps.AppCatalog
import com.intentlauncher.app.apps.AppResolution
import com.intentlauncher.app.apps.AppResolver
import com.intentlauncher.app.apps.InstalledApp
import com.intentlauncher.app.intent.LauncherIntent
import com.intentlauncher.app.intent.ReminderTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * On-device checks that executor confirmation/API gates work with an injected
 * fake dispatcher, so no third-party clock/notes/maps app is required.
 */
@RunWith(AndroidJUnit4::class)
class EverydayActionExecutorInstrumentedTest {

    private class FakeCatalog : AppCatalog {
        private val resolver = AppResolver()
        override fun allApps(): List<InstalledApp> = emptyList()
        override fun resolve(query: String): AppResolution = resolver.resolve(query, emptyList())
        override fun findApp(packageName: String): InstalledApp? = null
    }

    private object NoOpLauncher : ActionLauncher {
        override fun launchApp(app: InstalledApp): Boolean = false
        override fun openUrl(url: String): Boolean = false
        override fun findOnPlayStore(query: String): Boolean = false
        override fun openCamera(): Boolean = false
    }

    private class FakeDispatcher(
        override val capabilities: PlatformCapabilities,
    ) : PlatformDispatcher {
        val dispatched = mutableListOf<PlatformRequest>()
        var outcome: HandoffOutcome = HandoffOutcome.Dispatched

        override fun dispatch(request: PlatformRequest): HandoffOutcome {
            when (val built = PlatformIntentBuilder.build(request, capabilities)) {
                is PlatformIntentResult.Unsupported ->
                    return HandoffOutcome.Unsupported(built.message)
                is PlatformIntentResult.Built -> dispatched += request
            }
            return outcome
        }
    }

    private fun executor(
        dispatcher: FakeDispatcher,
        apiLevel: Int = dispatcher.capabilities.apiLevel,
    ) = ActionExecutor(
        catalog = FakeCatalog(),
        launcher = NoOpLauncher,
        platformDispatcher = dispatcher,
        planner = ActionPlanner(capabilities = PlatformCapabilities(apiLevel)),
    )

    @Test
    fun noteAndReminderHandOffOnlyAfterExplicitConfirmation() {
        val dispatcher = FakeDispatcher(PlatformCapabilities(36))
        val executor = executor(dispatcher)

        val note = executor.execute(LauncherIntent.CreateNote(title = "Groceries", body = "Milk"))
        assertTrue(note is ExecutionResult.NeedsConfirmation)
        assertTrue(dispatcher.dispatched.isEmpty())
        val noteResult = executor.executeConfirmed((note as ExecutionResult.NeedsConfirmation).plan)
        assertTrue(noteResult is ExecutionResult.HandedOff)
        assertEquals(1, dispatcher.dispatched.size)

        val reminder = executor.execute(
            LauncherIntent.CreateReminder("call Mom", ReminderTime.AfterSeconds(1800)),
        )
        assertTrue(reminder is ExecutionResult.NeedsConfirmation)
        assertEquals(1, dispatcher.dispatched.size)
        val reminderResult = executor.executeConfirmed(
            (reminder as ExecutionResult.NeedsConfirmation).plan,
        )
        assertTrue(reminderResult is ExecutionResult.HandedOff)
        assertEquals(2, dispatcher.dispatched.size)
    }

    @Test
    fun noteSharesOnApi31AndReminderIsRejectedOnApi29() {
        val noteDispatcher = FakeDispatcher(PlatformCapabilities(31))
        val noteExecutor = executor(noteDispatcher, apiLevel = 31)
        val note = noteExecutor.execute(LauncherIntent.CreateNote(body = "Milk"))
        assertTrue(note is ExecutionResult.NeedsConfirmation)
        assertTrue(noteDispatcher.dispatched.isEmpty())
        val confirmed = noteExecutor.executeConfirmed((note as ExecutionResult.NeedsConfirmation).plan)
        assertTrue(confirmed is ExecutionResult.HandedOff)
        assertEquals(1, noteDispatcher.dispatched.size)

        val reminderDispatcher = FakeDispatcher(PlatformCapabilities(29))
        val reminderExecutor = executor(reminderDispatcher, apiLevel = 29)
        val reminder = reminderExecutor.execute(LauncherIntent.CreateReminder("call Mom"))
        assertTrue(reminder is ExecutionResult.NotSupported)
        assertTrue((reminder as ExecutionResult.NotSupported).message.contains("Android 11"))
        assertTrue(reminderDispatcher.dispatched.isEmpty())
    }

    @Test
    fun timerAlarmAndNavigationDispatchTypedRequests() {
        val dispatcher = FakeDispatcher(PlatformCapabilities(36))
        val executor = executor(dispatcher)

        val timer = executor.execute(LauncherIntent.SetTimer("15 minutes"))
        assertTrue(timer is ExecutionResult.HandedOff)
        assertEquals(PlatformRequest.SetTimer(900, null), dispatcher.dispatched.last())

        val alarm = executor.execute(LauncherIntent.SetAlarm("7 AM"))
        assertTrue(alarm is ExecutionResult.HandedOff)
        assertEquals(PlatformRequest.SetAlarm(7, 0, null), dispatcher.dispatched.last())

        val nav = executor.execute(LauncherIntent.OpenNavigation("Surat railway station"))
        assertTrue(nav is ExecutionResult.HandedOff)
        assertEquals(
            PlatformRequest.OpenNavigation("Surat railway station", false),
            dispatcher.dispatched.last(),
        )
        assertTrue(ActionId.OPEN_NAVIGATION in ActionExecutor.defaultActionIds())
    }
}
