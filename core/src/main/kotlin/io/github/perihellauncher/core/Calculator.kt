// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

import java.math.BigDecimal
import java.math.MathContext

/**
 * Works out a sum typed in the search bar, such as `12*7+3` or `(2,5+1)^2`.
 * Knows + - × / ^ % and brackets; a comma or a dot is the decimal mark.
 * A percentage after + or - counts from what comes before it: `50+10%` is 55.
 */
object Calculator {
    private val allowed = Regex("[0-9.,+\\-−–*×x·/÷^%()\\s]+")
    private val plainNumber = Regex("\\s*[-+−]?\\s*[0-9]+([.,][0-9]+)?\\s*")
    private val operator = Regex("[+\\-−–*×x·/÷^%]")

    /** The answer, or null when [text] is not a sum: just a number, words, or something broken. */
    fun evaluate(text: String): Double? {
        if (!allowed.matches(text) || plainNumber.matches(text)) return null
        if (!text.any(Char::isDigit) || !operator.containsMatchIn(text)) return null
        val tokens = tokenize(text) ?: return null
        val parser = Parser(tokens)
        val value = runCatching { parser.expression().value }.getOrNull() ?: return null
        if (!parser.done() || value.isNaN() || value.isInfinite()) return null
        return value
    }

    /**
     * [value] with at most [digits] significant digits and [decimal] as the decimal mark,
     * without trailing zeros.
     */
    fun format(value: Double, decimal: Char = '.', digits: Int = 12): String {
        if (value == 0.0) return "0"
        val abs = kotlin.math.abs(value)
        val rounded = BigDecimal(value).round(MathContext(digits)).stripTrailingZeros()
        val text = if (abs >= 1e15 || abs < 1e-6) rounded.toString() else rounded.toPlainString()
        return text.replace('.', decimal)
    }

    private sealed interface Token {
        data class Number(val value: Double) : Token
        data class Op(val char: Char) : Token
    }

    private fun tokenize(text: String): List<Token>? {
        val out = mutableListOf<Token>()
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                c.isWhitespace() -> i++
                c.isDigit() || c == '.' || c == ',' -> {
                    val start = i
                    while (i < text.length && (text[i].isDigit() || text[i] == '.' || text[i] == ',')) i++
                    val raw = text.substring(start, i)
                    // One decimal mark at most: 1.000,5 or 1,2,3 is not clear enough to guess.
                    if (raw.count { it == '.' || it == ',' } > 1) return null
                    out += Token.Number(raw.replace(',', '.').toDoubleOrNull() ?: return null)
                }
                else -> {
                    out += Token.Op(
                        when (c) {
                            '−', '–' -> '-'
                            '×', 'x', '·' -> '*'
                            '÷' -> '/'
                            else -> c
                        },
                    )
                    i++
                }
            }
        }
        return out
    }

    private class Value(val value: Double, val percent: Boolean = false)

    private class Parser(private val tokens: List<Token>) {
        private var at = 0

        fun done() = at == tokens.size

        private fun peek(): Char? = (tokens.getOrNull(at) as? Token.Op)?.char

        private fun take(char: Char): Boolean {
            if (peek() != char) return false
            at++
            return true
        }

        fun expression(): Value {
            var left = term()
            while (true) {
                val plus = when {
                    take('+') -> true
                    take('-') -> false
                    else -> return left
                }
                val right = term()
                val amount = if (right.percent) left.value * right.value else right.value
                left = Value(if (plus) left.value + amount else left.value - amount)
            }
        }

        private fun term(): Value {
            var left = power()
            while (true) {
                left = when {
                    take('*') -> Value(left.value * power().value)
                    take('/') -> {
                        val right = power().value
                        if (right == 0.0) error("division by zero")
                        Value(left.value / right)
                    }
                    else -> return left
                }
            }
        }

        private fun power(): Value {
            val base = unary()
            if (!take('^')) return base
            return Value(Math.pow(base.value, power().value))
        }

        private fun unary(): Value = when {
            take('-') -> Value(-unary().value)
            take('+') -> unary()
            else -> postfix()
        }

        private fun postfix(): Value {
            val value = primary()
            return if (take('%')) Value(value / 100, percent = true) else Value(value)
        }

        private fun primary(): Double {
            if (take('(')) {
                val inner = expression().value
                if (!take(')')) error("missing bracket")
                return inner
            }
            val token = tokens.getOrNull(at) as? Token.Number ?: error("number expected")
            at++
            return token.value
        }
    }
}
