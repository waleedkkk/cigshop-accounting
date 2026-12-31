package com.cigshop.accounting.reports

import com.cigshop.accounting.core.data.ExpItem
import com.cigshop.accounting.core.data.Party
import com.cigshop.accounting.core.data.PartyKind
import com.cigshop.accounting.core.data.ProductItem
import com.cigshop.accounting.core.data.StockAdjustmentItem
import com.cigshop.accounting.core.data.TxItem
import com.cigshop.accounting.core.data.TxLineItem
import com.cigshop.accounting.feature.reports.ReportsCalculator
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Locale

class ReportsCalculatorTest {

    @Test
    fun `compute calculates sales, returns, piece and kilo COGS, profits, aging, and inventory accurately`() {
        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.US)
        val now = sdf.parse("31/12/2026")!!.time

        val customer = Party("c1", "زبون أ", "", "", PartyKind.CUSTOMER)
        val supplier = Party("s1", "مورد أ", "", "", PartyKind.SUPPLIER)

        val packProduct = ProductItem(
            id = "p1", name = "علبة", sku = "1", mode = "علبة",
            stock = 10, stockUnit = "علبة", price = BigDecimal("20.00"),
            priceUnit = "/علبة", isLow = false, costPrice = BigDecimal("15.00")
        )
        val kiloProduct = ProductItem(
            id = "p2", name = "تبغ", sku = "2", mode = "كيلو",
            stock = 2000, stockUnit = "كيلو", price = BigDecimal("100.00"),
            priceUnit = "/كيلو", isLow = false, costPrice = BigDecimal("60.00")
        )

        val sale = TxItem(
            id = "t1", date = "29/12/2026", party = "زبون أ", type = "بيع",
            subtotal = BigDecimal("200.00"), total = BigDecimal("200.00"),
            paid = BigDecimal("120.00"), due = BigDecimal("80.00"),
            status = "PARTIAL", statusLabel = "جزئي",
            lineItems = listOf(
                TxLineItem("p1", "علبة", 5, BigDecimal("20.00"), BigDecimal("100.00"), costAtSale = BigDecimal("15.00")), // COGS = 75
                TxLineItem("p2", "تبغ", 500, BigDecimal("100.00"), BigDecimal("100.00"), costAtSale = BigDecimal("60.00"))  // COGS = 30
            )
        )
        val customerReturn = TxItem(
            id = "t2", date = "30/12/2026", party = "زبون أ", type = "مرتجع",
            subtotal = BigDecimal("20.00"), total = BigDecimal("20.00"),
            paid = BigDecimal("20.00"), due = BigDecimal.ZERO,
            status = "FULL", statusLabel = "مسدد",
            lineItems = listOf(
                TxLineItem("p1", "علبة", 1, BigDecimal("20.00"), BigDecimal("20.00"), costAtSale = BigDecimal("15.00")) // COGS reversal = 15
            )
        )
        val oldPurchase = TxItem(
            id = "t3", date = "01/11/2026", party = "مورد أ", type = "شراء",
            subtotal = BigDecimal("500.00"), total = BigDecimal("500.00"),
            paid = BigDecimal("300.00"), due = BigDecimal("200.00"),
            status = "PARTIAL", statusLabel = "جزئي"
        )
        val expense = ExpItem(
            id = "e1", date = "31/12/2026", category = "كهرباء", notes = "",
            amount = BigDecimal("30.00"), paid = BigDecimal("30.00"), due = BigDecimal.ZERO,
            status = "FULL", statusLabel = "مسدد"
        )

        val snap = ReportsCalculator.compute(
            transactions = listOf(sale, customerReturn, oldPurchase),
            expenses = listOf(expense),
            products = listOf(packProduct, kiloProduct),
            customers = listOf(customer),
            suppliers = listOf(supplier),
            lowStockThreshold = 5,
            nowMillis = now
        )

