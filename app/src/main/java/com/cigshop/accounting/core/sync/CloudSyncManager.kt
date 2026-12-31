package com.cigshop.accounting.core.sync

import android.content.Context
import android.util.Log
import com.cigshop.accounting.core.data.*
import com.cigshop.accounting.core.persistence.StorePersistence
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CloudSyncManager {
    private const val SYNC_ID = "cigshop_backup"
    private var lastSyncTime: Long = 0L
    private const val MIN_SYNC_INTERVAL_MS = 30_000L // 30 seconds minimum between syncs

    /**
     * Full sync: push local data then pull remote data.
     * Rate-limited to once per [MIN_SYNC_INTERVAL_MS] unless [force] is true.
     * Free plan users cannot sync to cloud.
     */
    suspend fun sync(context: Context, force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!force && now - lastSyncTime < MIN_SYNC_INTERVAL_MS) {
            Log.d("CloudSync", "sync: rate-limited, skipping")
            return@withContext false
        }
        val netOk = SupabaseClient.isNetworkAvailable(context)
        Log.d("CloudSync", "sync: networkAvailable=$netOk")
        if (!netOk || !SupabaseClient.isConfigured() || !com.cigshop.accounting.core.auth.AuthSessionManager.ensureValidTokenBlocking()) {
            return@withContext false
        }

        // Refresh subscription status on each sync
        val op = com.cigshop.accounting.core.auth.CurrentUser.ownerPhone
        Log.d("CloudSync", "sync: ownerPhone='$op'")
        if (op.isNotBlank()) {
            com.cigshop.accounting.core.subscription.SubscriptionManager.fetchFromCloud(op)
            com.cigshop.accounting.core.subscription.FeatureFlagManager.fetchFlags()
        }

        // Free plan: skip cloud sync
        // TODO: Re-enable once subscription system is fully deployed
        // if (!com.cigshop.accounting.core.subscription.SubscriptionManager.canSync()) {
        //     Log.d("CloudSync", "sync: free plan, skipping cloud sync")
        //     return@withContext false
        // }

        lastSyncTime = now
        val pushOk = push(context)
        Log.d("CloudSync", "sync: push result=$pushOk")
        val pullOk = pullFromTables(context)
        Log.d("CloudSync", "sync: pull result=$pullOk")
        pushOk || pullOk
    }

    /**
     * Push all store data to Supabase. Returns true on success.
     */
    suspend fun push(context: Context): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseClient.isNetworkAvailable(context) || !SupabaseClient.isConfigured()) return@withContext false
        if (!com.cigshop.accounting.core.auth.AuthSessionManager.ensureValidTokenBlocking()) return@withContext false
        val op = com.cigshop.accounting.core.auth.CurrentUser.ownerPhone
        if (op.isBlank()) {
            Log.w("CloudSync", "push: ownerPhone is blank — aborting to prevent data leakage")
            return@withContext false
        }
        Log.d("CloudSync", "push: ownerPhone='$op', products=${com.cigshop.accounting.core.data.InventoryStore.products.size}, txs=${com.cigshop.accounting.core.data.TransactionStore.transactions.size}")
        val allData = StorePersistence.exportAll()
        val syncId = if (op.isNotBlank()) "cigshop_backup_$op" else SYNC_ID
        val blobResult = SupabaseClient.upsertSync(syncId, allData)
        Log.d("CloudSync", "push: upsertSync($syncId) result=$blobResult")
        var corePushSuccess = false
        // Push individual products so the products TABLE is up-to-date before pull
        try {
            retryOperation {
                SupabaseSyncService.pushAllProducts(
                    com.cigshop.accounting.core.data.InventoryStore.products.toList(), op
                )
            }
            corePushSuccess = true
            Log.d("CloudSync", "push: pushed ${com.cigshop.accounting.core.data.InventoryStore.products.size} products individually")
        } catch (e: Exception) { Log.e("CloudSync", "push: pushAllProducts failed", e) }
        // Push individual transactions
        try {
            retryOperation { SupabaseSyncService.pushAllTransactions(TransactionStore.transactions.toList(), op) }
            corePushSuccess = true
            Log.d("CloudSync", "push: pushed ${TransactionStore.transactions.size} transactions individually")
        } catch (e: Exception) { Log.e("CloudSync", "push: pushAllTransactions failed", e) }

        // Push individual expenses
        try {
            retryOperation { SupabaseSyncService.pushAllExpenses(ExpenseStore.expenses.toList(), op) }
            corePushSuccess = true
            Log.d("CloudSync", "push: pushed ${ExpenseStore.expenses.size} expenses individually")
        } catch (e: Exception) { Log.e("CloudSync", "push: pushAllExpenses failed", e) }

        // Push individual parties
        try {
            val allParties = PartyStore.customers.toList() + PartyStore.suppliers.toList()
            retryOperation { SupabaseSyncService.pushAllParties(allParties, op) }
            corePushSuccess = true
            Log.d("CloudSync", "push: pushed ${allParties.size} parties individually")
        } catch (e: Exception) { Log.e("CloudSync", "push: pushAllParties failed", e) }

        // Push individual payments
        try {
            retryOperation { SupabaseSyncService.pushAllPayments(PaymentStore.payments.toList(), op) }
            corePushSuccess = true
            Log.d("CloudSync", "push: pushed ${PaymentStore.payments.size} payments individually")
        } catch (e: Exception) { Log.e("CloudSync", "push: pushAllPayments failed", e) }

        // Push deliveries
        try {
            retryOperation { SupabaseSyncService.pushAllDeliveries(DeliveryStore.deliveries.toList(), op) }
            corePushSuccess = true
            Log.d("CloudSync", "push: pushed ${DeliveryStore.deliveries.size} deliveries individually")
        } catch (e: Exception) { Log.e("CloudSync", "push: pushAllDeliveries failed", e) }

        // Push audit log
        try {
            retryOperation { SupabaseSyncService.pushAllAuditEntries(AuditLogStore.entries.toList(), op) }
            corePushSuccess = true
            Log.d("CloudSync", "push: pushed ${AuditLogStore.entries.size} audit entries individually")
        } catch (e: Exception) { Log.e("CloudSync", "push: pushAllAuditEntries failed", e) }

        // Also push settings
        com.cigshop.accounting.feature.settings.SettingsStore.syncToCloud()
        blobResult || corePushSuccess
    }

    /**
     * Pull from individual Supabase tables and merge into local stores.
     * Merges by ID: remote records that don't exist locally are added.
     * If local is empty (new device), replaces entirely.
     */
    suspend fun pullFromTables(context: Context): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseClient.isNetworkAvailable(context) || !SupabaseClient.isConfigured()) return@withContext false
        if (!com.cigshop.accounting.core.auth.AuthSessionManager.ensureValidTokenBlocking()) return@withContext false
        val op = com.cigshop.accounting.core.auth.CurrentUser.ownerPhone
        var anySuccess = false

        try {
            retryOperation {
                val remoteTx = SupabaseSyncService.fetchAllTransactions(op)
                if (remoteTx != null && remoteTx.isNotEmpty()) {
                    withContext(Dispatchers.Main) { TransactionStore.mergeRemote(remoteTx) }
                    anySuccess = true
                    Log.d("CloudSync", "pullFromTables: merged ${remoteTx.size} transactions")
                } else {
                    Log.w("CloudSync", "pullFromTables: transactions null=${remoteTx == null}, size=${remoteTx?.size ?: -1}")
                }
            }
        } catch (e: Exception) { Log.e("CloudSync", "pullFromTables: transactions failed", e) }

        try {
            retryOperation {
                val remoteExp = SupabaseSyncService.fetchAllExpenses(op)
                if (remoteExp != null && remoteExp.isNotEmpty()) {
                    withContext(Dispatchers.Main) { ExpenseStore.mergeRemote(remoteExp) }
                    anySuccess = true
                    Log.d("CloudSync", "pullFromTables: merged ${remoteExp.size} expenses")
                } else {
                    Log.w("CloudSync", "pullFromTables: expenses null=${remoteExp == null}, size=${remoteExp?.size ?: -1}")
                }
            }
        } catch (e: Exception) { Log.e("CloudSync", "pullFromTables: expenses failed", e) }

        try {
            retryOperation {
                val remoteProd = SupabaseSyncService.fetchAllProducts(op)
                if (remoteProd != null && remoteProd.isNotEmpty()) {
                    withContext(Dispatchers.Main) { InventoryStore.mergeRemote(remoteProd) }
                    anySuccess = true
                    Log.d("CloudSync", "pullFromTables: merged ${remoteProd.size} products")
                }
            }
            // Download images that exist on cloud but not locally
            downloadMissingImages(context)
        } catch (e: Exception) { Log.e("CloudSync", "pullFromTables: products failed", e) }

        try {
            retryOperation {
                val remoteParties = SupabaseSyncService.fetchAllParties(op)
                if (remoteParties != null && remoteParties.isNotEmpty()) {
                    withContext(Dispatchers.Main) { PartyStore.mergeRemote(remoteParties) }
                    anySuccess = true
                    Log.d("CloudSync", "pullFromTables: merged ${remoteParties.size} parties")
                }
            }
        } catch (e: Exception) { Log.e("CloudSync", "pullFromTables: parties failed", e) }

        try {
            retryOperation {
                val remotePay = SupabaseSyncService.fetchAllPayments(op)
                if (remotePay != null && remotePay.isNotEmpty()) {
                    withContext(Dispatchers.Main) { PaymentStore.mergeRemote(remotePay) }
                    anySuccess = true
                    Log.d("CloudSync", "pullFromTables: merged ${remotePay.size} payments")
                } else {
                    Log.w("CloudSync", "pullFromTables: payments null=${remotePay == null}, size=${remotePay?.size ?: -1}")
                }
            }
        } catch (e: Exception) { Log.e("CloudSync", "pullFromTables: payments failed", e) }

        // Pull settings
        try {
            val remoteSettings = SupabaseSyncService.fetchSettings(op)
            if (remoteSettings != null && remoteSettings.isNotEmpty()) {
                withContext(Dispatchers.Main) {
                    com.cigshop.accounting.feature.settings.SettingsStore.loadFromSyncMap(remoteSettings)
                }
                anySuccess = true
                Log.d("CloudSync", "pullFromTables: merged ${remoteSettings.size} settings")
            }
        } catch (e: Exception) { Log.e("CloudSync", "pullFromTables: settings failed", e) }

        // Pull deliveries
        try {
            retryOperation {
                val remoteDeliveries = SupabaseSyncService.fetchAllDeliveries(op)
                if (remoteDeliveries != null && remoteDeliveries.isNotEmpty()) {
                    withContext(Dispatchers.Main) { DeliveryStore.mergeRemote(remoteDeliveries) }
                    anySuccess = true
                    Log.d("CloudSync", "pullFromTables: merged ${remoteDeliveries.size} deliveries")
                }
            }
        } catch (e: Exception) { Log.e("CloudSync", "pullFromTables: deliveries failed", e) }

        // Pull audit log
        try {
            retryOperation {
                val remoteAudit = SupabaseSyncService.fetchAllAuditEntries(op)
                if (remoteAudit != null && remoteAudit.isNotEmpty()) {
                    withContext(Dispatchers.Main) { AuditLogStore.mergeRemote(remoteAudit) }
                    anySuccess = true
                    Log.d("CloudSync", "pullFromTables: merged ${remoteAudit.size} audit entries")
                }
            }
        } catch (e: Exception) { Log.e("CloudSync", "pullFromTables: audit_log failed", e) }

        // Pull users (refresh during sync, not just on startup)
        try {
            retryOperation {
                val remoteUsers = SupabaseSyncService.fetchAllUsersBlocking(op)
                if (remoteUsers != null && remoteUsers.isNotEmpty()) {
                    withContext(Dispatchers.Main) {
                        com.cigshop.accounting.core.auth.UserAccountStore.replaceFromCloud(remoteUsers)
                        val currentId = com.cigshop.accounting.core.auth.CurrentUser.user?.id
                        if (!currentId.isNullOrBlank()) {
                            com.cigshop.accounting.core.auth.UserAccountStore.users
                                .firstOrNull { it.id == currentId }
                                ?.let { com.cigshop.accounting.core.auth.CurrentUser.user = it }
                        }
                    }
                    anySuccess = true
                    Log.d("CloudSync", "pullFromTables: merged ${remoteUsers.size} users")
                }
            }
        } catch (e: Exception) { Log.e("CloudSync", "pullFromTables: users failed", e) }

        anySuccess
    }

    /**
     * Pull from the app_sync backup blob (legacy/fallback).
     */
    suspend fun pull(context: Context): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseClient.isNetworkAvailable(context)) {
            Log.w("CloudSync", "pull: no network")
            return@withContext false
        }
        val dataJson = SupabaseClient.fetchSync(SYNC_ID)
        if (dataJson == null) {
            Log.w("CloudSync", "pull: fetchSync returned null")
            return@withContext false
        }
        Log.d("CloudSync", "pull: got data, length=${dataJson.length}")
        val restored = StorePersistence.importAll(dataJson)
        Log.d("CloudSync", "pull: importAll result=$restored")
        if (restored) {
            withContext(Dispatchers.Main) {
                TransactionStore.loadFromDisk()
                ExpenseStore.loadFromDisk()
                InventoryStore.loadFromDisk()
                PartyStore.loadFromDisk()
                PaymentStore.loadFromDisk()
            }
        }
        restored
    }

    /**
     * Download product images that exist on cloud but not locally.
     * Saves to app-internal storage (invisible to gallery/media apps).
     */
    private suspend fun downloadMissingImages(context: Context) {
        val imageDir = File(context.filesDir, "product_images")
        if (!imageDir.exists()) imageDir.mkdirs()

        val productsNeedingImages = InventoryStore.products.filter { p ->
            !p.imageUrl.isNullOrBlank() &&
                (p.imagePath.isNullOrBlank() || !File(p.imagePath).exists())
        }
        if (productsNeedingImages.isEmpty()) return
        Log.d("CloudSync", "downloadMissingImages: ${productsNeedingImages.size} images to download")

        for (product in productsNeedingImages) {
            try {
                val bytes = SupabaseClient.downloadFileFromUrl(product.imageUrl) ?: continue
                val localFile = File(imageDir, "product_${product.id}.jpg")
                localFile.writeBytes(bytes)
                withContext(Dispatchers.Main) {
                    InventoryStore.updateImagePath(product.id, localFile.absolutePath)
                }
                Log.d("CloudSync", "downloadMissingImages: saved ${product.id}")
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
                    Log.w("CloudSync", "Retry ${attempt + 1}/$maxRetries", e)
                } else {
                    Log.e("CloudSync", "All retries failed", e)
                }
            }
        }
        return null
    }
}
