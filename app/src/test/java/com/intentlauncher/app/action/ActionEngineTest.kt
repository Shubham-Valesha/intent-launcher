package com.intentlauncher.app.action

import com.intentlauncher.app.apps.AppCatalog
import com.intentlauncher.app.apps.AppResolution
import com.intentlauncher.app.apps.AppResolver
import com.intentlauncher.app.apps.InstalledApp
import com.intentlauncher.app.calculator.CalculationProblem
import com.intentlauncher.app.calculator.CalculationRequest
import com.intentlauncher.app.calculator.GstBasis
import com.intentlauncher.app.execution.ExecutionResult
import com.intentlauncher.app.execution.ExecutionStatus
import com.intentlauncher.app.intent.LauncherIntent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class ActionEngineTest {

    private class FakeCatalog(
        private val apps: List<InstalledApp> = emptyList(),
    ) : AppCatalog {
        private val resolver = AppResolver()
        override fun allApps(): List<InstalledApp> = apps
        override fun resolve(query: String): AppResolution = resolver.resolve(query, apps)
        override fun findApp(packageName: String): InstalledApp? =
            apps.firstOrNull { it.packageName == packageName }
    }

    private class RecordingHandler(
        override val actionId: ActionId,
        private val result: (ActionPlan) -> ExecutionResult = {
            ExecutionResult.Success("handled ${it.actionId}")
        },
    ) : ActionHandler {
        val plans = mutableListOf<ActionPlan>()

        override fun execute(plan: ActionPlan): ExecutionResult {
            plans += plan
            return result(plan)
        }
    }

    private val planner = ActionPlanner()

    @Test
    fun `open application planning carries validated parameters and hand-off policy`() {
        val planned = planner.plan(LauncherIntent.OpenApplication(" Spotify "))
        assertTrue(planned is ActionPlanResult.Planned)
        val plan = (planned as ActionPlanResult.Planned).plan

        assertEquals(ActionId.OPEN_APPLICATION, plan.actionId)
        assertEquals(ActionParameters.OpenApplication("Spotify"), plan.parameters)
        assertEquals(ActionConfidence.HIGH, plan.confidence)
        assertEquals(ResolutionState.UNRESOLVED, plan.resolution)
        assertEquals(ExecutionPolicy.HAND_OFF, plan.policy)
    }

    @Test
    fun `web search planning is resolved and hand-off`() {
        val planned = planner.plan(LauncherIntent.WebSearch("  AI news  "))
        assertTrue(planned is ActionPlanResult.Planned)
        val plan = (planned as ActionPlanResult.Planned).plan

        assertEquals(ActionId.WEB_SEARCH, plan.actionId)
        assertEquals(ActionParameters.WebSearch("AI news"), plan.parameters)
        assertEquals(ActionConfidence.HIGH, plan.confidence)
        assertEquals(ResolutionState.RESOLVED, plan.resolution)
        assertEquals(ExecutionPolicy.HAND_OFF, plan.policy)
    }

    @Test
    fun `calculator planning validates parameters and resolves locally`() {
        val planned = planner.plan(
            LauncherIntent.Calculate(
                CalculationRequest.PercentageOf("18", "5000"),
            ),
        )
        assertTrue(planned is ActionPlanResult.Planned)
        val plan = (planned as ActionPlanResult.Planned).plan

        assertEquals(ActionId.CALCULATE, plan.actionId)
        assertEquals(
            ActionParameters.Calculate(
                CalculationProblem.PercentageOf(BigDecimal("18"), BigDecimal("5000")),
            ),
            plan.parameters,
        )
        assertEquals(ActionConfidence.HIGH, plan.confidence)
        assertEquals(ResolutionState.RESOLVED, plan.resolution)
        assertEquals(ExecutionPolicy.AUTOMATIC, plan.policy)
    }

    @Test
    fun `unknown and blank intents never become executable plans`() {
        val unknown = planner.plan(LauncherIntent.Unknown)
        assertTrue(unknown is ActionPlanResult.Rejected)
        assertEquals(PlanRejectionKind.UNKNOWN, (unknown as ActionPlanResult.Rejected).kind)
        assertNull(unknown.message)

        val blankApp = planner.plan(LauncherIntent.OpenApplication("   "))
        assertTrue(blankApp is ActionPlanResult.Rejected)
        assertEquals(PlanRejectionKind.INVALID, (blankApp as ActionPlanResult.Rejected).kind)
        assertEquals("Tell me which app to open.", blankApp.message)

        val blankSearch = planner.plan(LauncherIntent.WebSearch(" "))
        assertTrue(blankSearch is ActionPlanResult.Rejected)
        assertEquals(PlanRejectionKind.INVALID, (blankSearch as ActionPlanResult.Rejected).kind)
        assertEquals("Tell me what to search for.", blankSearch.message)
    }

    @Test
    fun `malformed, unsupported, and ambiguous calculations are rejected during planning`() {
        val malformed = planner.plan(
            LauncherIntent.Calculate(CalculationRequest.Arithmetic("(2 + 3")),
        )
        assertTrue(malformed is ActionPlanResult.Rejected)
        assertEquals(PlanRejectionKind.INVALID, (malformed as ActionPlanResult.Rejected).kind)
        assertTrue(malformed.message.orEmpty().contains("parentheses"))

        val unsupported = planner.plan(
            LauncherIntent.Calculate(CalculationRequest.Arithmetic("sqrt(25)")),
        )
        assertTrue(unsupported is ActionPlanResult.Rejected)
        assertEquals(
            PlanRejectionKind.NOT_SUPPORTED,
            (unsupported as ActionPlanResult.Rejected).kind,
        )
        assertTrue(unsupported.message.orEmpty().contains("sqrt"))

        val ambiguousGst = planner.plan(
            LauncherIntent.Calculate(
                CalculationRequest.Gst("18", "5000", GstBasis.UNSPECIFIED),
            ),
        )
        assertTrue(ambiguousGst is ActionPlanResult.Rejected)
        assertEquals(
            PlanRejectionKind.INVALID,
            (ambiguousGst as ActionPlanResult.Rejected).kind,
        )
    }

    @Test
    fun `registry routes each plan to its independent handler`() {
        val appHandler = RecordingHandler(ActionId.OPEN_APPLICATION)
        val searchHandler = RecordingHandler(ActionId.WEB_SEARCH)
        val calcHandler = RecordingHandler(ActionId.CALCULATE)
        val registry = ActionRegistry(listOf(appHandler, searchHandler, calcHandler))
        val plan = ActionPlan(
            actionId = ActionId.WEB_SEARCH,
            parameters = ActionParameters.WebSearch("news"),
            confidence = ActionConfidence.HIGH,
            resolution = ResolutionState.RESOLVED,
            policy = ExecutionPolicy.HAND_OFF,
        )

        val result = registry.execute(plan)

        assertEquals(ExecutionStatus.SUCCESS, result.status)
        assertEquals(listOf(plan), searchHandler.plans)
        assertTrue(appHandler.plans.isEmpty())
        assertTrue(calcHandler.plans.isEmpty())
    }

    @Test
    fun `registry returns not supported when no handler is registered`() {
        val registry = ActionRegistry(listOf(RecordingHandler(ActionId.WEB_SEARCH)))
        val plan = ActionPlan(
            actionId = ActionId.CALCULATE,
            parameters = ActionParameters.WebSearch("wrong parameters"),
            confidence = ActionConfidence.HIGH,
            resolution = ResolutionState.RESOLVED,
            policy = ExecutionPolicy.AUTOMATIC,
        )

        val result = registry.execute(plan)

        assertTrue(result is ExecutionResult.NotSupported)
        assertEquals(ExecutionStatus.NOT_SUPPORTED, result.status)
    }

    @Test
    fun `registry stops before execution when confirmation is required`() {
        val handler = RecordingHandler(ActionId.CALCULATE)
        val registry = ActionRegistry(listOf(handler))
        val planned = planner.plan(
            LauncherIntent.Calculate(CalculationRequest.Arithmetic("2 + 2")),
        ) as ActionPlanResult.Planned
        val plan = planned.plan.copy(policy = ExecutionPolicy.REQUIRES_CONFIRMATION)

        val result = registry.execute(plan)

        assertTrue(result is ExecutionResult.NeedsConfirmation)
        assertEquals(ExecutionStatus.NEEDS_CONFIRMATION, result.status)
        assertEquals(
            "This action needs your confirmation before it can run.",
            (result as ExecutionResult.NeedsConfirmation).message,
        )
        assertTrue(handler.plans.isEmpty())
    }

    @Test
    fun `destination resolution is pure and precedes execution`() {
        val apps = listOf(
            InstalledApp("com.google.android.apps.youtube.music", "YouTube Music"),
            InstalledApp("com.voxtrona.music", "Music"),
        )
        val resolver = ApplicationDestinationResolver(FakeCatalog(apps))

        val ambiguous = resolver.resolve("music")
        assertTrue(ambiguous is ApplicationDestinationResolver.Resolution.Ambiguous)
        assertEquals(2, (ambiguous as ApplicationDestinationResolver.Resolution.Ambiguous).candidates.size)

        val camera = ApplicationDestinationResolver(FakeCatalog()).resolve("camera")
        assertTrue(camera is ApplicationDestinationResolver.Resolution.CameraFallback)
        assertEquals("camera", (camera as ApplicationDestinationResolver.Resolution.CameraFallback).query)

        val missing = ApplicationDestinationResolver(FakeCatalog()).resolve("spotify")
        assertTrue(missing is ApplicationDestinationResolver.Resolution.NotFound)
        assertEquals("spotify", (missing as ApplicationDestinationResolver.Resolution.NotFound).query)
    }

    @Test
    fun `handlers reject mismatched parameters without side effects`() {
        val handler = OpenApplicationHandler(FakeCatalog(), object : com.intentlauncher.app.execution.ActionLauncher {
            override fun launchApp(app: InstalledApp): Boolean = error("must not launch")
            override fun openUrl(url: String): Boolean = error("must not open url")
            override fun findOnPlayStore(query: String): Boolean = error("must not open store")
            override fun openCamera(): Boolean = error("must not open camera")
        })
        val plan = ActionPlan(
            actionId = ActionId.OPEN_APPLICATION,
            parameters = ActionParameters.WebSearch("news"),
            confidence = ActionConfidence.HIGH,
            resolution = ResolutionState.RESOLVED,
            policy = ExecutionPolicy.HAND_OFF,
        )

        val result = handler.execute(plan)

        assertTrue(result is ExecutionResult.Failed)
        assertEquals("Tell me which app to open.", (result as ExecutionResult.Failed).message)
    }
}
