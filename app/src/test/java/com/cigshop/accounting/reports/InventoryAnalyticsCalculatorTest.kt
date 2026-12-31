package com.cigshop.accounting.reports

import com.cigshop.accounting.core.data.ProductItem
import com.cigshop.accounting.core.data.TxItem
import com.cigshop.accounting.core.data.TxLineItem
import com.cigshop.accounting.feature.reports.InventoryAnalyticsCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Locale

class InventoryAnalyticsCalculatorTest {

    private val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.US)
    private val nowMillis = sdf.parse("31/12/2026")!!.time

    @Test
    fun `compute ranks profitability, flags dead stock capital, and calculates smart reorder`() {
        val fastMover = ProductItem(
            id = "p-fast", name = "سريع البيع", sku = "1", mode = "علبة",
            stock = 5, stockUnit = "علبة", price = BigDecimal("25.00"),
            priceUnit = "/علبة", isLow = true, costPrice = BigDecimal("15.00")
        )
        val deadItem = ProductItem(
            id = "p-dead", name = "راكد", sku = "2", mode = "علبة",
            stock = 20, stockUnit = "علبة", price = BigDecimal("30.00"),
            priceUnit = "/علبة", isLow = false, costPrice = BigDecimal("10.00")
        )
        val txRecent = TxItem(
            id = "t1", date = "28/12/2026", party = "زبون", type = "بيع",
            subtotal = BigDecimal("750.00"), total = BigDecimal("750.00"),
            paid = BigDecimal("750.00"), due = BigDecimal.ZERO,
            status = "FULL", statusLabel = "مسدد",
            lineItems = listOf(
                TxLineItem("p-fast", "سريع البيع", 30, BigDecimal("25.00"), BigDecimal("750.00"), costAtSale = BigDecimal("15.00"))
            )
        )
        val txOld = TxItem(
            id = "t2", date = "01/10/2026", party = "زبون", type = "بيع",
            subtotal = BigDecimal("30.00"), total = BigDecimal("30.00"),
            paid = BigDecimal("30.00"), due = BigDecimal.ZERO,
            status = "FULL", statusLabel = "مسدد",
            lineItems = listOf(
                TxLineItem("p-dead", "راكد", 1, BigDecimal("30.00"), BigDecimal("30.00"), costAtSale = BigDecimal("10.00"))
            )
        )

        val snap = InventoryAnalyticsCalculator.compute(
            products = listOf(fastMover, deadItem),
            transactions = listOf(txRecent, txOld),
            windowDays = 30,
            deadStockDays = 30,
            leadTimeDays = 7,
            targetCoverDays = 14,
            lowStockThreshold = 10,
            nowMillis = nowMillis
        )

        // Profitability: fastMover profit = 750 - 450 = 300 (40%)
        assertEquals("p-fast", snap.profitability.first().productId)
        assertEquals(0, BigDecimal("300.00").compareTo(snap.profitability.first().grossProfit))
        assertEquals(0, BigDecimal("40.0").compareTo(snap.profitability.first().marginPercent))

        // Dead stock: only deadItem (20 * 10 = 200)
        assertEquals(1, snap.deadStock.size)
        assertEquals("p-dead", snap.deadStock[0].productId)
        assertEquals(0, BigDecimal("200.00").compareTo(snap.totalDeadStockCapital))
        assertTrue((snap.deadStock[0].daysSinceLastSale ?: 0L) >= 90L)

        // Smart reorder: fastMover (avgDaily = 1/day, stock = 5 -> 5 days cover, target 14 -> suggest 9)
        assertEquals(1, snap.reorderSuggestions.size)
        val r = snap.reorderSuggestions[0]
        assertEquals("p-fast", r.productId)
        assertEquals(9, r.suggestedQty)
        assertEquals(0, BigDecimal("135.00").compareTo(r.estimatedCost))
    }
}
