package com.cigshop.accounting.db

import com.cigshop.accounting.core.data.AuditEntry
import com.cigshop.accounting.core.data.CheckItem
import com.cigshop.accounting.core.data.DeliveryItem
import com.cigshop.accounting.core.data.DeliveryLineItem
import com.cigshop.accounting.core.data.ExpItem
import com.cigshop.accounting.core.data.Party
import com.cigshop.accounting.core.data.PartyKind
import com.cigshop.accounting.core.data.PaymentRecord
import com.cigshop.accounting.core.data.ProductItem
import com.cigshop.accounting.core.data.ShiftItem
import com.cigshop.accounting.core.data.StockAdjustmentItem
import com.cigshop.accounting.core.data.TxItem
import com.cigshop.accounting.core.data.TxLineItem
import com.cigshop.accounting.core.data.TxPaymentEntry
import com.cigshop.accounting.core.db.EntityMappers.toDomain
import com.cigshop.accounting.core.db.EntityMappers.toEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal

class EntityMappersTest {

    @Test
    fun `TxItem round-trips BigDecimal precision, nested lists, attribution, shiftId, and deletedAt`() {
        val original = TxItem(
            id = "tx-uuid-1",
            date = "31/12/2026",
            party = "أحمد",
            type = "بيع",
            subtotal = BigDecimal("123.45"),
            discount = BigDecimal("3.45"),
            tax = BigDecimal("19.20"),
            total = BigDecimal("139.20"),
            paid = BigDecimal("50.00"),
            due = BigDecimal("89.20"),
            status = "PARTIAL",
            statusLabel = "جزئي",
            lineItems = listOf(
                TxLineItem(
                    productId = "p-1",
                    productName = "مارلبورو",
                    quantity = 20,
                    unitPrice = BigDecimal("246.90"),
                    lineTotal = BigDecimal("493.80"),
                    freeQty = 1,
                    offerSaving = BigDecimal("24.69"),
                    costAtSale = BigDecimal("19.50"),
                    soldUnit = "كروز",
                    soldQty = 2,
                    unitMultiplier = 10
                )
            ),
            paymentMethod = "نقدي",
            dueDate = "15/01/2027",
            paymentHistory = listOf(TxPaymentEntry("31/12/2026", BigDecimal("50.00"))),
            updatedAt = 1798735000000L,
            discountType = "percent",
            discountValue = BigDecimal("2.5"),
            taxPercent = BigDecimal("16"),
            deletedAt = 1798736000000L,
            createdByUid = "uid-1",
            createdByName = "خالد",
            shiftId = "shift-1",
            currencyCode = "USD",
            exchangeRate = BigDecimal("3.65"),
            originalTotal = BigDecimal("38.14")
        )
        val restored = original.toEntity().toDomain()
        assertEquals(original.id, restored.id)
        assertEquals(0, original.total.compareTo(restored.total))
        assertEquals(0, original.due.compareTo(restored.due))
        assertEquals(1, restored.safeLineItems.size)
        assertEquals("مارلبورو", restored.safeLineItems[0].productName)
        assertEquals(0, BigDecimal("19.50").compareTo(restored.safeLineItems[0].safeCostAtSale))
        assertEquals("كروز", restored.safeLineItems[0].safeSoldUnit)
        assertEquals(2, restored.safeLineItems[0].soldQty)
        assertEquals(10, restored.safeLineItems[0].safeUnitMultiplier)
        assertEquals(1, restored.safePaymentHistory.size)
        assertEquals(original.deletedAt, restored.deletedAt)
        assertEquals("uid-1", restored.safeCreatedByUid)
        assertEquals("خالد", restored.safeCreatedByName)
        assertEquals("shift-1", restored.shiftId)
        assertEquals("USD", restored.safeCurrencyCode)
        assertEquals(0, BigDecimal("3.65").compareTo(restored.safeExchangeRate))
        assertEquals(0, BigDecimal("38.14").compareTo(restored.originalTotal!!))
    }

