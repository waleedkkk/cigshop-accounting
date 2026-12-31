package com.cigshop.accounting.core.notifications

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.cigshop.accounting.core.data.ExpenseStore
import com.cigshop.accounting.core.data.InventoryStore
import com.cigshop.accounting.core.data.TransactionStore
import com.cigshop.accounting.core.i18n.MoneyFormatter
import com.cigshop.accounting.core.preferences.UserPreferencesRepository

class AlertNotificationWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return try {
            ensureStoresLoaded()

            // Read settings from DataStore (survives process death)
            val prefs = UserPreferencesRepository(applicationContext).loadAll()

            var notifId = 1000
            val tapIntent = NotificationHelper.launchAppIntent(applicationContext)
            val partiesIntent = NotificationHelper.launchDeepLinkIntent(applicationContext, "parties")
            val inventoryIntent = NotificationHelper.launchDeepLinkIntent(applicationContext, "inventory")
            val expensesIntent = NotificationHelper.launchDeepLinkIntent(applicationContext, "expenses")

            // Daily summary
            if (prefs.dailySummary) {
                val sales = TransactionStore.todaySales()
                val expenses = ExpenseStore.todayExpenses()
                val profit = TransactionStore.todayProfit()
                NotificationHelper.showNotification(
                    applicationContext, notifId++,
                    "📊 ملخص اليوم",
                    "المبيعات: ${MoneyFormatter.format(sales)} | المصروفات: ${MoneyFormatter.format(expenses)} | الصافي: ${MoneyFormatter.format(profit)}",
                    tapIntent
                )
            }

            // Smart debt alerts
            if (prefs.overdueAlerts) {
                val reminderDays = prefs.debtReminderDays
                val smartAlerts = TransactionStore.smartDebtAlerts(reminderDays)

                smartAlerts.take(5).forEach { alert ->
                    val title = when {
                        alert.daysUntilDue < -60 -> "⚠️ دين متأخر جداً — ${alert.partyName}"
                        alert.daysUntilDue < 0   -> "🔴 دين مستحق — ${alert.partyName}"
                        alert.daysUntilDue == 0L -> "🟡 دين مستحق اليوم — ${alert.partyName}"
                        else                     -> "🟢 تذكير — ${alert.partyName}"
                    }
                    NotificationHelper.showNotification(
                        applicationContext, notifId++,
                        title,
                        "${alert.label} | المبلغ: ${MoneyFormatter.format(alert.amount)}",
                        partiesIntent
                    )
                }

                val expenseAlerts = ExpenseStore.smartExpenseAlerts(reminderDays)
                expenseAlerts.take(3).forEach { alert ->
                    NotificationHelper.showNotification(
                        applicationContext, notifId++,
                        "💰 مصروف ${alert.label} — ${alert.category}",
                        "${alert.notes} | المبلغ: ${MoneyFormatter.format(alert.amount)}",
                        expensesIntent
                    )
                }

                val checkAlerts = com.cigshop.accounting.core.data.CheckStore.dueAlerts(reminderDays)
                val checksIntent = NotificationHelper.launchDeepLinkIntent(applicationContext, "checks")
                checkAlerts.take(3).forEach { alert ->
                    val chk = alert.check
                    val dirLabel = if (chk.isIncoming) "شيك وارد" else "شيك صادر"
                    NotificationHelper.showNotification(
                        applicationContext, notifId++,
                        "🧾 $dirLabel ${alert.label} — ${chk.partyName}",
                        "رقم ${chk.checkNumber.ifBlank { "—" }} | المبلغ: ${MoneyFormatter.format(chk.amount)}",
                        checksIntent
                    )
                }
            }

            // Low stock alerts
            if (prefs.lowStockAlerts) {
                val lowStock = InventoryStore.lowStockProducts()
                lowStock.take(3).forEach { product ->
                    NotificationHelper.showNotification(
                        applicationContext, notifId++,
                        "مخزون منخفض — ${product.name}",
                        "المتبقي: ${product.stock} ${product.stockUnit}",
                        inventoryIntent
                    )
                }
            }

            // Out-of-stock alerts
            if (prefs.outOfStockAlerts) {
                val outOfStock = InventoryStore.products.filter { it.stock <= 0 }
                if (outOfStock.isNotEmpty()) {
                    NotificationHelper.showNotification(
                        applicationContext, notifId++,
                        "🚫 منتجات نفدت من المخزون",
                        "${outOfStock.size} منتج نفد: ${outOfStock.take(3).joinToString("، ") { it.name }}",
                        inventoryIntent
                    )
                }
            }

            Result.success()
        } catch (e: Exception) {
            Log.e("AlertNotifWorker", "Failed: ${e.message}", e)
            Result.retry()
        }
    }

    private fun ensureStoresLoaded() {
        if (TransactionStore.transactions.isEmpty()) TransactionStore.loadFromDisk()
        if (ExpenseStore.expenses.isEmpty()) ExpenseStore.loadFromDisk()
        if (InventoryStore.products.isEmpty()) InventoryStore.loadFromDisk()
        if (com.cigshop.accounting.core.data.CheckStore.checks.isEmpty()) {
            com.cigshop.accounting.core.data.CheckStore.loadFromDisk()
        }
    }
}
