package com.cigshop.accounting.data

import com.cigshop.accounting.core.data.ExpItem
import com.cigshop.accounting.core.data.PaymentRecord
import com.cigshop.accounting.core.data.ShiftCalculator
import com.cigshop.accounting.core.data.ShiftItem
import com.cigshop.accounting.core.data.TxItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class ShiftCalculatorTest {

    @Test
    fun `isCashMethod treats blank, arabic cash, and english cash as cash`() {
        assertTrue(ShiftCalculator.isCashMethod(null))
        assertTrue(ShiftCalculator.isCashMethod(""))
        assertTrue(ShiftCalculator.isCashMethod("نقدي"))
        assertTrue(ShiftCalculator.isCashMethod("cash"))
        assertTrue(ShiftCalculator.isCashMethod("CASH"))
        assertFalse(ShiftCalculator.isCashMethod("تحويل"))
        assertFalse(ShiftCalculator.isCashMethod("شيك"))
        assertFalse(ShiftCalculator.isCashMethod("بطاقة"))
    }

    @Test
    fun `compute calculates expectedCash without double-counting same-shift payments`() {
        val shift = ShiftItem(
            id = "shift-1",
            cashierName = "أحمد",
            openingCash = BigDecimal("100.00")
        )

        val txs = listOf(
            // Cash sale: +50 cash
            TxItem(
                id = "t1", date = "31/12/2026", party = "زبون أ", type = "بيع",
                subtotal = BigDecimal("50.00"), total = BigDecimal("50.00"),
                paid = BigDecimal("50.00"), due = BigDecimal.ZERO,
                status = "FULL", statusLabel = "مسدد", paymentMethod = "نقدي",
                shiftId = "shift-1"
            ),
            // Non-cash sale: does NOT add to drawer cash
            TxItem(
                id = "t2", date = "31/12/2026", party = "زبون أ", type = "بيع",
                subtotal = BigDecimal("80.00"), total = BigDecimal("80.00"),
                paid = BigDecimal("80.00"), due = BigDecimal.ZERO,
                status = "FULL", statusLabel = "مسدد", paymentMethod = "تحويل",
                shiftId = "shift-1"
            ),
            // Credit sale originally paid 30, then 20 collected in SAME shift (so tx.paid == 50, tx.due == 50)
            TxItem(
                id = "t3", date = "31/12/2026", party = "زبون أ", type = "بيع",
                subtotal = BigDecimal("100.00"), total = BigDecimal("100.00"),
                paid = BigDecimal("50.00"), due = BigDecimal("50.00"),
                status = "PARTIAL", statusLabel = "جزئي", paymentMethod = "نقدي",
                shiftId = "shift-1"
            ),
            // Customer cash return: -10 cash
            TxItem(
                id = "t4", date = "31/12/2026", party = "زبون أ", type = "مرتجع",
                subtotal = BigDecimal("10.00"), total = BigDecimal("10.00"),
                paid = BigDecimal("10.00"), due = BigDecimal.ZERO,
                status = "FULL", statusLabel = "مسدد", paymentMethod = "نقدي",
                shiftId = "shift-1"
            ),
            // Supplier cash return: +12 cash
            TxItem(
                id = "t5", date = "31/12/2026", party = "مورد أ", type = "مرتجع",
                subtotal = BigDecimal("12.00"), total = BigDecimal("12.00"),
                paid = BigDecimal("12.00"), due = BigDecimal.ZERO,
                status = "FULL", statusLabel = "مسدد", paymentMethod = "نقدي",
                shiftId = "shift-1"
            ),
            // Cash purchase: -40 cash
            TxItem(
                id = "t6", date = "31/12/2026", party = "مورد أ", type = "شراء",
                subtotal = BigDecimal("40.00"), total = BigDecimal("40.00"),
                paid = BigDecimal("40.00"), due = BigDecimal.ZERO,
                status = "FULL", statusLabel = "مسدد", paymentMethod = "نقدي",
                shiftId = "shift-1"
            ),
            // Ignored: soft-deleted and different shift
            TxItem(
                id = "t-del", date = "31/12/2026", party = "زبون أ", type = "بيع",
                subtotal = BigDecimal("999.00"), total = BigDecimal("999.00"),
                paid = BigDecimal("999.00"), due = BigDecimal.ZERO,
                status = "FULL", statusLabel = "مسدد", paymentMethod = "نقدي",
                deletedAt = 1000L, shiftId = "shift-1"
            ),
            TxItem(
                id = "t-other", date = "31/12/2026", party = "زبون أ", type = "بيع",
                subtotal = BigDecimal("500.00"), total = BigDecimal("500.00"),
                paid = BigDecimal("500.00"), due = BigDecimal.ZERO,
                status = "FULL", statusLabel = "مسدد", paymentMethod = "نقدي",
                shiftId = "shift-2"
            )
        )

        val payments = listOf(
            // Same-shift collection on t3: must NOT be double-counted with t3.paid
            PaymentRecord("p1", "31/12/2026", "زبون أ", BigDecimal("20.00"), "نقدي", "", txId = "t3", shiftId = "shift-1"),
            // Standalone cash customer collection: +15 cash
            PaymentRecord("p2", "31/12/2026", "زبون أ", BigDecimal("15.00"), "نقدي", "", txId = null, shiftId = "shift-1"),
            // Standalone non-cash customer collection: does NOT add to drawer cash
            PaymentRecord("p3", "31/12/2026", "زبون أ", BigDecimal("40.00"), "شيك", "", txId = null, shiftId = "shift-1"),
            // Cash supplier payment: -25 cash
            PaymentRecord("p4", "31/12/2026", "مورد أ", BigDecimal("25.00"), "نقدي", "", txId = null, shiftId = "shift-1")
        )

        val expenses = listOf(
            // Cash expense partially paid: -10 cash
            ExpItem(
                "e1", "31/12/2026", "كهرباء", "",
                BigDecimal("15.00"), BigDecimal("10.00"), BigDecimal("5.00"),
                "PARTIAL", "جزئي", paymentMethod = "نقدي", shiftId = "shift-1"
            ),
            // Non-cash expense: counted in totalExpenses only
            ExpItem(
                "e2", "31/12/2026", "إنترنت", "",
                BigDecimal("20.00"), BigDecimal("20.00"), BigDecimal.ZERO,
                "FULL", "مسدد", paymentMethod = "تحويل", shiftId = "shift-1"
            )
        )

        val summary = ShiftCalculator.compute(
            shift = shift,
            transactions = txs,
            expenses = expenses,
            payments = payments,
            customerNames = setOf("زبون أ"),
            supplierNames = setOf("مورد أ")
        )

        assertEquals(6, summary.txCount)
        assertEquals(0, BigDecimal("230.00").compareTo(summary.totalSales))
        assertEquals(0, BigDecimal("80.00").compareTo(summary.cashSales))
        assertEquals(0, BigDecimal("80.00").compareTo(summary.nonCashSales))
        assertEquals(0, BigDecimal("50.00").compareTo(summary.creditSales))
        assertEquals(0, BigDecimal("35.00").compareTo(summary.cashCollections))
        assertEquals(0, BigDecimal("40.00").compareTo(summary.nonCashCollections))
        assertEquals(0, BigDecimal("10.00").compareTo(summary.cashCustomerReturns))
        assertEquals(0, BigDecimal("12.00").compareTo(summary.cashSupplierReturns))
        assertEquals(0, BigDecimal("22.00").compareTo(summary.totalReturns))
        assertEquals(0, BigDecimal("65.00").compareTo(summary.cashPurchases))
        assertEquals(0, BigDecimal("10.00").compareTo(summary.cashExpenses))
        assertEquals(0, BigDecimal("35.00").compareTo(summary.totalExpenses))
        // 100 + 80 + 35 + 12 - 10 - 40 - 25 - 10 = 142
        assertEquals(0, BigDecimal("142.00").compareTo(summary.expectedCash))
    }
}
