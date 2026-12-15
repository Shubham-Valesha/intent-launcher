package com.intentlauncher.app.calculator

import java.math.BigDecimal

sealed interface ExpressionParseResult {
    data class Parsed(val expression: ExpressionNode) : ExpressionParseResult
    data class Error(val kind: CalculatorErrorKind, val message: String) : ExpressionParseResult
}

/**
 * Small recursive-descent parser for +, -, *, /, parentheses, decimals, and unary
 * signs. The input length, nesting depth, and numeric magnitude are all bounded
 * before evaluation.
 */
class CalculatorExpressionParser {

    fun parse(raw: String): ExpressionParseResult {
        val normalized = normalizeSymbols(raw).trim()
        if (normalized.isEmpty()) {
            return invalid("Enter a calculation to evaluate, like \"2 + 2\".")
        }
        if (normalized.length > CalculatorLimits.MAX_INPUT_LENGTH) {
            return outOfBounds(
                "That calculation is too long (max ${CalculatorLimits.MAX_INPUT_LENGTH} characters).",
            )
        }

        val tokens = tokenize(normalized)
        if (tokens is TokenizeResult.Failed) {
            return ExpressionParseResult.Error(tokens.kind, tokens.message)
        }

        val state = ParserState((tokens as TokenizeResult.Ok).tokens)
        val expression = state.parseExpression() ?: return state.errorResult()
        if (!state.isAtEnd()) {
            val next = state.peek()
            if (next is Token.RightParen) {
                return invalid("I couldn't read that calculation. Check the parentheses.")
            }
            return invalid(MALFORMED_MESSAGE)
        }
        return ExpressionParseResult.Parsed(expression)
    }

    private fun normalizeSymbols(raw: String): String = raw
        .replace('×', '*')
        .replace('÷', '/')
        .replace('−', '-')
        .replace('–', '-')
        .replace('—', '-')

    private fun tokenize(input: String): TokenizeResult {
        val tokens = mutableListOf<Token>()
        var index = 0
        while (index < input.length) {
            val ch = input[index]
            when {
                ch.isWhitespace() -> index++

                ch.isDigit() || ch == '.' -> {
                    val start = index
                    while (index < input.length &&
                        (input[index].isDigit() || input[index] == ',' || input[index] == '.')
                    ) {
                        index++
                    }
                    val rawToken = input.substring(start, index)
                    val value = CalculatorNumbers.parse(rawToken)
                        ?: return TokenizeResult.Failed(
                            CalculatorErrorKind.INVALID_INPUT,
                            "I couldn't read \"$rawToken\" as a number.",
                        )
                    if (value.abs() > CalculatorLimits.MAX_MAGNITUDE) {
                        return TokenizeResult.Failed(
                            CalculatorErrorKind.OUT_OF_BOUNDS,
                            "That number is too large. Keep values within " +
                                "${CalculatorLimits.MAX_MAGNITUDE_LABEL}.",
                        )
                    }
                    tokens += Token.Number(value)
                }

                ch == '(' -> {
                    tokens += Token.LeftParen
                    index++
                }

                ch == ')' -> {
                    tokens += Token.RightParen
                    index++
                }

                ch == '+' -> {
                    tokens += Token.Plus
                    index++
                }

                ch == '-' -> {
                    tokens += Token.Minus
                    index++
                }

                ch == '*' -> {
                    tokens += Token.Star
                    index++
                }

                ch == '/' -> {
                    tokens += Token.Slash
                    index++
                }

                ch == '^' -> return TokenizeResult.Failed(
                    CalculatorErrorKind.UNSUPPORTED,
                    "Exponents aren't supported yet. Use +, -, *, /, and parentheses.",
                )

                ch == '%' -> return TokenizeResult.Failed(
                    CalculatorErrorKind.UNSUPPORTED,
                    "Use percentage phrases like \"18% of 5000\" or \"Add 18% to 5000\".",
                )

                ch == '!' -> return TokenizeResult.Failed(
                    CalculatorErrorKind.UNSUPPORTED,
                    "Factorials aren't supported yet. Use +, -, *, /, and parentheses.",
                )

                ch.isLetter() || ch == '_' -> {
                    val start = index
                    while (index < input.length &&
                        (input[index].isLetterOrDigit() || input[index] == '_')
                    ) {
                        index++
                    }
                    val word = input.substring(start, index)
                    return TokenizeResult.Failed(
                        CalculatorErrorKind.UNSUPPORTED,
                        "\"$word\" isn't a supported function. Use +, -, *, /, and parentheses.",
                    )
                }

                else -> return TokenizeResult.Failed(
                    CalculatorErrorKind.INVALID_INPUT,
                    MALFORMED_MESSAGE,
                )
            }
        }
        if (tokens.isEmpty()) return TokenizeResult.Failed(
            CalculatorErrorKind.INVALID_INPUT,
            MALFORMED_MESSAGE,
        )
        return TokenizeResult.Ok(tokens)
    }

