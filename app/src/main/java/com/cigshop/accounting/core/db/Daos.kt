package com.cigshop.accounting.core.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions WHERE deletedAt IS NULL")
    fun getActiveAll(): List<TransactionEntity>

    @Query("SELECT * FROM transactions")
    fun getAllIncludingDeleted(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    fun getById(id: String): TransactionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsert(entity: TransactionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertAll(entities: List<TransactionEntity>)

    @Query("UPDATE transactions SET deletedAt = :deletedAt, updatedAt = :updatedAt WHERE id = :id")
    fun softDelete(id: String, deletedAt: Long, updatedAt: Long)

    @Query("SELECT COUNT(*) FROM transactions")
    fun countAll(): Int

    @Query("DELETE FROM transactions")
    fun deleteAll()
}

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses WHERE deletedAt IS NULL")
    fun getActiveAll(): List<ExpenseEntity>

    @Query("SELECT * FROM expenses")
    fun getAllIncludingDeleted(): List<ExpenseEntity>

    @Query("SELECT * FROM expenses WHERE id = :id LIMIT 1")
    fun getById(id: String): ExpenseEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsert(entity: ExpenseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertAll(entities: List<ExpenseEntity>)

    @Query("UPDATE expenses SET deletedAt = :deletedAt, updatedAt = :updatedAt WHERE id = :id")
    fun softDelete(id: String, deletedAt: Long, updatedAt: Long)

    @Query("SELECT COUNT(*) FROM expenses")
    fun countAll(): Int

    @Query("DELETE FROM expenses")
    fun deleteAll()
}

@Dao
interface ProductDao {
    @Query("SELECT * FROM products WHERE deletedAt IS NULL")
    fun getActiveAll(): List<ProductEntity>

    @Query("SELECT * FROM products")
    fun getAllIncludingDeleted(): List<ProductEntity>

    @Query("SELECT * FROM products WHERE id = :id LIMIT 1")
    fun getById(id: String): ProductEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsert(entity: ProductEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertAll(entities: List<ProductEntity>)

    @Query("UPDATE products SET deletedAt = :deletedAt, updatedAt = :updatedAt WHERE id = :id")
    fun softDelete(id: String, deletedAt: Long, updatedAt: Long)

    @Query("SELECT COUNT(*) FROM products")
    fun countAll(): Int

    @Query("DELETE FROM products")
    fun deleteAll()
}

@Dao
interface PartyDao {
    @Query("SELECT * FROM parties WHERE deletedAt IS NULL AND type = :type")
    fun getActiveByType(type: String): List<PartyEntity>

    @Query("SELECT * FROM parties WHERE deletedAt IS NULL")
    fun getActiveAll(): List<PartyEntity>

    @Query("SELECT * FROM parties")
    fun getAllIncludingDeleted(): List<PartyEntity>

    @Query("SELECT * FROM parties WHERE id = :id LIMIT 1")
    fun getById(id: String): PartyEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsert(entity: PartyEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertAll(entities: List<PartyEntity>)

    @Query("UPDATE parties SET deletedAt = :deletedAt, updatedAt = :updatedAt WHERE id = :id")
    fun softDelete(id: String, deletedAt: Long, updatedAt: Long)

    @Query("SELECT COUNT(*) FROM parties")
    fun countAll(): Int

    @Query("DELETE FROM parties")
    fun deleteAll()
}

@Dao
interface PaymentDao {
    @Query("SELECT * FROM payments WHERE deletedAt IS NULL")
    fun getActiveAll(): List<PaymentEntity>

    @Query("SELECT * FROM payments")
    fun getAllIncludingDeleted(): List<PaymentEntity>

    @Query("SELECT * FROM payments WHERE id = :id LIMIT 1")
    fun getById(id: String): PaymentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsert(entity: PaymentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertAll(entities: List<PaymentEntity>)

    @Query("UPDATE payments SET deletedAt = :deletedAt, updatedAt = :updatedAt WHERE id = :id")
    fun softDelete(id: String, deletedAt: Long, updatedAt: Long)

    @Query("SELECT COUNT(*) FROM payments")
    fun countAll(): Int

    @Query("DELETE FROM payments")
    fun deleteAll()
}

@Dao
interface DeliveryDao {
    @Query("SELECT * FROM deliveries WHERE deletedAt IS NULL")
    fun getActiveAll(): List<DeliveryEntity>

    @Query("SELECT * FROM deliveries")
    fun getAllIncludingDeleted(): List<DeliveryEntity>

    @Query("SELECT * FROM deliveries WHERE id = :id LIMIT 1")
    fun getById(id: String): DeliveryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsert(entity: DeliveryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertAll(entities: List<DeliveryEntity>)

    @Query("UPDATE deliveries SET deletedAt = :deletedAt, updatedAt = :updatedAt WHERE id = :id")
    fun softDelete(id: String, deletedAt: Long, updatedAt: Long)

    @Query("SELECT COUNT(*) FROM deliveries")
    fun countAll(): Int

    @Query("DELETE FROM deliveries")
    fun deleteAll()
}

@Dao
interface AuditLogDao {
    @Query("SELECT * FROM audit_log WHERE deletedAt IS NULL ORDER BY updatedAt DESC LIMIT 500")
    fun getActiveAll(): List<AuditEntryEntity>

    @Query("SELECT * FROM audit_log")
    fun getAllIncludingDeleted(): List<AuditEntryEntity>

    @Query("SELECT * FROM audit_log WHERE id = :id LIMIT 1")
    fun getById(id: String): AuditEntryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsert(entity: AuditEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertAll(entities: List<AuditEntryEntity>)

    @Query("UPDATE audit_log SET deletedAt = :deletedAt, updatedAt = :updatedAt WHERE id = :id")
    fun softDelete(id: String, deletedAt: Long, updatedAt: Long)

    @Query("SELECT COUNT(*) FROM audit_log")
    fun countAll(): Int

    @Query("DELETE FROM audit_log")
    fun deleteAll()
}

@Dao
interface ShiftDao {
    @Query("SELECT * FROM shifts WHERE deletedAt IS NULL ORDER BY openedAt DESC")
    fun getActiveAll(): List<ShiftEntity>

    @Query("SELECT * FROM shifts")
    fun getAllIncludingDeleted(): List<ShiftEntity>

    @Query("SELECT * FROM shifts WHERE id = :id LIMIT 1")
    fun getById(id: String): ShiftEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsert(entity: ShiftEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertAll(entities: List<ShiftEntity>)

    @Query("UPDATE shifts SET deletedAt = :deletedAt, updatedAt = :updatedAt WHERE id = :id")
    fun softDelete(id: String, deletedAt: Long, updatedAt: Long)

    @Query("SELECT COUNT(*) FROM shifts")
    fun countAll(): Int

    @Query("DELETE FROM shifts")
    fun deleteAll()
}

@Dao
interface CheckDao {
    @Query("SELECT * FROM checks WHERE deletedAt IS NULL")
    fun getActiveAll(): List<CheckEntity>

    @Query("SELECT * FROM checks")
    fun getAllIncludingDeleted(): List<CheckEntity>

    @Query("SELECT * FROM checks WHERE id = :id LIMIT 1")
    fun getById(id: String): CheckEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsert(entity: CheckEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertAll(entities: List<CheckEntity>)

    @Query("UPDATE checks SET deletedAt = :deletedAt, updatedAt = :updatedAt WHERE id = :id")
    fun softDelete(id: String, deletedAt: Long, updatedAt: Long)

    @Query("SELECT COUNT(*) FROM checks")
    fun countAll(): Int

    @Query("DELETE FROM checks")
    fun deleteAll()
}

@Dao
interface StockAdjustmentDao {
    @Query("SELECT * FROM stock_adjustments WHERE deletedAt IS NULL ORDER BY updatedAt DESC")
    fun getActiveAll(): List<StockAdjustmentEntity>

    @Query("SELECT * FROM stock_adjustments")
    fun getAllIncludingDeleted(): List<StockAdjustmentEntity>

    @Query("SELECT * FROM stock_adjustments WHERE id = :id LIMIT 1")
    fun getById(id: String): StockAdjustmentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsert(entity: StockAdjustmentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertAll(entities: List<StockAdjustmentEntity>)

    @Query("UPDATE stock_adjustments SET deletedAt = :deletedAt, updatedAt = :updatedAt WHERE id = :id")
    fun softDelete(id: String, deletedAt: Long, updatedAt: Long)

    @Query("SELECT COUNT(*) FROM stock_adjustments")
    fun countAll(): Int

    @Query("DELETE FROM stock_adjustments")
    fun deleteAll()
}

@Dao
interface SyncOutboxDao {
    @Query("SELECT * FROM sync_outbox ORDER BY createdAt ASC")
    fun getAll(): List<SyncOutboxEntity>

    @Query("SELECT * FROM sync_outbox WHERE tableName = :tableName ORDER BY createdAt ASC")
    fun getByTable(tableName: String): List<SyncOutboxEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsert(item: SyncOutboxEntity)

    @Query("DELETE FROM sync_outbox WHERE compositeKey = :compositeKey")
    fun deleteByKey(compositeKey: String)

    @Query("DELETE FROM sync_outbox WHERE compositeKey = :compositeKey AND updatedAt <= :updatedAt")
    fun deleteIfNotNewer(compositeKey: String, updatedAt: Long)

    @Query("DELETE FROM sync_outbox")
    fun deleteAll()
}

@Dao
interface SyncMetadataDao {
    @Query("SELECT * FROM sync_metadata WHERE tableName = :tableName LIMIT 1")
    fun get(tableName: String): SyncMetadataEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsert(meta: SyncMetadataEntity)

    @Query("DELETE FROM sync_metadata")
    fun deleteAll()
}
