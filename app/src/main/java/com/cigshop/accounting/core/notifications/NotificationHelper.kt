package com.cigshop.accounting.core.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.cigshop.accounting.R

object NotificationHelper {
    const val CHANNEL_ID = "cigshop_alerts"
    const val DELIVERY_CHANNEL_ID = "cigshop_deliveries"
    const val ADMIN_CHANNEL_ID = "cigshop_admin"
    private const val CHANNEL_NAME = "تنبيهات CIGShop"
    private const val DELIVERY_CHANNEL_NAME = "تنبيهات التوصيلات"
    private const val ADMIN_CHANNEL_NAME = "رسائل الإدارة"

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "تنبيهات الديون المستحقة والمخزون المنخفض" }
            val deliveryChannel = NotificationChannel(
                DELIVERY_CHANNEL_ID, DELIVERY_CHANNEL_NAME, NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "تنبيهات التوصيلات المعلقة والمتأخرة" }
            val adminChannel = NotificationChannel(
                ADMIN_CHANNEL_ID, ADMIN_CHANNEL_NAME, NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "رسائل من إدارة متجري" }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
            nm.createNotificationChannel(deliveryChannel)
            nm.createNotificationChannel(adminChannel)
        }
    }

    fun launchAppIntent(context: Context): PendingIntent {
        val intent = Intent(context, com.cigshop.accounting.MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        return PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun launchDeepLinkIntent(context: Context, route: String): PendingIntent {
        val intent = Intent(context, com.cigshop.accounting.MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("deep_link_route", route)
        }
        return PendingIntent.getActivity(
            context, route.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun showNotification(context: Context, id: Int, title: String, body: String) {
        showNotification(context, id, title, body, launchAppIntent(context))
    }

    fun showNotification(context: Context, id: Int, title: String, body: String, pendingIntent: PendingIntent) {
        showNotification(context, id, title, body, pendingIntent, CHANNEL_ID)
    }

    fun showDeliveryNotification(context: Context, id: Int, title: String, body: String) {
        showNotification(context, id, title, body, launchAppIntent(context), DELIVERY_CHANNEL_ID)
    }

    fun showNotification(context: Context, id: Int, title: String, body: String, pendingIntent: PendingIntent, channelId: String) {
        // Check POST_NOTIFICATIONS permission on Android 13+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            android.util.Log.w("NotificationHelper", "POST_NOTIFICATIONS permission not granted, skipping notification id=$id")
            return
        }

        // Ensure channel exists (no-op if already created)
        createChannel(context)

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(id, notification)
    }
}