    private sealed interface TokenizeResult {
        data class Ok(val tokens: List<Token>) : TokenizeResult
        data class Failed(val kind: CalculatorErrorKind, val message: String) : TokenizeResult
    }

    private sealed interface Token {
        data class Number(val value: BigDecimal) : Token
        data object Plus : Token
        data object Minus : Token
        data object Star : Token
        data object Slash : Token
        data object LeftParen : Token
        data object RightParen : Token
    }

    private class ParserState(private val tokens: List<Token>) {
        private var position = 0
        private var depth = 0
        private var error: ExpressionParseResult.Error? = null

        fun isAtEnd(): Boolean = position >= tokens.size

        fun peek(): Token? = tokens.getOrNull(position)

        fun errorResult(): ExpressionParseResult.Error = error ?: invalid(MALFORMED_MESSAGE)

        fun parseExpression(): ExpressionNode? {
            var left = parseTerm() ?: return null
            while (true) {
                val operator = when (peek()) {
                    Token.Plus -> BinaryOperator.ADD
                    Token.Minus -> BinaryOperator.SUBTRACT
                    else -> null
                } ?: break
                position++
                val right = parseTerm() ?: return null
                left = ExpressionNode.Binary(left, operator, right)
            }
            return left
        }

        private fun parseTerm(): ExpressionNode? {
            var left = parseUnary() ?: return null
            while (true) {
                val operator = when (peek()) {
                    Token.Star -> BinaryOperator.MULTIPLY
                    Token.Slash -> BinaryOperator.DIVIDE
                    else -> null
                } ?: break
                position++
                val right = parseUnary() ?: return null
                left = ExpressionNode.Binary(left, operator, right)
            }
            return left
        }

        private fun parseUnary(): ExpressionNode? {
            return when (peek()) {
                Token.Plus -> {
                    position++
                    val operand = parseUnary() ?: return null
                    ExpressionNode.Unary(UnaryOperator.PLUS, operand)
                }

                Token.Minus -> {
                    position++
                    val operand = parseUnary() ?: return null
                    ExpressionNode.Unary(UnaryOperator.MINUS, operand)
                }

                else -> parsePrimary()
            }
        }

        private fun parsePrimary(): ExpressionNode? {
            return when (val token = peek()) {
                is Token.Number -> {
                    position++
                    ExpressionNode.Number(token.value)
                }

                Token.LeftParen -> {
                    depth++
                    if (depth > CalculatorLimits.MAX_NESTING_DEPTH) {
                        error = outOfBounds(
                            "That calculation is nested too deeply " +
                                "(max ${CalculatorLimits.MAX_NESTING_DEPTH} levels).",
                        )
                        return null
                    }
                    position++
                    val inner = parseExpression() ?: return null
                    if (peek() != Token.RightParen) {
                        error = invalid("I couldn't read that calculation. Check the parentheses.")
                        return null
                    }
                    position++
                    depth--
                    inner
                }

                null -> {
                    error = invalid(MALFORMED_MESSAGE)
                    null
                }

                else -> {
                    error = invalid(MALFORMED_MESSAGE)
                    null
                }
            }
        }
    }

    private companion object {
        const val MALFORMED_MESSAGE =
            "I couldn't read that calculation. Check the numbers and try \"(10 + 5) * 2\"."

        fun invalid(message: String) =
            ExpressionParseResult.Error(CalculatorErrorKind.INVALID_INPUT, message)

        fun outOfBounds(message: String) =
            ExpressionParseResult.Error(CalculatorErrorKind.OUT_OF_BOUNDS, message)
    }
}
