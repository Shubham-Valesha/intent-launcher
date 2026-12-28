package com.intentlauncher.app.calculator

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * Pure, offline calculator: validates a [CalculationRequest] into a bounded
 * [CalculationProblem], then evaluates it with decimal-safe arithmetic.
 */
object CalculatorEngine {

    private val MATH = MathContext(34, RoundingMode.HALF_UP)
    private val HUNDRED = BigDecimal("100")
    private val TWO_DECIMALS = 2

    fun prepare(request: CalculationRequest): CalculationPreparation {
        return when (request) {
        is CalculationRequest.Arithmetic -> {
            when (val parsed = CalculatorExpressionParser().parse(request.expression)) {
                is ExpressionParseResult.Parsed -> CalculationPreparation.Ready(
                    CalculationProblem.Arithmetic(parsed.expression, request.expression.trim()),
                )

                is ExpressionParseResult.Error -> CalculationPreparation.Rejected(
                    parsed.kind,
                    parsed.message,
                )
            }
        }

        is CalculationRequest.PercentageOf -> {
            val percent = parsePercent(request.percent)
                ?: return invalid("I couldn't read that percentage.")
            val amount = parseAmount(request.amount)
                ?: return invalid("I couldn't read that amount.")
            if (percent.signum() < 0) return invalid("A percentage can't be negative.")
            magnitudeRejection(percent)?.let { return it }
            magnitudeRejection(amount)?.let { return it }
            CalculationPreparation.Ready(CalculationProblem.PercentageOf(percent, amount))
        }

        is CalculationRequest.PercentageChange -> {
            val percent = parsePercent(request.percent)
                ?: return invalid("I couldn't read that percentage.")
            val amount = parseAmount(request.amount)
                ?: return invalid("I couldn't read that amount.")
            if (percent.signum() < 0) return invalid("A percentage can't be negative.")
            magnitudeRejection(percent)?.let { return it }
            magnitudeRejection(amount)?.let { return it }
            CalculationPreparation.Ready(
                CalculationProblem.PercentageChange(request.direction, percent, amount),
            )
        }

        is CalculationRequest.Gst -> {
            if (request.basis == GstBasis.UNSPECIFIED) {
                return invalid(
                    "Tell me whether that amount is before or after GST. Try " +
                        "\"18% GST on 5000\" (exclusive) or " +
                        "\"18% GST inclusive of 5900\" (inclusive).",
                )
            }
            val rate = parsePercent(request.rate)
                ?: return invalid("I couldn't read that GST rate.")
            val amount = parseAmount(request.amount)
                ?: return invalid("I couldn't read that amount.")
            if (rate.signum() < 0 || rate > HUNDRED) {
                return invalid("GST rate must be between 0% and 100%.")
            }
            if (amount.signum() < 0) {
                return invalid("GST amount can't be negative.")
            }
            magnitudeRejection(rate)?.let { return it }
            magnitudeRejection(amount)?.let { return it }
            CalculationPreparation.Ready(
                CalculationProblem.Gst(rate, amount, request.basis),
            )
        }
        }
    }

    fun evaluate(
        problem: CalculationProblem,
        locale: Locale = Locale.getDefault(),
    ): CalculationOutcome {
        return when (problem) {
        is CalculationProblem.Arithmetic -> evaluateArithmetic(problem, locale)
        is CalculationProblem.PercentageOf -> evaluatePercentageOf(problem, locale)
        is CalculationProblem.PercentageChange -> evaluatePercentageChange(problem, locale)
        is CalculationProblem.Gst -> evaluateGst(problem, locale)
        }
    }

    private fun evaluateArithmetic(
        problem: CalculationProblem.Arithmetic,
        locale: Locale,
    ): CalculationOutcome {
        return when (val result = evaluateNode(problem.expression)) {
            is EvalOutcome.Failure -> CalculationOutcome.Failure(result.kind, result.message)

            is EvalOutcome.Value -> {
                val rounded = roundForDisplay(result.value, CalculatorLimits.MAX_DISPLAY_DECIMALS)
                CalculationOutcome.Success(
                    CalculationResult(
                        expression = problem.source,
                        headline = format(rounded, locale),
                        copyText = plain(rounded),
                    ),
                )
            }
        }
    }

    private fun evaluatePercentageOf(
        problem: CalculationProblem.PercentageOf,
        locale: Locale,
    ): CalculationOutcome {
        val raw = problem.amount.multiply(problem.percent).divide(HUNDRED, MATH)
        if (raw.abs() > CalculatorLimits.MAX_MAGNITUDE) {
            return tooLarge()
        }
        val rounded = roundForDisplay(raw, CalculatorLimits.MAX_PERCENT_DECIMALS)
        val expression = "${format(problem.percent, locale)}% of ${format(problem.amount, locale)}"
        return CalculationOutcome.Success(
            CalculationResult(
                expression = expression,
                headline = format(rounded, locale),
                copyText = plain(rounded),
            ),
        )
    }

