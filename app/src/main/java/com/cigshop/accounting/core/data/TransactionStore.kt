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

enum class AlertSeverity { HIGH, MEDIUM, LOW }

data class TxLineItem(
    val productId: String,
    val productName: String,
    val quantity: Int,
    val unitPrice: BigDecimal,
    val lineTotal: BigDecimal,
    val freeQty: Int = 0,
    val offerSaving: BigDecimal = BigDecimal.ZERO,
    val costAtSale: BigDecimal = BigDecimal.ZERO,
    val soldUnit: String = "",
    val soldQty: Int = 0,
    val unitMultiplier: Int = 1
) {
    // Gson can set non-null fields to null via reflection
    @Suppress("USELESS_ELVIS")
    val safeCostAtSale: BigDecimal get() = costAtSale ?: BigDecimal.ZERO
    @Suppress("USELESS_ELVIS")
    val safeSoldUnit: String get() = soldUnit ?: ""
    val safeUnitMultiplier: Int get() = if (unitMultiplier > 0) unitMultiplier else 1
}

data class TxPaymentEntry(
    val date: String,
    val amount: BigDecimal
)

data class TxItem(
    val id: String,
    val date: String,
    val party: String,
    val type: String,       // "بيع" or "شراء" or "مرتجع"
    val subtotal: BigDecimal,
    val discount: BigDecimal = BigDecimal.ZERO,
    val tax: BigDecimal = BigDecimal.ZERO,
    val total: BigDecimal,
    val paid: BigDecimal,
    val due: BigDecimal,
    val status: String,     // "FULL", "PARTIAL", "CREDIT"
    val statusLabel: String, // "مسدد", "جزئي", "آجل"
    val lineItems: List<TxLineItem>? = emptyList(),
    val paymentMethod: String? = "",
    val dueDate: String? = "",
    val paymentHistory: List<TxPaymentEntry>? = emptyList(),
    val updatedAt: Long = System.currentTimeMillis(),
    val discountType: String = "",
    val discountValue: BigDecimal = BigDecimal.ZERO,
    val taxPercent: BigDecimal = BigDecimal.ZERO,
    val deletedAt: Long? = null,
    val createdByUid: String = "",
    val createdByName: String = "",
    val shiftId: String? = null,
    val currencyCode: String = "",
    val exchangeRate: BigDecimal = BigDecimal.ONE,
    val originalTotal: BigDecimal? = null
) {
    val safeLineItems: List<TxLineItem> get() = lineItems ?: emptyList()
    val safePaymentMethod: String get() = paymentMethod ?: ""
    val safeDueDate: String get() = dueDate ?: ""
    val safePaymentHistory: List<TxPaymentEntry> get() = paymentHistory ?: emptyList()
    @Suppress("USELESS_ELVIS")
    val safeCreatedByUid: String get() = createdByUid ?: ""
    @Suppress("USELESS_ELVIS")
    val safeCreatedByName: String get() = createdByName ?: ""
    @Suppress("USELESS_ELVIS")
    val safeCurrencyCode: String get() = currencyCode ?: ""
    @Suppress("USELESS_ELVIS")
    val safeExchangeRate: BigDecimal get() = (exchangeRate ?: BigDecimal.ONE).let { if (it > BigDecimal.ZERO) it else BigDecimal.ONE }
    val isForeignCurrency: Boolean
        get() = safeCurrencyCode.isNotBlank() && originalTotal != null && originalTotal > BigDecimal.ZERO
}

object TransactionStore {
    private const val STORE_KEY = "transactions"
    const val TABLE_NAME = "transactions"
    private val dateFmt = SimpleDateFormat("dd/MM/yyyy", Locale.US)

    /** Parse dd/MM/yyyy to epoch millis for correct chronological sorting */
    private fun parseDate(dateStr: String): Long =
        try { dateFmt.parse(dateStr)?.time ?: 0L } catch (_: Exception) { 0L }

    fun persist() {
        if (LocalDatabaseManager.isInitialized) {
            val snapshot = transactions.toList()
            LocalDatabaseManager.runWriteAsync { db ->
                db.transactionDao().upsertAll(snapshot.map { it.toEntity() })
            }
        } else {
            StorePersistence.save(STORE_KEY, transactions.toList())
        }
    }

