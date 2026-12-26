package com.example.util

import java.text.DecimalFormat
import kotlin.math.pow
import kotlin.math.sqrt

object MathAndUnitUtils {

    private val numberFormat = DecimalFormat("0.######")

    fun evaluateExpression(raw: String): Result<String> {
        val clean = raw.replace("×", "*").replace("÷", "/").replace(" ", "")
        if (clean.isBlank()) return Result.failure(IllegalArgumentException("Enter an expression"))
        return try {
            val parser = ExprParser(clean)
            val value = parser.parse()
            if (value.isNaN() || value.isInfinite()) {
                Result.failure(ArithmeticException("Cannot divide by zero"))
            } else {
                Result.success(numberFormat.format(value))
            }
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException(e.message ?: "Invalid expression"))
        }
    }

    private class ExprParser(private val s: String) {
        private var pos = -1
        private var ch = 0

        fun parse(): Double {
            nextChar()
            val x = parseExpression()
            if (pos < s.length) throw IllegalArgumentException("Unexpected '${ch.toChar()}'")
            return x
        }

        private fun nextChar() {
            ch = if (++pos < s.length) s[pos].code else -1
        }

        private fun eat(charToEat: Int): Boolean {
            if (ch == charToEat) {
                nextChar()
                return true
            }
            return false
        }

        private fun parseExpression(): Double {
            var x = parseTerm()
            while (true) {
                when {
                    eat('+'.code) -> x += parseTerm()
                    eat('-'.code) -> x -= parseTerm()
                    else -> return x
                }
            }
        }

        private fun parseTerm(): Double {
            var x = parseFactor()
            while (true) {
                when {
                    eat('*'.code) -> x *= parseFactor()
                    eat('/'.code) -> x /= parseFactor()
                    eat('%'.code) -> x %= parseFactor()
                    else -> return x
                }
            }
        }

        private fun parseFactor(): Double {
            if (eat('+'.code)) return parseFactor()
            if (eat('-'.code)) return -parseFactor()
            var x: Double
            val startPos = pos
            when {
                eat('('.code) -> {
                    x = parseExpression()
                    if (!eat(')'.code)) throw IllegalArgumentException("Missing ')'")
                }
                ch in '0'.code..'9'.code || ch == '.'.code -> {
                    while (ch in '0'.code..'9'.code || ch == '.'.code) nextChar()
                    x = s.substring(startPos, pos).toDouble()
                }
                ch in 'a'.code..'z'.code -> {
                    while (ch in 'a'.code..'z'.code) nextChar()
                    val fn = s.substring(startPos, pos)
                    x = parseFactor()
                    x = when (fn) {
                        "sqrt" -> sqrt(x)
                        else -> throw IllegalArgumentException("Unknown function '$fn'")
                    }
                }
                else -> throw IllegalArgumentException("Unexpected character")
            }
            if (eat('^'.code)) x = x.pow(parseFactor())
            return x
        }
    }

    enum class UnitCategory(val label: String, val units: List<String>) {
        LENGTH("Length", listOf("m", "km", "cm", "mm", "mi", "ft", "in")),
        WEIGHT("Weight", listOf("kg", "g", "lb", "oz")),
        TEMP("Temperature", listOf("°C", "°F", "K")),
        VOLUME("Volume", listOf("L", "mL", "gal")),
        DATA("Data", listOf("MB", "GB", "TB", "KB"))
    }

    fun convert(value: Double, category: UnitCategory, from: String, to: String): String {
        if (from == to) return numberFormat.format(value)
        val result = when (category) {
            UnitCategory.TEMP -> convertTemp(value, from, to)
            UnitCategory.LENGTH -> {
                val meters = when (from) {
                    "m" -> value; "km" -> value * 1000; "cm" -> value * 0.01
                    "mm" -> value * 0.001; "mi" -> value * 1609.344
                    "ft" -> value * 0.3048; "in" -> value * 0.0254; else -> value
                }
                when (to) {
                    "m" -> meters; "km" -> meters / 1000; "cm" -> meters / 0.01
                    "mm" -> meters / 0.001; "mi" -> meters / 1609.344
                    "ft" -> meters / 0.3048; "in" -> meters / 0.0254; else -> meters
                }
            }
            UnitCategory.WEIGHT -> {
                val kg = when (from) {
                    "kg" -> value; "g" -> value / 1000; "lb" -> value * 0.45359237
                    "oz" -> value * 0.0283495; else -> value
                }
                when (to) {
                    "kg" -> kg; "g" -> kg * 1000; "lb" -> kg / 0.45359237
                    "oz" -> kg / 0.0283495; else -> kg
                }
            }
            UnitCategory.VOLUME -> {
                val liters = when (from) {
                    "L" -> value; "mL" -> value / 1000; "gal" -> value * 3.78541; else -> value
                }
                when (to) {
                    "L" -> liters; "mL" -> liters * 1000; "gal" -> liters / 3.78541; else -> liters
                }
            }
            UnitCategory.DATA -> {
                val mb = when (from) {
                    "KB" -> value / 1024; "MB" -> value; "GB" -> value * 1024
                    "TB" -> value * 1024 * 1024; else -> value
                }
                when (to) {
                    "KB" -> mb * 1024; "MB" -> mb; "GB" -> mb / 1024
                    "TB" -> mb / (1024 * 1024); else -> mb
                }
            }
        }
        return numberFormat.format(result)
    }

    private fun convertTemp(value: Double, from: String, to: String): Double {
        val c = when (from) {
            "°C" -> value; "°F" -> (value - 32) * 5.0 / 9.0; "K" -> value - 273.15; else -> value
        }
        return when (to) {
            "°C" -> c; "°F" -> c * 9.0 / 5.0 + 32; "K" -> c + 273.15; else -> c
        }
    }
}
