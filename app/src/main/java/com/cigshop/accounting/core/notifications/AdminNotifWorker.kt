package com.cigshop.accounting.core.notifications

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.cigshop.accounting.core.auth.CurrentUser
import com.cigshop.accounting.core.preferences.UserPreferencesRepository
import com.cigshop.accounting.core.sync.SupabaseClient
import java.util.concurrent.TimeUnit

class AdminNotifWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            val prefsRepo = UserPreferencesRepository(applicationContext)
            val phone = prefsRepo.loadAll().shopPhone
            if (phone.isBlank()) return Result.success()

            if (com.cigshop.accounting.core.auth.AuthSessionManager.currentSession == null) {
                com.cigshop.accounting.core.auth.AuthSessionManager.loadFromDisk()
            }
            if (!SupabaseClient.isConfigured() || !com.cigshop.accounting.core.auth.AuthSessionManager.ensureValidTokenBlocking()) {
                return Result.success()
            }

            val result = SupabaseClient.fetchNotificationsForPhone(phone)
                ?: return Result.retry()

            val lastSeenId = prefsRepo.getLastNotifId()
            val unread = result.filter { notif ->
                val id = notif["id"]?.toLongOrNull() ?: 0L
                id > lastSeenId
            }

            if (unread.isNotEmpty()) {
                val pendingIntent = NotificationHelper.launchAppIntent(applicationContext)
                unread.forEachIndexed { index, notif ->
                    NotificationHelper.showNotification(
                        context = applicationContext,
                        id = 9000 + index,
                        title = notif["title"] ?: "إشعار من متجري",
                        body = notif["body"] ?: "",
                        pendingIntent = pendingIntent,
                        channelId = NotificationHelper.ADMIN_CHANNEL_ID
                    )
                }
                val maxId = unread.mapNotNull { it["id"]?.toLongOrNull() }.maxOrNull() ?: lastSeenId
                prefsRepo.setLastNotifId(maxId)
                Log.d("AdminNotifWorker", "Showed ${unread.size} new notifications")
            }

            // Check support ticket replies
            checkSupportReplies(prefsRepo, phone)

            Result.success()
        } catch (e: Exception) {
            Log.e("AdminNotifWorker", "Failed to fetch notifications", e)
            Result.retry()
        }
    }

    private suspend fun checkSupportReplies(prefsRepo: UserPreferencesRepository, phone: String) {
        try {
            val lastMsgId = prefsRepo.getLastSupportMsgId()
            // Fetch admin replies for this user's tickets
            val messagesJson = SupabaseClient.fetchRows(
                "support_messages",
                mapOf(
                    "sender" to "admin",
                    "select" to "id,ticket_id,body,created_at",
                    "order" to "created_at.desc",
                    "limit" to "5"
                )
            ) ?: return

            val messages = com.google.gson.JsonParser.parseString(messagesJson).asJsonArray
            if (messages.size() == 0) return

            // Get user's ticket IDs
            val ticketsJson = SupabaseClient.fetchRows(
                "support_tickets",
                mapOf("user_phone" to phone, "select" to "id")
            ) ?: return
            val ticketIds = com.google.gson.JsonParser.parseString(ticketsJson).asJsonArray
                .map { it.asJsonObject.get("id").asString }
                .toSet()

            val newReplies = messages.filter { msg ->
                val obj = msg.asJsonObject
                val ticketId = obj.get("ticket_id")?.asString ?: ""
                val msgId = obj.get("id")?.asString ?: ""
                val msgIdNum = msgId.toLongOrNull() ?: 0L
                val lastNum = lastMsgId.toLongOrNull() ?: 0L
                ticketIds.contains(ticketId) && msgIdNum > lastNum
            }

            if (newReplies.isNotEmpty()) {
                val pendingIntent = NotificationHelper.launchAppIntent(applicationContext)
                newReplies.forEachIndexed { index, msg ->
                    val body = msg.asJsonObject.get("body")?.asString ?: ""
                    NotificationHelper.showNotification(
                        context = applicationContext,
                        id = 8000 + index,
                        title = "رد من الدعم الفني",
                        body = body.take(100),
                        pendingIntent = pendingIntent,
                        channelId = NotificationHelper.ADMIN_CHANNEL_ID
                    )
                }
                val maxId = newReplies.maxOf { it.asJsonObject.get("id").asString }
                prefsRepo.setLastSupportMsgId(maxId)
                Log.d("AdminNotifWorker", "Showed ${newReplies.size} support replies")
            }
        } catch (e: Exception) {
            Log.e("AdminNotifWorker", "Failed to check support replies", e)
        }
    }

    companion object {
        private const val WORK_NAME = "admin_notif_check"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<AdminNotifWorker>(
                15, TimeUnit.MINUTES
            ).build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