    private fun persistSingle(tx: TxItem) {
        if (LocalDatabaseManager.isInitialized) {
            LocalDatabaseManager.runWriteAsync { db ->
                db.transactionDao().upsert(tx.toEntity())
            }
            LocalDatabaseManager.enqueueOutbox(TABLE_NAME, tx.id, "UPSERT", tx.updatedAt)
        } else {
            StorePersistence.save(STORE_KEY, transactions.toList())
        }
    }

    private fun persistSoftDelete(id: String, now: Long) {
        if (LocalDatabaseManager.isInitialized) {
            LocalDatabaseManager.runWriteAsync { db ->
                db.transactionDao().softDelete(id, now, now)
            }
            LocalDatabaseManager.enqueueOutbox(TABLE_NAME, id, "DELETE", now)
        } else {
            StorePersistence.save(STORE_KEY, transactions.toList())
        }
    }

    fun loadFromDisk() {
        val loaded = if (LocalDatabaseManager.isInitialized) {
            LocalDatabaseManager.flushBlocking()
            LocalDatabaseManager.db!!.transactionDao().getActiveAll().map { it.toDomain() }
        } else {
            StorePersistence.load<List<TxItem>>(STORE_KEY).orEmpty()
        }
        transactions.clear()
        transactions.addAll(loaded.sortedByDescending { parseDate(it.date) })
    }

    fun mergeRemote(remote: List<TxItem>) {
        mergeRemoteDelta(remote, isFullPull = true)
    }

    fun mergeRemoteDelta(remote: List<TxItem>, isFullPull: Boolean) {
        val merged = DeltaMergeHelper.merge(
            local = transactions.toList(),
            remote = remote,
            isFullPull = isFullPull,
            idOf = { it.id },
            updatedAtOf = { it.updatedAt },
            deletedAtOf = { it.deletedAt }
        )
        transactions.clear()
        transactions.addAll(merged.activeItems.sortedByDescending { parseDate(it.date) })
        if (LocalDatabaseManager.isInitialized) {
            val upserts = merged.upserted
            val deletes = merged.deletedIds
            val now = System.currentTimeMillis()
            LocalDatabaseManager.runWriteAsync { db ->
                if (upserts.isNotEmpty()) db.transactionDao().upsertAll(upserts.map { it.toEntity() })
                deletes.forEach { id -> db.transactionDao().softDelete(id, now, now) }
            }
        } else {
            StorePersistence.save(STORE_KEY, transactions.toList())
        }
    }

    val transactions = mutableStateListOf<TxItem>()

