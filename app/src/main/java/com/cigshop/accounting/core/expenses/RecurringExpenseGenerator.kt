package com.cigshop.accounting.core.expenses

import com.cigshop.accounting.core.data.ExpenseStore
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Scans recurring expenses and generates new unpaid expenses when due.
 * Frequency options: أسبوعي (weekly), شهري (monthly), سنوي (yearly).
 */
object RecurringExpenseGenerator {

    private fun sdf() = SimpleDateFormat("dd/MM/yyyy", Locale.US)

    /**
     * Check all recurring expenses and generate any that are due.
     * Returns the number of expenses generated.
     */
    fun generateDueExpenses(): Int {
        val today = Calendar.getInstance()
        today.set(Calendar.HOUR_OF_DAY, 0)
        today.set(Calendar.MINUTE, 0)
        today.set(Calendar.SECOND, 0)
        today.set(Calendar.MILLISECOND, 0)

        var generated = 0
        variableAmountExpenses.clear()

        val recurringList = ExpenseStore.expenses.filter { it.isRecurring }.toList()

        for (template in recurringList) {
            val lastDate = parseDate(template.safeLastGenerated)
                ?: parseDate(template.date)
                ?: continue

            val nextDue = computeNextDue(lastDate, template.safeRecurringFrequency)

            // Generate all missed expenses (could be multiple if app wasn't opened for a while)
            while (!nextDue.after(today)) {
                val dateStr = sdf().format(nextDue.time)
                val isVariable = template.isVariableAmount
                val notes = if (isVariable) {
                    "${template.notes} (تلقائي 🔄 — مبلغ تقديري، يرجى التعديل)"
                } else {
                    "${template.notes} (تلقائي 🔄)"
                }
                ExpenseStore.addGenerated(
                    category = template.category,
                    notes = notes,
                    amount = template.amount,
                    date = dateStr
                )
                ExpenseStore.updateLastGenerated(template.id, dateStr)
                generated++

                if (isVariable) {
                    variableAmountExpenses.add(template.category)
                }

                advanceByFrequency(nextDue, template.safeRecurringFrequency)
            }
        }

        return generated
    }

    /** Categories of variable-amount expenses generated in the last run. */
    val variableAmountExpenses = mutableListOf<String>()

    private fun parseDate(dateStr: String): Calendar? {
        if (dateStr.isBlank()) return null
        return try {
            val date = sdf().parse(dateStr) ?: return null
            Calendar.getInstance().apply { time = date }
        } catch (_: Exception) { null }
    }

    private fun computeNextDue(lastDate: Calendar, frequency: String): Calendar {
        val next = lastDate.clone() as Calendar
        advanceByFrequency(next, frequency)
        return next
    }

    private fun advanceByFrequency(cal: Calendar, frequency: String) {
        when (frequency) {
            "أسبوعي" -> cal.add(Calendar.WEEK_OF_YEAR, 1)
            "شهري" -> cal.add(Calendar.MONTH, 1)
            "سنوي" -> cal.add(Calendar.YEAR, 1)
            else -> cal.add(Calendar.MONTH, 1)
        }
    }
}
