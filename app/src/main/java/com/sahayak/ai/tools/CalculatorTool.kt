package com.sahayak.ai.tools

import kotlin.math.pow

/**
 * Safe offline recursive-descent arithmetic evaluator.
 * Supports +, -, *, /, %, ^, parentheses, and unary +/-.
 * Zero eval(), zero dynamic code execution, zero internet.
 */
object CalculatorTool {
    fun evaluate(expression: String): Result<Double> {
        val cleaned = expression.replace(",", "").replace("×", "*").replace("÷", "/").trim()
        if (cleaned.isEmpty()) return Result.failure(IllegalArgumentException("Enter a math expression."))
        return try {
            val parser = Parser(cleaned)
            val value = parser.parse()
            if (value.isNaN() || value.isInfinite()) {
                Result.failure(ArithmeticException("Result is undefined or infinite."))
            } else {
                Result.success(value)
            }
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException(e.message ?: "Invalid math expression."))
        }
    }

    private class Parser(private val s: String) {
        private var pos = -1
        private var ch = 0

        fun parse(): Double {
            nextChar()
            val x = parseExpression()
            if (pos < s.length) throw IllegalArgumentException("Unexpected '${ch.toChar()}' at position $pos")
            return x
        }

        private fun nextChar() {
            ch = if (++pos < s.length) s[pos].code else -1
        }

        private fun eat(charToEat: Int): Boolean {
            while (ch == ' '.code) nextChar()
            if (ch == charToEat) {
                nextChar()
                return true
            }
            return false
        }

        private fun parseExpression(): Double {
            var x = parseTerm()
            while (true) {
                x = when {
                    eat('+'.code) -> x + parseTerm()
                    eat('-'.code) -> x - parseTerm()
                    else -> return x
                }
            }
        }

        private fun parseTerm(): Double {
            var x = parseFactor()
            while (true) {
                x = when {
                    eat('*'.code) -> x * parseFactor()
                    eat('/'.code) -> {
                        val d = parseFactor()
                        if (d == 0.0) throw ArithmeticException("Cannot divide by zero.")
                        x / d
                    }
                    eat('%'.code) -> x % parseFactor()
                    else -> return x
                }
            }
        }

        private fun parseFactor(): Double {
            if (eat('+'.code)) return parseFactor()
            if (eat('-'.code)) return -parseFactor()
            var x: Double
            val startPos = pos
            if (eat('('.code)) {
                x = parseExpression()
                if (!eat(')'.code)) throw IllegalArgumentException("Missing closing parenthesis ')'.")
            } else if (ch in '0'.code..'9'.code || ch == '.'.code) {
                while (ch in '0'.code..'9'.code || ch == '.'.code) nextChar()
                x = s.substring(startPos, pos).toDouble()
            } else {
                throw IllegalArgumentException("Unexpected character in expression.")
            }
            if (eat('^'.code)) x = x.pow(parseFactor())
            return x
        }
    }
}
