package com.cigshop.accounting.db

import com.cigshop.accounting.core.data.AuditEntry
import com.cigshop.accounting.core.data.DeliveryItem
import com.cigshop.accounting.core.data.DeliveryLineItem
import com.cigshop.accounting.core.data.ExpItem
import com.cigshop.accounting.core.data.Party
import com.cigshop.accounting.core.data.PartyKind
import com.cigshop.accounting.core.data.PaymentRecord
import com.cigshop.accounting.core.data.ProductItem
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
    fun `TxItem round-trips BigDecimal precision, nested lists, and deletedAt`() {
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
                    quantity = 5,
                    unitPrice = BigDecimal("24.69"),
                    lineTotal = BigDecimal("123.45"),
                    freeQty = 1,
                    offerSaving = BigDecimal("24.69"),
                    costAtSale = BigDecimal("19.50")
                )
            ),
            paymentMethod = "نقدي",
            dueDate = "15/01/2027",
            paymentHistory = listOf(TxPaymentEntry("31/12/2026", BigDecimal("50.00"))),
            updatedAt = 1798735000000L,
            discountType = "percent",
            discountValue = BigDecimal("2.5"),
            taxPercent = BigDecimal("16"),
            deletedAt = 1798736000000L
        )
        val restored = original.toEntity().toDomain()
        assertEquals(original.id, restored.id)
        assertEquals(0, original.total.compareTo(restored.total))
        assertEquals(0, original.due.compareTo(restored.due))
        assertEquals(1, restored.safeLineItems.size)
        assertEquals("مارلبورو", restored.safeLineItems[0].productName)
        assertEquals(0, BigDecimal("19.50").compareTo(restored.safeLineItems[0].safeCostAtSale))
        assertEquals(1, restored.safePaymentHistory.size)
        assertEquals(original.deletedAt, restored.deletedAt)
    }

    @Test
    fun `ProductItem round-trips extraBarcodes and costPrice`() {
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
            deletedAt = null
        )
        val restored = original.toEntity().toDomain()
        assertEquals(listOf("987654", "555666"), restored.extraBarcodes)
        assertEquals(0, BigDecimal("20.25").compareTo(restored.safeCostPrice))
        assertNull(restored.deletedAt)
    }

    @Test
    fun `ExpItem, Party, PaymentRecord, DeliveryItem, and AuditEntry round-trip cleanly`() {
        val exp = ExpItem("e1", "31/12/2026", "كهرباء", "فاتورة", BigDecimal("100.00"), BigDecimal("40.00"), BigDecimal("60.00"), "PARTIAL", "جزئي", updatedAt = 10L)
        assertEquals(0, exp.due.compareTo(exp.toEntity().toDomain().due))

        val party = Party("c-1", "محمد", "0591234567", "رام الله", PartyKind.CUSTOMER, BigDecimal("500.00"), 20L, 30L)
        val restoredParty = party.toEntity().toDomain()
        assertEquals(PartyKind.CUSTOMER, restoredParty.type)
        assertEquals(30L, restoredParty.deletedAt)

        val payment = PaymentRecord("pay-1", "31/12/2026", "محمد", BigDecimal("75.50"), "شيك", "شيك رقم 12", "tx-1", 40L)
        assertEquals("tx-1", payment.toEntity().toDomain().txId)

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
    }
}
