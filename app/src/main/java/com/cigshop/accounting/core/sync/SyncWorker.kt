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
            // Ensure data stores & auth session are loaded (may run after process death without MainActivity)
            if (com.cigshop.accounting.core.auth.AuthSessionManager.currentSession == null) {
                com.cigshop.accounting.core.auth.AuthSessionManager.loadFromDisk()
            }
            if (com.cigshop.accounting.core.auth.UserAccountStore.users.isEmpty()) {
                com.cigshop.accounting.core.auth.UserAccountStore.loadFromDisk()
            }
            val session = com.cigshop.accounting.core.auth.AuthSessionManager.currentSession
            if (com.cigshop.accounting.core.auth.CurrentUser.user == null && session != null) {
                com.cigshop.accounting.core.auth.CurrentUser.user =
                    com.cigshop.accounting.core.auth.UserAccountStore.users.firstOrNull { it.phone == session.userPhone }
            }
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
