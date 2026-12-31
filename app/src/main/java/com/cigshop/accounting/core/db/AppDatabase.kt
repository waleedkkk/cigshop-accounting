package com.cigshop.accounting.core.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        TransactionEntity::class,
        ExpenseEntity::class,
        ProductEntity::class,
        PartyEntity::class,
        PaymentEntity::class,
        DeliveryEntity::class,
        AuditEntryEntity::class,
        ShiftEntity::class,
        SyncOutboxEntity::class,
        SyncMetadataEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun productDao(): ProductDao
    abstract fun partyDao(): PartyDao
    abstract fun paymentDao(): PaymentDao
    abstract fun deliveryDao(): DeliveryDao
    abstract fun auditLogDao(): AuditLogDao
    abstract fun shiftDao(): ShiftDao
    abstract fun syncOutboxDao(): SyncOutboxDao
    abstract fun syncMetadataDao(): SyncMetadataDao

    companion object {
        private const val DB_NAME = "cigshop_accounting.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `createdByUid` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `createdByName` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `shiftId` TEXT")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_shiftId` ON `transactions` (`shiftId`)")

                db.execSQL("ALTER TABLE `expenses` ADD COLUMN `createdByUid` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `expenses` ADD COLUMN `createdByName` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `expenses` ADD COLUMN `shiftId` TEXT")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_shiftId` ON `expenses` (`shiftId`)")

                db.execSQL("ALTER TABLE `payments` ADD COLUMN `createdByUid` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `payments` ADD COLUMN `createdByName` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `payments` ADD COLUMN `shiftId` TEXT")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_payments_shiftId` ON `payments` (`shiftId`)")

                db.execSQL("ALTER TABLE `products` ADD COLUMN `packUnitName` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `products` ADD COLUMN `packSize` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `products` ADD COLUMN `packPrice` TEXT NOT NULL DEFAULT '0'")
                db.execSQL("ALTER TABLE `products` ADD COLUMN `packBarcode` TEXT NOT NULL DEFAULT ''")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `shifts` (
                        `id` TEXT NOT NULL,
                        `cashierUid` TEXT NOT NULL,
                        `cashierName` TEXT NOT NULL,
                        `openedAt` INTEGER NOT NULL,
                        `closedAt` INTEGER,
                        `openingCash` TEXT NOT NULL,
                        `expectedCash` TEXT NOT NULL,
                        `closingCash` TEXT,
                        `cashDifference` TEXT,
                        `totalSales` TEXT NOT NULL,
                        `cashSales` TEXT NOT NULL,
                        `nonCashSales` TEXT NOT NULL,
                        `creditSales` TEXT NOT NULL,
                        `totalReturns` TEXT NOT NULL,
                        `totalExpenses` TEXT NOT NULL,
                        `totalCollections` TEXT NOT NULL,
                        `txCount` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `deletedAt` INTEGER,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_shifts_updatedAt` ON `shifts` (`updatedAt`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_shifts_deletedAt` ON `shifts` (`deletedAt`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_shifts_status` ON `shifts` (`status`)")
            }
        }

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, DB_NAME)
                .allowMainThreadQueries()
                .addMigrations(MIGRATION_1_2)
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}
