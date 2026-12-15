package com.intentlauncher.app.calculator

import com.intentlauncher.app.intent.TextNormalizer
import java.util.Locale

/**
 * Independent local-language interpreter for calculator requests.
 *
 * It only extracts a typed [CalculationRequest]; it never evaluates anything.
 * The main intent parser delegates to this class after app/search verbs so that
 * requests like "open calculator" and "best calculator app" keep their original
 * application and web-search behavior.
 */
class CalculatorInterpreter {

    fun interpret(rawInput: String): CalculationRequest? {
        val normalized = normalizeInput(rawInput)
        if (normalized.isBlank()) return null

        val lower = normalized.lowercase(Locale.ROOT)
        val explicitBody = stripPrefix(lower, normalized, EXPLICIT_PREFIXES)
        val questionBody = if (explicitBody == null) {
            stripPrefix(lower, normalized, QUESTION_PREFIXES)
        } else {
            null
        }

        val body = explicitBody ?: questionBody ?: normalized
        val bodyLower = body.lowercase(Locale.ROOT)
        val hadExplicitPrefix = explicitBody != null

        if (body.isBlank()) {
            return if (hadExplicitPrefix) CalculationRequest.Arithmetic("") else null
        }

        interpretStructured(bodyLower)?.let { return it }

        val numericOnly = CalculatorNumbers.parse(body) != null
        val arithmetic = looksLikeArithmetic(bodyLower) || looksLikeFunctionExpression(bodyLower)
        if (arithmetic || (hadExplicitPrefix && numericOnly)) {
            return CalculationRequest.Arithmetic(body)
        }
        return null
    }

    private fun normalizeInput(rawInput: String): String =
        TextNormalizer.stripPoliteness(rawInput)
            .replace('\u00D7', '*')
            .replace('\u00F7', '/')
            .replace('\u2212', '-')
            .replace('\u2013', '-')
            .replace('\u2014', '-')
            .replace(WHITESPACE, " ")
            .trim()

    private fun stripPrefix(
        lower: String,
        original: String,
        prefixes: List<String>,
    ): String? {
        for (prefix in prefixes.sortedByDescending { it.length }) {
            if (lower == prefix) return ""
            if (lower.startsWith("$prefix ") || lower.startsWith("$prefix:")) {
                return original.substring(prefix.length)
                    .trim()
                    .trimStart(':', ' ')
                    .trim()
            }
        }
        return null
    }

    private fun interpretStructured(lower: String): CalculationRequest? {
        if (GST_WORD.containsMatchIn(lower)) {
            interpretGst(lower)?.let { return it }
        }

        ADD_PERCENT_TO.matchEntire(lower)?.let { match ->
            return CalculationRequest.PercentageChange(
                direction = PercentageDirection.INCREASE,
                percent = match.groupValues[1],
                amount = match.groupValues[2],
            )
        }
        SUBTRACT_PERCENT_FROM.matchEntire(lower)?.let { match ->
            return CalculationRequest.PercentageChange(
                direction = PercentageDirection.DECREASE,
                percent = match.groupValues[1],
                amount = match.groupValues[2],
            )
        }
        INCREASE_AMOUNT_BY.matchEntire(lower)?.let { match ->
            return CalculationRequest.PercentageChange(
                direction = PercentageDirection.INCREASE,
                percent = match.groupValues[2],
                amount = match.groupValues[1],
            )
        }
        DECREASE_AMOUNT_BY.matchEntire(lower)?.let { match ->
            return CalculationRequest.PercentageChange(
                direction = PercentageDirection.DECREASE,
                percent = match.groupValues[2],
                amount = match.groupValues[1],
            )
        }
        PERCENT_OF.matchEntire(lower)?.let { match ->
            return CalculationRequest.PercentageOf(
                percent = match.groupValues[1],
                amount = match.groupValues[2],
            )
        }
        return null
    }

    private fun interpretGst(lower: String): CalculationRequest? {
        val rateMatch = RATE_WITH_PERCENT.find(lower) ?: return null
        val remainder = lower.removeRange(rateMatch.range)
        val amounts = NUMBER_TOKEN.findAll(remainder).map { it.value }.toList()
        if (amounts.size != 1) return null

        val inclusive = INCLUDED_MARKER.containsMatchIn(lower) &&
            !NOT_INCLUDED_MARKER.containsMatchIn(lower)
        val exclusive = EXCLUSIVE_MARKER.containsMatchIn(lower) ||
            NOT_INCLUDED_MARKER.containsMatchIn(lower)

        val basis = when {
            inclusive && exclusive -> GstBasis.UNSPECIFIED
            inclusive -> GstBasis.INCLUSIVE
            exclusive -> GstBasis.EXCLUSIVE
            PREPOSITIONAL_EXCLUSIVE.containsMatchIn(lower) -> GstBasis.EXCLUSIVE
            else -> GstBasis.UNSPECIFIED
        }

        return CalculationRequest.Gst(
            rate = rateMatch.groupValues[1],
            amount = amounts.single(),
            basis = basis,
        )
    }

