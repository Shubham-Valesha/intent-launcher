package com.intentlauncher.app.calculator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.util.Locale

class CalculatorEngineTest {

    private fun ready(request: CalculationRequest): CalculationProblem {
        val prepared = CalculatorEngine.prepare(request)
        assertTrue("Expected $request to be valid: $prepared", prepared is CalculationPreparation.Ready)
        return (prepared as CalculationPreparation.Ready).problem
    }

    private fun success(
        request: CalculationRequest,
        locale: Locale = Locale.US,
    ): CalculationResult {
        val outcome = CalculatorEngine.evaluate(ready(request), locale)
        assertTrue("Expected success for $request: $outcome", outcome is CalculationOutcome.Success)
        return (outcome as CalculationOutcome.Success).result
    }

    @Test
    fun `percentage of returns the expected value`() {
        val result = success(CalculationRequest.PercentageOf("18", "5000"))
        assertEquals("18% of 5,000", result.expression)
        assertEquals("900", result.headline)
        assertEquals("900", result.copyText)
        assertTrue(result.lines.isEmpty())
    }

    @Test
    fun `percentage of handles decimals and negative amounts`() {
        assertEquals("100", success(CalculationRequest.PercentageOf("12.5", "800")).copyText)
        assertEquals("-900", success(CalculationRequest.PercentageOf("18", "-5000")).copyText)
        assertEquals("5", success(CalculationRequest.PercentageOf("2.5", "200")).copyText)
    }

    @Test
    fun `percentage increase and decrease use the original amount as the base`() {
        val increased = success(
            CalculationRequest.PercentageChange(
                PercentageDirection.INCREASE,
                "18",
                "5000",
            ),
        )
        assertEquals("5,900", increased.headline)
        assertEquals("5900", increased.copyText)

        val decreased = success(
            CalculationRequest.PercentageChange(
                PercentageDirection.DECREASE,
                "18",
                "5000",
            ),
        )
        assertEquals("4,100", decreased.headline)
        assertEquals("4100", decreased.copyText)
    }

    @Test
    fun `percentage calculations reject invalid and negative percentages`() {
        val invalid = CalculatorEngine.prepare(CalculationRequest.PercentageOf("abc", "5000"))
        assertTrue(invalid is CalculationPreparation.Rejected)
        assertEquals(CalculatorErrorKind.INVALID_INPUT, (invalid as CalculationPreparation.Rejected).kind)

        val negative = CalculatorEngine.prepare(CalculationRequest.PercentageOf("-18", "5000"))
        assertTrue(negative is CalculationPreparation.Rejected)
        assertEquals(CalculatorErrorKind.INVALID_INPUT, (negative as CalculationPreparation.Rejected).kind)
        assertTrue((negative as CalculationPreparation.Rejected).message.contains("can't be negative"))
    }

    @Test
    fun `GST exclusive returns tax and payable total with a stated assumption`() {
        val result = success(CalculationRequest.Gst("18", "5000", GstBasis.EXCLUSIVE))
        assertEquals("18% GST on 5,000", result.expression)
        assertEquals("5,900", result.headline)
        assertEquals(
            listOf(
                CalculationLine("Tax (18%)", "900"),
                CalculationLine("Total (incl. GST)", "5,900"),
            ),
            result.lines,
        )
        assertTrue(result.note.orEmpty().contains("before tax"))
        assertTrue(result.note.orEmpty().contains("GST exclusive"))
        assertEquals(
            "Tax (18%): 900\nTotal (incl. GST): 5900",
            result.copyText,
        )
    }

    @Test
    fun `GST exclusive rounds tax to paise`() {
        val result = success(CalculationRequest.Gst("18", "5000.50", GstBasis.EXCLUSIVE))
        assertEquals("5,900.59", result.headline)
        assertEquals("900.09", result.lines[0].value)
        assertEquals("5,900.59", result.lines[1].value)

        val rounded = success(CalculationRequest.Gst("18", "100.05", GstBasis.EXCLUSIVE))
        assertEquals("18.01", rounded.lines[0].value)
        assertEquals("118.06", rounded.lines[1].value)
    }

    @Test
    fun `GST inclusive separates base tax and total`() {
        val result = success(CalculationRequest.Gst("18", "5900", GstBasis.INCLUSIVE))
        assertEquals("18% GST inclusive of 5,900", result.expression)
        assertEquals("5,900", result.headline)
        assertEquals(
            listOf(
                CalculationLine("Base (before GST)", "5,000"),
                CalculationLine("Tax (18%)", "900"),
                CalculationLine("Total (incl. GST)", "5,900"),
            ),
            result.lines,
        )
        assertTrue(result.note.orEmpty().contains("includes GST"))
        assertTrue(result.note.orEmpty().contains("GST inclusive"))
        assertEquals(
            "Base (before GST): 5000\nTax (18%): 900\nTotal (incl. GST): 5900",
            result.copyText,
        )
    }

