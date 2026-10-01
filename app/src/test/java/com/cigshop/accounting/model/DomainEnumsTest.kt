package com.cigshop.accounting.model

import com.cigshop.accounting.core.model.*
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class DomainEnumsTest {
    @Test
    fun `role enum has all roles`() {
        assertArrayEquals(
            arrayOf("SUPER_ADMIN", "MANAGER", "ACCOUNTANT", "SELLER", "VIEWER"),
            Role.entries.map { it.name }.toTypedArray()
        )
    }

    @Test
    fun `transaction type has sale and purchase`() {
        assertEquals(2, TransactionType.entries.size)
        assertEquals("SALE", TransactionType.SALE.name)
        assertEquals("PURCHASE", TransactionType.PURCHASE.name)
    }

    @Test
    fun `party type has customer and supplier`() {
        assertEquals(2, PartyType.entries.size)
    }

    @Test
    fun `quantity mode has piece and gram only`() {
        assertArrayEquals(
            arrayOf("PIECE", "GRAM"),
            QuantityMode.entries.map { it.name }.toTypedArray()
        )
    }

    @Test
    fun `payment mode has full, partial, credit`() {
        assertArrayEquals(
            arrayOf("FULL", "PARTIAL", "CREDIT"),
            PaymentMode.entries.map { it.name }.toTypedArray()
        )
    }

    @Test
    fun `record status has active, void, closed`() {
        assertEquals(3, RecordStatus.entries.size)
    }

    @Test
    fun `sync state has local_only, synced, conflict`() {
        assertEquals(3, SyncState.entries.size)
    }
}
