package com.cigshop.accounting.core.db

import android.content.Context
import android.util.Log
import java.util.concurrent.Executors

object LocalDatabaseManager {
    private const val TAG = "LocalDatabaseManager"

    @Volatile
    private var database: AppDatabase? = null

    private val writeExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "cigshop-room-writer").apply { isDaemon = true }
    }

    val isInitialized: Boolean
        get() = database != null

    val db: AppDatabase?
        get() = database

    fun init(context: Context) {
        if (database != null) return
        synchronized(this) {
            if (database == null) {
                val created = AppDatabase.create(context)
                database = created
                LegacyJsonToRoomMigrator.migrateIfNeeded(created)
                Log.d(TAG, "Room database initialized")
            }
        }
    }

    fun runWriteAsync(block: (AppDatabase) -> Unit) {
        val currentDb = database ?: return
        writeExecutor.execute {
            try {
                block(currentDb)
            } catch (e: Exception) {
                Log.e(TAG, "Async Room write failed: ${e.message}", e)
            }
        }
    }

    fun flushBlocking() {
        if (database == null) return
        try {
            writeExecutor.submit { }.get()
        } catch (e: Exception) {
            Log.e(TAG, "flushBlocking failed: ${e.message}", e)
        }
    }

    fun enqueueOutbox(tableName: String, recordId: String, operation: String, updatedAt: Long) {
        val now = System.currentTimeMillis()
        val key = "$tableName:$recordId"
        runWriteAsync { db ->
            db.syncOutboxDao().upsert(
                SyncOutboxEntity(
                    compositeKey = key,
                    tableName = tableName,
                    recordId = recordId,
                    operation = operation,
                    updatedAt = updatedAt,
                    createdAt = now
                )
            )
        }
    }

    fun markSynced(tableName: String, recordId: String, updatedAt: Long) {
        val key = "$tableName:$recordId"
        runWriteAsync { db ->
            db.syncOutboxDao().deleteIfNotNewer(key, updatedAt)
        }
    }

    fun clearAllData() {
        val currentDb = database ?: return
        flushBlocking()
        try {
            currentDb.runInTransaction {
                currentDb.transactionDao().deleteAll()
                currentDb.expenseDao().deleteAll()
                currentDb.productDao().deleteAll()
                currentDb.partyDao().deleteAll()
                currentDb.paymentDao().deleteAll()
                currentDb.deliveryDao().deleteAll()
                currentDb.auditLogDao().deleteAll()
                currentDb.shiftDao().deleteAll()
                currentDb.checkDao().deleteAll()
                currentDb.stockAdjustmentDao().deleteAll()
                currentDb.syncOutboxDao().deleteAll()
                currentDb.syncMetadataDao().deleteAll()
            }
        } catch (e: Exception) {
            Log.e(TAG, "clearAllData failed: ${e.message}", e)
        }
    }
}