    private fun evaluatePercentageChange(
        problem: CalculationProblem.PercentageChange,
        locale: Locale,
    ): CalculationOutcome {
        val factor = when (problem.direction) {
            PercentageDirection.INCREASE -> HUNDRED.add(problem.percent)
            PercentageDirection.DECREASE -> HUNDRED.subtract(problem.percent)
        }
        val raw = problem.amount.multiply(factor).divide(HUNDRED, MATH)
        if (raw.abs() > CalculatorLimits.MAX_MAGNITUDE) {
            return tooLarge()
        }
        val rounded = roundForDisplay(raw, CalculatorLimits.MAX_PERCENT_DECIMALS)
        val sign = if (problem.direction == PercentageDirection.INCREASE) "+" else "-"
        val expression = "${format(problem.amount, locale)} $sign ${format(problem.percent, locale)}%"
        return CalculationOutcome.Success(
            CalculationResult(
                expression = expression,
                headline = format(rounded, locale),
                copyText = plain(rounded),
            ),
        )
    }

    private fun evaluateGst(
        problem: CalculationProblem.Gst,
        locale: Locale,
    ): CalculationOutcome {
        if (problem.amount.signum() < 0) {
            return CalculationOutcome.Failure(
                CalculatorErrorKind.INVALID_INPUT,
                "GST amount can't be negative.",
            )
        }
        val rate = problem.ratePercent
        val rateText = format(rate, locale)
        return when (problem.basis) {
            GstBasis.EXCLUSIVE -> {
                val base = roundMoney(problem.amount)
                val tax = roundMoney(base.multiply(rate).divide(HUNDRED, TWO_DECIMALS, RoundingMode.HALF_UP))
                val total = base.add(tax)
                if (base.abs() > CalculatorLimits.MAX_MAGNITUDE ||
                    total.abs() > CalculatorLimits.MAX_MAGNITUDE
                ) {
                    return tooLarge()
                }

                val taxLine = CalculationLine("Tax ($rateText%)", format(tax, locale))
                val totalLine = CalculationLine("Total (incl. GST)", format(total, locale))
                CalculationOutcome.Success(
                    CalculationResult(
                        expression = "$rateText% GST on ${format(base, locale)}",
                        headline = format(total, locale),
                        plainTotal = plain(total),
                        lines = listOf(taxLine, totalLine),
                        note = "Assuming ${format(base, locale)} is before tax (GST exclusive).",
                        copyText = "Tax ($rateText%): ${plain(tax)}\n" +
                            "Total (incl. GST): ${plain(total)}",
                    ),
                )
            }

            GstBasis.INCLUSIVE -> {
                val total = roundMoney(problem.amount)
                val denominator = HUNDRED.add(rate)
                val tax = roundMoney(
                    total.multiply(rate).divide(denominator, TWO_DECIMALS, RoundingMode.HALF_UP),
                )
                val base = total.subtract(tax)
                if (total.abs() > CalculatorLimits.MAX_MAGNITUDE ||
                    base.abs() > CalculatorLimits.MAX_MAGNITUDE
                ) {
                    return tooLarge()
                }

                val baseLine = CalculationLine("Base (before GST)", format(base, locale))
                val taxLine = CalculationLine("Tax ($rateText%)", format(tax, locale))
                val totalLine = CalculationLine("Total (incl. GST)", format(total, locale))
                CalculationOutcome.Success(
                    CalculationResult(
                        expression = "$rateText% GST inclusive of ${format(total, locale)}",
                        headline = format(total, locale),
                        plainTotal = plain(total),
                        lines = listOf(baseLine, taxLine, totalLine),
                        note = "Assuming ${format(total, locale)} includes GST (GST inclusive).",
                        copyText = "Base (before GST): ${plain(base)}\n" +
                            "Tax ($rateText%): ${plain(tax)}\n" +
                            "Total (incl. GST): ${plain(total)}",
                    ),
                )
            }

            GstBasis.UNSPECIFIED -> CalculationOutcome.Failure(
                CalculatorErrorKind.INVALID_INPUT,
                "Tell me whether that amount is before or after GST.",
            )
        }
    }

