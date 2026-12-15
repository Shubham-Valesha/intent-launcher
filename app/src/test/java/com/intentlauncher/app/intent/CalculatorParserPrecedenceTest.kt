package com.intentlauncher.app.intent

import com.intentlauncher.app.calculator.CalculationRequest
import com.intentlauncher.app.calculator.GstBasis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Parser precedence regressions for the 3.1 calculator capability. */
class CalculatorParserPrecedenceTest {

    private val parser = IntentParser()

    @Test
    fun `calculator phrases become calculate intents`() {
        val gst = parser.parse("Calculate 18% GST on 5000")
        assertTrue(gst is LauncherIntent.Calculate)
        assertEquals(
            CalculationRequest.Gst("18", "5000", GstBasis.EXCLUSIVE),
            (gst as LauncherIntent.Calculate).request,
        )

        val percent = parser.parse("What is 18% of 5000?")
        assertTrue(percent is LauncherIntent.Calculate)
        assertEquals(
            CalculationRequest.PercentageOf("18", "5000"),
            (percent as LauncherIntent.Calculate).request,
        )

        val increase = parser.parse("Add 18% to 5000")
        assertTrue(increase is LauncherIntent.Calculate)
        assertEquals(
            CalculationRequest.PercentageChange(
                com.intentlauncher.app.calculator.PercentageDirection.INCREASE,
                "18",
                "5000",
            ),
            (increase as LauncherIntent.Calculate).request,
        )

        val arithmetic = parser.parse("What is (10 + 5) * 2?")
        assertTrue(arithmetic is LauncherIntent.Calculate)
        assertEquals(
            CalculationRequest.Arithmetic("(10 + 5) * 2"),
            (arithmetic as LauncherIntent.Calculate).request,
        )
    }

    @Test
    fun `calculator app searches remain web searches`() {
        val result = parser.parse("best calculator app")
        assertTrue(result is LauncherIntent.WebSearch)
        assertEquals("best calculator app", (result as LauncherIntent.WebSearch).query)

        val explicit = parser.parse("search for 2+2")
        assertTrue(explicit is LauncherIntent.WebSearch)
        assertEquals("2+2", (explicit as LauncherIntent.WebSearch).query)

        val google = parser.parse("google 18% GST on 5000")
        assertTrue(google is LauncherIntent.WebSearch)
        assertEquals("18% GST on 5000", (google as LauncherIntent.WebSearch).query)
    }

    @Test
    fun `open verbs still take priority over calculator detection`() {
        val result = parser.parse("open calculator")
        assertTrue(result is LauncherIntent.OpenApplication)
        assertEquals("calculator", (result as LauncherIntent.OpenApplication).appQuery)

        val youtube = parser.parse("Open YouTube")
        assertTrue(youtube is LauncherIntent.OpenApplication)
        assertEquals("YouTube", (youtube as LauncherIntent.OpenApplication).appQuery)
    }

    @Test
    fun `non-mathematical calculate requests keep the web-request fallback`() {
        val area = parser.parse("Calculate area of a circle")
        assertTrue(area is LauncherIntent.WebSearch)
        assertEquals("Calculate area of a circle", (area as LauncherIntent.WebSearch).query)

        val question = parser.parse("What is a black hole?")
        assertTrue(question is LauncherIntent.WebSearch)
        assertEquals("What is a black hole", (question as LauncherIntent.WebSearch).query)
    }

    @Test
    fun `function-like expressions are never treated as app names`() {
        val result = parser.parse("sqrt(16)")
        assertTrue(result is LauncherIntent.Calculate)
        assertEquals(
            CalculationRequest.Arithmetic("sqrt(16)"),
            (result as LauncherIntent.Calculate).request,
        )
    }

    @Test
    fun `bare app names and unknown input keep their existing behavior`() {
        val app = parser.parse("YouTube")
        assertTrue(app is LauncherIntent.OpenApplication)
        assertEquals("YouTube", (app as LauncherIntent.OpenApplication).appQuery)

        assertEquals(LauncherIntent.Unknown, parser.parse("Do something cool"))
        assertEquals(LauncherIntent.Unknown, parser.parse(""))
    }
}
