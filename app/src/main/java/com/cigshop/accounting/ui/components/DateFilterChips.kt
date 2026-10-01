package com.cigshop.accounting.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class DateFilter(val label: String) {
    ALL("الكل"),
    TODAY("اليوم"),
    WEEK("الأسبوع"),
    MONTH("الشهر"),
    YEAR("السنة"),
    CUSTOM("تاريخ محدد")
}

// Shared selected custom date — set when user picks a date
object CustomDateHolder {
    var selectedDate: String by androidx.compose.runtime.mutableStateOf("")
}

fun isWithinDays(dateStr: String, days: Int): Boolean {
    val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.US)
    return try {
        val date = sdf.parse(dateStr) ?: return false
        // Truncate current time to midnight for accurate day comparison
        val cal = java.util.Calendar.getInstance()
        cal.set(java.util.Calendar.HOUR_OF_DAY, 23)
        cal.set(java.util.Calendar.MINUTE, 59)
        cal.set(java.util.Calendar.SECOND, 59)
        cal.set(java.util.Calendar.MILLISECOND, 999)
        val diff = cal.timeInMillis - date.time
        diff >= 0 && diff <= (days.toLong() + 1) * 24 * 60 * 60 * 1000
    } catch (_: Exception) { false }
}

fun matchesDate(dateStr: String, targetDate: String): Boolean = dateStr == targetDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateFilterChips(
    selected: DateFilter,
    onSelect: (DateFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    var showDatePicker by remember { mutableStateOf(false) }

    Row(
        modifier = modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.Start)
    ) {
        DateFilter.entries.forEach { filter ->
            val chipLabel = if (filter == DateFilter.CUSTOM && CustomDateHolder.selectedDate.isNotEmpty() && selected == DateFilter.CUSTOM) {
                CustomDateHolder.selectedDate
            } else {
                filter.label
            }
            FilterChip(
                selected = filter == selected,
                onClick = {
                    if (filter == DateFilter.CUSTOM) {
                        showDatePicker = true
                    } else {
                        onSelect(filter)
                    }
                },
                label = { Text(chipLabel, fontSize = 10.sp) }
            )
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { millis ->
                        // DatePicker returns UTC midnight — use UTC to get correct date
                        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.US)
                        sdf.timeZone = java.util.TimeZone.getTimeZone("UTC")
                        CustomDateHolder.selectedDate = sdf.format(Date(millis))
                        onSelect(DateFilter.CUSTOM)
                    }
                    showDatePicker = false
                }) { Text("تأكيد") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("إلغاء") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}
