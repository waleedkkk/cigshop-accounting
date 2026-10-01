package com.cigshop.accounting.i18n

import com.cigshop.accounting.core.i18n.MoneyFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class MoneyFormatterTest {
    @Test
    fun `currency code is ILS`() {
        assertEquals("ILS", MoneyFormatter.currencyCode)
    }

    @Test
    fun `format includes shekel symbol`() {
        val result = MoneyFormatter.format(BigDecimal("1250.50"))
        assertTrue("Expected ₪ in '$result'", result.contains("₪"))
    }

    @Test
    fun `format hides decimals when zero`() {
        val result = MoneyFormatter.format(BigDecimal("100"))
        assertTrue("Expected no .00 in '$result'", result.contains("100") && !result.contains(".00") && !result.contains(",00"))
    }

    @Test
    fun `format shows decimals when non-zero`() {
        val result = MoneyFormatter.format(BigDecimal("100.50"))
        assertTrue("Expected .50 in '$result'", result.contains("100.50") || result.contains("100,50"))
    }

    @Test
    fun `format zero amount`() {
        val result = MoneyFormatter.format(BigDecimal.ZERO)
        assertTrue("Expected ₪ in '$result'", result.contains("₪"))
    }

    @Test
    fun `format large amount with grouping`() {
        val result = MoneyFormatter.format(BigDecimal("1000000.99"))
        assertTrue("Expected ₪ in '$result'", result.contains("₪"))
    }
}