    @Test
    fun `GST inclusive rounds tax and keeps the components consistent`() {
        val result = success(CalculationRequest.Gst("18", "5000", GstBasis.INCLUSIVE))
        assertEquals(
            listOf(
                CalculationLine("Base (before GST)", "4,237.29"),
                CalculationLine("Tax (18%)", "762.71"),
                CalculationLine("Total (incl. GST)", "5,000"),
            ),
            result.lines,
        )
    }

    @Test
    fun `GST without an explicit basis is rejected instead of guessed`() {
        val prepared = CalculatorEngine.prepare(CalculationRequest.Gst("18", "5000", GstBasis.UNSPECIFIED))
        assertTrue(prepared is CalculationPreparation.Rejected)
        val rejected = prepared as CalculationPreparation.Rejected
        assertEquals(CalculatorErrorKind.INVALID_INPUT, rejected.kind)
        assertTrue(rejected.message.contains("before or after GST"))

        val problem = CalculationProblem.Gst(BigDecimal("18"), BigDecimal("5000"), GstBasis.UNSPECIFIED)
        val evaluated = CalculatorEngine.evaluate(problem, Locale.US)
        assertTrue(evaluated is CalculationOutcome.Failure)
        assertEquals(CalculatorErrorKind.INVALID_INPUT, (evaluated as CalculationOutcome.Failure).kind)
    }

    @Test
    fun `GST validates rate and amount bounds`() {
        val negativeAmount = CalculatorEngine.prepare(CalculationRequest.Gst("18", "-5000", GstBasis.EXCLUSIVE))
        assertTrue(negativeAmount is CalculationPreparation.Rejected)
        assertTrue((negativeAmount as CalculationPreparation.Rejected).message.contains("negative"))

        val tooHighRate = CalculatorEngine.prepare(CalculationRequest.Gst("101", "5000", GstBasis.EXCLUSIVE))
        assertTrue(tooHighRate is CalculationPreparation.Rejected)
        assertTrue((tooHighRate as CalculationPreparation.Rejected).message.contains("between 0% and 100%"))

        val negativeRate = CalculatorEngine.prepare(CalculationRequest.Gst("-5", "5000", GstBasis.EXCLUSIVE))
        assertTrue(negativeRate is CalculationPreparation.Rejected)

        val tooLarge = CalculatorEngine.prepare(
            CalculationRequest.Gst("18", "1000000000000000001", GstBasis.EXCLUSIVE),
        )
        assertTrue(tooLarge is CalculationPreparation.Rejected)
        assertEquals(CalculatorErrorKind.OUT_OF_BOUNDS, (tooLarge as CalculationPreparation.Rejected).kind)

        val totalOverflow = CalculatorEngine.evaluate(
            ready(CalculationRequest.Gst("18", "1000000000000000000", GstBasis.EXCLUSIVE)),
            Locale.US,
        )
        assertTrue(totalOverflow is CalculationOutcome.Failure)
        assertEquals(
            CalculatorErrorKind.OUT_OF_BOUNDS,
            (totalOverflow as CalculationOutcome.Failure).kind,
        )
    }

    @Test
    fun `GST zero rate leaves the amount unchanged`() {
        val exclusive = success(CalculationRequest.Gst("0", "5000", GstBasis.EXCLUSIVE))
        assertEquals("0", exclusive.lines[0].value)
        assertEquals("5,000", exclusive.lines[1].value)

        val inclusive = success(CalculationRequest.Gst("0", "5000", GstBasis.INCLUSIVE))
        assertEquals("5,000", inclusive.lines[0].value)
        assertEquals("0", inclusive.lines[1].value)
        assertEquals("5,000", inclusive.lines[2].value)
    }

    @Test
    fun `arithmetic failure outcomes are typed`() {
        val divide = CalculatorEngine.prepare(CalculationRequest.Arithmetic("10 / (5 - 5)"))
        val divideResult = CalculatorEngine.evaluate(
            (divide as CalculationPreparation.Ready).problem,
            Locale.US,
        )
        assertTrue(divideResult is CalculationOutcome.Failure)
        assertEquals(CalculatorErrorKind.DIVIDE_BY_ZERO, (divideResult as CalculationOutcome.Failure).kind)

        val unsupported = CalculatorEngine.prepare(CalculationRequest.Arithmetic("sqrt(16)"))
        assertTrue(unsupported is CalculationPreparation.Rejected)
        assertEquals(
            CalculatorErrorKind.UNSUPPORTED,
            (unsupported as CalculationPreparation.Rejected).kind,
        )
    }

    @Test
    fun `formats results using the requested locale`() {
        val localized = success(
            CalculationRequest.Arithmetic("1234.5"),
            locale = Locale.GERMANY,
        )
        assertEquals("1.234,5", localized.headline)
        assertEquals("1234.5", localized.copyText)

        val germanPercent = success(
            CalculationRequest.PercentageOf("18", "50000"),
            locale = Locale.GERMANY,
        )
        assertEquals("9.000", germanPercent.headline)
        assertFalse(germanPercent.copyText.contains("."))
    }
}
