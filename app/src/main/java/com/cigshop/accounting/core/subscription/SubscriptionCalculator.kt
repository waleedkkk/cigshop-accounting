package com.cigshop.accounting.core.subscription

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Pure JVM helper for subscription dates, 14-day trial status, and dynamic plan cap enforcement.
 * Supports both ISO (yyyy-MM-dd) and local (dd/MM/yyyy) date strings used by Supabase and Android.
 */
object SubscriptionCalculator {
    private const val ONE_DAY_MS = 24L * 60L * 60L * 1000L

    private fun startOfDay(millis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun parseEndDateMillis(dateStr: String?): Long? {
        val s = dateStr?.trim().orEmpty()
        if (s.isBlank()) return null
        val patterns = listOf("yyyy-MM-dd", "dd/MM/yyyy")
        for (pattern in patterns) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }
                val parsed = sdf.parse(s) ?: continue
                return startOfDay(parsed.time)
            } catch (_: Exception) {
                // try next pattern
            }
        }
        return null
    }

    fun daysRemaining(endDate: String?, nowMillis: Long = System.currentTimeMillis()): Long? {
        val endStart = parseEndDateMillis(endDate) ?: return null
        val nowStart = startOfDay(nowMillis)
        return Math.round((endStart - nowStart).toDouble() / ONE_DAY_MS.toDouble())
    }

    fun isExpired(endDate: String?, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val remaining = daysRemaining(endDate, nowMillis) ?: return false
        return remaining < 0L
    }

    fun isTrial(plan: String?, paymentMethod: String?): Boolean =
        plan?.lowercase(Locale.US) != "free" && paymentMethod?.equals("trial", ignoreCase = true) == true

    fun effectivePlan(
        plan: String?,
        status: String?,
        endDate: String?,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val normalizedPlan = plan?.trim()?.lowercase(Locale.US).orEmpty().ifBlank { "free" }
        if (normalizedPlan == "free") return "free"
        if (status?.trim()?.lowercase(Locale.US) != "active") return "free"
        if (isExpired(endDate, nowMillis)) return "free"
        return normalizedPlan
    }

    /** -1 (or any negative number) represents unlimited capacity. */
    fun isWithinLimit(currentCount: Int, limit: Int): Boolean =
        if (limit < 0) true else currentCount < limit

    fun limitFor(
        effectivePlan: String,
        freeLimit: Int,
        proLimit: Int,
        businessLimit: Int
    ): Int = when (effectivePlan.lowercase(Locale.US)) {
        "business" -> businessLimit
        "pro" -> proLimit
        else -> freeLimit
    }
}
