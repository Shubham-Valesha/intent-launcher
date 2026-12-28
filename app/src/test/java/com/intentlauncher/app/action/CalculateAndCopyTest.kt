package com.intentlauncher.app.action

import com.intentlauncher.app.calculator.CopyStep
import com.intentlauncher.app.execution.ExecutionResult
import com.intentlauncher.app.intent.IntentParser
import com.intentlauncher.app.intent.LauncherIntent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalculateAndCopyTest {
    private val parser = IntentParser()
    private val planner = ActionPlanner()

    private fun evaluate(input: String): ExecutionResult {
        val planned = planner.plan(parser.parse(input)) as ActionPlanResult.Planned
        return CalculatorHandler().execute(planned.plan)
    }

    private fun result(input: String) =
        requireNotNull((evaluate(input) as ExecutionResult.Success).calculation)

    @Test
    fun `copy total prepares only the unformatted amount`() {
        val exclusive = result("Calculate 18% GST on 5000 and copy the total.")
        assertEquals(CopyStep.TOTAL, exclusive.copyStep)
        assertEquals("5900", exclusive.clipboardText)
        assertEquals(2, exclusive.lines.size)
        assertEquals("5900", result("18% GST inclusive of 5900, then copy total").clipboardText)
    }

    @Test
    fun `copy result retains the ordinary breakdown`() {
        val ordinary = result("18% GST on 5000")
        assertNull(ordinary.copyStep)
        val requested = result("18% GST on 5000 AND THEN COPY RESULT")
        assertEquals(CopyStep.RESULT, requested.copyStep)
        assertEquals(ordinary.copyText, requested.clipboardText)
        assertEquals("4", result("2+2 and copy the result").clipboardText)
    }

    @Test
    fun `failed calculation has no clipboard payload`() {
        assertTrue(evaluate("1/0 and copy the result") is ExecutionResult.Failed)
        assertTrue(planner.plan(parser.parse("120% GST on 5000 and copy total")) is ActionPlanResult.Rejected)
    }

    @Test
    fun `explicit searches retain the whole query`() {
        val query = "2+2 and copy the result"
        assertEquals(LauncherIntent.WebSearch(query), parser.parse("search for $query"))
    }
}
