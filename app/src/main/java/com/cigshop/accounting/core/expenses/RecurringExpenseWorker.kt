package com.cigshop.accounting.core.expenses

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.cigshop.accounting.core.data.ExpenseStore
import com.cigshop.accounting.core.notifications.NotificationHelper

/**
 * WorkManager worker that generates recurring expenses daily in the background.
 * Sends a notification with the count of generated expenses.
 */
class RecurringExpenseWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        // Ensure data stores are loaded (may run after process death without MainActivity)
        if (ExpenseStore.expenses.isEmpty()) {
            ExpenseStore.loadFromDisk()
        }

        val count = RecurringExpenseGenerator.generateDueExpenses()

        if (count > 0) {
            val tapIntent = NotificationHelper.launchAppIntent(applicationContext)
            NotificationHelper.showNotification(
                applicationContext,
                NOTIFICATION_ID,
                "🔄 مصروفات متكررة",
                "تم توليد $count مصروف متكرر تلقائياً",
                tapIntent
            )

            // Extra notification for variable-amount expenses
            val variableCategories = RecurringExpenseGenerator.variableAmountExpenses
            if (variableCategories.isNotEmpty()) {
                val names = variableCategories.distinct().joinToString("، ")
                NotificationHelper.showNotification(
                    applicationContext,
                    NOTIFICATION_ID + 1,
                    "📝 مصروفات بمبلغ تقديري",
                    "يرجى تعديل المبلغ الفعلي لـ: $names",
                    tapIntent
                )
            }
        }

        return Result.success()
    }

    companion object {
        const val NOTIFICATION_ID = 2000
        const val WORK_NAME = "recurring_expense_daily"
    }
}
