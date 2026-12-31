package com.cigshop.accounting.data

import com.cigshop.accounting.core.data.ProductItem
import com.cigshop.accounting.core.data.StockAdjustmentItem
import com.cigshop.accounting.core.data.StocktakeCalculator
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal

class StocktakeCalculatorTest {

    @Test
    fun `calculateImpact and calculateLossValue handle pieces, kilos, and sign correctly`() {
        assertEquals(0, BigDecimal("45.00").compareTo(StocktakeCalculator.calculateImpact(-3, BigDecimal("15.00"), isKilo = false)))
        assertEquals(0, BigDecimal("45.00").compareTo(StocktakeCalculator.calculateLossValue(-3, BigDecimal("15.00"), isKilo = false)))
        assertEquals(0, BigDecimal.ZERO.compareTo(StocktakeCalculator.calculateLossValue(3, BigDecimal("15.00"), isKilo = false)))

        // Kilo stock is stored in grams: 250g at 60/kg = 15.00
        assertEquals(0, BigDecimal("15.00").compareTo(StocktakeCalculator.calculateImpact(-250, BigDecimal("60.00"), isKilo = true)))
        assertEquals(0, BigDecimal("15.00").compareTo(StocktakeCalculator.calculateLossValue(-250, BigDecimal("60.00"), isKilo = true)))
        assertEquals(0, BigDecimal.ZERO.compareTo(StocktakeCalculator.calculateImpact(0, BigDecimal("60.00"), isKilo = true)))
    }

    @Test
    fun `evaluateSession computes matched, surplus, shortage counts and net variance value`() {
        val p1 = ProductItem("p1", "صنف مطابق", "1", "علبة", 10, "علبة", BigDecimal("20"), "/علبة", false, costPrice = BigDecimal("10"))
        val p2 = ProductItem("p2", "صنف فائض", "2", "علبة", 5, "علبة", BigDecimal("20"), "/علبة", false, costPrice = BigDecimal("12"))
        val p3 = ProductItem("p3", "صنف نقص", "3", "علبة", 8, "علبة", BigDecimal("25"), "/علبة", false, costPrice = BigDecimal("15"))
        val p4 = ProductItem("p4", "غير مجرود", "4", "علبة", 4, "علبة", BigDecimal("20"), "/علبة", false, costPrice = BigDecimal("10"))

        val (lines, summary) = StocktakeCalculator.evaluateSession(
            products = listOf(p1, p2, p3, p4),
            countedMap = mapOf("p1" to 10, "p2" to 7, "p3" to 5)
        )
        assertEquals(3, lines.size)
        assertEquals(3, summary.countedProducts)
        assertEquals(1, summary.matchedCount)
        assertEquals(1, summary.surplusCount)
        assertEquals(1, summary.shortageCount)
        assertEquals(0, BigDecimal("24.00").compareTo(summary.totalSurplusValue))
        assertEquals(0, BigDecimal("45.00").compareTo(summary.totalShortageValue))
        assertEquals(0, BigDecimal("-21.00").compareTo(summary.netVarianceValue))
    }

    @Test
    fun `totalDamagedAndShortageLoss sums only negative non-deleted adjustments`() {
        val adjustments = listOf(
            StockAdjustmentItem("1", "31/12/2026", "p1", "أ", "تلف", -2, BigDecimal("10"), BigDecimal("20.00")),
            StockAdjustmentItem("2", "31/12/2026", "p2", "ب", "فقدان", -1, BigDecimal("15"), BigDecimal("15.50")),
            StockAdjustmentItem("3", "31/12/2026", "p3", "ج", "جرد", 3, BigDecimal("10"), BigDecimal("30.00")),
            StockAdjustmentItem("4", "31/12/2026", "p4", "د", "تلف", -5, BigDecimal("10"), BigDecimal("50.00"), deletedAt = 100L)
        )
        assertEquals(0, BigDecimal("35.50").compareTo(StocktakeCalculator.totalDamagedAndShortageLoss(adjustments)))
    }
}
