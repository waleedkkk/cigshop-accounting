package com.cigshop.accounting.core.db

import android.util.Log
import com.cigshop.accounting.core.data.AuditEntry
import com.cigshop.accounting.core.data.DeliveryItem
import com.cigshop.accounting.core.data.ExpItem
import com.cigshop.accounting.core.data.Party
import com.cigshop.accounting.core.data.PaymentRecord
import com.cigshop.accounting.core.data.ProductItem
import com.cigshop.accounting.core.data.TxItem
import com.cigshop.accounting.core.db.EntityMappers.toEntity
import com.cigshop.accounting.core.persistence.StorePersistence

object LegacyJsonToRoomMigrator {
    private const val TAG = "RoomMigrator"
    private const val MIGRATED_KEY = "room_v1_migrated"

    fun migrateIfNeeded(db: AppDatabase) {
        if (StorePersistence.load<Boolean>(MIGRATED_KEY) == true) return
        try {
            val transactions = StorePersistence.load<List<TxItem>>("transactions").orEmpty()
            val expenses = StorePersistence.load<List<ExpItem>>("expenses").orEmpty()
            val products = StorePersistence.load<List<ProductItem>>("inventory")
                ?.takeIf { it.isNotEmpty() }
                ?: StorePersistence.load<List<ProductItem>>("inventory_backup").orEmpty()
            val customers = StorePersistence.load<List<Party>>("customers").orEmpty()
            val suppliers = StorePersistence.load<List<Party>>("suppliers").orEmpty()
            val payments = StorePersistence.load<List<PaymentRecord>>("payments").orEmpty()
            val deliveries = StorePersistence.load<List<DeliveryItem>>("deliveries").orEmpty()
            val auditEntries = StorePersistence.load<List<AuditEntry>>("audit_log").orEmpty()

            db.runInTransaction {
                if (transactions.isNotEmpty()) {
                    db.transactionDao().upsertAll(transactions.map { it.toEntity() })
                }
                if (expenses.isNotEmpty()) {
                    db.expenseDao().upsertAll(expenses.map { it.toEntity() })
                }
                if (products.isNotEmpty()) {
                    db.productDao().upsertAll(products.map { it.toEntity() })
                }
                val allParties = customers + suppliers
                if (allParties.isNotEmpty()) {
                    db.partyDao().upsertAll(allParties.map { it.toEntity() })
                }
                if (payments.isNotEmpty()) {
                    db.paymentDao().upsertAll(payments.map { it.toEntity() })
                }
                if (deliveries.isNotEmpty()) {
                    db.deliveryDao().upsertAll(deliveries.map { it.toEntity() })
                }
                if (auditEntries.isNotEmpty()) {
                    db.auditLogDao().upsertAll(auditEntries.map { it.toEntity() })
                }
            }

            StorePersistence.save(MIGRATED_KEY, true)
            Log.i(
                TAG,
                "Migrated legacy JSON -> Room: tx=${transactions.size}, exp=${expenses.size}, " +
                    "prod=${products.size}, parties=${customers.size + suppliers.size}, " +
                    "pay=${payments.size}, del=${deliveries.size}, audit=${auditEntries.size}"
            )
        } catch (e: Exception) {
            Log.e(TAG, "Legacy JSON -> Room migration failed: ${e.message}", e)
        }
    }
}