    private fun evaluateNode(node: ExpressionNode): EvalOutcome {
        return when (node) {
        is ExpressionNode.Number -> {
            if (node.value.abs() > CalculatorLimits.MAX_MAGNITUDE) {
                EvalOutcome.Failure(
                    CalculatorErrorKind.OUT_OF_BOUNDS,
                    "That number is too large. Keep values within " +
                        "${CalculatorLimits.MAX_MAGNITUDE_LABEL}.",
                )
            } else {
                EvalOutcome.Value(node.value)
            }
        }

        is ExpressionNode.Unary -> {
            when (val operand = evaluateNode(node.operand)) {
                is EvalOutcome.Failure -> operand
                is EvalOutcome.Value -> {
                    val value = when (node.operator) {
                        UnaryOperator.PLUS -> operand.value
                        UnaryOperator.MINUS -> operand.value.negate()
                    }
                    checkMagnitude(value)
                }
            }
        }

        is ExpressionNode.Binary -> {
            val left = evaluateNode(node.left)
            if (left is EvalOutcome.Failure) return left
            val right = evaluateNode(node.right)
            if (right is EvalOutcome.Failure) return right

            left as EvalOutcome.Value
            right as EvalOutcome.Value
            val value = when (node.operator) {
                BinaryOperator.ADD -> left.value.add(right.value)
                BinaryOperator.SUBTRACT -> left.value.subtract(right.value)
                BinaryOperator.MULTIPLY -> left.value.multiply(right.value, MATH)
                BinaryOperator.DIVIDE -> {
                    if (right.value.compareTo(BigDecimal.ZERO) == 0) {
                        return EvalOutcome.Failure(
                            CalculatorErrorKind.DIVIDE_BY_ZERO,
                            "Cannot divide by zero.",
                        )
                    }
                    left.value.divide(right.value, MATH)
                }
            }
            checkMagnitude(value)
        }
        }
    }

    private fun checkMagnitude(value: BigDecimal): EvalOutcome = if (
        value.abs() > CalculatorLimits.MAX_MAGNITUDE
    ) {
        EvalOutcome.Failure(
            CalculatorErrorKind.OUT_OF_BOUNDS,
            "That result is too large. Keep values within " +
                "${CalculatorLimits.MAX_MAGNITUDE_LABEL}.",
        )
    } else {
        EvalOutcome.Value(value)
    }

    private fun parsePercent(raw: String): BigDecimal? = CalculatorNumbers.parse(raw)

    private fun parseAmount(raw: String): BigDecimal? = CalculatorNumbers.parse(raw)

    private fun magnitudeRejection(value: BigDecimal): CalculationPreparation.Rejected? =
        if (value.abs() > CalculatorLimits.MAX_MAGNITUDE) {
            CalculationPreparation.Rejected(
                CalculatorErrorKind.OUT_OF_BOUNDS,
                "That number is too large. Keep values within " +
                    "${CalculatorLimits.MAX_MAGNITUDE_LABEL}.",
            )
        } else {
            null
        }

    private fun invalid(message: String) = CalculationPreparation.Rejected(
        CalculatorErrorKind.INVALID_INPUT,
        message,
    )

    private fun tooLarge() = CalculationOutcome.Failure(
        CalculatorErrorKind.OUT_OF_BOUNDS,
        "That result is too large. Keep values within " +
            "${CalculatorLimits.MAX_MAGNITUDE_LABEL}.",
    )

    private fun roundMoney(value: BigDecimal): BigDecimal {
        val rounded = value.setScale(TWO_DECIMALS, RoundingMode.HALF_UP)
        return normalizeZeroAndTrailingZeros(rounded)
    }

    private fun roundForDisplay(value: BigDecimal, maxScale: Int): BigDecimal {
        val rounded = value.setScale(maxScale, RoundingMode.HALF_UP)
        return normalizeZeroAndTrailingZeros(rounded)
    }

    private fun normalizeZeroAndTrailingZeros(value: BigDecimal): BigDecimal {
        if (value.compareTo(BigDecimal.ZERO) == 0) return BigDecimal.ZERO
        val stripped = value.stripTrailingZeros()
        return if (stripped.scale() < 0) stripped.setScale(0) else stripped
    }

    private fun format(value: BigDecimal, locale: Locale): String {
        val symbols = DecimalFormatSymbols(locale)
        val pattern = "#,##0." + "#".repeat(CalculatorLimits.MAX_DISPLAY_DECIMALS)
        val formatter = DecimalFormat(pattern, symbols).apply {
            roundingMode = RoundingMode.HALF_UP
        }
        return formatter.format(value)
    }

    private fun plain(value: BigDecimal): String {
        val normalized = normalizeZeroAndTrailingZeros(value)
        return normalized.toPlainString()
    }

    private sealed interface EvalOutcome {
        data class Value(val value: BigDecimal) : EvalOutcome
        data class Failure(val kind: CalculatorErrorKind, val message: String) : EvalOutcome
    }
}
