// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class CalculatorTest {
    private fun calc(text: String) = Calculator.evaluate(text)

    @Test
    fun works_out_sums() {
        assertEquals(87.0, calc("12*7+3"))
        assertEquals(12.25, calc("(2,5+1)^2"))
        assertEquals(2.5, calc("5 / 2"))
        assertEquals(6.0, calc("2×3"))
        assertEquals(6.0, calc("2x3"))
        assertEquals(-1.0, calc("2−3"))
        assertEquals(512.0, calc("2^3^2"))
        assertEquals(-4.0, calc("-2*2"))
    }

    @Test
    fun percentages() {
        assertEquals(55.0, calc("50+10%"))
        assertEquals(45.0, calc("50-10%"))
        assertEquals(20.0, calc("200*10%"))
        assertEquals(0.5, calc("50%"))
    }

    @Test
    fun not_a_sum() {
        assertNull(calc("12"))
        assertNull(calc("-12"))
        assertNull(calc("3,5"))
        assertNull(calc("maps"))
        assertNull(calc("2+"))
        assertNull(calc("(2+3"))
        assertNull(calc("1/0"))
        assertNull(calc("1.000,5+1"))
        assertNull(calc("+"))
        assertNull(calc("4x4 offroad"))
    }

    @Test
    fun formats() {
        assertEquals("0,3", Calculator.format(0.1 + 0.2, ','))
        assertEquals("87", Calculator.format(87.0))
        assertEquals("3.33333333333", Calculator.format(10.0 / 3))
        assertEquals("1E+20", Calculator.format(1e20))
        assertEquals("93.2057", Calculator.format(93.20567883, digits = 6))
    }
}

class ConversionTest {
    private fun near(expected: Double, actual: Double?) {
        assertNotNull(actual)
        assertEquals(expected, actual, 1e-6 * maxOf(1.0, kotlin.math.abs(expected)))
    }

    @Test
    fun units_with_a_target() {
        near(93.205678836, Conversions.convert("150 km in miles")?.result)
        near(68.0, Conversions.convert("20 C naar F")?.result)
        near(-17.777777778, Conversions.convert("0 °F to c")?.result)
        near(25.4, Conversions.convert("10 in in cm")?.result)
        near(1000.0, Conversions.convert("1 GB = MB")?.result)
        near(90.0, Conversions.convert("1,5 uur in minuten")?.result)
        near(100.0, Conversions.convert("27.7777777778 m/s -> km/h")?.result)
        near(2.20462262185, Conversions.convert("1kg in lb")?.result)
        near(1.0, Conversions.convert("10000 vierkante meter in ha")?.result)
    }

    @Test
    fun units_without_a_target_go_to_the_other_system() {
        val c = Conversions.convert("150 km")
        assertEquals("mi", c?.to?.symbol)
        assertEquals("°F", Conversions.convert("20 c")?.to?.symbol)
        assertEquals("km", Conversions.convert("5 mijl in")?.to?.symbol)
        assertEquals("cm", Conversions.convert("5 in")?.to?.symbol)
    }

    @Test
    fun no_conversion() {
        assertNull(Conversions.convert("150 km in kg"))
        assertNull(Conversions.convert("150 apples"))
        assertNull(Conversions.convert("km"))
        assertNull(Conversions.convert("2 dots"))
        assertNull(Conversions.convert("5 km in km"))
    }

    @Test
    fun money_needs_rates() {
        val rates = mapOf("USD" to 1.25, "GBP" to 0.8)
        near(80.0, Conversions.convert("100 usd in eur", rates)?.result)
        near(40.0, Conversions.convert("€50 in £", rates)?.result)
        near(40.0, Conversions.convert("50€ in gbp", rates)?.result)
        assertEquals("EUR", Conversions.convert("100 usd", rates)?.to?.symbol)
        assertEquals("USD", Conversions.convert("100 eur", rates)?.to?.symbol)
        assertNull(Conversions.convert("100 usd in eur"))
        assertNull(Conversions.convert("100 jpy in eur", rates))
    }
}

class NicknameTest {
    private val bank = AppEntry(AppKey("be.bank", "Main", 0), "KBC Mobile", nicknames = listOf("b", "Bank"))
    private val browser = AppEntry(AppKey("org.browser", "Main", 0), "Browser")

    @Test
    fun a_nickname_counts_like_the_name() {
        assertEquals(listOf(bank, browser), AppSearch.search(listOf(browser, bank), "b"))
        assertEquals(listOf(bank), AppSearch.search(listOf(browser, bank), "bank"))
    }

    @Test
    fun nicknames_are_kept() {
        val key = bank.key
        val config = DrawerConfig().withNicknames(key, " b, bank ,, B ")
        assertEquals(listOf("b", "bank"), config.nicknames[key])
        assertEquals(config.nicknames, DrawerConfig.parse(config.serialize()).nicknames)
        assertEquals(emptyMap(), config.withNicknames(key, " ").nicknames)
    }
}
