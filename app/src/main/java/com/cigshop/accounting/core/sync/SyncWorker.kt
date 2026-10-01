package com.cigshop.accounting.core.sync

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.cigshop.accounting.core.data.TransactionStore
import com.cigshop.accounting.core.data.ExpenseStore
import com.cigshop.accounting.core.data.InventoryStore
import com.cigshop.accounting.core.data.PartyStore
import com.cigshop.accounting.core.data.PaymentStore
import com.cigshop.accounting.core.data.DeliveryStore
import com.cigshop.accounting.core.data.AuditLogStore

class SyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            // Ensure data stores are loaded (may run after process death without MainActivity)
            ensureStoresLoaded()

            Log.d("SyncWorker", "Starting periodic sync...")
            val success = CloudSyncManager.sync(applicationContext, force = true)
            Log.d("SyncWorker", "Periodic sync completed: success=$success")
            if (success) Result.success() else Result.retry()
        } catch (e: Exception) {
            Log.e("SyncWorker", "Periodic sync failed", e)
            Result.retry()
        }
    }

    private fun ensureStoresLoaded() {
        if (TransactionStore.transactions.isEmpty()) TransactionStore.loadFromDisk()
        if (ExpenseStore.expenses.isEmpty()) ExpenseStore.loadFromDisk()
        if (InventoryStore.products.isEmpty()) InventoryStore.loadFromDisk()
        if (PartyStore.customers.isEmpty() && PartyStore.suppliers.isEmpty()) PartyStore.loadFromDisk()
        if (PaymentStore.payments.isEmpty()) PaymentStore.loadFromDisk()
        if (DeliveryStore.deliveries.isEmpty()) DeliveryStore.loadFromDisk()
        if (AuditLogStore.entries.isEmpty()) AuditLogStore.loadFromDisk()
    }
}
