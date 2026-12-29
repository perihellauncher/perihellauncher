// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

/** What a unit measures. Only units of the same kind convert into each other. */
enum class Quantity { LENGTH, MASS, TEMPERATURE, VOLUME, SPEED, AREA, DATA, TIME, MONEY }

/**
 * A unit: [factor] times the amount, plus [offset], gives the amount in the base unit of
 * its [quantity] (metre, kilogram, kelvin, litre, m/s, m², byte, second).
 */
class MeasureUnit(
    val symbol: String,
    val quantity: Quantity,
    val factor: Double,
    val names: List<String>,
    val offset: Double = 0.0,
)

/** "150 km = 93.2 mi": [amount] of [from] is [result] of [to]. */
data class Conversion(val amount: Double, val from: MeasureUnit, val result: Double, val to: MeasureUnit)

/**
 * Converts units and money typed in the search bar: `150 km in miles`, `20 C naar F`,
 * `100 usd to eur`, `€50 in $`. Without a target a unit goes to the other system
 * (metric or imperial) and money goes to euro.
 */
object Conversions {
    private fun u(symbol: String, quantity: Quantity, factor: Double, vararg names: String, offset: Double = 0.0) =
        MeasureUnit(symbol, quantity, factor, names.toList(), offset)

    val units: List<MeasureUnit> = listOf(
        u("mm", Quantity.LENGTH, 0.001, "mm", "millimeter", "millimeters", "millimetre", "millimetres"),
        u("cm", Quantity.LENGTH, 0.01, "cm", "centimeter", "centimeters", "centimetre", "centimetres"),
        u("m", Quantity.LENGTH, 1.0, "m", "meter", "meters", "metre", "metres"),
        u("km", Quantity.LENGTH, 1000.0, "km", "kilometer", "kilometers", "kilometre", "kilometres"),
        u("in", Quantity.LENGTH, 0.0254, "in", "inch", "inches", "duim", "\""),
        u("ft", Quantity.LENGTH, 0.3048, "ft", "foot", "feet", "voet", "'"),
        u("yd", Quantity.LENGTH, 0.9144, "yd", "yard", "yards"),
        u("mi", Quantity.LENGTH, 1609.344, "mi", "mile", "miles", "mijl", "mijlen"),
        u("nmi", Quantity.LENGTH, 1852.0, "nmi", "zeemijl", "zeemijlen", "nautical mile", "nautical miles"),
        u("mg", Quantity.MASS, 1e-6, "mg", "milligram", "milligrams"),
        u("g", Quantity.MASS, 0.001, "g", "gr", "gram", "grams", "grammen"),
        u("kg", Quantity.MASS, 1.0, "kg", "kilo", "kilos", "kilogram", "kilograms"),
        u("t", Quantity.MASS, 1000.0, "t", "ton", "tonne", "tonnes", "tonnen"),
        u("oz", Quantity.MASS, 0.028349523125, "oz", "ounce", "ounces"),
        u("lb", Quantity.MASS, 0.45359237, "lb", "lbs", "pound", "pounds"),
        u("st", Quantity.MASS, 6.35029318, "st", "stone", "stones"),
        u("°C", Quantity.TEMPERATURE, 1.0, "c", "°c", "celsius", "graden", "graden celsius", "degrees celsius", offset = 273.15),
        u("°F", Quantity.TEMPERATURE, 5.0 / 9.0, "f", "°f", "fahrenheit", "degrees fahrenheit", offset = 459.67 * 5.0 / 9.0),
        u("K", Quantity.TEMPERATURE, 1.0, "k", "kelvin"),
        u("ml", Quantity.VOLUME, 0.001, "ml", "milliliter", "milliliters", "millilitre", "millilitres"),
        u("cl", Quantity.VOLUME, 0.01, "cl", "centiliter", "centiliters", "centilitre"),
        u("dl", Quantity.VOLUME, 0.1, "dl", "deciliter", "deciliters", "decilitre"),
        u("l", Quantity.VOLUME, 1.0, "l", "liter", "liters", "litre", "litres"),
        u("m³", Quantity.VOLUME, 1000.0, "m3", "m³", "kubieke meter", "cubic meter", "cubic metre"),
        u("fl oz", Quantity.VOLUME, 0.0295735295625, "fl oz", "floz", "fluid ounce", "fluid ounces"),
        u("cup", Quantity.VOLUME, 0.2365882365, "cup", "cups"),
        u("pt", Quantity.VOLUME, 0.473176473, "pt", "pint", "pints"),
        u("gal", Quantity.VOLUME, 3.785411784, "gal", "gallon", "gallons"),
        u("m/s", Quantity.SPEED, 1.0, "m/s", "mps"),
        u("km/h", Quantity.SPEED, 1 / 3.6, "km/h", "kmh", "kph", "km/u", "kmu"),
        u("mph", Quantity.SPEED, 0.44704, "mph", "mi/h"),
        u("kn", Quantity.SPEED, 1852.0 / 3600.0, "kn", "knot", "knots", "knoop", "knopen"),
        u("cm²", Quantity.AREA, 1e-4, "cm2", "cm²"),
        u("m²", Quantity.AREA, 1.0, "m2", "m²", "vierkante meter", "square meter", "square metre", "sq m"),
        u("km²", Quantity.AREA, 1e6, "km2", "km²", "vierkante kilometer", "square kilometer", "square kilometre"),
        u("ha", Quantity.AREA, 1e4, "ha", "hectare", "hectares"),
        u("ft²", Quantity.AREA, 0.09290304, "ft2", "ft²", "sq ft", "square foot", "square feet"),
        u("acre", Quantity.AREA, 4046.8564224, "acre", "acres"),
        u("mi²", Quantity.AREA, 2589988.110336, "mi2", "mi²", "sq mi", "square mile", "square miles"),
        u("B", Quantity.DATA, 1.0, "b", "byte", "bytes"),
        u("kB", Quantity.DATA, 1e3, "kb", "kilobyte", "kilobytes"),
        u("MB", Quantity.DATA, 1e6, "mb", "megabyte", "megabytes"),
        u("GB", Quantity.DATA, 1e9, "gb", "gigabyte", "gigabytes"),
        u("TB", Quantity.DATA, 1e12, "tb", "terabyte", "terabytes"),
        u("KiB", Quantity.DATA, 1024.0, "kib", "kibibyte"),
        u("MiB", Quantity.DATA, 1048576.0, "mib", "mebibyte"),
        u("GiB", Quantity.DATA, 1073741824.0, "gib", "gibibyte"),
        u("TiB", Quantity.DATA, 1099511627776.0, "tib", "tebibyte"),
        u("ms", Quantity.TIME, 0.001, "ms", "millisecond", "milliseconds", "milliseconde", "milliseconden"),
        u("s", Quantity.TIME, 1.0, "s", "sec", "second", "seconds", "seconde", "seconden"),
        u("min", Quantity.TIME, 60.0, "min", "minute", "minutes", "minuut", "minuten"),
        u("h", Quantity.TIME, 3600.0, "h", "u", "hr", "hour", "hours", "uur", "uren"),
        u("d", Quantity.TIME, 86400.0, "d", "day", "days", "dag", "dagen"),
        u("wk", Quantity.TIME, 604800.0, "wk", "week", "weeks", "weken"),
        u("yr", Quantity.TIME, 31557600.0, "yr", "year", "years", "jaar", "jaren"),
    )

