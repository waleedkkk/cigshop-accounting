package com.cigshop.accounting.core.data

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshots.Snapshot
import com.cigshop.accounting.core.auth.CurrentUser
import com.cigshop.accounting.core.db.EntityMappers.toDomain
import com.cigshop.accounting.core.db.EntityMappers.toEntity
import com.cigshop.accounting.core.db.LocalDatabaseManager
import com.cigshop.accounting.core.model.Role
import com.cigshop.accounting.core.persistence.StorePersistence
import com.cigshop.accounting.core.security.PermissionPolicy
import com.cigshop.accounting.core.sync.DeltaMergeHelper
import com.cigshop.accounting.core.sync.SupabaseSyncService
import com.cigshop.accounting.ui.components.CustomDateHolder
import com.cigshop.accounting.ui.components.DateFilter
import com.cigshop.accounting.ui.components.isWithinDays
import com.cigshop.accounting.ui.components.matchesDate
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ExpItem(
    val id: String,
    val date: String,
    val category: String,
    val notes: String,
    val amount: BigDecimal,
    val paid: BigDecimal,
    val due: BigDecimal,
    val status: String,
    val statusLabel: String,
    val dueDate: String? = "",
    val paymentMethod: String? = "",
    val isRecurring: Boolean = false,
    val recurringFrequency: String? = "",
    val lastGenerated: String? = "",
    val isVariableAmount: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null,
    val createdByUid: String = "",
    val createdByName: String = "",
    val shiftId: String? = null,
    val currencyCode: String = "",
    val exchangeRate: BigDecimal = BigDecimal.ONE,
    val originalAmount: BigDecimal? = null
) {
    val safeDueDate: String get() = dueDate ?: ""
    val safePaymentMethod: String get() = paymentMethod ?: ""
    val safeRecurringFrequency: String get() = recurringFrequency ?: ""
    val safeLastGenerated: String get() = lastGenerated ?: ""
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

object ExpenseStore {
    private const val STORE_KEY = "expenses"
    const val TABLE_NAME = "expenses"

    fun persist() {
        if (LocalDatabaseManager.isInitialized) {
            val snapshot = expenses.toList()
            LocalDatabaseManager.runWriteAsync { db ->
                db.expenseDao().upsertAll(snapshot.map { it.toEntity() })
            }
        } else {
            StorePersistence.save(STORE_KEY, expenses.toList())
        }
    }

    private fun persistSingle(exp: ExpItem) {
        if (LocalDatabaseManager.isInitialized) {
            LocalDatabaseManager.runWriteAsync { db ->
                db.expenseDao().upsert(exp.toEntity())
            }
            LocalDatabaseManager.enqueueOutbox(TABLE_NAME, exp.id, "UPSERT", exp.updatedAt)
        } else {
            StorePersistence.save(STORE_KEY, expenses.toList())
        }
    }

    private fun persistSoftDelete(id: String, now: Long) {
        if (LocalDatabaseManager.isInitialized) {
            LocalDatabaseManager.runWriteAsync { db ->
                db.expenseDao().softDelete(id, now, now)
            }
            LocalDatabaseManager.enqueueOutbox(TABLE_NAME, id, "DELETE", now)
        } else {
            StorePersistence.save(STORE_KEY, expenses.toList())
        }
    }

    fun loadFromDisk() {
        val loaded = if (LocalDatabaseManager.isInitialized) {
            LocalDatabaseManager.flushBlocking()
            LocalDatabaseManager.db!!.expenseDao().getActiveAll().map { it.toDomain() }
        } else {
            StorePersistence.load<List<ExpItem>>(STORE_KEY).orEmpty()
        }
        expenses.clear()
        expenses.addAll(loaded.sortedByDescending { it.date })
    }

    fun mergeRemote(remote: List<ExpItem>) {
        mergeRemoteDelta(remote, isFullPull = true)
    }

    fun mergeRemoteDelta(remote: List<ExpItem>, isFullPull: Boolean) {
        val merged = DeltaMergeHelper.merge(
            local = expenses.toList(),
            remote = remote,
            isFullPull = isFullPull,
            idOf = { it.id },
            updatedAtOf = { it.updatedAt },
            deletedAtOf = { it.deletedAt }
        )
        expenses.clear()
        expenses.addAll(merged.activeItems.sortedByDescending { it.date })
        if (LocalDatabaseManager.isInitialized) {
            val upserts = merged.upserted
            val deletes = merged.deletedIds
            val now = System.currentTimeMillis()
            LocalDatabaseManager.runWriteAsync { db ->
                if (upserts.isNotEmpty()) db.expenseDao().upsertAll(upserts.map { it.toEntity() })
                deletes.forEach { id -> db.expenseDao().softDelete(id, now, now) }
            }
        } else {
            StorePersistence.save(STORE_KEY, expenses.toList())
        }
    }

    private val defaultCategories = listOf("كهرباء", "رواتب", "نقل", "إيجار", "صيانة", "أخرى")

    val categories: List<String>
        get() {
            val custom = com.cigshop.accounting.feature.settings.SettingsStore.customExpenseCategories
            return if (custom.isNotEmpty()) custom else defaultCategories
        }

    val expenses = mutableStateListOf<ExpItem>()

    fun todayStr(): String {
        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.US)
        return sdf.format(Date())
    }

    private fun computeStatus(amount: BigDecimal, paid: BigDecimal): Pair<String, String> {
        val due = (amount - paid).coerceAtLeast(BigDecimal.ZERO)
        val status = when {
            due <= BigDecimal.ZERO -> "FULL"
            paid <= BigDecimal.ZERO -> "CREDIT"
            else -> "PARTIAL"
        }
        val statusLabel = when (status) { "FULL" -> "مسدد"; "CREDIT" -> "مستحق"; else -> "جزئي" }
        return status to statusLabel
    }

    fun add(category: String, notes: String, amount: BigDecimal, paid: BigDecimal, dueDate: String = "", paymentMethod: String = "", isRecurring: Boolean = false, recurringFrequency: String = "", isVariableAmount: Boolean = false, currencyCode: String = "", exchangeRate: BigDecimal = BigDecimal.ONE, originalAmount: BigDecimal? = null): ExpItem? {
        val role = CurrentUser.user?.role?.let { Role.fromString(it) } ?: return null
        if (!PermissionPolicy.canAddExpense(role)) return null
        require(amount > BigDecimal.ZERO) { "مبلغ المصروف يجب أن يكون أكبر من صفر" }
        require(paid >= BigDecimal.ZERO) { "المبلغ المدفوع لا يمكن أن يكون سالباً" }
        require(category.isNotBlank()) { "الفئة مطلوبة" }
        val clampedPaid = paid.min(amount)
        val due = (amount - clampedPaid).coerceAtLeast(BigDecimal.ZERO)
        val (status, statusLabel) = computeStatus(amount, clampedPaid)
        val exp = ExpItem(
            id = IdGenerator.newId(),
            date = todayStr(),
            category = category,
            notes = notes,
            amount = amount,
            paid = clampedPaid,
            due = due,
            status = status,
            statusLabel = statusLabel,
            dueDate = dueDate,
            paymentMethod = paymentMethod,
            isRecurring = isRecurring,
            recurringFrequency = recurringFrequency,
            isVariableAmount = isVariableAmount,
            updatedAt = System.currentTimeMillis(),
            createdByUid = CurrentUser.actorUid,
            createdByName = CurrentUser.actorName,
            shiftId = ShiftStore.activeShiftId,
            currencyCode = currencyCode.trim(),
            exchangeRate = if (exchangeRate > BigDecimal.ZERO) exchangeRate else BigDecimal.ONE,
            originalAmount = originalAmount
        )
        expenses.add(0, exp)
        persistSingle(exp)
        SupabaseSyncService.upsertExpense(exp)
        return exp
    }

    fun update(id: String, category: String, notes: String, amount: BigDecimal, paid: BigDecimal, dueDate: String = "", paymentMethod: String = "", isRecurring: Boolean = false, recurringFrequency: String = "", isVariableAmount: Boolean = false) {
        val idx = expenses.indexOfFirst { it.id == id }
        if (idx >= 0) {
            val clampedPaid = paid.min(amount)
            val due = (amount - clampedPaid).coerceAtLeast(BigDecimal.ZERO)
            val (status, statusLabel) = computeStatus(amount, clampedPaid)
            val updated = expenses[idx].copy(
                category = category, notes = notes,
                amount = amount, paid = clampedPaid, due = due,
                status = status, statusLabel = statusLabel,
                dueDate = dueDate, paymentMethod = paymentMethod,
                isRecurring = isRecurring, recurringFrequency = recurringFrequency,
                isVariableAmount = isVariableAmount,
                updatedAt = System.currentTimeMillis()
            )
            expenses[idx] = updated
            persistSingle(updated)
            SupabaseSyncService.upsertExpense(updated)
        }
    }

    fun remove(id: String) {
        val role = CurrentUser.user?.role?.let { Role.fromString(it) } ?: return
        if (!PermissionPolicy.canDeleteExpense(role)) return
        val removed = expenses.removeAll { it.id == id }
        if (removed) {
            val now = System.currentTimeMillis()
            persistSoftDelete(id, now)
            SupabaseSyncService.deleteExpense(id, now)
        }
    }

    fun addPayment(id: String, paymentAmount: BigDecimal) {
        require(paymentAmount > BigDecimal.ZERO) { "مبلغ الدفعة يجب أن يكون أكبر من صفر" }
        val idx = expenses.indexOfFirst { it.id == id }
        if (idx >= 0) {
            val exp = expenses[idx]
            val newPaid = (exp.paid + paymentAmount).coerceAtMost(exp.amount)
            val newDue = (exp.amount - newPaid).coerceAtLeast(BigDecimal.ZERO)
            val (status, statusLabel) = computeStatus(exp.amount, newPaid)
            val updated = exp.copy(paid = newPaid, due = newDue, status = status, statusLabel = statusLabel, updatedAt = System.currentTimeMillis())
            expenses[idx] = updated
            persistSingle(updated)
            SupabaseSyncService.upsertExpense(updated)
        }
    }

    /** Update lastGenerated date on a recurring expense template */
    fun updateLastGenerated(id: String, date: String) {
        val idx = expenses.indexOfFirst { it.id == id }
        if (idx >= 0) {
            val updated = expenses[idx].copy(lastGenerated = date, updatedAt = System.currentTimeMillis())
            expenses[idx] = updated
            persistSingle(updated)
            SupabaseSyncService.upsertExpense(updated)
        }
    }

    /** Add a generated recurring expense (new unpaid expense) */
    fun addGenerated(category: String, notes: String, amount: BigDecimal, date: String): ExpItem {
        val (status, statusLabel) = computeStatus(amount, BigDecimal.ZERO)
        val exp = ExpItem(
            id = IdGenerator.newId(),
            date = date,
            category = category,
            notes = notes,
            amount = amount,
            paid = BigDecimal.ZERO,
            due = amount,
            status = status,
            statusLabel = statusLabel,
            dueDate = "",
            paymentMethod = "",
            isRecurring = false,
            recurringFrequency = "",
            updatedAt = System.currentTimeMillis(),
            createdByUid = CurrentUser.actorUid,
            createdByName = CurrentUser.actorName,
            shiftId = ShiftStore.activeShiftId
        )
        expenses.add(0, exp)
        persistSingle(exp)
        SupabaseSyncService.upsertExpense(exp)
        return exp
    }

    fun filteredByDate(filter: DateFilter): List<ExpItem> {
        return when (filter) {
            DateFilter.ALL -> expenses.toList()
            DateFilter.TODAY -> expenses.filter { it.date == todayStr() }
            DateFilter.WEEK -> expenses.filter { isWithinDays(it.date, 7) }
            DateFilter.MONTH -> expenses.filter { isWithinDays(it.date, 30) }
            DateFilter.YEAR -> expenses.filter { isWithinDays(it.date, 365) }
            DateFilter.CUSTOM -> {
                val target = CustomDateHolder.selectedDate
                if (target.isNotEmpty()) expenses.filter { matchesDate(it.date, target) } else expenses.toList()
            }
        }
    }

    fun todayExpenses(): BigDecimal {
        val today = todayStr()
        return expenses.filter { it.date == today }.fold(BigDecimal.ZERO) { acc, e -> acc + e.amount }
    }

    fun monthTotal(): BigDecimal =
        expenses.filter { isWithinDays(it.date, 30) }.fold(BigDecimal.ZERO) { acc, e -> acc + e.amount }

    fun lastMonthTotal(): BigDecimal {
        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.US)
        val cal = java.util.Calendar.getInstance()
        cal.add(java.util.Calendar.DAY_OF_YEAR, -30)
        val thirtyAgo = cal.time
        cal.add(java.util.Calendar.DAY_OF_YEAR, -30)
        val sixtyAgo = cal.time
        return expenses.filter {
            try {
                val d = sdf.parse(it.date)
                d != null && d.after(sixtyAgo) && !d.after(thirtyAgo)
            } catch (_: Exception) { false }
        }.fold(BigDecimal.ZERO) { acc, e -> acc + e.amount }
    }

    fun pendingExpenses(): List<ExpItem> {
        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.US)
        val today = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
        }
        val tomorrow = (today.clone() as java.util.Calendar).apply { add(java.util.Calendar.DAY_OF_YEAR, 1) }

        return expenses.filter { exp ->
            exp.due > BigDecimal.ZERO && exp.safeDueDate.isNotEmpty() &&
            try {
                val dueDate = sdf.parse(exp.safeDueDate)
                dueDate != null && !dueDate.after(tomorrow.time)
            } catch (_: Exception) { false }
        }.sortedByDescending { it.due }
    }

    /** Smart expense alerts: upcoming + overdue expenses with severity */
    fun smartExpenseAlerts(reminderDays: Int = 3): List<SmartExpenseAlert> {
        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.US)
        val today = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
        }
        val todayMs = today.timeInMillis
        val msPerDay = 86_400_000L

        return expenses.filter { exp ->
            exp.due > BigDecimal.ZERO && exp.safeDueDate.isNotEmpty()
        }.mapNotNull { exp ->
            try {
                val dueDateParsed = sdf.parse(exp.safeDueDate) ?: return@mapNotNull null
                val daysUntilDue = (dueDateParsed.time - todayMs) / msPerDay
                if (daysUntilDue <= reminderDays) {
                    val (severity, label) = when {
                        daysUntilDue < -60 -> "HIGH" to "⚠️ متأخر +${-daysUntilDue} يوم"
                        daysUntilDue < 0   -> "HIGH" to "🔴 متأخر ${-daysUntilDue} يوم"
                        daysUntilDue == 0L -> "MEDIUM" to "🟡 مستحق اليوم"
                        else               -> "LOW" to "🟢 مستحق خلال $daysUntilDue يوم"
                    }
                    SmartExpenseAlert(exp.category, exp.notes, exp.due, severity, label, daysUntilDue)
                } else null
            } catch (_: Exception) { null }
        }.sortedWith(compareBy<SmartExpenseAlert> {
            when (it.severity) { "HIGH" -> 0; "MEDIUM" -> 1; else -> 2 }
        }.thenByDescending { it.amount })
    }

    data class SmartExpenseAlert(
        val category: String,
        val notes: String,
        val amount: BigDecimal,
        val severity: String,
        val label: String,
        val daysUntilDue: Long
    )

    fun renameCategoryInExpenses(oldCategory: String, newCategory: String) {
        val now = System.currentTimeMillis()
        val updatedItems = mutableListOf<ExpItem>()
        Snapshot.withMutableSnapshot {
            expenses.forEachIndexed { i, exp ->
                if (exp.category == oldCategory) {
                    val updated = exp.copy(category = newCategory, updatedAt = now)
                    expenses[i] = updated
                    updatedItems.add(updated)
                }
            }
        }
        updatedItems.forEach {
            persistSingle(it)
            SupabaseSyncService.upsertExpense(it)
        }
    }

    fun renamePaymentMethodInExpenses(oldMethod: String, newMethod: String) {
        val now = System.currentTimeMillis()
        val updatedItems = mutableListOf<ExpItem>()
        Snapshot.withMutableSnapshot {
            expenses.forEachIndexed { i, exp ->
                if (exp.safePaymentMethod == oldMethod) {
                    val updated = exp.copy(paymentMethod = newMethod, updatedAt = now)
                    expenses[i] = updated
                    updatedItems.add(updated)
                }
            }
        }
        updatedItems.forEach {
            persistSingle(it)
            SupabaseSyncService.upsertExpense(it)
        }
    }

    /**
     * Returns expense totals grouped by category for the last 30 days.
     * Result: List of Pair(categoryName, total) sorted highest→lowest
     */
    fun categoryBreakdown(): List<Pair<String, BigDecimal>> {
        return expenses.filter { isWithinDays(it.date, 30) }
            .groupBy { it.category }
            .map { (cat, items) -> cat to items.fold(BigDecimal.ZERO) { acc, e -> acc + e.amount } }
            .sortedByDescending { it.second }
    }
}
