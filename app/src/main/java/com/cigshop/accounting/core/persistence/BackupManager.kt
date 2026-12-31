package com.cigshop.accounting.core.persistence

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.cigshop.accounting.core.data.*
import com.cigshop.accounting.core.db.EntityMappers.toDomain
import com.cigshop.accounting.core.db.EntityMappers.toEntity
import com.cigshop.accounting.core.db.LocalDatabaseManager
import com.cigshop.accounting.core.db.SyncMetadataEntity
import com.cigshop.accounting.core.db.SyncOutboxEntity
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.BufferedReader
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object BackupManager {
    private val backupGson: Gson get() = StorePersistence.gson

    fun createBackupJson(): String {
        LocalDatabaseManager.flushBlocking()
        val allData = mutableMapOf<String, String>()
        // Include non-operational settings keys from StorePersistence (excludes auth_session)
        try {
            val existing: Map<String, String>? = backupGson.fromJson(
                StorePersistence.exportAll(),
                object : TypeToken<Map<String, String>>() {}.type
            )
            if (existing != null) allData.putAll(existing)
        } catch (_: Exception) {}

        val db = LocalDatabaseManager.db
        if (db != null) {
            val txs = db.transactionDao().getActiveAll().map { it.toDomain() }
            val exps = db.expenseDao().getActiveAll().map { it.toDomain() }
            val prods = db.productDao().getActiveAll().map { it.toDomain() }
            val parties = db.partyDao().getActiveAll().map { it.toDomain() }
            val pays = db.paymentDao().getActiveAll().map { it.toDomain() }
            val dels = db.deliveryDao().getActiveAll().map { it.toDomain() }
            val audits = db.auditLogDao().getActiveAll().map { it.toDomain() }
            val shifts = db.shiftDao().getActiveAll().map { it.toDomain() }
            val chks = db.checkDao().getActiveAll().map { it.toDomain() }
            val adjs = db.stockAdjustmentDao().getActiveAll().map { it.toDomain() }

            allData["transactions"] = backupGson.toJson(txs)
            allData["expenses"] = backupGson.toJson(exps)
            allData["inventory"] = backupGson.toJson(prods)
            allData["customers"] = backupGson.toJson(parties.filter { it.type == PartyKind.CUSTOMER })
            allData["suppliers"] = backupGson.toJson(parties.filter { it.type == PartyKind.SUPPLIER })
            allData["payments"] = backupGson.toJson(pays)
            allData["deliveries"] = backupGson.toJson(dels)
            allData["audit_log"] = backupGson.toJson(audits)
            allData["shifts"] = backupGson.toJson(shifts)
            allData["checks"] = backupGson.toJson(chks)
            allData["stock_adjustments"] = backupGson.toJson(adjs)
        }
        return backupGson.toJson(allData)
    }

    fun shareBackup(context: Context) {
        val json = createBackupJson()
        val sdf = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US)
        val filename = "CIGShop_backup_${sdf.format(Date())}.json"
        val file = java.io.File(context.cacheDir, filename)
        file.writeText(json)
        val uri = androidx.core.content.FileProvider.getUriForFile(
            context, "${context.packageName}.fileprovider", file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "نسخة احتياطية — CIGShop")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "حفظ النسخة الاحتياطية"))
    }

    fun restoreFromUri(context: Context, uri: Uri): Boolean {
        return try {
            val inputStream = context.contentResolver.openInputStream(uri)
            val reader = BufferedReader(InputStreamReader(inputStream))
            val json = reader.readText()
            reader.close()

            val result = StorePersistence.importAll(json)
            if (result) {
                importIntoRoomFromJson(json)
                reloadAllStores()
            }
            result
        } catch (_: Exception) { false }
    }

    private fun importIntoRoomFromJson(json: String) {
        val db = LocalDatabaseManager.db ?: return
        LocalDatabaseManager.flushBlocking()
        val allData: Map<String, String> = backupGson.fromJson(
            json,
            object : TypeToken<Map<String, String>>() {}.type
        ) ?: return

        fun <T> parseList(key: String, type: java.lang.reflect.Type): List<T> {
            val raw = allData[key] ?: return emptyList()
            return try { backupGson.fromJson<List<T>>(raw, type) ?: emptyList() } catch (_: Exception) { emptyList() }
        }

        val now = System.currentTimeMillis()
        val txs: List<TxItem> = parseList("transactions", object : TypeToken<List<TxItem>>() {}.type)
        val exps: List<ExpItem> = parseList("expenses", object : TypeToken<List<ExpItem>>() {}.type)
        val prods: List<ProductItem> = parseList("inventory", object : TypeToken<List<ProductItem>>() {}.type)
        val custs: List<Party> = parseList("customers", object : TypeToken<List<Party>>() {}.type)
        val supps: List<Party> = parseList("suppliers", object : TypeToken<List<Party>>() {}.type)
        val pays: List<PaymentRecord> = parseList("payments", object : TypeToken<List<PaymentRecord>>() {}.type)
        val dels: List<DeliveryItem> = parseList("deliveries", object : TypeToken<List<DeliveryItem>>() {}.type)
        val audits: List<AuditEntry> = parseList("audit_log", object : TypeToken<List<AuditEntry>>() {}.type)
        val shifts: List<ShiftItem> = parseList("shifts", object : TypeToken<List<ShiftItem>>() {}.type)
        val chks: List<CheckItem> = parseList("checks", object : TypeToken<List<CheckItem>>() {}.type)
        val adjs: List<StockAdjustmentItem> = parseList("stock_adjustments", object : TypeToken<List<StockAdjustmentItem>>() {}.type)

        db.runInTransaction {
            db.transactionDao().deleteAll()
            db.expenseDao().deleteAll()
            db.productDao().deleteAll()
            db.partyDao().deleteAll()
            db.paymentDao().deleteAll()
            db.deliveryDao().deleteAll()
            db.auditLogDao().deleteAll()
            db.shiftDao().deleteAll()
            db.checkDao().deleteAll()
            db.stockAdjustmentDao().deleteAll()
            db.syncOutboxDao().deleteAll()
            db.syncMetadataDao().deleteAll()

            if (txs.isNotEmpty()) db.transactionDao().upsertAll(txs.map { it.toEntity() })
            if (exps.isNotEmpty()) db.expenseDao().upsertAll(exps.map { it.toEntity() })
            if (prods.isNotEmpty()) db.productDao().upsertAll(prods.map { it.toEntity() })
            val allParties = custs + supps
            if (allParties.isNotEmpty()) db.partyDao().upsertAll(allParties.map { it.toEntity() })
            if (pays.isNotEmpty()) db.paymentDao().upsertAll(pays.map { it.toEntity() })
            if (dels.isNotEmpty()) db.deliveryDao().upsertAll(dels.map { it.toEntity() })
            if (audits.isNotEmpty()) db.auditLogDao().upsertAll(audits.map { it.toEntity() })
            if (shifts.isNotEmpty()) db.shiftDao().upsertAll(shifts.map { it.toEntity() })
            if (chks.isNotEmpty()) db.checkDao().upsertAll(chks.map { it.toEntity() })
            if (adjs.isNotEmpty()) db.stockAdjustmentDao().upsertAll(adjs.map { it.toEntity() })

            // Queue restored records for upload on next sync
            txs.forEach { db.syncOutboxDao().upsert(SyncOutboxEntity("transactions:${it.id}", "transactions", it.id, "UPSERT", it.updatedAt, now)) }
            exps.forEach { db.syncOutboxDao().upsert(SyncOutboxEntity("expenses:${it.id}", "expenses", it.id, "UPSERT", it.updatedAt, now)) }
            prods.forEach { db.syncOutboxDao().upsert(SyncOutboxEntity("products:${it.id}", "products", it.id, "UPSERT", it.updatedAt, now)) }
            allParties.forEach { db.syncOutboxDao().upsert(SyncOutboxEntity("parties:${it.id}", "parties", it.id, "UPSERT", it.updatedAt, now)) }
            pays.forEach { db.syncOutboxDao().upsert(SyncOutboxEntity("payments:${it.id}", "payments", it.id, "UPSERT", it.updatedAt, now)) }
            dels.forEach { db.syncOutboxDao().upsert(SyncOutboxEntity("deliveries:${it.id}", "deliveries", it.id, "UPSERT", it.updatedAt, now)) }
            audits.forEach { db.syncOutboxDao().upsert(SyncOutboxEntity("audit_log:${it.id}", "audit_log", it.id, "UPSERT", it.updatedAt, now)) }
            shifts.forEach { db.syncOutboxDao().upsert(SyncOutboxEntity("shifts:${it.id}", "shifts", it.id, "UPSERT", it.updatedAt, now)) }
            chks.forEach { db.syncOutboxDao().upsert(SyncOutboxEntity("checks:${it.id}", "checks", it.id, "UPSERT", it.updatedAt, now)) }
            adjs.forEach { db.syncOutboxDao().upsert(SyncOutboxEntity("stock_adjustments:${it.id}", "stock_adjustments", it.id, "UPSERT", it.updatedAt, now)) }

            db.syncMetadataDao().upsert(SyncMetadataEntity("initial_push", lastPushedAt = now))
        }
        StorePersistence.save("room_v1_migrated", true)
    }

    private fun reloadAllStores() {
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

    fun clearAllData() {
        LocalDatabaseManager.clearAllData()
        StorePersistence.clearAll()
        clearInMemoryStores()
    }

    fun clearAllDataExceptUsers() {
        LocalDatabaseManager.clearAllData()
        StorePersistence.clearAllExceptUsers()
        clearInMemoryStores()
    }

    private fun clearInMemoryStores() {
        TransactionStore.transactions.clear()
        ExpenseStore.expenses.clear()
        ShiftStore.shifts.clear()
        CheckStore.checks.clear()
        StockAdjustmentStore.adjustments.clear()
        InventoryStore.products.clear()
        PartyStore.customers.clear()
        PartyStore.suppliers.clear()
        PaymentStore.payments.clear()
        DeliveryStore.deliveries.clear()
        AuditLogStore.entries.clear()
        PartyStore.ensureCashCustomer()
        PartyStore.ensureCashSupplier()
    }
}
