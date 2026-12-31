package com.cigshop.accounting.core.sync

import android.content.Context
import android.util.Log
import com.cigshop.accounting.core.auth.AuthSessionManager
import com.cigshop.accounting.core.auth.CurrentUser
import com.cigshop.accounting.core.auth.UserAccountStore
import com.cigshop.accounting.core.data.*
import com.cigshop.accounting.core.db.EntityMappers.toDomain
import com.cigshop.accounting.core.db.LocalDatabaseManager
import com.cigshop.accounting.core.db.SyncMetadataEntity
import com.cigshop.accounting.core.persistence.StorePersistence
import com.cigshop.accounting.core.subscription.FeatureFlagManager
import com.cigshop.accounting.core.subscription.SubscriptionManager
import com.cigshop.accounting.feature.settings.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CloudSyncManager {
    private const val SYNC_ID = "cigshop_backup"
    private const val INITIAL_PUSH_KEY = "initial_push"
    private var lastSyncTime: Long = 0L
    private const val MIN_SYNC_INTERVAL_MS = 30_000L

    suspend fun sync(context: Context, force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!force && now - lastSyncTime < MIN_SYNC_INTERVAL_MS) {
            Log.d("CloudSync", "sync: rate-limited, skipping")
            return@withContext false
        }
        val netOk = SupabaseClient.isNetworkAvailable(context)
        if (!netOk || !SupabaseClient.isConfigured() || !AuthSessionManager.ensureValidTokenBlocking()) {
            return@withContext false
        }

        val op = CurrentUser.ownerPhone
        if (op.isNotBlank()) {
            SubscriptionManager.fetchFromCloud(op)
            FeatureFlagManager.fetchFlags()
        }

        lastSyncTime = now
        val pushOk = push(context)
        val pullOk = pullFromTables(context)
        pushOk || pullOk
    }

    /**
     * Outbox-backed batch push. On first run pushes all local Room rows in 100-row batches;
     * thereafter pushes only dirty/soft-deleted rows queued in sync_outbox.
     */
    suspend fun push(context: Context): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseClient.isNetworkAvailable(context) || !SupabaseClient.isConfigured()) return@withContext false
        if (!AuthSessionManager.ensureValidTokenBlocking()) return@withContext false
        val op = CurrentUser.ownerPhone
        if (op.isBlank()) {
            Log.w("CloudSync", "push: ownerPhone is blank — aborting to prevent data leakage")
            return@withContext false
        }

        LocalDatabaseManager.flushBlocking()
        val db = LocalDatabaseManager.db
        var corePushSuccess = false

        if (db != null) {
            val initialDone = (db.syncMetadataDao().get(INITIAL_PUSH_KEY)?.lastPushedAt ?: 0L) > 0L
            if (!initialDone) {
                val allOk = pushFullRoomSnapshot(db, op)
                if (allOk) {
                    db.syncMetadataDao().upsert(
                        SyncMetadataEntity(INITIAL_PUSH_KEY, lastPushedAt = System.currentTimeMillis())
                    )
                    db.syncOutboxDao().deleteAll()
                    corePushSuccess = true
                }
            } else {
                corePushSuccess = drainOutbox(db, op)
            }
        } else {
            corePushSuccess = pushFromMemoryFallback(op)
        }

        val settingsOk = SupabaseSyncService.pushSettingsBlocking(SettingsStore.toSyncMap(), op)
        corePushSuccess || settingsOk
    }

    private suspend fun pushFullRoomSnapshot(db: com.cigshop.accounting.core.db.AppDatabase, op: String): Boolean {
        var anyOk = true
        val prods = db.productDao().getAllIncludingDeleted().map { it.toDomain() }
        if (prods.isNotEmpty()) anyOk = SupabaseSyncService.pushAllProducts(prods, op) && anyOk
        val txs = db.transactionDao().getAllIncludingDeleted().map { it.toDomain() }
        if (txs.isNotEmpty()) anyOk = SupabaseSyncService.pushAllTransactions(txs, op) && anyOk
        val exps = db.expenseDao().getAllIncludingDeleted().map { it.toDomain() }
        if (exps.isNotEmpty()) anyOk = SupabaseSyncService.pushAllExpenses(exps, op) && anyOk
        val parties = db.partyDao().getAllIncludingDeleted().map { it.toDomain() }
        if (parties.isNotEmpty()) anyOk = SupabaseSyncService.pushAllParties(parties, op) && anyOk
        val pays = db.paymentDao().getAllIncludingDeleted().map { it.toDomain() }
        if (pays.isNotEmpty()) anyOk = SupabaseSyncService.pushAllPayments(pays, op) && anyOk
        val dels = db.deliveryDao().getAllIncludingDeleted().map { it.toDomain() }
        if (dels.isNotEmpty()) anyOk = SupabaseSyncService.pushAllDeliveries(dels, op) && anyOk
        val audits = db.auditLogDao().getAllIncludingDeleted().map { it.toDomain() }
        if (audits.isNotEmpty()) anyOk = SupabaseSyncService.pushAllAuditEntries(audits, op) && anyOk
        val shifts = db.shiftDao().getAllIncludingDeleted().map { it.toDomain() }
        if (shifts.isNotEmpty()) anyOk = SupabaseSyncService.pushAllShifts(shifts, op) && anyOk
        val checks = db.checkDao().getAllIncludingDeleted().map { it.toDomain() }
        if (checks.isNotEmpty()) anyOk = SupabaseSyncService.pushAllChecks(checks, op) && anyOk
        val adjs = db.stockAdjustmentDao().getAllIncludingDeleted().map { it.toDomain() }
        if (adjs.isNotEmpty()) anyOk = SupabaseSyncService.pushAllStockAdjustments(adjs, op) && anyOk
        return anyOk
    }

    private suspend fun drainOutbox(db: com.cigshop.accounting.core.db.AppDatabase, op: String): Boolean {
        val outbox = db.syncOutboxDao().getAll()
        if (outbox.isEmpty()) return true
        val byTable = outbox.groupBy { it.tableName }
        var allOk = true

        byTable[InventoryStore.TABLE_NAME]?.let { entries ->
            val items = entries.mapNotNull { db.productDao().getById(it.recordId)?.toDomain() }
            val ok = if (items.isNotEmpty()) SupabaseSyncService.pushAllProducts(items, op) else true
            if (ok) entries.forEach { db.syncOutboxDao().deleteIfNotNewer(it.compositeKey, it.updatedAt) }
            else allOk = false
        }
        byTable[TransactionStore.TABLE_NAME]?.let { entries ->
            val items = entries.mapNotNull { db.transactionDao().getById(it.recordId)?.toDomain() }
            val ok = if (items.isNotEmpty()) SupabaseSyncService.pushAllTransactions(items, op) else true
            if (ok) entries.forEach { db.syncOutboxDao().deleteIfNotNewer(it.compositeKey, it.updatedAt) }
            else allOk = false
        }
        byTable[ExpenseStore.TABLE_NAME]?.let { entries ->
            val items = entries.mapNotNull { db.expenseDao().getById(it.recordId)?.toDomain() }
            val ok = if (items.isNotEmpty()) SupabaseSyncService.pushAllExpenses(items, op) else true
            if (ok) entries.forEach { db.syncOutboxDao().deleteIfNotNewer(it.compositeKey, it.updatedAt) }
            else allOk = false
        }
        byTable[PartyStore.TABLE_NAME]?.let { entries ->
            val items = entries.mapNotNull { db.partyDao().getById(it.recordId)?.toDomain() }
            val ok = if (items.isNotEmpty()) SupabaseSyncService.pushAllParties(items, op) else true
            if (ok) entries.forEach { db.syncOutboxDao().deleteIfNotNewer(it.compositeKey, it.updatedAt) }
            else allOk = false
        }
        byTable[PaymentStore.TABLE_NAME]?.let { entries ->
            val items = entries.mapNotNull { db.paymentDao().getById(it.recordId)?.toDomain() }
            val ok = if (items.isNotEmpty()) SupabaseSyncService.pushAllPayments(items, op) else true
            if (ok) entries.forEach { db.syncOutboxDao().deleteIfNotNewer(it.compositeKey, it.updatedAt) }
            else allOk = false
        }
        byTable[DeliveryStore.TABLE_NAME]?.let { entries ->
            val items = entries.mapNotNull { db.deliveryDao().getById(it.recordId)?.toDomain() }
            val ok = if (items.isNotEmpty()) SupabaseSyncService.pushAllDeliveries(items, op) else true
            if (ok) entries.forEach { db.syncOutboxDao().deleteIfNotNewer(it.compositeKey, it.updatedAt) }
            else allOk = false
        }
        byTable[AuditLogStore.TABLE_NAME]?.let { entries ->
            val items = entries.mapNotNull { db.auditLogDao().getById(it.recordId)?.toDomain() }
            val ok = if (items.isNotEmpty()) SupabaseSyncService.pushAllAuditEntries(items, op) else true
            if (ok) entries.forEach { db.syncOutboxDao().deleteIfNotNewer(it.compositeKey, it.updatedAt) }
            else allOk = false
        }
        byTable[ShiftStore.TABLE_NAME]?.let { entries ->
            val items = entries.mapNotNull { db.shiftDao().getById(it.recordId)?.toDomain() }
            val ok = if (items.isNotEmpty()) SupabaseSyncService.pushAllShifts(items, op) else true
            if (ok) entries.forEach { db.syncOutboxDao().deleteIfNotNewer(it.compositeKey, it.updatedAt) }
            else allOk = false
        }
        byTable[CheckStore.TABLE_NAME]?.let { entries ->
            val items = entries.mapNotNull { db.checkDao().getById(it.recordId)?.toDomain() }
            val ok = if (items.isNotEmpty()) SupabaseSyncService.pushAllChecks(items, op) else true
            if (ok) entries.forEach { db.syncOutboxDao().deleteIfNotNewer(it.compositeKey, it.updatedAt) }
            else allOk = false
        }
        byTable[StockAdjustmentStore.TABLE_NAME]?.let { entries ->
            val items = entries.mapNotNull { db.stockAdjustmentDao().getById(it.recordId)?.toDomain() }
            val ok = if (items.isNotEmpty()) SupabaseSyncService.pushAllStockAdjustments(items, op) else true
            if (ok) entries.forEach { db.syncOutboxDao().deleteIfNotNewer(it.compositeKey, it.updatedAt) }
            else allOk = false
        }
        return allOk
    }

    private suspend fun pushFromMemoryFallback(op: String): Boolean {
        var ok = false
        ok = SupabaseSyncService.pushAllProducts(InventoryStore.products.toList(), op) || ok
        ok = SupabaseSyncService.pushAllTransactions(TransactionStore.transactions.toList(), op) || ok
        ok = SupabaseSyncService.pushAllExpenses(ExpenseStore.expenses.toList(), op) || ok
        ok = SupabaseSyncService.pushAllParties(PartyStore.customers.toList() + PartyStore.suppliers.toList(), op) || ok
        ok = SupabaseSyncService.pushAllPayments(PaymentStore.payments.toList(), op) || ok
        ok = SupabaseSyncService.pushAllDeliveries(DeliveryStore.deliveries.toList(), op) || ok
        ok = SupabaseSyncService.pushAllAuditEntries(AuditLogStore.entries.toList(), op) || ok
        ok = SupabaseSyncService.pushAllShifts(ShiftStore.shifts.toList(), op) || ok
        ok = SupabaseSyncService.pushAllChecks(CheckStore.checks.toList(), op) || ok
        ok = SupabaseSyncService.pushAllStockAdjustments(StockAdjustmentStore.adjustments.toList(), op) || ok
        return ok
    }

    /**
     * Delta pull from Supabase tables using per-table updated_at cursors stored in sync_metadata.
     */
    suspend fun pullFromTables(context: Context): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseClient.isNetworkAvailable(context) || !SupabaseClient.isConfigured()) return@withContext false
        if (!AuthSessionManager.ensureValidTokenBlocking()) return@withContext false
        val op = CurrentUser.ownerPhone
        val db = LocalDatabaseManager.db
        var anySuccess = false

        fun cursorFor(table: String, localCount: Int): Long {
            if (db == null || localCount == 0) return 0L
            return db.syncMetadataDao().get(table)?.lastPulledAt ?: 0L
        }

        fun advanceCursor(table: String, prev: Long, maxRemoteUpdated: Long) {
            if (db == null) return
            val existing = db.syncMetadataDao().get(table)
            val next = maxOf(prev, maxRemoteUpdated)
            db.syncMetadataDao().upsert(
                SyncMetadataEntity(tableName = table, lastPulledAt = next, lastPushedAt = existing?.lastPushedAt ?: 0L)
            )
        }

        try {
            val since = cursorFor(TransactionStore.TABLE_NAME, db?.transactionDao()?.countAll() ?: TransactionStore.transactions.size)
            val remoteTx = retryOperation { SupabaseSyncService.fetchAllTransactions(op, since) }
            if (remoteTx != null) {
                if (remoteTx.isNotEmpty()) {
                    withContext(Dispatchers.Main) { TransactionStore.mergeRemoteDelta(remoteTx, isFullPull = since == 0L) }
                    advanceCursor(TransactionStore.TABLE_NAME, since, remoteTx.maxOf { it.updatedAt })
                }
                anySuccess = true
            }
        } catch (e: Exception) { Log.e("CloudSync", "pullFromTables: transactions failed", e) }

        try {
            val since = cursorFor(ExpenseStore.TABLE_NAME, db?.expenseDao()?.countAll() ?: ExpenseStore.expenses.size)
            val remoteExp = retryOperation { SupabaseSyncService.fetchAllExpenses(op, since) }
            if (remoteExp != null) {
                if (remoteExp.isNotEmpty()) {
                    withContext(Dispatchers.Main) { ExpenseStore.mergeRemoteDelta(remoteExp, isFullPull = since == 0L) }
                    advanceCursor(ExpenseStore.TABLE_NAME, since, remoteExp.maxOf { it.updatedAt })
                }
                anySuccess = true
            }
        } catch (e: Exception) { Log.e("CloudSync", "pullFromTables: expenses failed", e) }

        try {
            val since = cursorFor(InventoryStore.TABLE_NAME, db?.productDao()?.countAll() ?: InventoryStore.products.size)
            val remoteProd = retryOperation { SupabaseSyncService.fetchAllProducts(op, since) }
            if (remoteProd != null) {
                if (remoteProd.isNotEmpty()) {
                    withContext(Dispatchers.Main) { InventoryStore.mergeRemoteDelta(remoteProd, isFullPull = since == 0L) }
                    advanceCursor(InventoryStore.TABLE_NAME, since, remoteProd.maxOf { it.updatedAt })
                }
                anySuccess = true
            }
            downloadMissingImages(context)
        } catch (e: Exception) { Log.e("CloudSync", "pullFromTables: products failed", e) }

        try {
            val since = cursorFor(PartyStore.TABLE_NAME, db?.partyDao()?.countAll() ?: (PartyStore.customers.size + PartyStore.suppliers.size))
            val remoteParties = retryOperation { SupabaseSyncService.fetchAllParties(op, since) }
            if (remoteParties != null) {
                if (remoteParties.isNotEmpty()) {
                    withContext(Dispatchers.Main) { PartyStore.mergeRemoteDelta(remoteParties, isFullPull = since == 0L) }
                    advanceCursor(PartyStore.TABLE_NAME, since, remoteParties.maxOf { it.updatedAt })
                }
                anySuccess = true
            }
        } catch (e: Exception) { Log.e("CloudSync", "pullFromTables: parties failed", e) }

        try {
            val since = cursorFor(PaymentStore.TABLE_NAME, db?.paymentDao()?.countAll() ?: PaymentStore.payments.size)
            val remotePay = retryOperation { SupabaseSyncService.fetchAllPayments(op, since) }
            if (remotePay != null) {
                if (remotePay.isNotEmpty()) {
                    withContext(Dispatchers.Main) { PaymentStore.mergeRemoteDelta(remotePay, isFullPull = since == 0L) }
                    advanceCursor(PaymentStore.TABLE_NAME, since, remotePay.maxOf { it.updatedAt })
                }
                anySuccess = true
            }
        } catch (e: Exception) { Log.e("CloudSync", "pullFromTables: payments failed", e) }

        try {
            val remoteSettings = SupabaseSyncService.fetchSettings(op)
            if (!remoteSettings.isNullOrEmpty()) {
                withContext(Dispatchers.Main) {
                    SettingsStore.loadFromSyncMap(remoteSettings)
                }
                anySuccess = true
            }
        } catch (e: Exception) { Log.e("CloudSync", "pullFromTables: settings failed", e) }

        try {
            val since = cursorFor(DeliveryStore.TABLE_NAME, db?.deliveryDao()?.countAll() ?: DeliveryStore.deliveries.size)
            val remoteDeliveries = retryOperation { SupabaseSyncService.fetchAllDeliveries(op, since) }
            if (remoteDeliveries != null) {
                if (remoteDeliveries.isNotEmpty()) {
                    withContext(Dispatchers.Main) { DeliveryStore.mergeRemoteDelta(remoteDeliveries, isFullPull = since == 0L) }
                    advanceCursor(DeliveryStore.TABLE_NAME, since, remoteDeliveries.maxOf { it.updatedAt })
                }
                anySuccess = true
            }
        } catch (e: Exception) { Log.e("CloudSync", "pullFromTables: deliveries failed", e) }

        try {
            val since = cursorFor(AuditLogStore.TABLE_NAME, db?.auditLogDao()?.countAll() ?: AuditLogStore.entries.size)
            val remoteAudit = retryOperation { SupabaseSyncService.fetchAllAuditEntries(op, since) }
            if (remoteAudit != null) {
                if (remoteAudit.isNotEmpty()) {
                    withContext(Dispatchers.Main) { AuditLogStore.mergeRemoteDelta(remoteAudit, isFullPull = since == 0L) }
                    advanceCursor(AuditLogStore.TABLE_NAME, since, remoteAudit.maxOf { it.updatedAt })
                }
                anySuccess = true
            }
        } catch (e: Exception) { Log.e("CloudSync", "pullFromTables: audit_log failed", e) }

        try {
            val since = cursorFor(ShiftStore.TABLE_NAME, db?.shiftDao()?.countAll() ?: ShiftStore.shifts.size)
            val remoteShifts = retryOperation { SupabaseSyncService.fetchAllShifts(op, since) }
            if (remoteShifts != null) {
                if (remoteShifts.isNotEmpty()) {
                    withContext(Dispatchers.Main) { ShiftStore.mergeRemoteDelta(remoteShifts, isFullPull = since == 0L) }
                    advanceCursor(ShiftStore.TABLE_NAME, since, remoteShifts.maxOf { it.updatedAt })
                }
                anySuccess = true
            }
        } catch (e: Exception) { Log.e("CloudSync", "pullFromTables: shifts failed", e) }

        try {
            val since = cursorFor(CheckStore.TABLE_NAME, db?.checkDao()?.countAll() ?: CheckStore.checks.size)
            val remoteChecks = retryOperation { SupabaseSyncService.fetchAllChecks(op, since) }
            if (remoteChecks != null) {
                if (remoteChecks.isNotEmpty()) {
                    withContext(Dispatchers.Main) { CheckStore.mergeRemoteDelta(remoteChecks, isFullPull = since == 0L) }
                    advanceCursor(CheckStore.TABLE_NAME, since, remoteChecks.maxOf { it.updatedAt })
                }
                anySuccess = true
            }
        } catch (e: Exception) { Log.e("CloudSync", "pullFromTables: checks failed", e) }

        try {
            val since = cursorFor(StockAdjustmentStore.TABLE_NAME, db?.stockAdjustmentDao()?.countAll() ?: StockAdjustmentStore.adjustments.size)
            val remoteAdjs = retryOperation { SupabaseSyncService.fetchAllStockAdjustments(op, since) }
            if (remoteAdjs != null) {
                if (remoteAdjs.isNotEmpty()) {
                    withContext(Dispatchers.Main) { StockAdjustmentStore.mergeRemoteDelta(remoteAdjs, isFullPull = since == 0L) }
                    advanceCursor(StockAdjustmentStore.TABLE_NAME, since, remoteAdjs.maxOf { it.updatedAt })
                }
                anySuccess = true
            }
        } catch (e: Exception) { Log.e("CloudSync", "pullFromTables: stock_adjustments failed", e) }

        try {
            val remoteUsers = retryOperation { SupabaseSyncService.fetchAllUsersBlocking(op) }
            if (!remoteUsers.isNullOrEmpty()) {
                withContext(Dispatchers.Main) {
                    UserAccountStore.replaceFromCloud(remoteUsers)
                    val currentId = CurrentUser.user?.id
                    if (!currentId.isNullOrBlank()) {
                        UserAccountStore.users
                            .firstOrNull { it.id == currentId }
                            ?.let { CurrentUser.user = it }
                    }
                }
                anySuccess = true
            }
        } catch (e: Exception) { Log.e("CloudSync", "pullFromTables: users failed", e) }

        anySuccess
    }

    suspend fun pull(context: Context): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseClient.isNetworkAvailable(context)) return@withContext false
        val dataJson = SupabaseClient.fetchSync(SYNC_ID) ?: return@withContext false
        val restored = StorePersistence.importAll(dataJson)
        if (restored) {
            withContext(Dispatchers.Main) {
                TransactionStore.loadFromDisk()
                ExpenseStore.loadFromDisk()
                InventoryStore.loadFromDisk()
                PartyStore.loadFromDisk()
                PaymentStore.loadFromDisk()
                DeliveryStore.loadFromDisk()
                AuditLogStore.loadFromDisk()
                ShiftStore.loadFromDisk()
                CheckStore.loadFromDisk()
                StockAdjustmentStore.loadFromDisk()
            }
        }
        restored
    }

    private suspend fun downloadMissingImages(context: Context) {
        val imageDir = File(context.filesDir, "product_images")
        if (!imageDir.exists()) imageDir.mkdirs()

        val productsNeedingImages = InventoryStore.products.filter { p ->
            !p.imageUrl.isNullOrBlank() &&
                (p.imagePath.isNullOrBlank() || !File(p.imagePath).exists())
        }
        if (productsNeedingImages.isEmpty()) return

        for (product in productsNeedingImages) {
            try {
                val bytes = SupabaseClient.downloadFileFromUrl(product.imageUrl) ?: continue
                val localFile = File(imageDir, "product_${product.id}.jpg")
                localFile.writeBytes(bytes)
                withContext(Dispatchers.Main) {
                    InventoryStore.updateImagePath(product.id, localFile.absolutePath)
                }
            } catch (e: Exception) {
                Log.e("CloudSync", "downloadMissingImages: failed for ${product.id}", e)
            }
        }
    }

    fun lastSyncLabel(): String {
        val sdf = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US)
        return sdf.format(Date())
    }

    private suspend fun <T> retryOperation(
        maxRetries: Int = 2,
        delayMs: Long = 1000,
        operation: suspend () -> T
    ): T? {
        repeat(maxRetries + 1) { attempt ->
            try {
                return operation()
            } catch (e: Exception) {
                if (attempt < maxRetries) {
                    kotlinx.coroutines.delay(delayMs * (attempt + 1))
                } else {
                    Log.e("CloudSync", "All retries failed", e)
                }
            }
        }
        return null
    }
}