    @Test
    fun `ProductItem round-trips extraBarcodes, costPrice, and bulk unit fields`() {
        val original = ProductItem(
            id = "prod-1",
            name = "دخان",
            sku = "1234567890",
            mode = "علبة",
            stock = 42,
            stockUnit = "علبة",
            price = BigDecimal("25.50"),
            priceUnit = "/علبة",
            isLow = false,
            costPrice = BigDecimal("20.25"),
            category = "تبغ",
            updatedAt = 5000L,
            extraBarcodes = listOf("987654", "555666"),
            deletedAt = null,
            packUnitName = "كروز",
            packSize = 10,
            packPrice = BigDecimal("245.00"),
            packBarcode = "11223344"
        )
        val restored = original.toEntity().toDomain()
        assertEquals(listOf("987654", "555666"), restored.extraBarcodes)
        assertEquals(0, BigDecimal("20.25").compareTo(restored.safeCostPrice))
        assertEquals("كروز", restored.safePackUnitName)
        assertEquals(10, restored.safePackSize)
        assertEquals(0, BigDecimal("245.00").compareTo(restored.safePackPrice))
        assertEquals("11223344", restored.safePackBarcode)
        assertNull(restored.deletedAt)
    }

    @Test
    fun `ExpItem, Party, PaymentRecord, DeliveryItem, AuditEntry, and ShiftItem round-trip cleanly`() {
        val exp = ExpItem(
            "e1", "31/12/2026", "كهرباء", "فاتورة",
            BigDecimal("100.00"), BigDecimal("40.00"), BigDecimal("60.00"),
            "PARTIAL", "جزئي", updatedAt = 10L,
            createdByUid = "uid-2", createdByName = "سعيد", shiftId = "shift-2",
            currencyCode = "EUR", exchangeRate = BigDecimal("4.00"), originalAmount = BigDecimal("25.00")
        )
        val restoredExp = exp.toEntity().toDomain()
        assertEquals(0, exp.due.compareTo(restoredExp.due))
        assertEquals("uid-2", restoredExp.safeCreatedByUid)
        assertEquals("سعيد", restoredExp.safeCreatedByName)
        assertEquals("shift-2", restoredExp.shiftId)
        assertEquals("EUR", restoredExp.safeCurrencyCode)
        assertEquals(0, BigDecimal("4.00").compareTo(restoredExp.safeExchangeRate))
        assertEquals(0, BigDecimal("25.00").compareTo(restoredExp.originalAmount!!))

        val party = Party("c-1", "محمد", "0591234567", "رام الله", PartyKind.CUSTOMER, BigDecimal("500.00"), 20L, 30L)
        val restoredParty = party.toEntity().toDomain()
        assertEquals(PartyKind.CUSTOMER, restoredParty.type)
        assertEquals(30L, restoredParty.deletedAt)

        val payment = PaymentRecord(
            "pay-1", "31/12/2026", "محمد", BigDecimal("75.50"), "شيك", "شيك رقم 12", "tx-1", 40L,
            createdByUid = "uid-3", createdByName = "وليد", shiftId = "shift-3",
            currencyCode = "JOD", exchangeRate = BigDecimal("5.15"), originalAmount = BigDecimal("14.66")
        )
        val restoredPay = payment.toEntity().toDomain()
        assertEquals("tx-1", restoredPay.txId)
        assertEquals("uid-3", restoredPay.safeCreatedByUid)
        assertEquals("وليد", restoredPay.safeCreatedByName)
        assertEquals("shift-3", restoredPay.shiftId)
        assertEquals("JOD", restoredPay.safeCurrencyCode)
        assertEquals(0, BigDecimal("5.15").compareTo(restoredPay.safeExchangeRate))
        assertEquals(0, BigDecimal("14.66").compareTo(restoredPay.originalAmount!!))

        val delivery = DeliveryItem(
            id = "d-1", date = "31/12/2026", partyId = "c-1", partyName = "محمد",
            partyPhone = "059", address = "نابلس", driverName = "خالد",
            deliveryCost = BigDecimal("15.00"), status = "معلق", notes = "",
            transactionId = "tx-1",
            items = listOf(DeliveryLineItem("dl-1", "d-1", "p-1", "منتج", 3, "علبة")),
            updatedAt = 50L
        )
        assertEquals(1, delivery.toEntity().toDomain().items.size)

        val audit = AuditEntry("a-1", "31/12/2026 12:00:00", "وليد", "سوبر أدمن", "إضافة", "منتج", "تفاصيل", 60L)
        assertEquals("إضافة", audit.toEntity().toDomain().action)
        assertEquals(60L, audit.toEntity().toDomain().updatedAt)

        val shift = ShiftItem(
            id = "shift-9",
            cashierUid = "uid-9",
            cashierName = "كاشير 1",
            openedAt = 1000L,
            closedAt = 2000L,
            openingCash = BigDecimal("150.00"),
            expectedCash = BigDecimal("420.50"),
            closingCash = BigDecimal("415.00"),
            cashDifference = BigDecimal("-5.50"),
            totalSales = BigDecimal("300.00"),
            cashSales = BigDecimal("250.00"),
            nonCashSales = BigDecimal("50.00"),
            creditSales = BigDecimal("40.00"),
            totalReturns = BigDecimal("10.00"),
            totalExpenses = BigDecimal("20.00"),
            totalCollections = BigDecimal("50.50"),
            txCount = 7,
            status = "CLOSED",
            notes = "فرق بسيط",
            updatedAt = 2500L,
            deletedAt = null
        )
        val restoredShift = shift.toEntity().toDomain()
        assertEquals(shift.id, restoredShift.id)
        assertEquals("كاشير 1", restoredShift.cashierName)
        assertEquals(0, BigDecimal("420.50").compareTo(restoredShift.expectedCash))
        assertEquals(0, BigDecimal("-5.50").compareTo(restoredShift.cashDifference!!))
        assertEquals("CLOSED", restoredShift.status)
        assertEquals(7, restoredShift.txCount)
        assertEquals("فرق بسيط", restoredShift.notes)
    }

