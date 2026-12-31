package com.cigshop.accounting.core.data

import androidx.compose.runtime.mutableStateListOf
import com.cigshop.accounting.core.auth.CurrentUser
import com.cigshop.accounting.core.db.EntityMappers.toDomain
import com.cigshop.accounting.core.db.EntityMappers.toEntity
import com.cigshop.accounting.core.db.LocalDatabaseManager
import com.cigshop.accounting.core.model.Role
import com.cigshop.accounting.core.persistence.StorePersistence
import com.cigshop.accounting.core.security.PermissionPolicy
import com.cigshop.accounting.core.sync.DeltaMergeHelper
import com.cigshop.accounting.core.sync.SupabaseSyncService
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class DeliveryLineItem(
    val id: String,
    val deliveryId: String,
    val productId: String,
    val productName: String,
    val quantity: Int,
    val unit: String
)

data class DeliveryItem(
    val id: String,
    val date: String,
    val partyId: String,
    val partyName: String,
    val partyPhone: String,
    val address: String,
    val driverName: String,
    val deliveryCost: BigDecimal,
    val status: String,
    val notes: String,
    val transactionId: String? = null,
    val items: List<DeliveryLineItem> = emptyList(),
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null
) {
    val safeTransactionId: String get() = transactionId ?: ""
    val safeItems: List<DeliveryLineItem> get() = items

    val isOverdue: Boolean
        get() {
            if (status != "معلق") return false
            return try {
                val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.US)
                val parsed = sdf.parse(date) ?: return false
                val today = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }
                parsed.before(today.time)
            } catch (_: Exception) { false }
        }
}

object DeliveryStore {
    private const val STORE_KEY = "deliveries"
    const val TABLE_NAME = "deliveries"

    val deliveries = mutableStateListOf<DeliveryItem>()

    fun persist() {
        if (LocalDatabaseManager.isInitialized) {
            val snapshot = deliveries.toList()
            LocalDatabaseManager.runWriteAsync { db ->
                db.deliveryDao().upsertAll(snapshot.map { it.toEntity() })
            }
        } else {
            StorePersistence.save(STORE_KEY, deliveries.toList())
        }
    }

    private fun persistSingle(delivery: DeliveryItem) {
        if (LocalDatabaseManager.isInitialized) {
            LocalDatabaseManager.runWriteAsync { db ->
                db.deliveryDao().upsert(delivery.toEntity())
            }
            LocalDatabaseManager.enqueueOutbox(TABLE_NAME, delivery.id, "UPSERT", delivery.updatedAt)
        } else {
            StorePersistence.save(STORE_KEY, deliveries.toList())
        }
    }

    private fun persistSoftDelete(id: String, now: Long) {
        if (LocalDatabaseManager.isInitialized) {
            LocalDatabaseManager.runWriteAsync { db ->
                db.deliveryDao().softDelete(id, now, now)
            }
            LocalDatabaseManager.enqueueOutbox(TABLE_NAME, id, "DELETE", now)
        } else {
            StorePersistence.save(STORE_KEY, deliveries.toList())
        }
    }

    fun loadFromDisk() {
        val loaded = if (LocalDatabaseManager.isInitialized) {
            LocalDatabaseManager.flushBlocking()
            LocalDatabaseManager.db!!.deliveryDao().getActiveAll().map { it.toDomain() }
        } else {
            StorePersistence.load<List<DeliveryItem>>(STORE_KEY).orEmpty()
        }
        deliveries.clear()
        deliveries.addAll(loaded.sortedByDescending { it.date })
    }

    fun mergeRemote(remote: List<DeliveryItem>) {
        mergeRemoteDelta(remote, isFullPull = true)
    }

    fun mergeRemoteDelta(remote: List<DeliveryItem>, isFullPull: Boolean) {
        val merged = DeltaMergeHelper.merge(
            local = deliveries.toList(),
            remote = remote,
            isFullPull = isFullPull,
            idOf = { it.id },
            updatedAtOf = { it.updatedAt },
            deletedAtOf = { it.deletedAt }
        )
        deliveries.clear()
        deliveries.addAll(merged.activeItems.sortedByDescending { it.date })
        if (LocalDatabaseManager.isInitialized) {
            val upserts = merged.upserted
            val deletes = merged.deletedIds
            val now = System.currentTimeMillis()
            LocalDatabaseManager.runWriteAsync { db ->
                if (upserts.isNotEmpty()) db.deliveryDao().upsertAll(upserts.map { it.toEntity() })
                deletes.forEach { id -> db.deliveryDao().softDelete(id, now, now) }
            }
        } else {
            StorePersistence.save(STORE_KEY, deliveries.toList())
        }
    }

