package com.cigshop.accounting.core.model

enum class Role {
    SUPER_ADMIN, MANAGER, ACCOUNTANT, SELLER, VIEWER;
    companion object {
        fun fromString(role: String): Role = when (role) {
            "سوبر أدمن" -> SUPER_ADMIN
            "مدير" -> MANAGER
            "محاسب" -> ACCOUNTANT
            "بائع" -> SELLER
            else -> VIEWER
        }
    }
}
enum class TransactionType { SALE, PURCHASE }
enum class PartyType { CUSTOMER, SUPPLIER }
enum class QuantityMode { PIECE, GRAM }
enum class PaymentMode { FULL, PARTIAL, CREDIT }
enum class RecordStatus { ACTIVE, VOID, CLOSED }
enum class SyncState { LOCAL_ONLY, SYNCED, CONFLICT }