    /** Checked before falling through to the web-request tier. */
    private fun looksLikeArithmetic(lower: String): Boolean {
        if (lower.isEmpty()) return false
        if (!ARITHMETIC_CHARS.matches(lower)) return false
        if (lower.none { it.isDigit() }) return false
        return lower.any { it in "+-*/()%^!" }
    }

    /**
     * Recognises "sqrt(16)" or "sin(30) + 2" so those get an honest
     * "unsupported function" response instead of being treated as an app name.
     */
    private fun looksLikeFunctionExpression(lower: String): Boolean {
        if (lower.isEmpty()) return false
        if (!FUNCTION_CHARS.matches(lower)) return false
        if (lower.none { it.isDigit() }) return false
        return GENERIC_FUNCTION_CALL.containsMatchIn(lower) ||
            KNOWN_FUNCTION_CALL.containsMatchIn(lower)
    }

    private companion object {
        val WHITESPACE = Regex("\\s+")
        val ARITHMETIC_CHARS = Regex("^[0-9\\s+\\-*/().,%^!]+$")
        val FUNCTION_CHARS = Regex("^[a-z0-9\\s+\\-*/().,%^!]+$")
        val GENERIC_FUNCTION_CALL = Regex("\\b[a-z_][a-z0-9_]*\\(")
        val KNOWN_FUNCTION_CALL = Regex(
            "\\b(?:sqrt|cbrt|sin|cos|tan|log|ln|abs|pow|round|floor|ceil|min|max|fact|factorial)\\s*\\(",
        )
        val GST_WORD = Regex("\\bgst\\b")
        val INCLUDED_MARKER =
            Regex("\\b(?:inclusive|included|including|includes)\\b|after\\s+(?:tax|gst)")
        val NOT_INCLUDED_MARKER =
            Regex("\\b(?:not|isn't|is\\s+not)\\s+(?:included|inclusive)\\b")
        val EXCLUSIVE_MARKER =
            Regex(
                "\\b(?:exclusive|excluding|excluded)\\b|" +
                    "before\\s+(?:tax|gst)|plus\\s+gst|without\\s+gst",
            )
        val PREPOSITIONAL_EXCLUSIVE = Regex("\\b(?:on|for)\\b")
        val RATE_WITH_PERCENT = Regex("(\\d+(?:[.,]\\d+)?)\\s*(?:%|percent)")
        val NUMBER_TOKEN = Regex("-?\\d[\\d.,]*")
        val CURRENCY = "(?:\\u20B9|rs\\.?|inr|\\$)?\\s*"
        val NUMBER = "(-?\\d[\\d.,]*)"
        val PERCENT = "(\\d+(?:[.,]\\d+)?)"

        val PERCENT_OF = Regex(
            "^$PERCENT\\s*(?:%|percent)\\s+of\\s+$CURRENCY$NUMBER\\s*$",
        )
        val ADD_PERCENT_TO = Regex(
            "^(?:add|increase)\\s+$PERCENT\\s*(?:%|percent)\\s+to\\s+$CURRENCY$NUMBER\\s*$",
        )
        val SUBTRACT_PERCENT_FROM = Regex(
            "^(?:subtract|reduce|decrease|deduct|remove)\\s+$PERCENT\\s*" +
                "(?:%|percent)\\s+from\\s+$CURRENCY$NUMBER\\s*$",
        )
        val INCREASE_AMOUNT_BY = Regex(
            "^(?:increase|raise|grow)\\s+$CURRENCY$NUMBER\\s+by\\s+$PERCENT\\s*(?:%|percent)\\s*$",
        )
        val DECREASE_AMOUNT_BY = Regex(
            "^(?:decrease|reduce|lower)\\s+$CURRENCY$NUMBER\\s+by\\s+$PERCENT\\s*(?:%|percent)\\s*$",
        )

        val EXPLICIT_PREFIXES = listOf("calculate", "calc", "compute", "evaluate", "solve")
        val QUESTION_PREFIXES = listOf("what is", "what's", "whats", "how much is", "how much")
    }
}
