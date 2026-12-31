package com.cigshop.accounting.core.data

import androidx.compose.runtime.mutableStateListOf
import com.cigshop.accounting.core.auth.CurrentUser
import com.cigshop.accounting.core.db.EntityMappers.toDomain
import com.cigshop.accounting.core.db.EntityMappers.toEntity
import com.cigshop.accounting.core.db.LocalDatabaseManager
import com.cigshop.accounting.core.persistence.StorePersistence
import com.cigshop.accounting.core.sync.DeltaMergeHelper
import com.cigshop.accounting.core.sync.SupabaseSyncService
import com.cigshop.accounting.ui.components.CustomDateHolder
import com.cigshop.accounting.ui.components.DateFilter
import com.cigshop.accounting.ui.components.isWithinDays
import com.cigshop.accounting.ui.components.matchesDate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object StockAdjustmentStore {
    private const val STORE_KEY = "stock_adjustments"
    const val TABLE_NAME = "stock_adjustments"
    private val dateFmt = SimpleDateFormat("dd/MM/yyyy", Locale.US)

    val reasons = listOf("تلف", "منتهي الصلاحية", "فقدان", "جرد", "أخرى")
    val adjustments = mutableStateListOf<StockAdjustmentItem>()

    private fun parseDate(dateStr: String): Long =
        try { dateFmt.parse(dateStr)?.time ?: 0L } catch (_: Exception) { 0L }

    fun todayStr(): String = dateFmt.format(Date())

    fun persist() {
        if (LocalDatabaseManager.isInitialized) {
            val snapshot = adjustments.toList()
            LocalDatabaseManager.runWriteAsync { db ->
                db.stockAdjustmentDao().upsertAll(snapshot.map { it.toEntity() })
            }
        } else {
            StorePersistence.save(STORE_KEY, adjustments.toList())
        }
    }

    private fun persistSingle(item: StockAdjustmentItem) {
        if (LocalDatabaseManager.isInitialized) {
            LocalDatabaseManager.runWriteAsync { db ->
                db.stockAdjustmentDao().upsert(item.toEntity())
            }
            LocalDatabaseManager.enqueueOutbox(TABLE_NAME, item.id, "UPSERT", item.updatedAt)
        } else {
            StorePersistence.save(STORE_KEY, adjustments.toList())
        }
    }

    private fun persistSoftDelete(id: String, now: Long) {
        if (LocalDatabaseManager.isInitialized) {
            LocalDatabaseManager.runWriteAsync { db ->
                db.stockAdjustmentDao().softDelete(id, now, now)
            }
            LocalDatabaseManager.enqueueOutbox(TABLE_NAME, id, "DELETE", now)
        } else {
            StorePersistence.save(STORE_KEY, adjustments.toList())
        }
    }

    fun loadFromDisk() {
        val loaded = if (LocalDatabaseManager.isInitialized) {
            LocalDatabaseManager.flushBlocking()
            LocalDatabaseManager.db!!.stockAdjustmentDao().getActiveAll().map { it.toDomain() }
        } else {
            StorePersistence.load<List<StockAdjustmentItem>>(STORE_KEY).orEmpty()
        }
        adjustments.clear()
        adjustments.addAll(loaded.sortedByDescending { it.updatedAt })
    }

    fun mergeRemoteDelta(remote: List<StockAdjustmentItem>, isFullPull: Boolean) {
        val merged = DeltaMergeHelper.merge(
            local = adjustments.toList(),
            remote = remote,
            isFullPull = isFullPull,
            idOf = { it.id },
            updatedAtOf = { it.updatedAt },
            deletedAtOf = { it.deletedAt }
        )
        adjustments.clear()
        adjustments.addAll(merged.activeItems.sortedByDescending { it.updatedAt })
        if (LocalDatabaseManager.isInitialized) {
            val upserts = merged.upserted
            val deletes = merged.deletedIds
            val now = System.currentTimeMillis()
            LocalDatabaseManager.runWriteAsync { db ->
                if (upserts.isNotEmpty()) db.stockAdjustmentDao().upsertAll(upserts.map { it.toEntity() })
                deletes.forEach { id -> db.stockAdjustmentDao().softDelete(id, now, now) }
            }
        } else {
            StorePersistence.save(STORE_KEY, adjustments.toList())
        }
    }

    fun recordAdjustment(
        product: ProductItem,
        delta: Int,
        reason: String,
        notes: String = "",
        applyToInventory: Boolean = true
    ): StockAdjustmentItem {
        require(delta != 0) { "كمية التسوية يجب أن لا تساوي صفراً" }
        val unitCost = product.safeCostPrice
        val totalLoss = StocktakeCalculator.calculateLossValue(delta, unitCost, product.mode == "كيلو")
        val now = System.currentTimeMillis()
        val item = StockAdjustmentItem(
            id = IdGenerator.newId("adj"),
            date = todayStr(),
            productId = product.id,
            productName = product.name,
            reason = reason.ifBlank { "جرد" },
            quantityDelta = delta,
            unitCost = unitCost,
            totalLossValue = totalLoss,
            notes = notes.trim(),
            createdByUid = CurrentUser.actorUid,
            createdByName = CurrentUser.actorName,
            shiftId = ShiftStore.activeShiftId,
            updatedAt = now
        )
        if (applyToInventory) {
            InventoryStore.adjustStock(product.id, delta)
        }
        adjustments.add(0, item)
        persistSingle(item)
        SupabaseSyncService.upsertStockAdjustment(item)
        return item
    }

    fun filteredByDate(filter: DateFilter): List<StockAdjustmentItem> = when (filter) {
        DateFilter.ALL -> adjustments.toList()
        DateFilter.TODAY -> adjustments.filter { it.date == todayStr() }
        DateFilter.WEEK -> adjustments.filter { isWithinDays(it.date, 7) }
        DateFilter.MONTH -> adjustments.filter { isWithinDays(it.date, 30) }
        DateFilter.YEAR -> adjustments.filter { isWithinDays(it.date, 365) }
        DateFilter.CUSTOM -> {
            val target = CustomDateHolder.selectedDate
            if (target.isNotEmpty()) adjustments.filter { matchesDate(it.date, target) } else adjustments.toList()
        }
    }

    fun remove(id: String) {
        val removed = adjustments.removeAll { it.id == id }
        if (removed) {
            val now = System.currentTimeMillis()
            persistSoftDelete(id, now)
            SupabaseSyncService.deleteStockAdjustment(id, now)
        }
    }
}
