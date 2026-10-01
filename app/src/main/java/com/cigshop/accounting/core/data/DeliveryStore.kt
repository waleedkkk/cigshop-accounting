package com.cigshop.accounting.core.data

import androidx.compose.runtime.mutableStateListOf
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import com.cigshop.accounting.core.persistence.StorePersistence
import com.cigshop.accounting.core.sync.SupabaseSyncService
import com.cigshop.accounting.core.auth.CurrentUser
import com.cigshop.accounting.core.model.Role
import com.cigshop.accounting.core.security.PermissionPolicy
import java.util.concurrent.atomic.AtomicInteger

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
    val updatedAt: Long = System.currentTimeMillis()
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
    private val nextId = AtomicInteger(20)
    private const val STORE_KEY = "deliveries"

    val deliveries = mutableStateListOf<DeliveryItem>()

    fun persist() { StorePersistence.save(STORE_KEY, deliveries.toList()) }

    fun loadFromDisk() {
        val saved = StorePersistence.load<List<DeliveryItem>>(STORE_KEY)
        if (saved != null) {
            deliveries.clear()
            deliveries.addAll(saved)
            nextId.set((deliveries.maxOfOrNull { it.id.toIntOrNull() ?: 0 } ?: 0) + 1)
        }
    }

    /** Merge remote records using LWW conflict resolution + zombie prevention */
    fun mergeRemote(remote: List<DeliveryItem>) {
        val localMap = deliveries.associateBy { it.id }.toMutableMap()
        val remoteMap = remote.associateBy { it.id }
        for ((id, remoteItem) in remoteMap) {
            val localItem = localMap[id]
            if (localItem == null || remoteItem.updatedAt >= localItem.updatedAt) {
                localMap[id] = remoteItem
            }
        }
        // Remove local records deleted on remote (zombie prevention)
        // Keep records created in the last 10 minutes that haven't been pushed yet
        val recentThreshold = System.currentTimeMillis() - 600_000L
        localMap.keys.toList().forEach { id ->
            if (id !in remoteMap) {
                val local = localMap[id]
                if (local != null && local.updatedAt < recentThreshold) {
                    localMap.remove(id)
                }
            }
        }
        deliveries.clear()
        deliveries.addAll(localMap.values.sortedByDescending { it.date })
        nextId.set((deliveries.maxOfOrNull { it.id.toIntOrNull() ?: 0 } ?: 0) + 1)
        persist()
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
        val delivery = DeliveryItem(
            id = nextId.getAndIncrement().toString(),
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
            items = items
        )
        deliveries.add(0, delivery)
        persist()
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
            deliveries[idx] = deliveries[idx].copy(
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
                items = items,
                updatedAt = System.currentTimeMillis()
            )
            persist()
            SupabaseSyncService.upsertDelivery(deliveries[idx])
            AuditLogStore.log("تعديل", "توصيل", "$partyName — $address")
        }
    }

    fun remove(id: String) {
        val role = CurrentUser.user?.role?.let { Role.fromString(it) } ?: return
        if (!PermissionPolicy.canDeleteDelivery(role)) return
        val item = deliveries.firstOrNull { it.id == id }
        val removed = deliveries.removeAll { it.id == id }
        if (removed) {
            persist()
            SupabaseSyncService.deleteDelivery(id)
            AuditLogStore.log("حذف", "توصيل", item?.let { "${it.partyName} — ${it.address}" } ?: id)
        }
    }

    /** Clear transactionId from deliveries linked to a deleted transaction. */
    fun clearTransactionRef(txId: String) {
        var changed = false
        deliveries.forEachIndexed { i, d ->
            if (d.safeTransactionId == txId) {
                deliveries[i] = d.copy(transactionId = null)
                changed = true
            }
        }
        if (changed) persist()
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
