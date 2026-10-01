package com.cigshop.accounting.core.notifications

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.cigshop.accounting.core.data.DeliveryStore

class DeliveryAlertWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    companion object {
        const val WORK_NAME = "delivery_alerts"
    }

    override suspend fun doWork(): Result {
        return try {
            ensureStoresLoaded()

            var notifId = 5000
            val deliveriesIntent = NotificationHelper.launchDeepLinkIntent(applicationContext, "deliveries")

            // Overdue deliveries
            val overdue = DeliveryStore.overdueDeliveries()
            if (overdue.isNotEmpty()) {
                NotificationHelper.showNotification(
                    context = applicationContext, id = notifId++,
                    title = "🔴 توصيلات متأخرة (${overdue.size})",
                    body = overdue.take(3).joinToString("\n") { "${it.partyName} — ${it.address}" },
                    pendingIntent = deliveriesIntent,
                    channelId = NotificationHelper.DELIVERY_CHANNEL_ID
                )
            }

            // Tomorrow's deliveries
            val tomorrow = DeliveryStore.pendingTomorrow()
            if (tomorrow.isNotEmpty()) {
                NotificationHelper.showNotification(
                    context = applicationContext, id = notifId++,
                    title = "📦 توصيلات الغد (${tomorrow.size})",
                    body = tomorrow.take(3).joinToString("\n") { "${it.partyName} — ${it.address}" },
                    pendingIntent = deliveriesIntent,
                    channelId = NotificationHelper.DELIVERY_CHANNEL_ID
                )
            }

            // Today's pending deliveries
            val today = DeliveryStore.pendingToday()
            if (today.isNotEmpty()) {
                NotificationHelper.showNotification(
                    context = applicationContext, id = notifId++,
                    title = "📦 توصيلات اليوم (${today.size})",
                    body = today.take(3).joinToString("\n") { "${it.partyName} — ${it.address}" },
                    pendingIntent = deliveriesIntent,
                    channelId = NotificationHelper.DELIVERY_CHANNEL_ID
                )
            }

            Result.success()
        } catch (e: Exception) {
            Log.e("DeliveryAlertWorker", "Failed: ${e.message}", e)
            Result.retry()
        }
    }

    private fun ensureStoresLoaded() {
        if (DeliveryStore.deliveries.isEmpty()) {
            DeliveryStore.loadFromDisk()
        }
    }
}
