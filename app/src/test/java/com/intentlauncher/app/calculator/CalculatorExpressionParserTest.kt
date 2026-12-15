package com.intentlauncher.app.calculator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class CalculatorExpressionParserTest {

    private val parser = CalculatorExpressionParser()

    private fun evaluate(expression: String): CalculationOutcome {
        val prepared = CalculatorEngine.prepare(CalculationRequest.Arithmetic(expression))
        assertTrue("Expected $expression to prepare", prepared is CalculationPreparation.Ready)
        return CalculatorEngine.evaluate(
            (prepared as CalculationPreparation.Ready).problem,
            Locale.US,
        )
    }

    private fun headline(expression: String): String {
        val outcome = evaluate(expression)
        assertTrue("Expected $expression to evaluate: $outcome", outcome is CalculationOutcome.Success)
        return (outcome as CalculationOutcome.Success).result.headline
    }

    private fun parseError(expression: String): ExpressionParseResult.Error {
        val result = parser.parse(expression)
        assertTrue("Expected $expression to fail parsing", result is ExpressionParseResult.Error)
        return result as ExpressionParseResult.Error
    }

    @Test
    fun `respects multiplication and division precedence`() {
        assertEquals("14", headline("2 + 3 * 4"))
        assertEquals("20", headline("(2 + 3) * 4"))
        assertEquals("10", headline("20 / 5 + 3 * 2"))
        assertEquals("9", headline("2 * (3 + 4) - 5"))
    }

    @Test
    fun `uses standard left associativity`() {
        assertEquals("5", headline("10 - 3 - 2"))
        assertEquals("5", headline("100 / 10 / 2"))
    }

    @Test
    fun `supports unary negatives and decimal arithmetic`() {
        assertEquals("-3", headline("-5 + 2"))
        assertEquals("-6", headline("2 * -3"))
        assertEquals("-5", headline("-(2 + 3)"))
        assertEquals("5", headline("--5"))
        assertEquals("0.3", headline("0.1 + 0.2"))
        assertEquals("11", headline("5.5 * 2"))
        assertEquals("3.5", headline("7 / 2"))
        assertEquals("0.125", headline("1 / 8"))
        assertEquals("0.3333333333", headline("1 / 3"))
    }

    @Test
    fun `accepts grouped numbers and common math symbols`() {
        assertEquals("3,500", headline("1,000 + 2,500"))
        assertEquals("5", headline("10 \u00D7 2 \u00F7 4"))
        assertEquals("4", headline("5 \u2212 1"))
    }

    @Test
    fun `reports divide by zero safely`() {
        val simple = evaluate("1 / 0") as CalculationOutcome.Failure
        assertEquals(CalculatorErrorKind.DIVIDE_BY_ZERO, simple.kind)
        assertEquals("Cannot divide by zero.", simple.message)

        val nested = evaluate("5 / (2 - 2)") as CalculationOutcome.Failure
        assertEquals(CalculatorErrorKind.DIVIDE_BY_ZERO, nested.kind)
    }

    @Test
    fun `rejects malformed expressions`() {
        listOf(
            "",
            "   ",
            "2 +",
            "(2 + 3",
            "2 + 3)",
            "2 3",
            "()",
            "2 ** 3",
            "2 + / 3",
        ).forEach { expression ->
            val error = parseError(expression)
            assertEquals("For '$expression'", CalculatorErrorKind.INVALID_INPUT, error.kind)
            assertTrue("For '$expression'", error.message.isNotBlank())
        }
    }

    @Test
    fun `reports unsupported operators and functions`() {
        val power = parseError("2 ^ 3")
        assertEquals(CalculatorErrorKind.UNSUPPORTED, power.kind)
        assertTrue(power.message.contains("Exponents"))

        val percent = parseError("50%")
        assertEquals(CalculatorErrorKind.UNSUPPORTED, percent.kind)
        assertTrue(percent.message.contains("percentage"))

        val factorial = parseError("5!")
        assertEquals(CalculatorErrorKind.UNSUPPORTED, factorial.kind)
        assertTrue(factorial.message.contains("Factorials"))

        val function = parseError("sqrt(25)")
        assertEquals(CalculatorErrorKind.UNSUPPORTED, function.kind)
        assertTrue(function.message.contains("sqrt"))
        assertTrue(function.message.contains("supported function"))
    }

    @Test
    fun `enforces input length bound`() {
        val tooLong = "1" + "+1".repeat(CalculatorLimits.MAX_INPUT_LENGTH)
        val error = parseError(tooLong)
        assertEquals(CalculatorErrorKind.OUT_OF_BOUNDS, error.kind)
        assertTrue(error.message.contains("too long"))
    }

    @Test
    fun `enforces nesting depth bound`() {
        val allowed = "(".repeat(CalculatorLimits.MAX_NESTING_DEPTH) +
            "1" +
            ")".repeat(CalculatorLimits.MAX_NESTING_DEPTH)
        assertEquals("1", headline(allowed))

        val depth = CalculatorLimits.MAX_NESTING_DEPTH + 1
        val tooDeep = "(".repeat(depth) + "1" + ")".repeat(depth)
        val error = parseError(tooDeep)
        assertEquals(CalculatorErrorKind.OUT_OF_BOUNDS, error.kind)
        assertTrue(error.message.contains("nested too deeply"))
    }

    @Test
    fun `enforces numeric magnitude boundaries`() {
        val max = "1000000000000000000"
        assertEquals("1,000,000,000,000,000,000", headline(max))

        val literalTooLarge = parseError("1000000000000000001")
        assertEquals(CalculatorErrorKind.OUT_OF_BOUNDS, literalTooLarge.kind)
        assertTrue(literalTooLarge.message.contains("too large"))

        // Individual operands are within bounds, but the product is not.
        val overflow = evaluate("1000000000 * 2000000000") as CalculationOutcome.Failure
        assertEquals(CalculatorErrorKind.OUT_OF_BOUNDS, overflow.kind)
        assertTrue(overflow.message.contains("too large"))

        // Exactly at the magnitude ceiling is accepted.
        assertEquals(
            "1,000,000,000,000,000,000",
            headline("1000000000 * 1000000000"),
        )
    }
}
