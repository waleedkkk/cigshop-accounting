package com.cigshop.accounting.core.security

import com.cigshop.accounting.core.model.Role
import com.cigshop.accounting.feature.settings.SettingsStore

object PermissionPolicy {
    const val PERM_EDIT_DATA = "editData"
    const val PERM_ADD_SALE = "addSale"
    const val PERM_ADD_PURCHASE = "addPurchase"
    const val PERM_ADD_EXPENSE = "addExpense"
    const val PERM_DELETE_TRANSACTION = "deleteTransaction"
    const val PERM_DELETE_EXPENSE = "deleteExpense"
    const val PERM_RECORD_PAYMENT = "recordPayment"
    const val PERM_EXPORT_DATA = "exportData"
    const val PERM_BACKUP_DATA = "backupData"
    const val PERM_SYNC = "sync"
    const val PERM_VIEW_EXPENSES = "viewExpenses"
    const val PERM_VIEW_PROFITS = "viewProfits"
    const val PERM_MANAGE_DELIVERIES = "manageDeliveries"
    const val PERM_DELETE_DELIVERY = "deleteDelivery"

    val allPermissions = listOf(
        PERM_ADD_SALE to "إضافة مبيعات",
        PERM_ADD_PURCHASE to "إضافة مشتريات",
        PERM_ADD_EXPENSE to "إضافة مصروفات",
        PERM_EDIT_DATA to "تعديل البيانات",
        PERM_DELETE_TRANSACTION to "حذف معاملات",
        PERM_DELETE_EXPENSE to "حذف مصروفات",
        PERM_RECORD_PAYMENT to "تسجيل دفعات",
        PERM_EXPORT_DATA to "تصدير البيانات",
        PERM_BACKUP_DATA to "النسخ الاحتياطي",
        PERM_SYNC to "المزامنة",
        PERM_VIEW_EXPENSES to "عرض المصروفات",
        PERM_VIEW_PROFITS to "عرض الأرباح",
        PERM_MANAGE_DELIVERIES to "إدارة التوصيلات",
        PERM_DELETE_DELIVERY to "حذف التوصيلات"
    )

    private fun roleKey(role: Role): String = when (role) {
        Role.SUPER_ADMIN -> "سوبر أدمن"
        Role.MANAGER -> "مدير"
        Role.ACCOUNTANT -> "محاسب"
        Role.SELLER -> "بائع"
        Role.VIEWER -> "مشاهد"
    }

    private fun check(role: Role, permKey: String, default: Boolean): Boolean {
        if (role == Role.SUPER_ADMIN) return true
        val overrides = SettingsStore.permissionOverrides[roleKey(role)]
        return overrides?.get(permKey) ?: default
    }

    fun defaultFor(role: Role, permKey: String): Boolean {
        if (role == Role.SUPER_ADMIN || role == Role.MANAGER) return true
        return when (permKey) {
            PERM_EDIT_DATA -> false
            PERM_ADD_SALE -> role != Role.VIEWER
            PERM_ADD_PURCHASE -> role == Role.ACCOUNTANT
            PERM_ADD_EXPENSE -> role == Role.ACCOUNTANT
            PERM_DELETE_TRANSACTION -> false
            PERM_DELETE_EXPENSE -> false
            PERM_RECORD_PAYMENT -> role != Role.VIEWER
            PERM_EXPORT_DATA -> role == Role.ACCOUNTANT
            PERM_BACKUP_DATA -> false
            PERM_SYNC -> role == Role.ACCOUNTANT
            PERM_VIEW_EXPENSES -> role != Role.SELLER
            PERM_VIEW_PROFITS -> role == Role.ACCOUNTANT
            PERM_MANAGE_DELIVERIES -> role != Role.VIEWER
            PERM_DELETE_DELIVERY -> false
            else -> false
        }
    }

    fun canAccessUserProfile(actor: Role, target: Role): Boolean = actor == Role.SUPER_ADMIN
    fun canManageUsers(actor: Role): Boolean = actor == Role.SUPER_ADMIN || actor == Role.MANAGER
    fun canAccessSystemSettings(actor: Role): Boolean = actor == Role.SUPER_ADMIN

    fun canEditData(actor: Role): Boolean = check(actor, PERM_EDIT_DATA, actor == Role.SUPER_ADMIN || actor == Role.MANAGER)
    fun canAddSale(actor: Role): Boolean = check(actor, PERM_ADD_SALE, actor != Role.VIEWER)
    fun canAddPurchase(actor: Role): Boolean = check(actor, PERM_ADD_PURCHASE, actor == Role.SUPER_ADMIN || actor == Role.MANAGER || actor == Role.ACCOUNTANT)
    fun canAddExpense(actor: Role): Boolean = check(actor, PERM_ADD_EXPENSE, actor == Role.SUPER_ADMIN || actor == Role.MANAGER || actor == Role.ACCOUNTANT)
    fun canDeleteTransaction(actor: Role): Boolean = check(actor, PERM_DELETE_TRANSACTION, actor == Role.SUPER_ADMIN || actor == Role.MANAGER)
    fun canDeleteExpense(actor: Role): Boolean = check(actor, PERM_DELETE_EXPENSE, actor == Role.SUPER_ADMIN || actor == Role.MANAGER)
    fun canRecordPayment(actor: Role): Boolean = check(actor, PERM_RECORD_PAYMENT, actor != Role.VIEWER)
    fun canExportData(actor: Role): Boolean = check(actor, PERM_EXPORT_DATA, actor == Role.SUPER_ADMIN || actor == Role.MANAGER || actor == Role.ACCOUNTANT)
    fun canBackupData(actor: Role): Boolean = check(actor, PERM_BACKUP_DATA, actor == Role.SUPER_ADMIN || actor == Role.MANAGER)
    fun canSync(actor: Role): Boolean = check(actor, PERM_SYNC, actor == Role.SUPER_ADMIN || actor == Role.MANAGER || actor == Role.ACCOUNTANT)
    fun canViewExpenses(actor: Role): Boolean = check(actor, PERM_VIEW_EXPENSES, actor != Role.SELLER)
    fun canViewProfits(actor: Role): Boolean = check(actor, PERM_VIEW_PROFITS, actor == Role.SUPER_ADMIN || actor == Role.MANAGER || actor == Role.ACCOUNTANT)
    fun canManageDeliveries(actor: Role): Boolean = check(actor, PERM_MANAGE_DELIVERIES, actor != Role.VIEWER)
    fun canDeleteDelivery(actor: Role): Boolean = check(actor, PERM_DELETE_DELIVERY, actor == Role.SUPER_ADMIN || actor == Role.MANAGER)
}