    @Test
    fun `CheckItem and StockAdjustmentItem round-trip all fields cleanly`() {
        val check = CheckItem(
            id = "chk-1",
            direction = "INCOMING",
            checkNumber = "884422",
            bankName = "بنك فلسطين",
            partyName = "خالد",
            amount = BigDecimal("365.00"),
            currencyCode = "USD",
            exchangeRate = BigDecimal("3.65"),
            originalAmount = BigDecimal("100.00"),
            issueDate = "31/12/2026",
            dueDate = "30/01/2027",
            status = "PENDING",
            txId = "tx-9",
            paymentId = "tx:tx-9",
            notes = "دفعة أولى",
            createdByUid = "uid-1",
            createdByName = "وليد",
            shiftId = "shift-1",
            updatedAt = 7777L,
            deletedAt = null
        )
        val restoredCheck = check.toEntity().toDomain()
        assertEquals(check.id, restoredCheck.id)
        assertEquals("INCOMING", restoredCheck.direction)
        assertEquals("884422", restoredCheck.checkNumber)
        assertEquals("بنك فلسطين", restoredCheck.bankName)
        assertEquals(0, BigDecimal("365.00").compareTo(restoredCheck.amount))
        assertEquals("USD", restoredCheck.safeCurrencyCode)
        assertEquals(0, BigDecimal("3.65").compareTo(restoredCheck.safeExchangeRate))
        assertEquals(0, BigDecimal("100.00").compareTo(restoredCheck.originalAmount!!))
        assertEquals("tx:tx-9", restoredCheck.paymentId)
        assertEquals("shift-1", restoredCheck.shiftId)

        val adj = StockAdjustmentItem(
            id = "adj-1",
            date = "31/12/2026",
            productId = "p-1",
            productName = "مارلبورو",
            reason = "تلف",
            quantityDelta = -4,
            unitCost = BigDecimal("18.50"),
            totalLossValue = BigDecimal("74.00"),
            notes = "رطوبة",
            createdByUid = "uid-2",
            createdByName = "سعيد",
            shiftId = "shift-2",
            updatedAt = 8888L,
            deletedAt = null
        )
        val restoredAdj = adj.toEntity().toDomain()
        assertEquals(adj.id, restoredAdj.id)
        assertEquals("تلف", restoredAdj.reason)
        assertEquals(-4, restoredAdj.quantityDelta)
        assertEquals(0, BigDecimal("18.50").compareTo(restoredAdj.safeUnitCost))
        assertEquals(0, BigDecimal("74.00").compareTo(restoredAdj.safeTotalLossValue))
        assertEquals("رطوبة", restoredAdj.notes)
        assertEquals("shift-2", restoredAdj.shiftId)
    }
}
