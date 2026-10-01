package com.cigshop.accounting.core.notifications

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.cigshop.accounting.core.expenses.RecurringExpenseWorker
import java.util.concurrent.TimeUnit

/** Centralized worker scheduling — called from MainActivity and BootCompletionReceiver. */
object WorkScheduler {

    fun scheduleAll(context: Context) {
        val wm = WorkManager.getInstance(context)

        // Daily alerts (stock, debts, summary)
        val alertWork = PeriodicWorkRequestBuilder<AlertNotificationWorker>(
            1, TimeUnit.DAYS
        ).setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
            .build()
        wm.enqueueUniquePeriodicWork("daily_alerts", ExistingPeriodicWorkPolicy.KEEP, alertWork)

        // Daily recurring expense generation
        val recurringWork = PeriodicWorkRequestBuilder<RecurringExpenseWorker>(
            1, TimeUnit.DAYS
        ).setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
            .build()
        wm.enqueueUniquePeriodicWork(RecurringExpenseWorker.WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, recurringWork)

        // Admin notification checks (every 15 min)
        AdminNotifWorker.schedule(context)

        // Daily delivery alerts
        val deliveryWork = PeriodicWorkRequestBuilder<DeliveryAlertWorker>(
            1, TimeUnit.DAYS
        ).setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
            .build()
        wm.enqueueUniquePeriodicWork(DeliveryAlertWorker.WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, deliveryWork)
    }
}