    fun todayStr(): String {
        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.US)
        return sdf.format(Date())
    }

    private fun computeStatus(total: BigDecimal, paid: BigDecimal): Pair<String, String> {
        val due = (total - paid).coerceAtLeast(BigDecimal.ZERO)
        val status = when {
            due <= BigDecimal.ZERO -> "FULL"
            paid <= BigDecimal.ZERO -> "CREDIT"
            else -> "PARTIAL"
        }
        val statusLabel = when (status) { "FULL" -> "مسدد"; "CREDIT" -> "آجل"; else -> "جزئي" }
        return status to statusLabel
    }

    private fun isCustomerParty(partyName: String): Boolean {
        if (PartyStore.customers.any { it.name == partyName }) return true
        if (PartyStore.suppliers.any { it.name == partyName }) return false
        return transactions.any { it.party == partyName && it.type == "بيع" }
    }

    fun add(party: String, type: String, subtotal: BigDecimal, paid: BigDecimal, lineItems: List<TxLineItem> = emptyList(), discount: BigDecimal = BigDecimal.ZERO, taxPercent: BigDecimal = BigDecimal.ZERO, paymentMethod: String = "", dueDate: String = "", discountType: String = "", discountValue: BigDecimal = BigDecimal.ZERO, currencyCode: String = "", exchangeRate: BigDecimal = BigDecimal.ONE, originalTotal: BigDecimal? = null): TxItem {
        require(subtotal > BigDecimal.ZERO) { "المبلغ الفرعي يجب أن يكون أكبر من صفر" }
        require(paid >= BigDecimal.ZERO) { "المبلغ المدفوع لا يمكن أن يكون سالباً" }
        require(discount >= BigDecimal.ZERO) { "الخصم لا يمكن أن يكون سالباً" }
        require(taxPercent >= BigDecimal.ZERO) { "الضريبة لا يمكن أن تكون سالبة" }
        val afterDiscount = (subtotal - discount).coerceAtLeast(BigDecimal.ZERO)
        val tax = if (taxPercent > BigDecimal.ZERO) afterDiscount.multiply(taxPercent).divide(BigDecimal("100"), 2, java.math.RoundingMode.HALF_UP) else BigDecimal.ZERO
        val total = afterDiscount + tax
        val clampedPaid = paid.min(total)
        val due = (total - clampedPaid).coerceAtLeast(BigDecimal.ZERO)
        val (status, statusLabel) = computeStatus(total, clampedPaid)
        val enrichedItems = lineItems.map { li ->
            val product = InventoryStore.products.find { it.id == li.productId }
            li.copy(costAtSale = if (li.safeCostAtSale > BigDecimal.ZERO) li.safeCostAtSale else product?.safeCostPrice ?: BigDecimal.ZERO)
        }
        // Block sale if any line item exceeds available stock
        if (type == "بيع") {
            enrichedItems.forEach { li ->
                val product = InventoryStore.products.find { it.id == li.productId }
                if (product != null && product.stock <= 0) {
                    throw IllegalStateException("المنتج \"${product.name}\" نفد من المخزون")
                }
                if (product != null && li.quantity > product.stock) {
                    throw IllegalStateException("المنتج \"${product.name}\" — الكمية المطلوبة (${li.quantity}) أكثر من المتوفر (${product.stock})")
                }
            }
        }
        val tx = TxItem(
            id = IdGenerator.newId(),
            date = todayStr(),
            party = party,
            type = type,
            subtotal = subtotal,
            discount = discount,
            tax = tax,
            total = total,
            paid = clampedPaid,
            due = due,
            status = status,
            statusLabel = statusLabel,
            lineItems = enrichedItems,
            paymentMethod = paymentMethod,
            dueDate = dueDate,
            updatedAt = System.currentTimeMillis(),
            discountType = discountType,
            discountValue = discountValue,
            taxPercent = taxPercent,
            createdByUid = CurrentUser.actorUid,
            createdByName = CurrentUser.actorName,
            shiftId = ShiftStore.activeShiftId,
            currencyCode = currencyCode.trim(),
            exchangeRate = if (exchangeRate > BigDecimal.ZERO) exchangeRate else BigDecimal.ONE,
            originalTotal = originalTotal
        )
        transactions.add(0, tx)
        enrichedItems.forEach { li ->
            val delta = when (type) {
                "بيع" -> -li.quantity
                "مرتجع" -> {
                    val isCustomer = isCustomerParty(party)
                    if (isCustomer) li.quantity else -li.quantity
                }
                else -> li.quantity // شراء
            }
            InventoryStore.adjustStock(li.productId, delta)
            if (type == "شراء") {
                InventoryStore.updateCostPrice(li.productId, UnitConversionHelper.purchaseBaseCostPerUnit(li), li.quantity)
            }
        }
        persistSingle(tx)
        SupabaseSyncService.upsertTransaction(tx)
        return tx
    }

    fun update(id: String, party: String, type: String, subtotal: BigDecimal, paid: BigDecimal, lineItems: List<TxLineItem>? = null, discount: BigDecimal = BigDecimal.ZERO, taxPercent: BigDecimal = BigDecimal.ZERO, paymentMethod: String = "") {
        require(subtotal > BigDecimal.ZERO) { "المبلغ الفرعي يجب أن يكون أكبر من صفر" }
        require(paid >= BigDecimal.ZERO) { "المبلغ المدفوع لا يمكن أن يكون سالباً" }
        require(discount >= BigDecimal.ZERO) { "الخصم لا يمكن أن يكون سالباً" }
        require(taxPercent >= BigDecimal.ZERO) { "الضريبة لا يمكن أن تكون سالبة" }
        val idx = transactions.indexOfFirst { it.id == id }
        if (idx >= 0) {
            val oldTx = transactions[idx]
            val newLineItems = (lineItems ?: oldTx.safeLineItems).map { li ->
                val product = InventoryStore.products.find { it.id == li.productId }
                li.copy(costAtSale = if (li.safeCostAtSale > BigDecimal.ZERO) li.safeCostAtSale else product?.safeCostPrice ?: BigDecimal.ZERO)
            }

            // Reverse old stock adjustments
            oldTx.safeLineItems.forEach { li ->
                val reverseDelta = when (oldTx.type) {
                    "بيع" -> li.quantity
                    "مرتجع" -> if (isCustomerParty(oldTx.party)) -li.quantity else li.quantity
                    else -> -li.quantity
                }
                InventoryStore.adjustStock(li.productId, reverseDelta)
            }

            // Apply new stock adjustments
            newLineItems.forEach { li ->
                val delta = when (type) {
                    "بيع" -> -li.quantity
                    "مرتجع" -> if (isCustomerParty(party)) li.quantity else -li.quantity
                    else -> li.quantity
                }
                InventoryStore.adjustStock(li.productId, delta)
                if (type == "شراء") {
                    InventoryStore.updateCostPrice(li.productId, UnitConversionHelper.purchaseBaseCostPerUnit(li), li.quantity)
                }
            }

            val afterDiscount = (subtotal - discount).coerceAtLeast(BigDecimal.ZERO)
            val tax = if (taxPercent > BigDecimal.ZERO) afterDiscount.multiply(taxPercent).divide(BigDecimal("100"), 2, java.math.RoundingMode.HALF_UP) else BigDecimal.ZERO
            val total = afterDiscount + tax
            val clampedPaid = paid.min(total)
            val due = (total - clampedPaid).coerceAtLeast(BigDecimal.ZERO)
            val (status, statusLabel) = computeStatus(total, clampedPaid)
            val updated = oldTx.copy(
                party = party, type = type, subtotal = subtotal, discount = discount, tax = tax, total = total, paid = clampedPaid,
                due = due, status = status, statusLabel = statusLabel,
                lineItems = newLineItems,
                paymentMethod = paymentMethod,
                taxPercent = taxPercent,
                updatedAt = System.currentTimeMillis()
            )
            transactions[idx] = updated
            persistSingle(updated)
            SupabaseSyncService.upsertTransaction(updated)
        }
    }

    fun recordPayment(id: String, additionalPayment: BigDecimal, paymentMethod: String = "", notes: String = "", currencyCode: String = "", exchangeRate: BigDecimal = BigDecimal.ONE, originalAmount: BigDecimal? = null) {
        val role = CurrentUser.user?.role?.let { Role.fromString(it) } ?: return
        if (!PermissionPolicy.canRecordPayment(role)) return
        require(additionalPayment > BigDecimal.ZERO) { "مبلغ الدفعة يجب أن يكون أكبر من صفر" }
        val idx = transactions.indexOfFirst { it.id == id }
        if (idx >= 0) {
            val tx = transactions[idx]
            val clamped = additionalPayment.min(tx.due)
            val newPaid = tx.paid + clamped
            val newDue = (tx.total - newPaid).coerceAtLeast(BigDecimal.ZERO)
            val (status, statusLabel) = computeStatus(tx.total, newPaid)
            val record = TxPaymentEntry(todayStr(), clamped)
            val history = tx.safePaymentHistory + record
            val updated = tx.copy(paid = newPaid, due = newDue, status = status, statusLabel = statusLabel, paymentHistory = history, updatedAt = System.currentTimeMillis())
            transactions[idx] = updated
            persistSingle(updated)
            SupabaseSyncService.upsertTransaction(updated)
            val method = paymentMethod.ifBlank { tx.paymentMethod?.ifBlank { "نقدي" } ?: "نقدي" }
            PaymentStore.add(tx.party, clamped, method, notes, id, currencyCode, exchangeRate, originalAmount)
        }
    }

    fun remove(id: String) {
        val role = CurrentUser.user?.role?.let { Role.fromString(it) } ?: return
        if (!PermissionPolicy.canDeleteTransaction(role)) return
        val tx = transactions.firstOrNull { it.id == id } ?: return
        tx.safeLineItems.forEach { li ->
            val reverseDelta = when (tx.type) {
                "بيع" -> li.quantity
                "مرتجع" -> if (isCustomerParty(tx.party)) -li.quantity else li.quantity
                else -> -li.quantity
            }
            InventoryStore.adjustStock(li.productId, reverseDelta)
        }
        transactions.removeAll { it.id == id }
        PaymentStore.removeByTxId(id)
        DeliveryStore.clearTransactionRef(id)
        val now = System.currentTimeMillis()
        persistSoftDelete(id, now)
        SupabaseSyncService.deleteTransaction(id, now, tx.safeLineItems)
    }

    fun filteredByDate(filter: DateFilter): List<TxItem> {
        return when (filter) {
            DateFilter.ALL -> transactions.toList()
            DateFilter.TODAY -> transactions.filter { it.date == todayStr() }
            DateFilter.WEEK -> transactions.filter { isWithinDays(it.date, 7) }
            DateFilter.MONTH -> transactions.filter { isWithinDays(it.date, 30) }
            DateFilter.YEAR -> transactions.filter { isWithinDays(it.date, 365) }
            DateFilter.CUSTOM -> {
                val target = CustomDateHolder.selectedDate
                if (target.isNotEmpty()) transactions.filter { matchesDate(it.date, target) } else transactions.toList()
            }
        }
    }

    fun forParty(partyName: String): List<TxItem> =
        transactions.filter { it.party.trim() == partyName.trim() }

    fun partyBalance(partyName: String): BigDecimal {
        val isSupplier = PartyStore.suppliers.any { it.name.trim() == partyName.trim() }
        return forParty(partyName).fold(BigDecimal.ZERO) { acc, t ->
            when {
                t.type == "مرتجع" -> acc - t.due
                t.type == "شراء" && isSupplier -> acc + t.due
                t.type == "بيع" && !isSupplier -> acc + t.due
                else -> acc
            }
        }
    }

    fun renamePaymentMethodInTransactions(oldMethod: String, newMethod: String) {
        val now = System.currentTimeMillis()
        val updatedItems = mutableListOf<TxItem>()
        Snapshot.withMutableSnapshot {
            transactions.forEachIndexed { i, tx ->
                if (tx.safePaymentMethod == oldMethod) {
                    val updated = tx.copy(paymentMethod = newMethod, updatedAt = now)
                    transactions[i] = updated
                    updatedItems.add(updated)
                }
            }
        }
        updatedItems.forEach {
            persistSingle(it)
            SupabaseSyncService.upsertTransaction(it)
        }
    }

    fun todaySales(): BigDecimal {
        val today = todayStr()
        val sales = transactions.filter { it.type == "بيع" && it.date == today }.fold(BigDecimal.ZERO) { acc, t -> acc + t.total }
        val customerReturns = transactions.filter { it.type == "مرتجع" && it.date == today }
            .filter { t -> PartyStore.customers.any { it.name == t.party } }
            .fold(BigDecimal.ZERO) { acc, t -> acc + t.total }
        return (sales - customerReturns).coerceAtLeast(BigDecimal.ZERO)
    }

    fun todayPurchases(): BigDecimal {
        val today = todayStr()
        return transactions.filter { it.type == "شراء" && it.date == today }.fold(BigDecimal.ZERO) { acc, t -> acc + t.total }
    }

    fun todayPurchasesPaid(): BigDecimal {
        val today = todayStr()
        val purchasesPaid = transactions.filter { it.type == "شراء" && it.date == today }.fold(BigDecimal.ZERO) { acc, t -> acc + t.paid }
        val supplierReturnsPaid = transactions.filter { it.type == "مرتجع" && it.date == today }
            .filter { t -> PartyStore.suppliers.any { it.name == t.party } }
            .fold(BigDecimal.ZERO) { acc, t -> acc + t.paid }
        return (purchasesPaid - supplierReturnsPaid).coerceAtLeast(BigDecimal.ZERO)
    }

    fun todayCollections(): BigDecimal {
        val today = todayStr()
        val salesPaid = transactions.filter { it.type == "بيع" && it.date == today }.fold(BigDecimal.ZERO) { acc, t -> acc + t.paid }
        val laterPayments = transactions.filter { it.type == "بيع" && it.date != today }
            .flatMap { it.safePaymentHistory }
            .filter { it.date == today }
            .fold(BigDecimal.ZERO) { acc, p -> acc + p.amount }
        val supplierReturnsPaid = transactions.filter { it.type == "مرتجع" && it.date == today }
            .filter { t -> PartyStore.suppliers.any { it.name == t.party } }
            .fold(BigDecimal.ZERO) { acc, t -> acc + t.paid }
        val customerReturnsPaid = transactions.filter { it.type == "مرتجع" && it.date == today }
            .filter { t -> PartyStore.customers.any { it.name == t.party } }
            .fold(BigDecimal.ZERO) { acc, t -> acc + t.paid }
        return (salesPaid + laterPayments + supplierReturnsPaid - customerReturnsPaid).coerceAtLeast(BigDecimal.ZERO)
    }

    fun customerDebt(): BigDecimal {
        val salesDue = transactions.filter { it.type == "بيع" }.fold(BigDecimal.ZERO) { acc, t -> acc + t.due }
        val returnsDue = transactions.filter { it.type == "مرتجع" }
            .filter { t -> PartyStore.customers.any { it.name == t.party } }
            .fold(BigDecimal.ZERO) { acc, t -> acc + t.due }
        return (salesDue - returnsDue).coerceAtLeast(BigDecimal.ZERO)
    }

    fun customerDebtCount(): Int =
        transactions.filter { it.type == "بيع" && it.due > BigDecimal.ZERO }.map { it.party }.distinct().size

    fun supplierDebt(): BigDecimal {
        val purchasesDue = transactions.filter { it.type == "شراء" }.fold(BigDecimal.ZERO) { acc, t -> acc + t.due }
        val returnsDue = transactions.filter { it.type == "مرتجع" }
            .filter { t -> PartyStore.suppliers.any { it.name == t.party } }
            .fold(BigDecimal.ZERO) { acc, t -> acc + t.due }
        return (purchasesDue - returnsDue).coerceAtLeast(BigDecimal.ZERO)
    }

    fun supplierDebtCount(): Int =
        transactions.filter { it.type == "شراء" && it.due > BigDecimal.ZERO }.map { it.party }.distinct().size

    fun overdueAlerts(): List<Pair<String, BigDecimal>> {
        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.US)
        val today = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val tomorrow = (today.clone() as java.util.Calendar).apply { add(java.util.Calendar.DAY_OF_YEAR, 1) }

        return transactions.filter { tx ->
            tx.type == "بيع" && tx.due > BigDecimal.ZERO && tx.safeDueDate.isNotEmpty() &&
            try {
                val dueDate = sdf.parse(tx.safeDueDate)
                dueDate != null && !dueDate.after(tomorrow.time)
            } catch (_: Exception) { false }
        }
            .groupBy { it.party }
            .map { (party, txs) -> party to txs.fold(BigDecimal.ZERO) { acc, t -> acc + t.due } }
            .sortedByDescending { it.second }
    }

    /** Smart alerts: upcoming debts (due within N days), overdue, and aged 60+ days */
    data class SmartDebtAlert(
        val partyName: String,
        val amount: BigDecimal,
        val severity: AlertSeverity,
        val label: String,
        val daysUntilDue: Long
    )

    fun smartDebtAlerts(reminderDays: Int = 3): List<SmartDebtAlert> {
        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.US)
        val today = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val todayMs = today.timeInMillis
        val msPerDay = 86_400_000L

        return transactions.filter { tx ->
            tx.due > BigDecimal.ZERO && tx.safeDueDate.isNotEmpty()
        }.mapNotNull { tx ->
            try {
                val dueDateParsed = sdf.parse(tx.safeDueDate) ?: return@mapNotNull null
                val daysUntilDue = (dueDateParsed.time - todayMs) / msPerDay
                Triple(tx, daysUntilDue, dueDateParsed)
            } catch (_: Exception) { null }
        }
            .filter { (_, days, _) -> days <= reminderDays }
            .groupBy { it.first.party }
            .map { (party, entries) ->
                val totalDue = entries.fold(BigDecimal.ZERO) { acc, (tx, _, _) -> acc + tx.due }
                val minDays = entries.minOf { it.second }
                val (severity, label) = when {
                    minDays < -60 -> AlertSeverity.HIGH to "⚠️ متأخر +${-minDays} يوم"
                    minDays < 0   -> AlertSeverity.HIGH to "🔴 متأخر ${-minDays} يوم"
                    minDays == 0L -> AlertSeverity.MEDIUM to "🟡 مستحق اليوم"
                    else          -> AlertSeverity.LOW to "🟢 مستحق خلال $minDays يوم"
                }
                SmartDebtAlert(party, totalDue, severity, label, minDays)
            }
            .sortedWith(compareBy<SmartDebtAlert> { it.severity.ordinal }.reversed().thenByDescending { it.amount })
    }

    fun dailyTotalsLastNDays(n: Int = 7): List<Triple<String, BigDecimal, BigDecimal>> {
        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.US)
        val labelSdf = SimpleDateFormat("dd/M", Locale.US)
        val cal = java.util.Calendar.getInstance()
        return (n - 1 downTo 0).map { daysAgo ->
            cal.time = Date()
            cal.add(java.util.Calendar.DAY_OF_YEAR, -daysAgo)
            val dayStr = sdf.format(cal.time)
            val label = labelSdf.format(cal.time)
            val grossSales = transactions.filter { it.type == "بيع" && it.date == dayStr }
                .fold(BigDecimal.ZERO) { acc, t -> acc + t.total }
            val customerReturns = transactions.filter { it.type == "مرتجع" && it.date == dayStr }
                .filter { t -> PartyStore.customers.any { it.name == t.party } }
                .fold(BigDecimal.ZERO) { acc, t -> acc + t.total }
            val grossPurchases = transactions.filter { it.type == "شراء" && it.date == dayStr }
                .fold(BigDecimal.ZERO) { acc, t -> acc + t.total }
            val supplierReturns = transactions.filter { it.type == "مرتجع" && it.date == dayStr }
                .filter { t -> PartyStore.suppliers.any { it.name == t.party } }
                .fold(BigDecimal.ZERO) { acc, t -> acc + t.total }
            val netSales = (grossSales - customerReturns).coerceAtLeast(BigDecimal.ZERO)
            val netPurchases = (grossPurchases - supplierReturns).coerceAtLeast(BigDecimal.ZERO)
            Triple(label, netSales, netPurchases)
        }
    }

    private fun calculateLineItemsCost(lineItems: List<TxLineItem>): BigDecimal {
        return lineItems.fold(BigDecimal.ZERO) { acc, li ->
            val cost = if (li.safeCostAtSale > BigDecimal.ZERO) li.safeCostAtSale
                else InventoryStore.products.find { it.id == li.productId }?.safeCostPrice ?: BigDecimal.ZERO
            val product = InventoryStore.products.find { it.id == li.productId }
            val isKilo = product?.mode == "كيلو"
            val lineCost = if (isKilo) cost.multiply(BigDecimal(li.quantity)).divide(BigDecimal(1000), 2, java.math.RoundingMode.HALF_UP)
                else cost.multiply(BigDecimal(li.quantity))
            acc + lineCost
        }
    }

    private fun calculateNetProfit(salesTx: List<TxItem>, returnTx: List<TxItem>, expenses: BigDecimal): BigDecimal {
        val salesRevenue = salesTx.fold(BigDecimal.ZERO) { acc, tx -> acc + tx.total }
        val costOfGoodsSold = calculateLineItemsCost(salesTx.flatMap { it.safeLineItems })
        val customerReturnRevenue = returnTx.fold(BigDecimal.ZERO) { acc, t -> acc + t.total }
        val customerReturnCost = calculateLineItemsCost(returnTx.flatMap { it.safeLineItems })
        return (salesRevenue - customerReturnRevenue) - (costOfGoodsSold - customerReturnCost) - expenses
    }

    fun todayProfit(): BigDecimal {
        val today = todayStr()
        val todaySalesTx = transactions.filter { it.type == "بيع" && it.date == today }
        val customerReturnsTx = transactions.filter { it.type == "مرتجع" && it.date == today }
            .filter { t -> PartyStore.customers.any { it.name == t.party } }
        return calculateNetProfit(todaySalesTx, customerReturnsTx, ExpenseStore.todayExpenses())
    }

    fun monthProfit(): BigDecimal {
        val monthSalesTx = transactions.filter { it.type == "بيع" && isWithinDays(it.date, 30) }
        val customerReturnsTx = transactions.filter { it.type == "مرتجع" && isWithinDays(it.date, 30) }
            .filter { t -> PartyStore.customers.any { it.name == t.party } }
        return calculateNetProfit(monthSalesTx, customerReturnsTx, ExpenseStore.monthTotal())
    }
}