        // Net sales = 200 - 20 = 180
        assertEquals(0, BigDecimal("180.00").compareTo(snap.totalSales))
        // COGS = (75 + 30) - 15 = 90
        assertEquals(0, BigDecimal("90.00").compareTo(snap.cogs))
        // Gross profit = 180 - 90 = 90
        assertEquals(0, BigDecimal("90.00").compareTo(snap.grossProfit))
        // Net profit = 90 - 30 = 60
        assertEquals(0, BigDecimal("60.00").compareTo(snap.netProfit))
        // Inventory cost = (10 * 15) + (2 * 60) = 270
        assertEquals(0, BigDecimal("270.00").compareTo(snap.totalInventoryValue))
        // Inventory retail = (10 * 20) + (2 * 100) = 400
        assertEquals(0, BigDecimal("400.00").compareTo(snap.totalInventoryRetail))
        // Debt aging: 80 in 0-7 days, 200 in +30 days
        assertEquals(0, BigDecimal("80.00").compareTo(snap.debtAging[0].second))
        assertEquals(0, BigDecimal("200.00").compareTo(snap.debtAging[3].second))
        // Collection rate = 100 / 180 * 100 = 55.6%
        assertEquals(0, BigDecimal("55.6").compareTo(snap.collectionRate))
    }

    @Test
    fun `salesByEmployee groups sales by employee name and falls back to unspecified`() {
        val txs = listOf(
            TxItem(
                id = "t1", date = "31/12/2026", party = "زبون", type = "بيع",
                subtotal = BigDecimal("100.00"), total = BigDecimal("100.00"),
                paid = BigDecimal("80.00"), due = BigDecimal("20.00"),
                status = "PARTIAL", statusLabel = "جزئي",
                createdByName = "خالد"
            ),
            TxItem(
                id = "t2", date = "31/12/2026", party = "زبون", type = "بيع",
                subtotal = BigDecimal("50.00"), total = BigDecimal("50.00"),
                paid = BigDecimal("50.00"), due = BigDecimal.ZERO,
                status = "FULL", statusLabel = "مسدد",
                createdByName = "خالد"
            ),
            TxItem(
                id = "t3", date = "31/12/2026", party = "زبون", type = "بيع",
                subtotal = BigDecimal("40.00"), total = BigDecimal("40.00"),
                paid = BigDecimal("40.00"), due = BigDecimal.ZERO,
                status = "FULL", statusLabel = "مسدد",
                createdByName = ""
            )
        )
        val snap = ReportsCalculator.compute(
            transactions = txs,
            expenses = emptyList(),
            products = emptyList(),
            customers = emptyList(),
            suppliers = emptyList()
        )
        assertEquals(2, snap.salesByEmployee.size)
        assertEquals("خالد", snap.salesByEmployee[0].name)
        assertEquals(2, snap.salesByEmployee[0].txCount)
        assertEquals(0, BigDecimal("150.00").compareTo(snap.salesByEmployee[0].totalSales))
        assertEquals(0, BigDecimal("130.00").compareTo(snap.salesByEmployee[0].collected))
        assertEquals("غير محدد", snap.salesByEmployee[1].name)
        assertEquals(1, snap.salesByEmployee[1].txCount)
        assertEquals(0, BigDecimal("40.00").compareTo(snap.salesByEmployee[1].totalSales))
    }

    @Test
    fun `damagedLossTotal deducts negative stock adjustments from netProfit`() {
        val sale = TxItem(
            id = "t1", date = "31/12/2026", party = "زبون", type = "بيع",
            subtotal = BigDecimal("100.00"), total = BigDecimal("100.00"),
            paid = BigDecimal("100.00"), due = BigDecimal.ZERO,
            status = "FULL", statusLabel = "مسدد",
            lineItems = listOf(TxLineItem("p1", "علبة", 4, BigDecimal("25.00"), BigDecimal("100.00"), costAtSale = BigDecimal("15.00")))
        )
        val expense = ExpItem(
            id = "e1", date = "31/12/2026", category = "إيجار", notes = "",
            amount = BigDecimal("10.00"), paid = BigDecimal("10.00"), due = BigDecimal.ZERO,
            status = "FULL", statusLabel = "مسدد"
        )
        val adjustments = listOf(
            StockAdjustmentItem("a1", "31/12/2026", "p1", "علبة", "تلف", -1, BigDecimal("15.00"), BigDecimal("15.00")),
            StockAdjustmentItem("a2", "31/12/2026", "p1", "علبة", "جرد", 2, BigDecimal("15.00"), BigDecimal("30.00"))
        )
        val snap = ReportsCalculator.compute(
            transactions = listOf(sale),
            expenses = listOf(expense),
            products = emptyList(),
            customers = emptyList(),
            suppliers = emptyList(),
            stockAdjustments = adjustments
        )
        // grossProfit = 100 - 60 = 40; expenses = 10; damagedLoss = 15; netProfit = 15
        assertEquals(0, BigDecimal("40.00").compareTo(snap.grossProfit))
        assertEquals(0, BigDecimal("15.00").compareTo(snap.damagedLossTotal))
        assertEquals(0, BigDecimal("15.00").compareTo(snap.netProfit))
    }
}
