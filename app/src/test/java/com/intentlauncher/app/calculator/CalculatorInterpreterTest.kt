package com.intentlauncher.app.calculator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalculatorInterpreterTest {

    private val interpreter = CalculatorInterpreter()

    @Test
    fun `understands percentage of questions`() {
        assertEquals(
            CalculationRequest.PercentageOf("18", "5000"),
            interpreter.interpret("What is 18% of 5000?"),
        )
        assertEquals(
            CalculationRequest.PercentageOf("18", "5000"),
            interpreter.interpret("what is 18 percent of 5000"),
        )
        assertEquals(
            CalculationRequest.PercentageOf("12.5", "800"),
            interpreter.interpret("How much is 12.5% of 800?"),
        )
        assertEquals(
            CalculationRequest.PercentageOf("18", "5,000"),
            interpreter.interpret("18% of \u20B95,000"),
        )
    }

    @Test
    fun `understands percentage increase and decrease phrases`() {
        assertEquals(
            CalculationRequest.PercentageChange(PercentageDirection.INCREASE, "18", "5000"),
            interpreter.interpret("Add 18% to 5000"),
        )
        assertEquals(
            CalculationRequest.PercentageChange(PercentageDirection.DECREASE, "18", "5000"),
            interpreter.interpret("Subtract 18% from 5000"),
        )
        assertEquals(
            CalculationRequest.PercentageChange(PercentageDirection.INCREASE, "18", "5000"),
            interpreter.interpret("Increase 5000 by 18%"),
        )
        assertEquals(
            CalculationRequest.PercentageChange(PercentageDirection.DECREASE, "18", "5000"),
            interpreter.interpret("Reduce 5000 by 18 percent"),
        )
    }

    @Test
    fun `interprets explicit GST exclusive wording`() {
        assertEquals(
            CalculationRequest.Gst("18", "5000", GstBasis.EXCLUSIVE),
            interpreter.interpret("Calculate 18% GST on 5000"),
        )
        assertEquals(
            CalculationRequest.Gst("18", "5000", GstBasis.EXCLUSIVE),
            interpreter.interpret("What is 18% GST on 5000?"),
        )
        assertEquals(
            CalculationRequest.Gst("18", "5000", GstBasis.EXCLUSIVE),
            interpreter.interpret("18% GST exclusive of 5000"),
        )
        assertEquals(
            CalculationRequest.Gst("18", "5000", GstBasis.EXCLUSIVE),
            interpreter.interpret("18% GST on 5000 excluding GST"),
        )
        assertEquals(
            CalculationRequest.Gst("18", "5000", GstBasis.EXCLUSIVE),
            interpreter.interpret("18% GST on 5000 not included"),
        )
    }

    @Test
    fun `interprets explicit GST inclusive wording`() {
        assertEquals(
            CalculationRequest.Gst("18", "5900", GstBasis.INCLUSIVE),
            interpreter.interpret("18% GST inclusive of 5900"),
        )
        assertEquals(
            CalculationRequest.Gst("18", "5900", GstBasis.INCLUSIVE),
            interpreter.interpret("5900 including 18% GST"),
        )
        assertEquals(
            CalculationRequest.Gst("18", "5900", GstBasis.INCLUSIVE),
            interpreter.interpret("5900 at 18% GST after tax"),
        )
        assertEquals(
            CalculationRequest.Gst("18", "5900", GstBasis.INCLUSIVE),
            interpreter.interpret("18% GST on 5900 inclusive of GST"),
        )
    }

    @Test
    fun `leaves GST basis unspecified when the wording does not say`() {
        assertEquals(
            CalculationRequest.Gst("18", "5000", GstBasis.UNSPECIFIED),
            interpreter.interpret("18% GST 5000"),
        )
        assertEquals(
            CalculationRequest.Gst("18", "5000", GstBasis.UNSPECIFIED),
            interpreter.interpret("GST of 18% for 5000 inclusive and exclusive"),
        )
    }

    @Test
    fun `preserves a negative GST amount so validation can reject it`() {
        assertEquals(
            CalculationRequest.Gst("18", "-5000", GstBasis.EXCLUSIVE),
            interpreter.interpret("Calculate 18% GST on -5000"),
        )
    }

    @Test
    fun `extracts arithmetic expressions with optional prefixes`() {
        assertArithmetic("2 + 2", "2 + 2")
        assertArithmetic("What is 2 + 2?", "2 + 2")
        assertArithmetic("Calculate (10 + 5) * 2", "(10 + 5) * 2")
        assertArithmetic("solve 2 + 2", "2 + 2")
        assertArithmetic("calculate 5", "5")
        assertArithmetic("calc -7 * 3", "-7 * 3")
        assertArithmetic("5 \u00D7 4 \u00F7 2 \u2212 1", "5 * 4 / 2 - 1")
    }

    @Test
    fun `recognises function-like math expressions for unsupported recovery`() {
        assertArithmetic("sqrt(25)", "sqrt(25)")
        assertArithmetic("calculate sqrt(25)", "sqrt(25)")
        assertArithmetic("sin(30) + 2", "sin(30) + 2")
        assertArithmetic("calculate 3! + 2", "3! + 2")
    }

    @Test
    fun `does not claim non-mathematical calculate phrases or app searches`() {
        listOf(
            "best calculator app",
            "open calculator",
            "search for 2+2",
            "Calculate area of a circle",
            "calculate my BMI",
            "What is a black hole?",
            "What is the weather?",
            "Open YouTube",
            "YouTube",
        ).forEach { input ->
            assertNull("Expected no calculator request for '$input'", interpreter.interpret(input))
        }
    }

    private fun assertArithmetic(input: String, expectedExpression: String) {
        val request = interpreter.interpret(input)
        assertTrue("Expected arithmetic for '$input', got $request", request is CalculationRequest.Arithmetic)
        assertEquals(expectedExpression, (request as CalculationRequest.Arithmetic).expression)
    }
}
