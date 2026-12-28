package com.intentlauncher.app.action

import com.intentlauncher.app.action.handlers.CreateNoteHandler
import com.intentlauncher.app.action.handlers.CreateReminderHandler
import com.intentlauncher.app.action.handlers.OpenNavigationHandler
import com.intentlauncher.app.action.handlers.SetAlarmHandler
import com.intentlauncher.app.action.handlers.SetTimerHandler
import com.intentlauncher.app.apps.AppCatalog
import com.intentlauncher.app.apps.AppResolution
import com.intentlauncher.app.apps.AppResolver
import com.intentlauncher.app.apps.InstalledApp
import com.intentlauncher.app.execution.ActionExecutor
import com.intentlauncher.app.execution.ActionLauncher
import com.intentlauncher.app.execution.ExecutionResult
import com.intentlauncher.app.execution.ExecutionStatus
import com.intentlauncher.app.execution.HandoffOutcome
import com.intentlauncher.app.execution.PlatformCapabilities
import com.intentlauncher.app.execution.PlatformDispatcher
import com.intentlauncher.app.execution.PlatformIntentBuilder
import com.intentlauncher.app.execution.PlatformIntentResult
import com.intentlauncher.app.execution.PlatformRequest
import com.intentlauncher.app.intent.IntentParser
import com.intentlauncher.app.intent.LauncherIntent
import com.intentlauncher.app.intent.ReminderTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** 3.2 planner, API guard, handler, execution, and honesty tests. */
class EverydayActionEngineTest {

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
        override val capabilities: PlatformCapabilities = PlatformCapabilities(36),
        var outcome: HandoffOutcome = HandoffOutcome.Dispatched,
    ) : PlatformDispatcher {
        val dispatched = mutableListOf<PlatformRequest>()

        override fun dispatch(request: PlatformRequest): HandoffOutcome {
            when (val built = PlatformIntentBuilder.build(request, capabilities)) {
                is PlatformIntentResult.Unsupported ->
                    return HandoffOutcome.Unsupported(built.message)
                is PlatformIntentResult.Built -> dispatched += request
            }
            return outcome
        }
    }

    private class MutableClock(
        var instant: Instant,
        private val zone: ZoneId,
    ) : Clock() {
        override fun getZone(): ZoneId = zone
        override fun withZone(zone: ZoneId): Clock = MutableClock(instant, zone)
        override fun instant(): Instant = instant
    }

    private val fixedNow = 1_767_264_000_000L // 2026-01-01T10:40:00Z
    private val utc = ZoneId.of("UTC")

    private fun clockAt(millis: Long, zone: ZoneId = utc): Clock =
        Clock.fixed(Instant.ofEpochMilli(millis), zone)

    private fun planner(
        apiLevel: Int = 36,
        now: Long = fixedNow,
        zone: ZoneId = utc,
    ) = ActionPlanner(
        clock = clockAt(now, zone),
        capabilities = PlatformCapabilities(apiLevel),
    )

    private fun plannerAt(
        localNow: LocalDateTime,
        zone: ZoneId,
        apiLevel: Int = 36,
    ) = ActionPlanner(
        clock = Clock.fixed(localNow.atZone(zone).toInstant(), zone),
        capabilities = PlatformCapabilities(apiLevel),
    )

    private fun epochAt(local: LocalDateTime, zone: ZoneId = utc): Long =
        local.atZone(zone).toInstant().toEpochMilli()

    private fun executor(
        dispatcher: FakeDispatcher,
        apiLevel: Int = dispatcher.capabilities.apiLevel,
        now: Long = fixedNow,
        clock: Clock = clockAt(now, utc),
    ) = ActionExecutor(
        catalog = FakeCatalog(),
        launcher = NoOpLauncher,
        platformDispatcher = dispatcher,
        clock = clock,
        planner = ActionPlanner(
            clock = clock,
            capabilities = PlatformCapabilities(apiLevel),
        ),
    )

    private val parser = IntentParser()

    @Test
    fun `timer planning validates durations and builds typed parameters`() {
        val planned = planner().plan(LauncherIntent.SetTimer("1 hour 15 minutes", "Tea"))
        assertTrue(planned is ActionPlanResult.Planned)
        val plan = (planned as ActionPlanResult.Planned).plan
        assertEquals(ActionId.SET_TIMER, plan.actionId)
        assertEquals(
            ActionParameters.SetTimer(4500, "Tea"),
            plan.parameters,
        )
        assertEquals(ExecutionPolicy.HAND_OFF, plan.policy)
        assertEquals(ResolutionState.RESOLVED, plan.resolution)

        val invalid = planner().plan(LauncherIntent.SetTimer("soon"))
        assertTrue(invalid is ActionPlanResult.Rejected)
        assertEquals(PlanRejectionKind.INVALID, (invalid as ActionPlanResult.Rejected).kind)

        val zero = planner().plan(LauncherIntent.SetTimer("0 minutes"))
        assertTrue(zero is ActionPlanResult.Rejected)
        assertTrue((zero as ActionPlanResult.Rejected).message.orEmpty().contains("greater than zero"))

        val tooLong = planner().plan(LauncherIntent.SetTimer("25 hours"))
        assertTrue(tooLong is ActionPlanResult.Rejected)
        assertTrue((tooLong as ActionPlanResult.Rejected).message.orEmpty().contains("24 hours"))
    }

    @Test
    fun `alarm planning validates hours minutes and am pm`() {
        val planned = planner().plan(LauncherIntent.SetAlarm("12:30 AM", "Sleep"))
        val plan = (planned as ActionPlanResult.Planned).plan
        assertEquals(ActionId.SET_ALARM, plan.actionId)
        assertEquals(ActionParameters.SetAlarm(0, 30, "Sleep"), plan.parameters)

        val invalid = planner().plan(LauncherIntent.SetAlarm("13 PM"))
        assertTrue(invalid is ActionPlanResult.Rejected)
        assertEquals(PlanRejectionKind.INVALID, (invalid as ActionPlanResult.Rejected).kind)

        val ambiguous = planner().plan(LauncherIntent.SetAlarm("7"))
        assertTrue(ambiguous is ActionPlanResult.Rejected)
        assertTrue((ambiguous as ActionPlanResult.Rejected).message.orEmpty().contains("AM or PM"))
    }

    @Test
    fun `navigation planning rejects blank invalid and accepts destination text`() {
        val planned = planner().plan(LauncherIntent.OpenNavigation("  Surat railway station "))
        val plan = (planned as ActionPlanResult.Planned).plan
        assertEquals(ActionId.OPEN_NAVIGATION, plan.actionId)
        assertEquals(
            ActionParameters.OpenNavigation("Surat railway station", false),
            plan.parameters,
        )
        assertEquals(ExecutionPolicy.HAND_OFF, plan.policy)

        val blank = planner().plan(LauncherIntent.OpenNavigation("   "))
        assertTrue(blank is ActionPlanResult.Rejected)
        assertEquals("Tell me where to navigate.", (blank as ActionPlanResult.Rejected).message)

        val symbols = planner().plan(LauncherIntent.OpenNavigation("???"))
        assertTrue(symbols is ActionPlanResult.Rejected)
        assertTrue((symbols as ActionPlanResult.Rejected).message.orEmpty().contains("isn't valid"))
    }

    @Test
    fun `notes require confirmation and are supported on api 29 plus`() {
        val planned = planner(apiLevel = 34).plan(
            LauncherIntent.CreateNote(title = " Groceries ", body = " Milk "),
        )
        val plan = (planned as ActionPlanResult.Planned).plan
        assertEquals(ActionId.CREATE_NOTE, plan.actionId)
        assertEquals(ActionParameters.CreateNote("Groceries", "Milk"), plan.parameters)
        assertEquals(ExecutionPolicy.REQUIRES_CONFIRMATION, plan.policy)

        val api29 = planner(apiLevel = 29).plan(LauncherIntent.CreateNote(body = "Milk"))
        assertTrue(api29 is ActionPlanResult.Planned)
        assertEquals(ExecutionPolicy.REQUIRES_CONFIRMATION, (api29 as ActionPlanResult.Planned).plan.policy)

        val empty = planner().plan(LauncherIntent.CreateNote())
        assertTrue(empty is ActionPlanResult.Rejected)
        assertEquals("Tell me what to write in the note.", (empty as ActionPlanResult.Rejected).message)
    }

    @Test
    fun `reminder planning resolves confident times and rejects ambiguous dates`() {
        // fixedNow is 2026-01-01T10:40:00Z.
        val after = planner().plan(
            LauncherIntent.CreateReminder(
                title = "call Mom",
                time = ReminderTime.AfterSeconds(1800),
            ),
        )
        val afterPlan = (after as ActionPlanResult.Planned).plan
        assertEquals(ActionId.CREATE_REMINDER, afterPlan.actionId)
        assertEquals(ExecutionPolicy.REQUIRES_CONFIRMATION, afterPlan.policy)
        assertEquals(
            ActionParameters.CreateReminder(
                title = "call Mom",
                text = null,
                timeMillis = fixedNow + 1_800_000L,
                timeLabel = "In 30 minutes",
            ),
            afterPlan.parameters,
        )

        val tomorrow = planner().plan(
            LauncherIntent.CreateReminder(
                title = "call Mom",
                time = ReminderTime.At(dayOffset = 1, hour = 17, minute = 0),
            ),
        )
        val tomorrowPlan = (tomorrow as ActionPlanResult.Planned).plan
        val tomorrowParams = tomorrowPlan.parameters as ActionParameters.CreateReminder
        assertEquals("Tomorrow at 5:00 PM", tomorrowParams.timeLabel)
        // 2026-01-02T17:00:00Z
        assertEquals(1_767_373_200_000L, tomorrowParams.timeMillis)

        val noTime = planner().plan(LauncherIntent.CreateReminder("call Mom"))
        val noTimeParams = ((noTime as ActionPlanResult.Planned).plan.parameters)
            as ActionParameters.CreateReminder
        assertNull(noTimeParams.timeMillis)
        assertNull(noTimeParams.timeLabel)

        val ambiguous = planner().plan(
            LauncherIntent.CreateReminder(
                title = "call Mom",
                time = ReminderTime.Invalid("Ask today or tomorrow."),
            ),
        )
        assertTrue(ambiguous is ActionPlanResult.Rejected)
        assertEquals("Ask today or tomorrow.", (ambiguous as ActionPlanResult.Rejected).message)

        val api29 = planner(apiLevel = 29).plan(LauncherIntent.CreateReminder("call Mom"))
        assertTrue(api29 is ActionPlanResult.Rejected)
        assertEquals(PlanRejectionKind.NOT_SUPPORTED, (api29 as ActionPlanResult.Rejected).kind)
        assertTrue(api29.message.orEmpty().contains("Android 11"))
    }

    @Test
    fun `reminder time in the past today is rejected instead of inventing tomorrow`() {
        // fixedNow is 10:40 UTC, so 9:00 AM today has passed.
        val past = planner().plan(
            LauncherIntent.CreateReminder(
                title = "call Mom",
                time = ReminderTime.At(dayOffset = 0, hour = 9, minute = 0),
            ),
        )
        assertTrue(past is ActionPlanResult.Rejected)
        assertTrue((past as ActionPlanResult.Rejected).message.orEmpty().contains("already passed"))

        val future = planner().plan(
            LauncherIntent.CreateReminder(
                title = "call Mom",
                time = ReminderTime.At(dayOffset = 0, hour = 18, minute = 0),
            ),
        )
        val params = (future as ActionPlanResult.Planned).plan.parameters
            as ActionParameters.CreateReminder
        assertEquals("Today at 6:00 PM", params.timeLabel)
    }

    @Test
    fun `handlers dispatch typed requests and report hand-off honestly`() {
        val dispatcher = FakeDispatcher()
        val timer = SetTimerHandler(dispatcher).execute(
            ActionPlan(
                ActionId.SET_TIMER,
                ActionParameters.SetTimer(900, null),
                ActionConfidence.HIGH,
                ResolutionState.RESOLVED,
                ExecutionPolicy.HAND_OFF,
            ),
        )
        assertTrue(timer is ExecutionResult.HandedOff)
        assertEquals(ExecutionStatus.HANDED_OFF, timer.status)
        assertTrue((timer as ExecutionResult.HandedOff).message.contains("Confirm it there"))
        assertEquals(PlatformRequest.SetTimer(900, null), dispatcher.dispatched.last())

        val alarm = SetAlarmHandler(dispatcher).execute(
            ActionPlan(
                ActionId.SET_ALARM,
                ActionParameters.SetAlarm(7, 0, null),
                ActionConfidence.HIGH,
                ResolutionState.RESOLVED,
                ExecutionPolicy.HAND_OFF,
            ),
        )
        assertTrue(alarm is ExecutionResult.HandedOff)
        assertTrue((alarm as ExecutionResult.HandedOff).message.contains("7:00 AM"))
        assertEquals(PlatformRequest.SetAlarm(7, 0, null), dispatcher.dispatched.last())

        val nav = OpenNavigationHandler(dispatcher).execute(
            ActionPlan(
                ActionId.OPEN_NAVIGATION,
                ActionParameters.OpenNavigation("Cafe Coffee Day", false),
                ActionConfidence.HIGH,
                ResolutionState.RESOLVED,
                ExecutionPolicy.HAND_OFF,
            ),
        )
        assertTrue(nav is ExecutionResult.HandedOff)
        assertEquals("Opening Cafe Coffee Day in Maps.", (nav as ExecutionResult.HandedOff).message)
        assertEquals(
            PlatformRequest.OpenNavigation("Cafe Coffee Day", false),
            dispatcher.dispatched.last(),
        )

        val note = CreateNoteHandler(dispatcher).execute(
            ActionPlan(
                ActionId.CREATE_NOTE,
                ActionParameters.CreateNote("Title", "Body"),
                ActionConfidence.HIGH,
                ResolutionState.RESOLVED,
                ExecutionPolicy.REQUIRES_CONFIRMATION,
            ),
        )
        assertTrue(note is ExecutionResult.HandedOff)
        val noteMessage = (note as ExecutionResult.HandedOff).message
        assertTrue(noteMessage.contains("save it there"))
        assertFalse(noteMessage.contains("Saved"))
        assertFalse(noteMessage.contains("transferred"))
        assertEquals(
            PlatformRequest.CreateNote("Title", "Body"),
            dispatcher.dispatched.last(),
        )

        val reminder = CreateReminderHandler(dispatcher).execute(
            ActionPlan(
                ActionId.CREATE_REMINDER,
                ActionParameters.CreateReminder(
                    title = "Call Mom",
                    timeMillis = 1_700_000_000_000L,
                    timeLabel = "Tomorrow at 5:00 PM",
                ),
                ActionConfidence.HIGH,
                ResolutionState.RESOLVED,
                ExecutionPolicy.REQUIRES_CONFIRMATION,
            ),
        )
        assertTrue(reminder is ExecutionResult.HandedOff)
        val reminderMessage = (reminder as ExecutionResult.HandedOff).message
        assertTrue(reminderMessage.contains("Save it there"))
        assertFalse(reminderMessage.contains("Scheduled"))
        assertEquals(
            PlatformRequest.CreateReminder(
                title = "Call Mom",
                text = null,
                timeMillis = 1_700_000_000_000L,
            ),
            dispatcher.dispatched.last(),
        )
    }

    @Test
    fun `handler failure outcomes map to safe typed explanations`() {
        val dispatcher = FakeDispatcher(outcome = HandoffOutcome.NoHandler("none"))
        val timer = SetTimerHandler(dispatcher).execute(
            ActionPlan(
                ActionId.SET_TIMER,
                ActionParameters.SetTimer(60, null),
                ActionConfidence.HIGH,
                ResolutionState.RESOLVED,
                ExecutionPolicy.HAND_OFF,
            ),
        )
        assertTrue(timer is ExecutionResult.Failed)
        assertTrue((timer as ExecutionResult.Failed).message.contains("No clock app"))
        assertFalse((timer as ExecutionResult.Failed).offerSearch)

        val nav = OpenNavigationHandler(dispatcher).execute(
            ActionPlan(
                ActionId.OPEN_NAVIGATION,
                ActionParameters.OpenNavigation("Surat", false),
                ActionConfidence.HIGH,
                ResolutionState.RESOLVED,
                ExecutionPolicy.HAND_OFF,
            ),
        )
        assertTrue(nav is ExecutionResult.Failed)
        val navFailure = nav as ExecutionResult.Failed
        assertTrue(navFailure.offerSearch)
        assertEquals("Surat", navFailure.searchQuery)

        dispatcher.outcome = HandoffOutcome.SecurityDenied("denied")
        val alarm = SetAlarmHandler(dispatcher).execute(
            ActionPlan(
                ActionId.SET_ALARM,
                ActionParameters.SetAlarm(7, 0, null),
                ActionConfidence.HIGH,
                ResolutionState.RESOLVED,
                ExecutionPolicy.HAND_OFF,
            ),
        )
        assertTrue(alarm is ExecutionResult.Failed)
        assertTrue((alarm as ExecutionResult.Failed).message.contains("Android didn't allow"))

        dispatcher.outcome = HandoffOutcome.Failed("boom")
        val note = CreateNoteHandler(dispatcher).execute(
            ActionPlan(
                ActionId.CREATE_NOTE,
                ActionParameters.CreateNote(body = "Test"),
                ActionConfidence.HIGH,
                ResolutionState.RESOLVED,
                ExecutionPolicy.REQUIRES_CONFIRMATION,
            ),
        )
        assertTrue(note is ExecutionResult.Failed)
        assertTrue((note as ExecutionResult.Failed).message.contains("Nothing was saved"))

        dispatcher.outcome = HandoffOutcome.Unsupported("notes share hand-off unavailable")
        val unsupportedNote = CreateNoteHandler(dispatcher).execute(
            ActionPlan(
                ActionId.CREATE_NOTE,
                ActionParameters.CreateNote(body = "Test"),
                ActionConfidence.HIGH,
                ResolutionState.RESOLVED,
                ExecutionPolicy.REQUIRES_CONFIRMATION,
            ),
        )
        assertTrue(unsupportedNote is ExecutionResult.NotSupported)
        val noteUnsupported = unsupportedNote as ExecutionResult.NotSupported
        assertTrue(noteUnsupported.offerSearch)
        assertEquals("notes app", noteUnsupported.searchQuery)

        dispatcher.outcome = HandoffOutcome.Dispatched
        val oldApi = FakeDispatcher(capabilities = PlatformCapabilities(33))
        val api33Note = CreateNoteHandler(oldApi).execute(
            ActionPlan(
                ActionId.CREATE_NOTE,
                ActionParameters.CreateNote(body = "Test"),
                ActionConfidence.HIGH,
                ResolutionState.RESOLVED,
                ExecutionPolicy.REQUIRES_CONFIRMATION,
            ),
        )
        assertTrue(api33Note is ExecutionResult.HandedOff)
        assertEquals(1, oldApi.dispatched.size)

        val oldReminderApi = FakeDispatcher(capabilities = PlatformCapabilities(29))
        val unsupportedReminder = CreateReminderHandler(oldReminderApi).execute(
            ActionPlan(
                ActionId.CREATE_REMINDER,
                ActionParameters.CreateReminder("Call Mom"),
                ActionConfidence.HIGH,
                ResolutionState.RESOLVED,
                ExecutionPolicy.REQUIRES_CONFIRMATION,
            ),
        )
        assertTrue(unsupportedReminder is ExecutionResult.NotSupported)
        assertTrue((unsupportedReminder as ExecutionResult.NotSupported).message.contains("Android 11"))
        assertTrue(oldReminderApi.dispatched.isEmpty())
    }

    @Test
    fun `handlers reject mismatched parameters and invalid values without dispatch`() {
        val dispatcher = FakeDispatcher()
        val planFor = { id: ActionId, params: ActionParameters, policy: ExecutionPolicy ->
            ActionPlan(id, params, ActionConfidence.HIGH, ResolutionState.RESOLVED, policy)
        }

        assertTrue(SetTimerHandler(dispatcher).execute(
            planFor(ActionId.SET_TIMER, ActionParameters.WebSearch("x"), ExecutionPolicy.HAND_OFF),
        ) is ExecutionResult.Failed)
        assertTrue(SetTimerHandler(dispatcher).execute(
            planFor(ActionId.SET_TIMER, ActionParameters.SetTimer(0), ExecutionPolicy.HAND_OFF),
        ) is ExecutionResult.Failed)
        assertTrue(SetAlarmHandler(dispatcher).execute(
            planFor(ActionId.SET_ALARM, ActionParameters.SetAlarm(24, 0), ExecutionPolicy.HAND_OFF),
        ) is ExecutionResult.Failed)
        assertTrue(OpenNavigationHandler(dispatcher).execute(
            planFor(
                ActionId.OPEN_NAVIGATION,
                ActionParameters.OpenNavigation("  "),
                ExecutionPolicy.HAND_OFF,
            ),
        ) is ExecutionResult.Failed)
        assertTrue(CreateNoteHandler(dispatcher).execute(
            planFor(ActionId.CREATE_NOTE, ActionParameters.CreateNote(), ExecutionPolicy.REQUIRES_CONFIRMATION),
        ) is ExecutionResult.Failed)
        assertTrue(CreateReminderHandler(dispatcher).execute(
            planFor(
                ActionId.CREATE_REMINDER,
                ActionParameters.CreateReminder("   "),
                ExecutionPolicy.REQUIRES_CONFIRMATION,
            ),
        ) is ExecutionResult.Failed)

        assertTrue(dispatcher.dispatched.isEmpty())
    }

    @Test
    fun `executor gates notes and reminders behind confirmation before hand-off`() {
        val dispatcher = FakeDispatcher()
        val executor = executor(dispatcher)

        val noteResult = executor.execute(
            LauncherIntent.CreateNote(title = "Groceries", body = "Milk"),
        )
        assertTrue(noteResult is ExecutionResult.NeedsConfirmation)
        assertEquals(ExecutionStatus.NEEDS_CONFIRMATION, noteResult.status)
        assertTrue(dispatcher.dispatched.isEmpty())
        val notePlan = (noteResult as ExecutionResult.NeedsConfirmation).plan
        assertEquals(ExecutionPolicy.REQUIRES_CONFIRMATION, notePlan.policy)

        val confirmedNote = executor.executeConfirmed(notePlan)
        assertTrue(confirmedNote is ExecutionResult.HandedOff)
        assertEquals(1, dispatcher.dispatched.size)
        assertEquals(PlatformRequest.CreateNote("Groceries", "Milk"), dispatcher.dispatched.single())

        val reminderResult = executor.execute(
            LauncherIntent.CreateReminder(
                title = "call Mom",
                time = ReminderTime.AfterSeconds(1800),
            ),
        )
        assertTrue(reminderResult is ExecutionResult.NeedsConfirmation)
        assertEquals(1, dispatcher.dispatched.size)
        val reminderPlan = (reminderResult as ExecutionResult.NeedsConfirmation).plan
        val confirmedReminder = executor.executeConfirmed(reminderPlan)
        assertTrue(confirmedReminder is ExecutionResult.HandedOff)
        assertEquals(2, dispatcher.dispatched.size)
        assertEquals(
            PlatformRequest.CreateReminder(
                title = "call Mom",
                text = null,
                timeMillis = fixedNow + 1_800_000L,
            ),
            dispatcher.dispatched.last(),
        )
    }

    @Test
    fun `executor runs parsed timer alarm navigation and note flows`() {
        val dispatcher = FakeDispatcher()
        val executor = executor(dispatcher)

        val timer = executor.execute(parser.parse("Set a timer for 15 minutes"))
        assertTrue(timer is ExecutionResult.HandedOff)
        assertEquals(PlatformRequest.SetTimer(900, null), dispatcher.dispatched.last())

        val alarm = executor.execute(parser.parse("Set an alarm for 7 AM"))
        assertTrue(alarm is ExecutionResult.HandedOff)
        assertEquals(PlatformRequest.SetAlarm(7, 0, null), dispatcher.dispatched.last())

        val nav = executor.execute(parser.parse("Navigate to Surat railway station"))
        assertTrue(nav is ExecutionResult.HandedOff)
        assertEquals(
            PlatformRequest.OpenNavigation("Surat railway station", false),
            dispatcher.dispatched.last(),
        )

        val note = executor.execute(parser.parse("Save a note about Android development"))
        assertTrue(note is ExecutionResult.NeedsConfirmation)

        val reminder = executor.execute(parser.parse("Remind me to call Mom tomorrow"))
        assertTrue(reminder is ExecutionResult.Failed)
        assertTrue((reminder as ExecutionResult.Failed).message.contains("What time tomorrow"))
    }

    @Test
    fun `executor shares notes on api 29 31 and 33 and rejects reminder on api 29`() {
        listOf(29, 31, 33).forEach { apiLevel ->
            val noteDispatcher = FakeDispatcher(capabilities = PlatformCapabilities(apiLevel))
            val noteExecutor = executor(noteDispatcher, apiLevel = apiLevel)
            val note = noteExecutor.execute(LauncherIntent.CreateNote(body = "Milk"))
            assertTrue(note is ExecutionResult.NeedsConfirmation)
            assertTrue(noteDispatcher.dispatched.isEmpty())
            val confirmed = noteExecutor.executeConfirmed((note as ExecutionResult.NeedsConfirmation).plan)
            assertTrue(confirmed is ExecutionResult.HandedOff)
            assertEquals(1, noteDispatcher.dispatched.size)
        }

        val reminderDispatcher = FakeDispatcher(capabilities = PlatformCapabilities(29))
        val reminderExecutor = executor(reminderDispatcher, apiLevel = 29)
        val reminder = reminderExecutor.execute(LauncherIntent.CreateReminder("call Mom"))
        assertTrue(reminder is ExecutionResult.NotSupported)
        val reminderUnsupported = reminder as ExecutionResult.NotSupported
        assertTrue(reminderUnsupported.message.contains("Android 11"))
        assertTrue(reminderUnsupported.offerSearch)
        assertEquals("reminders app", reminderUnsupported.searchQuery)
        assertTrue(reminderDispatcher.dispatched.isEmpty())
    }

    @Test
    fun `reminder planning handles midnight month and year rollovers`() {
        val midnight = plannerAt(LocalDateTime.of(2026, 3, 15, 23, 50), utc)
            .plan(
                LauncherIntent.CreateReminder(
                    "call Mom",
                    ReminderTime.At(dayOffset = 1, hour = 0, minute = 15),
                ),
            ) as ActionPlanResult.Planned
        val midnightParams = midnight.plan.parameters as ActionParameters.CreateReminder
        assertEquals("Tomorrow at 12:15 AM", midnightParams.timeLabel)
        assertEquals(
            epochAt(LocalDateTime.of(2026, 3, 16, 0, 15)),
            midnightParams.timeMillis,
        )

        val month = plannerAt(LocalDateTime.of(2026, 1, 31, 23, 50), utc)
            .plan(
                LauncherIntent.CreateReminder(
                    "call Mom",
                    ReminderTime.At(dayOffset = 1, hour = 9, minute = 0),
                ),
            ) as ActionPlanResult.Planned
        assertEquals(
            epochAt(LocalDateTime.of(2026, 2, 1, 9, 0)),
            (month.plan.parameters as ActionParameters.CreateReminder).timeMillis,
        )

        val year = plannerAt(LocalDateTime.of(2026, 12, 31, 23, 50), utc)
            .plan(
                LauncherIntent.CreateReminder(
                    "call Mom",
                    ReminderTime.At(dayOffset = 1, hour = 9, minute = 0),
                ),
            ) as ActionPlanResult.Planned
        assertEquals(
            epochAt(LocalDateTime.of(2027, 1, 1, 9, 0)),
            (year.plan.parameters as ActionParameters.CreateReminder).timeMillis,
        )

        val yearlessNextYear = plannerAt(LocalDateTime.of(2026, 12, 30, 10, 0), utc)
            .plan(
                LauncherIntent.CreateReminder(
                    "call Mom",
                    ReminderTime.OnDate(year = null, month = 1, day = 2, hour = 9, minute = 0),
                ),
            ) as ActionPlanResult.Planned
        val nextYearParams = yearlessNextYear.plan.parameters as ActionParameters.CreateReminder
        assertEquals("2 January 2027 at 9:00 AM", nextYearParams.timeLabel)
        assertEquals(
            epochAt(LocalDateTime.of(2027, 1, 2, 9, 0)),
            nextYearParams.timeMillis,
        )
    }

    @Test
    fun `parsed calendar dates and 24-hour times produce interpreted preview labels`() {
        val dispatcher = FakeDispatcher()
        val executor = executor(dispatcher)

        val monthName = executor.execute(
            parser.parse("Remind me to call Mom on 25 December at 18:30"),
        )
        assertTrue(monthName is ExecutionResult.NeedsConfirmation)
        val monthParams = ((monthName as ExecutionResult.NeedsConfirmation).plan.parameters)
            as ActionParameters.CreateReminder
        assertEquals("call Mom", monthParams.title)
        assertEquals("25 December 2026 at 6:30 PM", monthParams.timeLabel)
        assertEquals(epochAt(LocalDateTime.of(2026, 12, 25, 18, 30)), monthParams.timeMillis)

        val numeric = executor.execute(
            parser.parse("Remind me to call Mom on 25/12/2028 at 09:15"),
        ) as ExecutionResult.NeedsConfirmation
        val numericParams = numeric.plan.parameters as ActionParameters.CreateReminder
        assertEquals("call Mom", numericParams.title)
        assertEquals("25 December 2028 at 9:15 AM", numericParams.timeLabel)
        assertEquals(epochAt(LocalDateTime.of(2028, 12, 25, 9, 15)), numericParams.timeMillis)
        assertTrue(dispatcher.dispatched.isEmpty())

        val pastDate = executor.execute(
            parser.parse("Remind me to call Mom on 25/12/2025 at 18:30"),
        )
        assertTrue(pastDate is ExecutionResult.Failed)
        assertTrue((pastDate as ExecutionResult.Failed).message.contains("already passed"))

        val invalidDate = executor.execute(
            parser.parse("Remind me to call Mom on 31/02/2026 at 18:30"),
        )
        assertTrue(invalidDate is ExecutionResult.Failed)
        assertTrue((invalidDate as ExecutionResult.Failed).message.contains("isn't valid"))
        assertTrue(dispatcher.dispatched.isEmpty())
    }

    @Test
    fun `reminder planning supports calendar dates and leap days safely`() {
        val leap = planner().plan(
            LauncherIntent.CreateReminder(
                "call Mom",
                ReminderTime.OnDate(year = 2028, month = 2, day = 29, hour = 9, minute = 0),
            ),
        ) as ActionPlanResult.Planned
        val leapParams = leap.plan.parameters as ActionParameters.CreateReminder
        assertEquals("29 February 2028 at 9:00 AM", leapParams.timeLabel)
        assertEquals(
            epochAt(LocalDateTime.of(2028, 2, 29, 9, 0)),
            leapParams.timeMillis,
        )

        val nonLeap = planner().plan(
            LauncherIntent.CreateReminder(
                "call Mom",
                ReminderTime.OnDate(year = 2026, month = 2, day = 29, hour = 9, minute = 0),
            ),
        )
        assertTrue(nonLeap is ActionPlanResult.Rejected)
        assertTrue((nonLeap as ActionPlanResult.Rejected).message.orEmpty().contains("isn't a leap year"))

        val yearlessLeap = planner().plan(
            LauncherIntent.CreateReminder(
                "call Mom",
                ReminderTime.OnDate(year = null, month = 2, day = 29, hour = 9, minute = 0),
            ),
        )
        assertTrue(yearlessLeap is ActionPlanResult.Rejected)
        assertTrue((yearlessLeap as ActionPlanResult.Rejected).message.orEmpty().contains("29 February 2028"))

        val explicitPast = planner().plan(
            LauncherIntent.CreateReminder(
                "call Mom",
                ReminderTime.OnDate(year = 2025, month = 12, day = 25, hour = 9, minute = 0),
            ),
        )
        assertTrue(explicitPast is ActionPlanResult.Rejected)
        assertTrue((explicitPast as ActionPlanResult.Rejected).message.orEmpty().contains("already passed"))

        val invalidDate = planner().plan(
            LauncherIntent.CreateReminder(
                "call Mom",
                ReminderTime.OnDate(year = 2026, month = 2, day = 31, hour = 9, minute = 0),
            ),
        )
        assertTrue(invalidDate is ActionPlanResult.Rejected)
        assertTrue((invalidDate as ActionPlanResult.Rejected).message.orEmpty().contains("isn't valid"))

        val todayPast = planner().plan(
            LauncherIntent.CreateReminder(
                "call Mom",
                ReminderTime.OnDate(year = null, month = 1, day = 1, hour = 9, minute = 0),
            ),
        )
        assertTrue(todayPast is ActionPlanResult.Rejected)
        assertTrue((todayPast as ActionPlanResult.Rejected).message.orEmpty().contains("already passed today"))

        val yearlessPastRolls = plannerAt(LocalDateTime.of(2026, 12, 26, 10, 0), utc).plan(
            LauncherIntent.CreateReminder(
                "call Mom",
                ReminderTime.OnDate(year = null, month = 12, day = 25, hour = 9, minute = 0),
            ),
        ) as ActionPlanResult.Planned
        val rolledParams = yearlessPastRolls.plan.parameters as ActionParameters.CreateReminder
        assertEquals("25 December 2027 at 9:00 AM", rolledParams.timeLabel)
        assertEquals(
            epochAt(LocalDateTime.of(2027, 12, 25, 9, 0)),
            rolledParams.timeMillis,
        )
    }

    @Test
    fun `reminder planning converts local date times in the configured timezone`() {
        val instant = Instant.parse("2026-06-15T20:00:00Z")
        val kolkata = ZoneId.of("Asia/Kolkata")

        val utcPlanner = ActionPlanner(
            clock = Clock.fixed(instant, utc),
            capabilities = PlatformCapabilities(36),
        )
        val kolkataPlanner = ActionPlanner(
            clock = Clock.fixed(instant, kolkata),
            capabilities = PlatformCapabilities(36),
        )

        val utcPlan = utcPlanner.plan(
            LauncherIntent.CreateReminder(
                "call Mom",
                ReminderTime.At(dayOffset = 1, hour = 9, minute = 0),
            ),
        ) as ActionPlanResult.Planned
        val kolkataPlan = kolkataPlanner.plan(
            LauncherIntent.CreateReminder(
                "call Mom",
                ReminderTime.At(dayOffset = 0, hour = 9, minute = 0),
            ),
        ) as ActionPlanResult.Planned

        assertEquals(
            epochAt(LocalDateTime.of(2026, 6, 16, 9, 0), utc),
            (utcPlan.plan.parameters as ActionParameters.CreateReminder).timeMillis,
        )
        assertEquals(
            epochAt(LocalDateTime.of(2026, 6, 16, 9, 0), kolkata),
            (kolkataPlan.plan.parameters as ActionParameters.CreateReminder).timeMillis,
        )

        val utcDate = utcPlanner.plan(
            LauncherIntent.CreateReminder(
                "call Mom",
                ReminderTime.OnDate(year = 2026, month = 12, day = 25, hour = 18, minute = 30),
            ),
        ) as ActionPlanResult.Planned
        val kolkataDate = kolkataPlanner.plan(
            LauncherIntent.CreateReminder(
                "call Mom",
                ReminderTime.OnDate(year = 2026, month = 12, day = 25, hour = 18, minute = 30),
            ),
        ) as ActionPlanResult.Planned
        val utcMillis = (utcDate.plan.parameters as ActionParameters.CreateReminder).timeMillis
        val kolkataMillis = (kolkataDate.plan.parameters as ActionParameters.CreateReminder).timeMillis
        assertEquals(epochAt(LocalDateTime.of(2026, 12, 25, 18, 30), utc), utcMillis)
        assertEquals(epochAt(LocalDateTime.of(2026, 12, 25, 18, 30), kolkata), kolkataMillis)
        assertFalse(utcMillis == kolkataMillis)
    }

    @Test
    fun `expired reminder preview is not dispatched and asks for a new time`() {
        val mutableClock = MutableClock(Instant.ofEpochMilli(fixedNow), utc)
        val dispatcher = FakeDispatcher()
        val executor = executor(dispatcher, clock = mutableClock)

        val preview = executor.execute(
            LauncherIntent.CreateReminder(
                title = "call Mom",
                time = ReminderTime.AfterSeconds(60),
            ),
        )
        assertTrue(preview is ExecutionResult.NeedsConfirmation)
        val plan = (preview as ExecutionResult.NeedsConfirmation).plan
        val params = plan.parameters as ActionParameters.CreateReminder
        assertEquals("call Mom", params.title)
        assertEquals(fixedNow + 60_000L, params.timeMillis)
        assertTrue(dispatcher.dispatched.isEmpty())

        // Advance the clock exactly to the planned timestamp: it has passed.
        mutableClock.instant = Instant.ofEpochMilli(fixedNow + 60_000L)
        val expired = executor.executeConfirmed(plan)
        assertTrue(expired is ExecutionResult.Failed)
        val message = (expired as ExecutionResult.Failed).message
        assertTrue(message.contains("has passed"))
        assertTrue(message.contains("Choose a new time"))
        assertTrue(dispatcher.dispatched.isEmpty())
        assertEquals("call Mom", (plan.parameters as ActionParameters.CreateReminder).title)
    }

    @Test
    fun `default action ids include every 3_2 capability`() {
        assertEquals(
            setOf(
                ActionId.OPEN_APPLICATION,
                ActionId.WEB_SEARCH,
                ActionId.CALCULATE,
                ActionId.SET_TIMER,
                ActionId.SET_ALARM,
                ActionId.OPEN_NAVIGATION,
                ActionId.CREATE_NOTE,
                ActionId.CREATE_REMINDER,
                ActionId.COMPOSE_MESSAGE,
            ),
            ActionExecutor.defaultActionIds(),
        )
    }
}