    /** Where a unit goes when no target is typed: the other system, or a handier size. */
    private val defaults = mapOf(
        "mm" to "in", "cm" to "in", "m" to "ft", "km" to "mi", "in" to "cm", "ft" to "m", "yd" to "m", "mi" to "km", "nmi" to "km",
        "mg" to "g", "g" to "oz", "kg" to "lb", "t" to "lb", "oz" to "g", "lb" to "kg", "st" to "kg",
        "°C" to "°F", "°F" to "°C", "K" to "°C",
        "ml" to "fl oz", "cl" to "fl oz", "dl" to "cup", "l" to "gal", "m³" to "gal", "fl oz" to "ml", "cup" to "ml", "pt" to "l", "gal" to "l",
        "m/s" to "km/h", "km/h" to "mph", "mph" to "km/h", "kn" to "km/h",
        "cm²" to "m²", "m²" to "ft²", "km²" to "mi²", "ha" to "acre", "ft²" to "m²", "acre" to "ha", "mi²" to "km²",
        "B" to "kB", "kB" to "MB", "MB" to "GB", "GB" to "MB", "TB" to "GB", "KiB" to "kB", "MiB" to "MB", "GiB" to "GB", "TiB" to "TB",
        "ms" to "s", "s" to "min", "min" to "h", "h" to "min", "d" to "h", "wk" to "d", "yr" to "d",
    )

