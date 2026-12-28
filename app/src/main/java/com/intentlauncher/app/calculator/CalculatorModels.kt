package com.intentlauncher.app.calculator

import java.math.BigDecimal

/** Safe, fixed bounds for every calculator operation. */
object CalculatorLimits {
    const val MAX_INPUT_LENGTH = 200
    const val MAX_NESTING_DEPTH = 32
    const val MAX_DISPLAY_DECIMALS = 10
    const val MAX_PERCENT_DECIMALS = 6

    val MAX_MAGNITUDE: BigDecimal = BigDecimal("1000000000000000000")

    val MAX_MAGNITUDE_LABEL: String = "1,000,000,000,000,000,000"
}

enum class PercentageDirection { INCREASE, DECREASE }

/** Whether a GST amount is tax-exclusive, tax-inclusive, or not stated explicitly. */
enum class GstBasis { EXCLUSIVE, INCLUSIVE, UNSPECIFIED }

/**
 * Raw calculator parameters extracted by [CalculatorInterpreter] before validation.
 * Nothing here is executed directly: [CalculatorEngine.prepare] turns it into a
 * validated [CalculationProblem] or a typed rejection.
 */
sealed interface CalculationRequest {
    data class Arithmetic(val expression: String) : CalculationRequest

    data class PercentageOf(val percent: String, val amount: String) : CalculationRequest

    data class PercentageChange(
        val direction: PercentageDirection,
        val percent: String,
        val amount: String,
    ) : CalculationRequest

    data class Gst(
        val rate: String,
        val amount: String,
        val basis: GstBasis,
    ) : CalculationRequest
}

/** Bounded, parsed calculator input. Only validated values reach the action handler. */
sealed interface CalculationProblem {
    data class Arithmetic(
        val expression: ExpressionNode,
        val source: String,
    ) : CalculationProblem

    data class PercentageOf(
        val percent: BigDecimal,
        val amount: BigDecimal,
    ) : CalculationProblem

    data class PercentageChange(
        val direction: PercentageDirection,
        val percent: BigDecimal,
        val amount: BigDecimal,
    ) : CalculationProblem

    data class Gst(
        val ratePercent: BigDecimal,
        val amount: BigDecimal,
        val basis: GstBasis,
    ) : CalculationProblem
}

/** A tiny arithmetic AST. No reflection, script engine, or arbitrary code evaluation. */
sealed interface ExpressionNode {
    data class Number(val value: BigDecimal) : ExpressionNode
    data class Unary(val operator: UnaryOperator, val operand: ExpressionNode) : ExpressionNode
    data class Binary(
        val left: ExpressionNode,
        val operator: BinaryOperator,
        val right: ExpressionNode,
    ) : ExpressionNode
}

enum class UnaryOperator { PLUS, MINUS }

enum class BinaryOperator { ADD, SUBTRACT, MULTIPLY, DIVIDE }

enum class CalculatorErrorKind {
    INVALID_INPUT,
    UNSUPPORTED,
    DIVIDE_BY_ZERO,
    OUT_OF_BOUNDS,
}

/** One labelled value inside a multi-line calculation result, such as GST tax/total. */
data class CalculationLine(
    val label: String,
    val value: String,
)

/** Optional second step, always deferred until the user taps the preview. */
enum class CopyStep { TOTAL, RESULT }

/** Presentation-ready result shown by the compact launcher card. */
data class CalculationResult(
    val expression: String,
    val headline: String,
    val lines: List<CalculationLine> = emptyList(),
    val note: String? = null,
    val copyText: String,
    val plainTotal: String = copyText,
    val copyStep: CopyStep? = null,
) {
    val clipboardText: String get() = if (copyStep == CopyStep.TOTAL) plainTotal else copyText
}

sealed interface CalculationPreparation {
    data class Ready(val problem: CalculationProblem) : CalculationPreparation
    data class Rejected(val kind: CalculatorErrorKind, val message: String) : CalculationPreparation
}

sealed interface CalculationOutcome {
    data class Success(val result: CalculationResult) : CalculationOutcome
    data class Failure(val kind: CalculatorErrorKind, val message: String) : CalculationOutcome
}
