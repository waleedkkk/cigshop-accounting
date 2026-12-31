package com.cigshop.accounting.core.data

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshots.Snapshot
import com.cigshop.accounting.core.db.EntityMappers.toDomain
import com.cigshop.accounting.core.db.EntityMappers.toEntity
import com.cigshop.accounting.core.db.LocalDatabaseManager
import com.cigshop.accounting.core.persistence.StorePersistence
import com.cigshop.accounting.core.sync.DeltaMergeHelper
import com.cigshop.accounting.core.sync.SupabaseSyncService
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PaymentRecord(
    val id: String,
    val date: String,
    val partyName: String,
    val amount: BigDecimal,
    val method: String,     // "نقدي", "تحويل", "شيك"
    val notes: String,
    val txId: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null,
    val createdByUid: String = "",
    val createdByName: String = "",
    val shiftId: String? = null,
    val currencyCode: String = "",
    val exchangeRate: BigDecimal = BigDecimal.ONE,
    val originalAmount: BigDecimal? = null
) {
    @Suppress("USELESS_ELVIS")
    val safeCreatedByUid: String get() = createdByUid ?: ""
    @Suppress("USELESS_ELVIS")
    val safeCreatedByName: String get() = createdByName ?: ""
    @Suppress("USELESS_ELVIS")
    val safeCurrencyCode: String get() = currencyCode ?: ""
    @Suppress("USELESS_ELVIS")
    val safeExchangeRate: BigDecimal get() = (exchangeRate ?: BigDecimal.ONE).let { if (it > BigDecimal.ZERO) it else BigDecimal.ONE }
    val isForeignCurrency: Boolean
        get() = safeCurrencyCode.isNotBlank() && originalAmount != null && originalAmount > BigDecimal.ZERO
}

object PaymentStore {
    private const val STORE_KEY = "payments"
    const val TABLE_NAME = "payments"
    private val dateFmt = SimpleDateFormat("dd/MM/yyyy", Locale.US)

    private fun parseDate(dateStr: String): Long =
        try { dateFmt.parse(dateStr)?.time ?: 0L } catch (_: Exception) { 0L }

    fun persist() {
        if (LocalDatabaseManager.isInitialized) {
            val snapshot = payments.toList()
            LocalDatabaseManager.runWriteAsync { db ->
                db.paymentDao().upsertAll(snapshot.map { it.toEntity() })
            }
        } else {
            StorePersistence.save(STORE_KEY, payments.toList())
        }
    }

    private fun persistSingle(record: PaymentRecord) {
        if (LocalDatabaseManager.isInitialized) {
            LocalDatabaseManager.runWriteAsync { db ->
                db.paymentDao().upsert(record.toEntity())
            }
            LocalDatabaseManager.enqueueOutbox(TABLE_NAME, record.id, "UPSERT", record.updatedAt)
        } else {
            StorePersistence.save(STORE_KEY, payments.toList())
        }
    }

    private fun persistSoftDelete(id: String, now: Long) {
        if (LocalDatabaseManager.isInitialized) {
            LocalDatabaseManager.runWriteAsync { db ->
                db.paymentDao().softDelete(id, now, now)
            }
            LocalDatabaseManager.enqueueOutbox(TABLE_NAME, id, "DELETE", now)
        } else {
            StorePersistence.save(STORE_KEY, payments.toList())
        }
    }

    fun loadFromDisk() {
        val loaded = if (LocalDatabaseManager.isInitialized) {
            LocalDatabaseManager.flushBlocking()
            LocalDatabaseManager.db!!.paymentDao().getActiveAll().map { it.toDomain() }
        } else {
            StorePersistence.load<List<PaymentRecord>>(STORE_KEY).orEmpty()
        }
        payments.clear()
        payments.addAll(loaded.sortedByDescending { parseDate(it.date) })
    }

    fun mergeRemote(remote: List<PaymentRecord>) {
        mergeRemoteDelta(remote, isFullPull = true)
    }