    /** The currencies the European Central Bank publishes a daily rate for, and the euro. */
    val currencies: List<String> = listOf(
        "EUR", "USD", "JPY", "BGN", "CZK", "DKK", "GBP", "HUF", "PLN", "RON", "SEK", "CHF", "ISK", "NOK", "TRY",
        "AUD", "BRL", "CAD", "CNY", "HKD", "IDR", "ILS", "INR", "KRW", "MXN", "MYR", "NZD", "PHP", "SGD", "THB", "ZAR",
    )

    private val currencyNames = mapOf(
        "€" to "EUR", "euro" to "EUR", "euros" to "EUR",
        "$" to "USD", "dollar" to "USD", "dollars" to "USD",
        "£" to "GBP", "¥" to "JPY", "yen" to "JPY", "frank" to "CHF", "franc" to "CHF", "francs" to "CHF",
        "₹" to "INR", "₩" to "KRW", "zloty" to "PLN", "złoty" to "PLN",
    )

    private val moneyUnits: Map<String, MeasureUnit> =
        currencies.associateWith { MeasureUnit(it, Quantity.MONEY, 1.0, listOf(it.lowercase())) }

    private val byName: Map<String, MeasureUnit> = buildMap {
        units.forEach { unit -> unit.names.forEach { put(it.lowercase(), unit) } }
        moneyUnits.forEach { (code, unit) -> put(code.lowercase(), unit) }
        currencyNames.forEach { (name, code) -> put(name, moneyUnits.getValue(code)) }
    }

    private val separators = setOf("in", "naar", "to", "into", "=", "->", "→", "als", "as")
    private val leadingSymbol = Regex("^\\s*([€$£¥₹₩])\\s*(.+)$")
    private val amountFirst = Regex("^\\s*([-+]?\\d+(?:[.,]\\d+)?)\\s*(.+?)\\s*$")

    fun unit(name: String): MeasureUnit? = byName[name.trim().lowercase().replace(Regex("\\s+"), " ")]

    /**
     * The conversion [text] asks for, or null. Money needs [rates]: how much of each
     * currency one euro buys; without a rate for both sides there is no answer.
     */
    fun convert(text: String, rates: Map<String, Double>? = null): Conversion? {
        // "€50 in $" means "50 € in $".
        val normal = leadingSymbol.matchEntire(text)?.let { m ->
            val rest = m.groupValues[2]
            val number = Regex("^([-+]?\\d+(?:[.,]\\d+)?)(.*)$").matchEntire(rest.trim()) ?: return@let null
            "${number.groupValues[1]} ${m.groupValues[1]} ${number.groupValues[2]}"
        } ?: text
        val match = amountFirst.matchEntire(normal) ?: return null
        val amount = match.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
        val words = match.groupValues[2]
            .replace("->", " -> ").replace("→", " → ").replace("=", " = ")
            .trim().split(Regex("\\s+")).toMutableList()
        while (words.size > 1 && words.last().lowercase() in separators) words.removeAt(words.lastIndex)
        if (words.isEmpty()) return null
        // Try every separator: "10 in in cm" is ten inches in centimetres.
        for (i in 1 until words.size) {
            if (words[i].lowercase() !in separators) continue
            val from = unit(words.subList(0, i).joinToString(" ")) ?: continue
            val to = unit(words.subList(i + 1, words.size).joinToString(" ")) ?: continue
            return between(amount, from, to, rates)
        }
        val from = unit(words.joinToString(" ")) ?: return null
        val to = if (from.quantity == Quantity.MONEY) {
            moneyUnits.getValue(if (from.symbol == "EUR") "USD" else "EUR")
        } else {
            units.first { it.symbol == defaults.getValue(from.symbol) }
        }
        return between(amount, from, to, rates)
    }

    private fun between(amount: Double, from: MeasureUnit, to: MeasureUnit, rates: Map<String, Double>?): Conversion? {
        if (from.quantity != to.quantity || from === to) return null
        val result = if (from.quantity == Quantity.MONEY) {
            val all = (rates ?: return null) + ("EUR" to 1.0)
            val fromRate = all[from.symbol] ?: return null
            val toRate = all[to.symbol] ?: return null
            amount / fromRate * toRate
        } else {
            (amount * from.factor + from.offset - to.offset) / to.factor
        }
        return Conversion(amount, from, result, to)
    }
}
