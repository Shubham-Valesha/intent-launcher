package com.intentlauncher.app.calculator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal
import java.util.Locale

class CalculatorNumbersTest {

    private fun assertDecimal(expected: String, actual: BigDecimal?) {
        assert(actual != null) { "Expected $expected but was null" }
        assertEquals(0, BigDecimal(expected).compareTo(actual))
    }

    @Test
    fun `parses plain integers and decimals`() {
        assertDecimal("5000", CalculatorNumbers.parse("5000"))
        assertDecimal("12.5", CalculatorNumbers.parse("12.5"))
        assertDecimal("0.5", CalculatorNumbers.parse(".5"))
        assertDecimal("-5000", CalculatorNumbers.parse("-5000"))
        assertDecimal("12.5", CalculatorNumbers.parse("+12.5"))
    }

    @Test
    fun `parses currency prefixes`() {
        assertDecimal("5000.50", CalculatorNumbers.parse("\u20B95,000.50"))
        assertDecimal("100000", CalculatorNumbers.parse("Rs. 1,00,000"))
        assertDecimal("2500", CalculatorNumbers.parse("inr 2500"))
        assertDecimal("12.50", CalculatorNumbers.parse("$12.50"))
    }

    @Test
    fun `parses western and Indian grouping`() {
        assertDecimal("1000", CalculatorNumbers.parse("1,000"))
        assertDecimal("1234567.89", CalculatorNumbers.parse("1,234,567.89"))
        assertDecimal("100000", CalculatorNumbers.parse("1,00,000"))
        assertDecimal("1234567", CalculatorNumbers.parse("1.234.567"))
    }

    @Test
    fun `parses decimal comma notation`() {
        assertDecimal("12.5", CalculatorNumbers.parse("12,5"))
        assertDecimal("1234.56", CalculatorNumbers.parse("1.234,56"))
        assertDecimal("1.5", CalculatorNumbers.parse("1,5"))
    }

    @Test
    fun `rejects malformed numbers`() {
        assertNull(CalculatorNumbers.parse(""))
        assertNull(CalculatorNumbers.parse("   "))
        assertNull(CalculatorNumbers.parse("abc"))
        assertNull(CalculatorNumbers.parse("12.3.4"))
        assertNull(CalculatorNumbers.parse("1,23,45"))
        assertNull(CalculatorNumbers.parse("5."))
        assertNull(CalculatorNumbers.parse("5,"))
        assertNull(CalculatorNumbers.parse("."))
        assertNull(CalculatorNumbers.parse(","))
        assertNull(CalculatorNumbers.parse("--5"))
    }

    @Test
    fun `formats locale aware output`() {
        val value = BigDecimal("1234.5")
        assertEquals("1,234.5", CalculatorNumbers.formatLocalized(value, Locale.US))
        assertEquals("1.234,5", CalculatorNumbers.formatLocalized(value, Locale.GERMANY))
    }
}