    fun mergeRemoteDelta(remote: List<PaymentRecord>, isFullPull: Boolean) {
        val merged = DeltaMergeHelper.merge(
            local = payments.toList(),
            remote = remote,
            isFullPull = isFullPull,
            idOf = { it.id },
            updatedAtOf = { it.updatedAt },
            deletedAtOf = { it.deletedAt }
        )
        payments.clear()
        payments.addAll(merged.activeItems.sortedByDescending { parseDate(it.date) })
        if (LocalDatabaseManager.isInitialized) {
            val upserts = merged.upserted
            val deletes = merged.deletedIds
            val now = System.currentTimeMillis()
            LocalDatabaseManager.runWriteAsync { db ->
                if (upserts.isNotEmpty()) db.paymentDao().upsertAll(upserts.map { it.toEntity() })
                deletes.forEach { id -> db.paymentDao().softDelete(id, now, now) }
            }
        } else {
            StorePersistence.save(STORE_KEY, payments.toList())
        }
    }

    val methods: List<String> get() = com.cigshop.accounting.feature.settings.SettingsStore.customPaymentMethods.ifEmpty { listOf("نقدي", "تحويل", "شيك") }

    val payments = mutableStateListOf<PaymentRecord>()

    fun todayStr(): String {
        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.US)
        return sdf.format(Date())
    }

    fun add(partyName: String, amount: BigDecimal, method: String, notes: String, txId: String? = null, currencyCode: String = "", exchangeRate: BigDecimal = BigDecimal.ONE, originalAmount: BigDecimal? = null): PaymentRecord {
        val p = PaymentRecord(
            id = IdGenerator.newId("pay"),
            date = todayStr(),
            partyName = partyName,
            amount = amount,
            method = method,
            notes = notes,
            txId = txId,
            updatedAt = System.currentTimeMillis(),
            createdByUid = com.cigshop.accounting.core.auth.CurrentUser.actorUid,
            createdByName = com.cigshop.accounting.core.auth.CurrentUser.actorName,
            shiftId = ShiftStore.activeShiftId,
            currencyCode = currencyCode.trim(),
            exchangeRate = if (exchangeRate > BigDecimal.ZERO) exchangeRate else BigDecimal.ONE,
            originalAmount = originalAmount
        )
        payments.add(0, p)
        persistSingle(p)
        SupabaseSyncService.upsertPayment(p)
        return p
    }

    fun remove(id: String) {
        val removed = payments.removeAll { it.id == id }
        if (removed) {
            val now = System.currentTimeMillis()
            persistSoftDelete(id, now)
            SupabaseSyncService.deletePayment(id, now)
        }
    }

    fun removeByTxId(txId: String) {
        val toRemove = payments.filter { it.txId == txId }
        if (toRemove.isNotEmpty()) {
            val now = System.currentTimeMillis()
            payments.removeAll { it.txId == txId }
            toRemove.forEach {
                persistSoftDelete(it.id, now)
                SupabaseSyncService.deletePayment(it.id, now)
            }
        }
    }

    fun forParty(partyName: String): List<PaymentRecord> =
        payments.filter { it.partyName == partyName }

    fun renameMethodInPayments(oldMethod: String, newMethod: String) {
        val now = System.currentTimeMillis()
        val updatedItems = mutableListOf<PaymentRecord>()
        Snapshot.withMutableSnapshot {
            payments.forEachIndexed { i, p ->
                if (p.method == oldMethod) {
                    val updated = p.copy(method = newMethod, updatedAt = now)
                    payments[i] = updated
                    updatedItems.add(updated)
                }
            }
        }
        updatedItems.forEach { updated ->
            persistSingle(updated)
            SupabaseSyncService.upsertPayment(updated)
        }
    }

    fun totalForParty(partyName: String): BigDecimal =
        forParty(partyName).fold(BigDecimal.ZERO) { acc, p -> acc + p.amount }

    fun todayTotal(): BigDecimal {
        val today = todayStr()
        return payments.filter { it.date == today }.fold(BigDecimal.ZERO) { acc, p -> acc + p.amount }
    }
}