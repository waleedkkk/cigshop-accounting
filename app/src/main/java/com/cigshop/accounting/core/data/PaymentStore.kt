package com.cigshop.accounting.core.data

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshots.Snapshot
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.cigshop.accounting.core.persistence.StorePersistence
import com.cigshop.accounting.core.sync.SupabaseSyncService
import java.util.concurrent.atomic.AtomicInteger

data class PaymentRecord(
    val id: String,
    val date: String,
    val partyName: String,
    val amount: BigDecimal,
    val method: String,     // "نقدي", "تحويل", "شيك"
    val notes: String,
    val txId: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

object PaymentStore {
    private val nextId = AtomicInteger(1)
    private const val STORE_KEY = "payments"
    private val dateFmt = SimpleDateFormat("dd/MM/yyyy", Locale.US)

    private fun parseDate(dateStr: String): Long =
        try { dateFmt.parse(dateStr)?.time ?: 0L } catch (_: Exception) { 0L }

    fun persist() { StorePersistence.save(STORE_KEY, payments.toList()) }

    fun loadFromDisk() {
        val saved = StorePersistence.load<List<PaymentRecord>>(STORE_KEY)
        if (saved != null) {
            payments.clear()
            payments.addAll(saved)
            nextId.set((payments.mapNotNull { it.id.removePrefix("pay-").toIntOrNull() }.maxOrNull() ?: 0) + 1)
        }
    }

    /** Merge remote records using updatedAt timestamps to resolve conflicts */
    fun mergeRemote(remote: List<PaymentRecord>) {
        val localMap = payments.associateBy { it.id }.toMutableMap()
        val remoteIds = remote.map { it.id }.toSet()
        for (item in remote) {
            val local = localMap[item.id]
            if (local == null || item.updatedAt >= local.updatedAt) {
                localMap[item.id] = item
            }
        }
        // Remove local records deleted on remote (zombie prevention)
        val recentThreshold = System.currentTimeMillis() - 600_000L
        localMap.keys.toList().forEach { id ->
            if (id !in remoteIds) {
                val local = localMap[id]
                if (local != null && local.updatedAt < recentThreshold) {
                    localMap.remove(id)
                }
            }
        }
        payments.clear()
        payments.addAll(localMap.values.sortedByDescending { parseDate(it.date) })
        nextId.set((payments.mapNotNull { it.id.removePrefix("pay-").toIntOrNull() }.maxOrNull() ?: 0) + 1)
        persist()
    }

    val methods: List<String> get() = com.cigshop.accounting.feature.settings.SettingsStore.customPaymentMethods.ifEmpty { listOf("نقدي", "تحويل", "شيك") }

    val payments = mutableStateListOf<PaymentRecord>()

    fun todayStr(): String {
        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.US)
        return sdf.format(Date())
    }

    fun add(partyName: String, amount: BigDecimal, method: String, notes: String, txId: String? = null): PaymentRecord {
        val p = PaymentRecord("pay-${nextId.getAndIncrement()}", todayStr(), partyName, amount, method, notes, txId)
        payments.add(0, p)
        persist()
        SupabaseSyncService.upsertPayment(p)
        return p
    }

    fun remove(id: String) { val removed = payments.removeAll { it.id == id }; if (removed) { persist(); SupabaseSyncService.deletePayment(id) } }

    fun removeByTxId(txId: String) {
        val toRemove = payments.filter { it.txId == txId }
        if (toRemove.isNotEmpty()) {
            payments.removeAll { it.txId == txId }
            persist()
            toRemove.forEach { SupabaseSyncService.deletePayment(it.id) }
        }
    }

    fun forParty(partyName: String): List<PaymentRecord> =
        payments.filter { it.partyName == partyName }

    fun renameMethodInPayments(oldMethod: String, newMethod: String) {
        val now = System.currentTimeMillis()
        var changed = false
        Snapshot.withMutableSnapshot {
            payments.forEachIndexed { i, p ->
                if (p.method == oldMethod) {
                    val updated = p.copy(method = newMethod, updatedAt = now)
                    payments[i] = updated
                    SupabaseSyncService.upsertPayment(updated)
                    changed = true
                }
            }
        }
        if (changed) persist()
    }

    fun totalForParty(partyName: String): BigDecimal =
        forParty(partyName).fold(BigDecimal.ZERO) { acc, p -> acc + p.amount }

    fun todayTotal(): BigDecimal {
        val today = todayStr()
        return payments.filter { it.date == today }.fold(BigDecimal.ZERO) { acc, p -> acc + p.amount }
    }
}