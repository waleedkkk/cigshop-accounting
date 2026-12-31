package com.cigshop.accounting.core.crash

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.util.Log
import com.cigshop.accounting.core.auth.CurrentUser
import com.cigshop.accounting.core.sync.SupabaseClient
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CrashHandler {

    private const val PREFS_NAME = "crash_reports"
    private const val KEY_PENDING_CRASH = "pending_crash"
    private const val TAG = "CrashHandler"

    private lateinit var appContext: Context

    fun install(context: Context) {
        appContext = context.applicationContext
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                saveCrashReport(thread, throwable)
            } catch (_: Exception) {
                // Don't let crash handler crash
            }
            defaultHandler?.uncaughtException(thread, throwable)
        }
    }

    private fun saveCrashReport(thread: Thread, throwable: Throwable) {
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val stackTrace = sw.toString()

        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val timestamp = dateFormat.format(Date())
        val ownerPhone = try { CurrentUser.ownerPhone } catch (_: Exception) { "unknown" }
        val userName = try { CurrentUser.user?.name ?: "unknown" } catch (_: Exception) { "unknown" }

        val report = buildString {
            appendLine("⏰ $timestamp")
            appendLine("📱 الجهاز: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("📦 Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("👤 المستخدم: $userName")
            appendLine("📞 الهاتف: $ownerPhone")
            appendLine("🧵 Thread: ${thread.name}")
            appendLine("❌ ${throwable.javaClass.simpleName}: ${throwable.message}")
            appendLine("---")
            append(stackTrace)
        }

        prefs().edit().putString(KEY_PENDING_CRASH, report).commit()
        Log.e(TAG, "Crash saved for next launch: ${throwable.message}")
    }

    fun hasPendingCrash(): Boolean {
        return prefs().getString(KEY_PENDING_CRASH, null) != null
    }

    fun getPendingCrash(): String? {
        return prefs().getString(KEY_PENDING_CRASH, null)
    }

    fun clearPendingCrash() {
        prefs().edit().remove(KEY_PENDING_CRASH).apply()
    }

    fun sendCrashReport(report: String, onResult: (Boolean) -> Unit) {
        Thread {
            val success = try {
                val ownerPhone = try { CurrentUser.ownerPhone } catch (_: Exception) { "unknown" }
                val tenantUid = com.cigshop.accounting.core.auth.AuthSessionManager.tenantUid
                val json = com.google.gson.JsonObject().apply {
                    addProperty("owner_phone", ownerPhone)
                    if (tenantUid.isNotBlank()) addProperty("owner_uid", tenantUid)
                    addProperty("report", report)
                    addProperty("status", "new")
                }.toString()
                SupabaseClient.insertRow("crash_reports", json)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to send crash report: ${e.message}")
                false
            }
            onResult(success)
        }.start()
    }

    private fun prefs(): SharedPreferences {
        return appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
}