    fun todayStr(): String {
        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.US)
        return sdf.format(Date())
    }

    fun add(
        date: String,
        partyId: String,
        partyName: String,
        partyPhone: String,
        address: String,
        driverName: String,
        deliveryCost: BigDecimal,
        status: String,
        notes: String,
        transactionId: String? = null,
        items: List<DeliveryLineItem> = emptyList()
    ): DeliveryItem? {
        val role = CurrentUser.user?.role?.let { Role.fromString(it) } ?: return null
        if (!PermissionPolicy.canManageDeliveries(role)) return null
        val newId = IdGenerator.newId()
        val normalizedItems = items.map { li ->
            li.copy(
                id = if (li.id.isBlank() || li.id.length < 8) IdGenerator.newId("dl") else li.id,
                deliveryId = newId
            )
        }
        val delivery = DeliveryItem(
            id = newId,
            date = date,
            partyId = partyId,
            partyName = partyName,
            partyPhone = partyPhone,
            address = address,
            driverName = driverName,
            deliveryCost = deliveryCost,
            status = status,
            notes = notes,
            transactionId = transactionId,
            items = normalizedItems,
            updatedAt = System.currentTimeMillis()
        )
        deliveries.add(0, delivery)
        persistSingle(delivery)
        SupabaseSyncService.upsertDelivery(delivery)
        AuditLogStore.log("إضافة", "توصيل", "$partyName — $address")
        return delivery
    }

    fun update(
        id: String,
        date: String,
        partyId: String,
        partyName: String,
        partyPhone: String,
        address: String,
        driverName: String,
        deliveryCost: BigDecimal,
        status: String,
        notes: String,
        transactionId: String? = null,
        items: List<DeliveryLineItem> = emptyList()
    ) {
        val role = CurrentUser.user?.role?.let { Role.fromString(it) } ?: return
        if (!PermissionPolicy.canManageDeliveries(role)) return
        val idx = deliveries.indexOfFirst { it.id == id }
        if (idx >= 0) {
            val updated = deliveries[idx].copy(
                date = date,
                partyId = partyId,
                partyName = partyName,
                partyPhone = partyPhone,
                address = address,
                driverName = driverName,
                deliveryCost = deliveryCost,
                status = status,
                notes = notes,
                transactionId = transactionId,
                items = items.map { li ->
                    li.copy(
                        id = if (li.id.isBlank()) IdGenerator.newId("dl") else li.id,
                        deliveryId = id
                    )
                },
                updatedAt = System.currentTimeMillis()
            )
            deliveries[idx] = updated
            persistSingle(updated)
            SupabaseSyncService.upsertDelivery(updated)
            AuditLogStore.log("تعديل", "توصيل", "$partyName — $address")
        }
    }

    fun remove(id: String) {
        val role = CurrentUser.user?.role?.let { Role.fromString(it) } ?: return
        if (!PermissionPolicy.canDeleteDelivery(role)) return
        val item = deliveries.firstOrNull { it.id == id }
        val removed = deliveries.removeAll { it.id == id }
        if (removed) {
            val now = System.currentTimeMillis()
            persistSoftDelete(id, now)
            SupabaseSyncService.deleteDelivery(id, now, item?.safeItems.orEmpty())
            AuditLogStore.log("حذف", "توصيل", item?.let { "${it.partyName} — ${it.address}" } ?: id)
        }
    }

    /** Clear transactionId from deliveries linked to a deleted transaction. */
    fun clearTransactionRef(txId: String) {
        val now = System.currentTimeMillis()
        val updatedItems = mutableListOf<DeliveryItem>()
        deliveries.forEachIndexed { i, d ->
            if (d.safeTransactionId == txId) {
                val updated = d.copy(transactionId = null, updatedAt = now)
                deliveries[i] = updated
                updatedItems.add(updated)
            }
        }
        updatedItems.forEach {
            persistSingle(it)
            SupabaseSyncService.upsertDelivery(it)
        }
    }

    fun pendingCount(): Int = deliveries.count { it.status == "معلق" }

    fun overdueCount(): Int = deliveries.count { it.isOverdue }

    fun pendingToday(): List<DeliveryItem> {
        val today = todayStr()
        return deliveries.filter { it.status == "معلق" && it.date == today }
    }

    fun pendingTomorrow(): List<DeliveryItem> {
        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.US)
        val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
        val tomorrow = sdf.format(cal.time)
        return deliveries.filter { it.status == "معلق" && it.date == tomorrow }
    }

    fun overdueDeliveries(): List<DeliveryItem> = deliveries.filter { it.isOverdue }
}
