package com.cigshop.accounting.data

import com.cigshop.accounting.core.data.AlertSeverity
import com.cigshop.accounting.core.data.CheckCalculator
import com.cigshop.accounting.core.data.CheckItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Locale

class CheckCalculatorTest {

    private val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.US)
    private val nowMillis = sdf.parse("15/06/2026")!!.time

    @Test
    fun `daysUntilDue computes exact day offsets and rejects invalid dates`() {
        assertEquals(-2L, CheckCalculator.daysUntilDue("13/06/2026", nowMillis))
        assertEquals(0L, CheckCalculator.daysUntilDue("15/06/2026", nowMillis))
        assertEquals(1L, CheckCalculator.daysUntilDue("16/06/2026", nowMillis))
        assertEquals(5L, CheckCalculator.daysUntilDue("20/06/2026", nowMillis))
        assertNull(CheckCalculator.daysUntilDue("", nowMillis))
        assertNull(CheckCalculator.daysUntilDue("32/13/2026", nowMillis))
    }

    @Test
    fun `computeAlerts filters window, sorts by urgency, and ignores non-pending or deleted checks`() {
        val checks = listOf(
            CheckItem(id = "c-late", dueDate = "12/06/2026", amount = BigDecimal("100"), status = "PENDING"),
            CheckItem(id = "c-today", dueDate = "15/06/2026", amount = BigDecimal("200"), status = "PENDING"),
            CheckItem(id = "c-soon", dueDate = "18/06/2026", amount = BigDecimal("150"), status = "PENDING"),
            CheckItem(id = "c-low", dueDate = "21/06/2026", amount = BigDecimal("90"), status = "PENDING"),
            CheckItem(id = "c-far", dueDate = "30/06/2026", amount = BigDecimal("500"), status = "PENDING"),
            CheckItem(id = "c-cleared", dueDate = "14/06/2026", amount = BigDecimal("50"), status = "CLEARED"),
            CheckItem(id = "c-bounced", dueDate = "14/06/2026", amount = BigDecimal("50"), status = "BOUNCED"),
            CheckItem(id = "c-del", dueDate = "14/06/2026", amount = BigDecimal("50"), status = "PENDING", deletedAt = 123L)
        )

        val alerts = CheckCalculator.computeAlerts(checks, reminderDays = 7, nowMillis = nowMillis)
        assertEquals(listOf("c-late", "c-today", "c-soon", "c-low"), alerts.map { it.check.id })
        assertEquals(AlertSeverity.HIGH, alerts[0].severity)
        assertEquals(AlertSeverity.HIGH, alerts[1].severity)
        assertEquals(AlertSeverity.MEDIUM, alerts[2].severity)
        assertEquals(AlertSeverity.LOW, alerts[3].severity)
    }

    @Test
    fun `summarize aggregates pending incoming and outgoing checks, bounced count, and due alerts`() {
        val checks = listOf(
            CheckItem(id = "1", direction = "INCOMING", amount = BigDecimal("250.50"), dueDate = "15/06/2026", status = "PENDING"),
            CheckItem(id = "2", direction = "INCOMING", amount = BigDecimal("100.00"), dueDate = "29/06/2026", status = "PENDING"),
            CheckItem(id = "3", direction = "OUTGOING", amount = BigDecimal("400.00"), dueDate = "14/06/2026", status = "PENDING"),
            CheckItem(id = "4", direction = "INCOMING", amount = BigDecimal("75.00"), dueDate = "10/06/2026", status = "BOUNCED"),
            CheckItem(id = "5", direction = "OUTGOING", amount = BigDecimal("99.00"), dueDate = "10/06/2026", status = "CLEARED"),
            CheckItem(id = "6", direction = "INCOMING", amount = BigDecimal("999.00"), dueDate = "15/06/2026", status = "PENDING", deletedAt = 1L)
        )

        val summary = CheckCalculator.summarize(checks, reminderDays = 7, nowMillis = nowMillis)
        assertEquals(2, summary.pendingIncomingCount)
        assertEquals(0, BigDecimal("350.50").compareTo(summary.pendingIncomingTotal))
        assertEquals(1, summary.pendingOutgoingCount)
        assertEquals(0, BigDecimal("400.00").compareTo(summary.pendingOutgoingTotal))
        assertEquals(1, summary.bouncedCount)
        assertEquals(2, summary.dueSoonOrOverdueCount)
    }
}
