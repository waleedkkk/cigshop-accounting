package com.cigshop.accounting.sync

import com.cigshop.accounting.core.data.IdGenerator
import com.cigshop.accounting.core.data.Party
import com.cigshop.accounting.core.data.PartyKind
import com.cigshop.accounting.core.sync.DeltaMergeHelper
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class SyncEngineTest {

    @Test
    fun `IdGenerator creates unique UUIDs with optional prefix`() {
        val id1 = IdGenerator.newId()
        val id2 = IdGenerator.newId()
        assertTrue(id1.length >= 36)
        assertFalse(id1 == id2)

        val custId = IdGenerator.newId("c")
        assertTrue(custId.startsWith("c-"))
        val payId = IdGenerator.newId("pay")
        assertTrue(payId.startsWith("pay-"))
    }

    @Test
    fun `buildBatchJsonArrays splits 250 items into chunks of 100, 100, and 50`() {
        val items = (1..250).map { """{"id":"$it"}""" }
        val chunks = DeltaMergeHelper.buildBatchJsonArrays(items, chunkSize = 100)
        assertEquals(3, chunks.size)
        assertEquals(100, JsonParser.parseString(chunks[0]).asJsonArray.size())
        assertEquals(100, JsonParser.parseString(chunks[1]).asJsonArray.size())
        assertEquals(50, JsonParser.parseString(chunks[2]).asJsonArray.size())
        assertEquals("1", JsonParser.parseString(chunks[0]).asJsonArray[0].asJsonObject.get("id").asString)
        assertEquals("250", JsonParser.parseString(chunks[2]).asJsonArray[49].asJsonObject.get("id").asString)
    }

    @Test
    fun `delta merge applies newer tombstones, ignores stale tombstones, and protects cash parties`() {
        val local = listOf(
            Party("c0", "زبون نقدي", "", "", PartyKind.CUSTOMER, BigDecimal.ZERO, updatedAt = 100L),
            Party("c-1", "علي", "", "", PartyKind.CUSTOMER, BigDecimal.ZERO, updatedAt = 200L),
            Party("c-2", "سامي محدث محلياً", "", "", PartyKind.CUSTOMER, BigDecimal.ZERO, updatedAt = 500L)
        )
        val remote = listOf(
            // Attempted tombstone on protected cash customer — must be ignored
            Party("c0", "زبون نقدي", "", "", PartyKind.CUSTOMER, BigDecimal.ZERO, updatedAt = 999L, deletedAt = 999L),
            // Newer tombstone on c-1 — must delete locally
            Party("c-1", "علي", "", "", PartyKind.CUSTOMER, BigDecimal.ZERO, updatedAt = 300L, deletedAt = 300L),
            // Older tombstone on c-2 — must NOT override newer local edit (500 > 400)
            Party("c-2", "سامي", "", "", PartyKind.CUSTOMER, BigDecimal.ZERO, updatedAt = 400L, deletedAt = 400L),
            // New remote item
            Party("c-3", "خالد", "", "", PartyKind.CUSTOMER, BigDecimal.ZERO, updatedAt = 600L)
        )

        val result = DeltaMergeHelper.merge(
            local = local,
            remote = remote,
            isFullPull = false,
            protectedIds = setOf("c0", "s0"),
            idOf = { it.id },
            updatedAtOf = { it.updatedAt },
            deletedAtOf = { it.deletedAt }
        )

        val ids = result.activeItems.map { it.id }.toSet()
        assertEquals(setOf("c0", "c-2", "c-3"), ids)
        assertEquals(listOf("c-1"), result.deletedIds)
        assertEquals(listOf("c-3"), result.upserted.map { it.id })
    }
}
