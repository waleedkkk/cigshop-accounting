package com.cigshop.accounting.core.data

import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class CheckItem(
    val id: String,
    val direction: String = "INCOMING", // "INCOMING" | "OUTGOING"
    val checkNumber: String = "",
    val bankName: String = "",
    val partyName: String = "",
    val amount: BigDecimal = BigDecimal.ZERO,
    val currencyCode: String = "",
    val exchangeRate: BigDecimal = BigDecimal.ONE,
    val originalAmount: BigDecimal? = null,
    val issueDate: String = "",
    val dueDate: String = "",
    val status: String = "PENDING", // "PENDING" | "CLEARED" | "BOUNCED" | "CANCELLED"
    val txId: String? = null,
    val paymentId: String? = null,
    val notes: String = "",
    val createdByUid: String = "",
    val createdByName: String = "",
    val shiftId: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null
) {
    @Suppress("USELESS_ELVIS")
    val safeCurrencyCode: String get() = currencyCode ?: ""
    @Suppress("USELESS_ELVIS")
    val safeExchangeRate: BigDecimal get() = (exchangeRate ?: BigDecimal.ONE).let { if (it > BigDecimal.ZERO) it else BigDecimal.ONE }
    @Suppress("USELESS_ELVIS")
    val safeCreatedByUid: String get() = createdByUid ?: ""
    @Suppress("USELESS_ELVIS")
    val safeCreatedByName: String get() = createdByName ?: ""
    val isIncoming: Boolean get() = direction == "INCOMING"
    val isPending: Boolean get() = status == "PENDING" && deletedAt == null
    val isCleared: Boolean get() = status == "CLEARED"
    val isBounced: Boolean get() = status == "BOUNCED"
    val isForeignCurrency: Boolean
        get() = safeCurrencyCode.isNotBlank() && originalAmount != null && originalAmount > BigDecimal.ZERO
}

data class CheckAlert(
    val check: CheckItem,
    val daysUntilDue: Long,
    val severity: AlertSeverity,
    val label: String
)

data class CheckPortfolioSummary(
    val pendingIncomingTotal: BigDecimal,
    val pendingIncomingCount: Int,
    val pendingOutgoingTotal: BigDecimal,
    val pendingOutgoingCount: Int,
    val bouncedCount: Int,
    val dueSoonOrOverdueCount: Int
)

/**
 * Pure JVM helper for post-dated check due-date alerts and portfolio summaries.
 */
object CheckCalculator {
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

    fun daysUntilDue(dueDateStr: String, nowMillis: Long = System.currentTimeMillis()): Long? {
        if (dueDateStr.isBlank()) return null
        return try {
            val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.US).apply { isLenient = false }
            val parsed: Date = sdf.parse(dueDateStr.trim()) ?: return null
            val dueStart = startOfDay(parsed.time)
            val nowStart = startOfDay(nowMillis)
            Math.round((dueStart - nowStart).toDouble() / ONE_DAY_MS.toDouble())
        } catch (_: Exception) {
            null
        }
    }

    fun computeAlerts(
        checks: List<CheckItem>,
        reminderDays: Int = 7,
        nowMillis: Long = System.currentTimeMillis()
    ): List<CheckAlert> {
        val safeWindow = reminderDays.coerceAtLeast(0).toLong()
        return checks
            .filter { it.isPending }
            .mapNotNull { check ->
                val days = daysUntilDue(check.dueDate, nowMillis) ?: return@mapNotNull null
                if (days > safeWindow) return@mapNotNull null
                val severity = when {
                    days <= 0L -> AlertSeverity.HIGH
                    days <= 3L -> AlertSeverity.MEDIUM
                    else -> AlertSeverity.LOW
                }
                val label = when {
                    days < 0L -> "متأخر بـ ${-days} يوم"
                    days == 0L -> "يستحق اليوم"
                    days == 1L -> "يستحق غداً"
                    else -> "يستحق خلال $days أيام"
                }
                CheckAlert(check = check, daysUntilDue = days, severity = severity, label = label)
            }
            .sortedBy { it.daysUntilDue }
    }

    fun summarize(
        checks: List<CheckItem>,
        reminderDays: Int = 7,
        nowMillis: Long = System.currentTimeMillis()
    ): CheckPortfolioSummary {
        val active = checks.filter { it.deletedAt == null }
        val pendingIncoming = active.filter { it.isPending && it.isIncoming }
        val pendingOutgoing = active.filter { it.isPending && !it.isIncoming }
        val bouncedCount = active.count { it.isBounced }
        val dueSoonOrOverdueCount = computeAlerts(active, reminderDays, nowMillis).size
        return CheckPortfolioSummary(
            pendingIncomingTotal = pendingIncoming.fold(BigDecimal.ZERO) { acc, c -> acc + c.amount },
            pendingIncomingCount = pendingIncoming.size,
            pendingOutgoingTotal = pendingOutgoing.fold(BigDecimal.ZERO) { acc, c -> acc + c.amount },
            pendingOutgoingCount = pendingOutgoing.size,
            bouncedCount = bouncedCount,
            dueSoonOrOverdueCount = dueSoonOrOverdueCount
        )
    }
}
