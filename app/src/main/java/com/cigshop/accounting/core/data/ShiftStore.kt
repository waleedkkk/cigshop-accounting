package com.cigshop.accounting.core.data

import androidx.compose.runtime.mutableStateListOf
import com.cigshop.accounting.core.auth.CurrentUser
import com.cigshop.accounting.core.db.EntityMappers.toDomain
import com.cigshop.accounting.core.db.EntityMappers.toEntity
import com.cigshop.accounting.core.db.LocalDatabaseManager
import com.cigshop.accounting.core.persistence.StorePersistence
import com.cigshop.accounting.core.sync.DeltaMergeHelper
import com.cigshop.accounting.core.sync.SupabaseSyncService
import java.math.BigDecimal

object ShiftStore {
    private const val STORE_KEY = "shifts"
    const val TABLE_NAME = "shifts"

    val shifts = mutableStateListOf<ShiftItem>()

    val currentOpenShift: ShiftItem?
        get() = shifts.firstOrNull { it.isOpen }

    val activeShiftId: String?
        get() = currentOpenShift?.id

    fun persist() {
        if (LocalDatabaseManager.isInitialized) {
            val snapshot = shifts.toList()
            LocalDatabaseManager.runWriteAsync { db ->
                db.shiftDao().upsertAll(snapshot.map { it.toEntity() })
            }
        } else {
            StorePersistence.save(STORE_KEY, shifts.toList())
        }
    }

    private fun persistSingle(shift: ShiftItem) {
        if (LocalDatabaseManager.isInitialized) {
            LocalDatabaseManager.runWriteAsync { db ->
                db.shiftDao().upsert(shift.toEntity())
            }
            LocalDatabaseManager.enqueueOutbox(TABLE_NAME, shift.id, "UPSERT", shift.updatedAt)
        } else {
            StorePersistence.save(STORE_KEY, shifts.toList())
        }
    }

    fun loadFromDisk() {
        val loaded = if (LocalDatabaseManager.isInitialized) {
            LocalDatabaseManager.flushBlocking()
            LocalDatabaseManager.db!!.shiftDao().getActiveAll().map { it.toDomain() }
        } else {
            StorePersistence.load<List<ShiftItem>>(STORE_KEY).orEmpty()
        }
        shifts.clear()
        shifts.addAll(loaded.sortedByDescending { it.openedAt })
    }

    fun mergeRemoteDelta(remote: List<ShiftItem>, isFullPull: Boolean) {
        val merged = DeltaMergeHelper.merge(
            local = shifts.toList(),
            remote = remote,
            isFullPull = isFullPull,
            idOf = { it.id },
            updatedAtOf = { it.updatedAt },
            deletedAtOf = { it.deletedAt }
        )
        shifts.clear()
        shifts.addAll(merged.activeItems.sortedByDescending { it.openedAt })
        if (LocalDatabaseManager.isInitialized) {
            val upserts = merged.upserted
            val deletes = merged.deletedIds
            val now = System.currentTimeMillis()
            LocalDatabaseManager.runWriteAsync { db ->
                if (upserts.isNotEmpty()) db.shiftDao().upsertAll(upserts.map { it.toEntity() })
                deletes.forEach { id -> db.shiftDao().softDelete(id, now, now) }
            }
        } else {
            StorePersistence.save(STORE_KEY, shifts.toList())
        }
    }

    fun openShift(openingCash: BigDecimal, notes: String = ""): ShiftItem {
        require(openingCash >= BigDecimal.ZERO) { "الرصيد الافتتاحي لا يمكن أن يكون سالباً" }
        currentOpenShift?.let { return it }
        val now = System.currentTimeMillis()
        val shift = ShiftItem(
            id = IdGenerator.newId("sh"),
            cashierUid = CurrentUser.actorUid,
            cashierName = CurrentUser.actorName,
            openedAt = now,
            openingCash = openingCash,
            expectedCash = openingCash,
            status = "OPEN",
            notes = notes.trim(),
            updatedAt = now
        )
        shifts.add(0, shift)
        persistSingle(shift)
        SupabaseSyncService.upsertShift(shift)
        return shift
    }

    fun computeSummary(shift: ShiftItem): ShiftSummary = ShiftCalculator.compute(
        shift = shift,
        transactions = TransactionStore.transactions.toList(),
        expenses = ExpenseStore.expenses.toList(),
        payments = PaymentStore.payments.toList(),
        customerNames = PartyStore.customers.map { it.name }.toSet(),
        supplierNames = PartyStore.suppliers.map { it.name }.toSet()
    )

    fun closeShift(shiftId: String, closingCash: BigDecimal, notes: String = ""): ShiftItem? {
        require(closingCash >= BigDecimal.ZERO) { "المبلغ المعدود لا يمكن أن يكون سالباً" }
        val idx = shifts.indexOfFirst { it.id == shiftId }
        if (idx < 0) return null
        val shift = shifts[idx]
        if (!shift.isOpen) return shift
        val summary = computeSummary(shift)
        val now = System.currentTimeMillis()
        val diff = closingCash - summary.expectedCash
        val closed = shift.copy(
            closedAt = now,
            expectedCash = summary.expectedCash,
            closingCash = closingCash,
            cashDifference = diff,
            totalSales = summary.totalSales,
            cashSales = summary.cashSales,
            nonCashSales = summary.nonCashSales,
            creditSales = summary.creditSales,
            totalReturns = summary.totalReturns,
            totalExpenses = summary.totalExpenses,
            totalCollections = summary.cashCollections + summary.nonCashCollections,
            txCount = summary.txCount,
            status = "CLOSED",
            notes = notes.trim().ifBlank { shift.notes },
            updatedAt = now
        )
        shifts[idx] = closed
        persistSingle(closed)
        SupabaseSyncService.upsertShift(closed)
        return closed
    }
}
