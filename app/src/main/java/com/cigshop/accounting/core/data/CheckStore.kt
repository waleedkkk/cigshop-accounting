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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CheckStore {
    private const val STORE_KEY = "checks"
    const val TABLE_NAME = "checks"
    private val dateFmt = SimpleDateFormat("dd/MM/yyyy", Locale.US)

    val checks = mutableStateListOf<CheckItem>()

    val regionalBanks = listOf("بنك فلسطين", "البنك العربي", "بنك القاهرة عمان", "البنك الإسلامي الفلسطيني", "البنك الإسلامي العربي")

    private fun parseDate(dateStr: String): Long =
        try { dateFmt.parse(dateStr)?.time ?: 0L } catch (_: Exception) { 0L }

    fun todayStr(): String = dateFmt.format(Date())

    fun persist() {
        if (LocalDatabaseManager.isInitialized) {
            val snapshot = checks.toList()
            LocalDatabaseManager.runWriteAsync { db ->
                db.checkDao().upsertAll(snapshot.map { it.toEntity() })
            }
        } else {
            StorePersistence.save(STORE_KEY, checks.toList())
        }
    }

    private fun persistSingle(item: CheckItem) {
        if (LocalDatabaseManager.isInitialized) {
            LocalDatabaseManager.runWriteAsync { db ->
                db.checkDao().upsert(item.toEntity())
            }
            LocalDatabaseManager.enqueueOutbox(TABLE_NAME, item.id, "UPSERT", item.updatedAt)
        } else {
            StorePersistence.save(STORE_KEY, checks.toList())
        }
    }

    private fun persistSoftDelete(id: String, now: Long) {
        if (LocalDatabaseManager.isInitialized) {
            LocalDatabaseManager.runWriteAsync { db ->
                db.checkDao().softDelete(id, now, now)
            }
            LocalDatabaseManager.enqueueOutbox(TABLE_NAME, id, "DELETE", now)
        } else {
            StorePersistence.save(STORE_KEY, checks.toList())
        }
    }

    fun loadFromDisk() {
        val loaded = if (LocalDatabaseManager.isInitialized) {
            LocalDatabaseManager.flushBlocking()
            LocalDatabaseManager.db!!.checkDao().getActiveAll().map { it.toDomain() }
        } else {
            StorePersistence.load<List<CheckItem>>(STORE_KEY).orEmpty()
        }
        checks.clear()
        checks.addAll(loaded.sortedBy { parseDate(it.dueDate) })
    }

    fun mergeRemoteDelta(remote: List<CheckItem>, isFullPull: Boolean) {
        val merged = DeltaMergeHelper.merge(
            local = checks.toList(),
            remote = remote,
            isFullPull = isFullPull,
            idOf = { it.id },
            updatedAtOf = { it.updatedAt },
            deletedAtOf = { it.deletedAt }
        )
        checks.clear()
        checks.addAll(merged.activeItems.sortedBy { parseDate(it.dueDate) })
        if (LocalDatabaseManager.isInitialized) {
            val upserts = merged.upserted
            val deletes = merged.deletedIds
            val now = System.currentTimeMillis()
            LocalDatabaseManager.runWriteAsync { db ->
                if (upserts.isNotEmpty()) db.checkDao().upsertAll(upserts.map { it.toEntity() })
                deletes.forEach { id -> db.checkDao().softDelete(id, now, now) }
            }
        } else {
            StorePersistence.save(STORE_KEY, checks.toList())
        }
    }

    fun add(
        direction: String,
        checkNumber: String,
        bankName: String,
        partyName: String,
        amount: BigDecimal,
        dueDate: String,
        issueDate: String = todayStr(),
        currencyCode: String = "",
        exchangeRate: BigDecimal = BigDecimal.ONE,
        originalAmount: BigDecimal? = null,
        txId: String? = null,
        paymentId: String? = null,
        notes: String = ""
    ): CheckItem {
        require(amount > BigDecimal.ZERO) { "مبلغ الشيك يجب أن يكون أكبر من صفر" }
        require(dueDate.isNotBlank()) { "تاريخ الاستحقاق مطلوب" }
        val now = System.currentTimeMillis()
        val item = CheckItem(
            id = IdGenerator.newId("chk"),
            direction = if (direction == "OUTGOING") "OUTGOING" else "INCOMING",
            checkNumber = checkNumber.trim(),
            bankName = bankName.trim(),
            partyName = partyName.trim(),
            amount = amount,
            currencyCode = currencyCode.trim(),
            exchangeRate = if (exchangeRate > BigDecimal.ZERO) exchangeRate else BigDecimal.ONE,
            originalAmount = originalAmount,
            issueDate = issueDate.ifBlank { todayStr() },
            dueDate = dueDate.trim(),
            status = "PENDING",
            txId = txId,
            paymentId = paymentId,
            notes = notes.trim(),
            createdByUid = CurrentUser.actorUid,
            createdByName = CurrentUser.actorName,
            shiftId = ShiftStore.activeShiftId,
            updatedAt = now
        )
        checks.add(0, item)
        checks.sortBy { parseDate(it.dueDate) }
        persistSingle(item)
        SupabaseSyncService.upsertCheck(item)
        return item
    }

    fun markCleared(id: String, recordAsPayment: Boolean = true): CheckItem? {
        val idx = checks.indexOfFirst { it.id == id }
        if (idx < 0) return null
        val check = checks[idx]
        if (check.isCleared) return check

        var linkedPaymentId = check.paymentId
        if (recordAsPayment && linkedPaymentId.isNullOrBlank()) {
            val checkNote = "صرف شيك #${check.checkNumber.ifBlank { check.id.takeLast(4) }}" +
                if (check.bankName.isNotBlank()) " — ${check.bankName}" else ""
            if (!check.txId.isNullOrBlank()) {
                TransactionStore.recordPayment(
                    id = check.txId,
                    additionalPayment = check.amount,
                    paymentMethod = "شيك",
                    notes = checkNote,
                    currencyCode = check.safeCurrencyCode,
                    exchangeRate = check.safeExchangeRate,
                    originalAmount = check.originalAmount
                )
                linkedPaymentId = "tx:${check.txId}"
            } else if (check.partyName.isNotBlank()) {
                val targetType = if (check.isIncoming) "بيع" else "شراء"
                val unpaid = TransactionStore.forParty(check.partyName)
                    .filter { it.type == targetType && it.due > BigDecimal.ZERO }
                    .sortedBy { parseDate(it.date) }
                var remaining = check.amount
                for (tx in unpaid) {
                    if (remaining <= BigDecimal.ZERO) break
                    val apply = remaining.min(tx.due)
                    TransactionStore.recordPayment(
                        id = tx.id,
                        additionalPayment = apply,
                        paymentMethod = "شيك",
                        notes = checkNote
                    )
                    remaining -= apply
                }
                if (remaining > BigDecimal.ZERO) {
                    PaymentStore.add(
                        partyName = check.partyName,
                        amount = remaining,
                        method = "شيك",
                        notes = checkNote,
                        txId = null,
                        currencyCode = check.safeCurrencyCode,
                        exchangeRate = check.safeExchangeRate,
                        originalAmount = if (remaining.compareTo(check.amount) == 0) check.originalAmount else null
                    )
                }
                linkedPaymentId = "cleared:${check.id}"
            }
        }

        val updated = check.copy(
            status = "CLEARED",
            paymentId = linkedPaymentId,
            updatedAt = System.currentTimeMillis()
        )
        checks[idx] = updated
        persistSingle(updated)
        SupabaseSyncService.upsertCheck(updated)
        return updated
    }

    fun markBounced(id: String, extraNotes: String = ""): CheckItem? {
        val idx = checks.indexOfFirst { it.id == id }
        if (idx < 0) return null
        val current = checks[idx]
        val newNotes = if (extraNotes.isNotBlank()) {
            listOf(current.notes, extraNotes.trim()).filter { it.isNotBlank() }.joinToString(" | ")
        } else current.notes
        val updated = current.copy(
            status = "BOUNCED",
            notes = newNotes,
            updatedAt = System.currentTimeMillis()
        )
        checks[idx] = updated
        persistSingle(updated)
        SupabaseSyncService.upsertCheck(updated)
        return updated
    }

    fun markPending(id: String): CheckItem? {
        val idx = checks.indexOfFirst { it.id == id }
        if (idx < 0) return null
        val updated = checks[idx].copy(status = "PENDING", updatedAt = System.currentTimeMillis())
        checks[idx] = updated
        persistSingle(updated)
        SupabaseSyncService.upsertCheck(updated)
        return updated
    }

    fun remove(id: String) {
        val removed = checks.removeAll { it.id == id }
        if (removed) {
            val now = System.currentTimeMillis()
            persistSoftDelete(id, now)
            SupabaseSyncService.deleteCheck(id, now)
        }
    }

    fun dueAlerts(reminderDays: Int = 7): List<CheckAlert> =
        CheckCalculator.computeAlerts(checks.toList(), reminderDays)
}
