package com.cigshop.accounting.core.auth

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.cigshop.accounting.core.model.Role
import com.cigshop.accounting.core.security.PermissionPolicy

object CurrentUser {
    var user by mutableStateOf<UserAccount?>(null)

    val role: String get() = user?.role ?: "مشاهد"
    val ownerPhone: String get() = user?.ownerPhone ?: ""
    val actorUid: String
        get() = AuthSessionManager.currentSession?.authUid?.takeIf { it.isNotBlank() }
            ?: user?.id.orEmpty()
    val actorName: String
        get() = user?.name?.takeIf { it.isNotBlank() }
            ?: com.cigshop.accounting.feature.settings.SettingsStore.userName

    private val resolvedRole: Role get() = Role.fromString(role)

    // Role checks
    val isSuperAdmin: Boolean get() = resolvedRole == Role.SUPER_ADMIN
    val isManager: Boolean get() = resolvedRole == Role.MANAGER
    val isAccountant: Boolean get() = resolvedRole == Role.ACCOUNTANT
    val isSeller: Boolean get() = resolvedRole == Role.SELLER
    val isViewer: Boolean get() = resolvedRole == Role.VIEWER

    // Permission checks — all delegate to PermissionPolicy
    val canManageUsers: Boolean get() = PermissionPolicy.canManageUsers(resolvedRole)
    val canChangeSettings: Boolean get() = PermissionPolicy.canAccessSystemSettings(resolvedRole)
    val canEditBusinessInfo: Boolean get() = PermissionPolicy.canEditData(resolvedRole)
    val canEditData: Boolean get() = PermissionPolicy.canEditData(resolvedRole)
    val canAddSale: Boolean get() = PermissionPolicy.canAddSale(resolvedRole)
    val canAddPurchase: Boolean get() = PermissionPolicy.canAddPurchase(resolvedRole)
    val canAddExpense: Boolean get() = PermissionPolicy.canAddExpense(resolvedRole)
    val canDeleteTransaction: Boolean get() = PermissionPolicy.canDeleteTransaction(resolvedRole)
    val canDeleteExpense: Boolean get() = PermissionPolicy.canDeleteExpense(resolvedRole)
    val canDeleteData: Boolean get() = PermissionPolicy.canDeleteTransaction(resolvedRole)
    val canRecordPayment: Boolean get() = PermissionPolicy.canRecordPayment(resolvedRole)
    val canExportData: Boolean get() = PermissionPolicy.canExportData(resolvedRole)
    val canBackupData: Boolean get() = PermissionPolicy.canBackupData(resolvedRole)
    val canSync: Boolean get() = PermissionPolicy.canSync(resolvedRole)
    val canViewExpenses: Boolean get() = PermissionPolicy.canViewExpenses(resolvedRole)
    val canViewProfits: Boolean get() = PermissionPolicy.canViewProfits(resolvedRole)
    val canManageDeliveries: Boolean get() = PermissionPolicy.canManageDeliveries(resolvedRole)
    val canDeleteDelivery: Boolean get() = PermissionPolicy.canDeleteDelivery(resolvedRole)
    val isReadOnly: Boolean get() = resolvedRole == Role.VIEWER

    fun logout() {
        user = null
        AuthSessionManager.clearSession()
        com.cigshop.accounting.feature.settings.SettingsStore.resetOnLogout()
        com.cigshop.accounting.core.subscription.SubscriptionManager.reset()
        com.cigshop.accounting.core.data.TransactionStore.transactions.clear()
        com.cigshop.accounting.core.data.ExpenseStore.expenses.clear()
        com.cigshop.accounting.core.data.ShiftStore.shifts.clear()
        com.cigshop.accounting.core.data.CheckStore.checks.clear()
        com.cigshop.accounting.core.data.StockAdjustmentStore.adjustments.clear()
        com.cigshop.accounting.core.data.InventoryStore.products.clear()
        com.cigshop.accounting.core.data.PartyStore.customers.clear()
        com.cigshop.accounting.core.data.PartyStore.suppliers.clear()
        com.cigshop.accounting.core.data.PaymentStore.payments.clear()
        com.cigshop.accounting.core.data.AuditLogStore.entries.clear()
        com.cigshop.accounting.core.data.DeliveryStore.deliveries.clear()
        // Delete disk files & Room SQLite tables so a new user cannot see previous user's data on next load
        com.cigshop.accounting.core.db.LocalDatabaseManager.clearAllData()
        com.cigshop.accounting.core.persistence.StorePersistence.clearAllExceptUsers()
        // Re-create default cash customer
        com.cigshop.accounting.core.data.PartyStore.ensureCashCustomer()
    }
}
