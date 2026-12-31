package com.cigshop.accounting.core.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["updatedAt"]),
        Index(value = ["deletedAt"]),
        Index(value = ["party"])
    ]
)
data class TransactionEntity(
    @PrimaryKey val id: String,
    val date: String,
    val party: String,
    val type: String,
    val subtotal: String,
    val discount: String,
    val tax: String,
    val total: String,
    val paid: String,
    val due: String,
    val status: String,
    val statusLabel: String,
    val lineItemsJson: String,
    val paymentMethod: String,
    val dueDate: String,
    val paymentHistoryJson: String,
    val updatedAt: Long,
    val discountType: String,
    val discountValue: String,
    val taxPercent: String,
    val deletedAt: Long? = null
)

@Entity(
    tableName = "expenses",
    indices = [Index(value = ["updatedAt"]), Index(value = ["deletedAt"])]
)
data class ExpenseEntity(
    @PrimaryKey val id: String,
    val date: String,
    val category: String,
    val notes: String,
    val amount: String,
    val paid: String,
    val due: String,
    val status: String,
    val statusLabel: String,
    val dueDate: String,
    val paymentMethod: String,
    val isRecurring: Boolean,
    val recurringFrequency: String,
    val lastGenerated: String,
    val isVariableAmount: Boolean,
    val updatedAt: Long,
    val deletedAt: Long? = null
)

@Entity(
    tableName = "products",
    indices = [Index(value = ["updatedAt"]), Index(value = ["deletedAt"]), Index(value = ["sku"])]
)
data class ProductEntity(
    @PrimaryKey val id: String,
    val name: String,
    val sku: String,
    val mode: String,
    val stock: Int,
    val stockUnit: String,
    val price: String,
    val priceUnit: String,
    val isLow: Boolean,
    val costPrice: String,
    val category: String,
    val updatedAt: Long,
    val offerEnabled: Boolean,
    val offerBuyQty: Int,
    val offerGetQty: Int,
    val imagePath: String,
    val imageUrl: String,
    val extraBarcodesJson: String,
    val deletedAt: Long? = null
)

@Entity(
    tableName = "parties",
    indices = [Index(value = ["updatedAt"]), Index(value = ["deletedAt"]), Index(value = ["type"])]
)
data class PartyEntity(
    @PrimaryKey val id: String,
    val name: String,
    val phone: String,
    val address: String,
    val type: String,
    val creditLimit: String,
    val updatedAt: Long,
    val deletedAt: Long? = null
)

@Entity(
    tableName = "payments",
    indices = [Index(value = ["updatedAt"]), Index(value = ["deletedAt"]), Index(value = ["partyName"])]
)
data class PaymentEntity(
    @PrimaryKey val id: String,
    val date: String,
    val partyName: String,
    val amount: String,
    val method: String,
    val notes: String,
    val txId: String?,
    val updatedAt: Long,
    val deletedAt: Long? = null
)

@Entity(
    tableName = "deliveries",
    indices = [Index(value = ["updatedAt"]), Index(value = ["deletedAt"])]
)
data class DeliveryEntity(
    @PrimaryKey val id: String,
    val date: String,
    val partyId: String,
    val partyName: String,
    val partyPhone: String,
    val address: String,
    val driverName: String,
    val deliveryCost: String,
    val status: String,
    val notes: String,
    val transactionId: String?,
    val itemsJson: String,
    val updatedAt: Long,
    val deletedAt: Long? = null
)

@Entity(
    tableName = "audit_log",
    indices = [Index(value = ["updatedAt"]), Index(value = ["deletedAt"])]
)
data class AuditEntryEntity(
    @PrimaryKey val id: String,
    val timestamp: String,
    val userName: String,
    val userRole: String,
    val action: String,
    val target: String,
    val details: String,
    val updatedAt: Long,
    val deletedAt: Long? = null
)

@Entity(
    tableName = "sync_outbox",
    indices = [Index(value = ["tableName"])]
)
data class SyncOutboxEntity(
    @PrimaryKey val compositeKey: String,
    val tableName: String,
    val recordId: String,
    val operation: String,
    val updatedAt: Long,
    val createdAt: Long
)

@Entity(tableName = "sync_metadata")
data class SyncMetadataEntity(
    @PrimaryKey val tableName: String,
    val lastPulledAt: Long = 0L,
    val lastPushedAt: Long = 0L
)
