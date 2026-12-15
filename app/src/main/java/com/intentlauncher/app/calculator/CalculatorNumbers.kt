package com.intentlauncher.app.calculator

import java.math.BigDecimal
import java.util.Locale

/**
 * Parses human-entered decimal numbers with optional currency markers, grouping
 * separators, and either dot or comma decimal notation.
 *
 * Returns null instead of throwing so invalid input always becomes a friendly
 * calculator error.
 */
object CalculatorNumbers {

    private val CURRENCY_PREFIX = Regex("^(?:₹|rs\\.?|inr|\\$)", RegexOption.IGNORE_CASE)
    private val WHITESPACE = Regex("\\s+")
    private val DIGITS_AND_SEPARATORS = Regex("^[0-9.,]+$")

    fun parse(raw: String): BigDecimal? {
        var text = raw.trim().replace(WHITESPACE, "").replace("_", "")
        text = text.replace(CURRENCY_PREFIX, "")
        if (text.isEmpty()) return null

        var negative = false
        when (text.first()) {
            '+' -> text = text.substring(1)
            '-' -> {
                negative = true
                text = text.substring(1)
            }
        }
        if (text.isEmpty() || !DIGITS_AND_SEPARATORS.matches(text)) return null
        if (text.startsWith('.') || text.endsWith('.') ||
            text.startsWith(',') || text.endsWith(',')
        ) {
            if (!(text.startsWith('.') && text.length > 1 && text[1].isDigit())) return null
        }

        val normalized = normalizeSeparators(text) ?: return null
        val signed = if (negative) "-$normalized" else normalized
        return runCatching { BigDecimal(signed) }.getOrNull()
    }

    /** Used for tolerant lookup when a phrase might contain a localized numeral. */
    fun looksLikeNumber(raw: String): Boolean = parse(raw) != null

    private fun normalizeSeparators(text: String): String? {
        val lastDot = text.lastIndexOf('.')
        val lastComma = text.lastIndexOf(',')
        val dotCount = text.count { it == '.' }
        val commaCount = text.count { it == ',' }

        return when {
            dotCount > 0 && commaCount > 0 -> {
                val decimalIsComma = lastComma > lastDot
                val decimalSeparator = if (decimalIsComma) ',' else '.'
                val groupingSeparator = if (decimalIsComma) '.' else ','

                if (text.count { it == decimalSeparator } != 1) return null
                val parts = text.split(decimalSeparator)
                if (parts.size != 2 || parts[1].isEmpty() || parts[1].any { !it.isDigit() }) return null
                val integerPart = normalizeGrouping(parts[0], groupingSeparator) ?: return null
                "$integerPart.${parts[1]}"
            }

            commaCount > 0 -> normalizeCommaOnly(text)

            dotCount > 0 -> normalizeDotOnly(text)

            else -> if (text.all { it.isDigit() }) text else null
        }
    }

    private fun normalizeCommaOnly(text: String): String? {
        val parts = text.split(',')
        if (text.count { it == ',' } == 1) {
            val integerPart = parts[0]
            val fraction = parts[1]
            if (integerPart.isEmpty() || integerPart.any { !it.isDigit() } ||
                fraction.isEmpty() || fraction.any { !it.isDigit() }
            ) {
                return null
            }
            // "5,000" is grouping; "12,5" is a decimal comma.
            return if (fraction.length == 3) {
                integerPart + fraction
            } else if (fraction.length in 1..2) {
                "$integerPart.$fraction"
            } else {
                null
            }
        }

        return normalizeGrouping(text, ',')
    }

    private fun normalizeDotOnly(text: String): String? {
        val dotCount = text.count { it == '.' }
        if (dotCount == 1) {
            val parts = text.split('.')
            val integerPart = parts[0].ifEmpty { "0" }
            val fraction = parts[1]
            if (integerPart.any { !it.isDigit() } || fraction.isEmpty() ||
                fraction.any { !it.isDigit() }
            ) {
                return null
            }
            return "$integerPart.$fraction"
        }

        return normalizeGrouping(text, '.')
    }

    /** Validates western (3-digit) and Indian (2,2,3) grouping. */
    private fun normalizeGrouping(integerPart: String, separator: Char): String? {
        if (integerPart.isEmpty()) return null
        if (separator !in integerPart) {
            return if (integerPart.all { it.isDigit() }) integerPart else null
        }

        val groups = integerPart.split(separator)
        if (groups.any { it.isEmpty() || it.any { ch -> !ch.isDigit() } }) return null
        if (groups.first().length !in 1..3) return null
        if (groups.size == 2) return if (groups[1].length == 3) groups.joinToString("") else null

        val western = groups.drop(1).all { it.length == 3 }
        val indian = groups.last().length == 3 &&
            groups.subList(1, groups.size - 1).all { it.length == 2 }
        return if (western || indian) groups.joinToString("") else null
    }

    /** Formats a canonical locale string for tests and debugging. */
    fun formatPlain(value: BigDecimal): String = value.toPlainString()

    fun formatLocalized(value: BigDecimal, locale: Locale): String {
        val pattern = "#,##0." + "#".repeat(CalculatorLimits.MAX_DISPLAY_DECIMALS)
        val symbols = java.text.DecimalFormatSymbols(locale)
        val format = java.text.DecimalFormat(pattern, symbols)
        format.roundingMode = java.math.RoundingMode.HALF_UP
        return format.format(value)
    }
}
