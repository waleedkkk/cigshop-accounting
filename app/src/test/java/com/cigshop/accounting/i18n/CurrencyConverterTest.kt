package com.cigshop.accounting.i18n

import com.cigshop.accounting.core.i18n.CurrencyConverter
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal

class CurrencyConverterTest {

    @Test
    fun `defaultRatesForBase sets base to 1 and derives positive rates for all supported currencies`() {
        val ilsRates = CurrencyConverter.defaultRatesForBase("ILS")
        assertEquals(0, BigDecimal.ONE.compareTo(ilsRates["ILS"]!!))
        assertEquals(0, BigDecimal("3.65").compareTo(ilsRates["USD"]!!))
        assertEquals(0, BigDecimal("5.15").compareTo(ilsRates["JOD"]!!))
        assertEquals(0, BigDecimal("3.95").compareTo(ilsRates["EUR"]!!))

        val usdRates = CurrencyConverter.defaultRatesForBase("USD")
        assertEquals(0, BigDecimal.ONE.compareTo(usdRates["USD"]!!))
        assertEquals(true, usdRates["ILS"]!! > BigDecimal.ZERO)
        assertEquals(true, usdRates["JOD"]!! > BigDecimal.ONE)
    }

    @Test
    fun `rateToBase respects base currency, custom overrides, and defaults`() {
        val custom = mapOf("USD" to BigDecimal("3.72"))
        assertEquals(0, BigDecimal.ONE.compareTo(CurrencyConverter.rateToBase("ILS", "ILS", custom)))
        assertEquals(0, BigDecimal("3.72").compareTo(CurrencyConverter.rateToBase("usd", "ILS", custom)))
        assertEquals(0, BigDecimal("5.15").compareTo(CurrencyConverter.rateToBase("JOD", "ILS", custom)))
        assertEquals(0, BigDecimal.ONE.compareTo(CurrencyConverter.rateToBase("XYZ", "ILS", custom)))
    }

    @Test
    fun `toBase and fromBase round accurately to two decimals`() {
        assertEquals(0, BigDecimal("372.00").compareTo(CurrencyConverter.toBase(BigDecimal("100"), BigDecimal("3.72"))))
        assertEquals(0, BigDecimal("26.88").compareTo(CurrencyConverter.fromBase(BigDecimal("100"), BigDecimal("3.72"))))
        assertEquals(0, BigDecimal.ZERO.compareTo(CurrencyConverter.fromBase(BigDecimal("100"), BigDecimal.ZERO)))
    }

    @Test
    fun `parseRatesJson and toRatesJson round-trip valid rates and ignore invalid entries`() {
        val rates = mapOf(
            "USD" to BigDecimal("3.70"),
            "EUR" to BigDecimal("4.05"),
            "BAD" to BigDecimal("9.99"),
            "JOD" to BigDecimal.ZERO
        )
        val json = CurrencyConverter.toRatesJson(rates)
        assertEquals("""{"EUR":"4.05","USD":"3.7"}""", json)

        val parsed = CurrencyConverter.parseRatesJson(json)
        assertEquals(2, parsed.size)
        assertEquals(0, BigDecimal("3.7").compareTo(parsed["USD"]!!))
        assertEquals(0, BigDecimal("4.05").compareTo(parsed["EUR"]!!))
    }

    @Test
    fun `formatAmount uses currency symbol and requested number format`() {
        assertEquals("$ 1,234.50", CurrencyConverter.formatAmount(BigDecimal("1234.5"), "USD", "1,234.50"))
        assertEquals("€ 1.234,50", CurrencyConverter.formatAmount(BigDecimal("1234.5"), "EUR", "1.234,50"))
        assertEquals("د.أ 100", CurrencyConverter.formatAmount(BigDecimal("100.00"), "JOD", "1 234.50"))
    }
}
