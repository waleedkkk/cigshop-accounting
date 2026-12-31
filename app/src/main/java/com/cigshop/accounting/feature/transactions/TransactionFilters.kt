package com.cigshop.accounting.feature.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cigshop.accounting.ui.components.DateFilter
import com.cigshop.accounting.ui.components.DateFilterChips

internal val TRANSACTION_TYPE_FILTERS = listOf("الكل", "مبيعات", "مشتريات", "مرتجعات")

@Composable
internal fun TransactionFilters(
    filterType: String,
    onFilterTypeChange: (String) -> Unit,
    dateFilter: DateFilter,
    onDateFilterChange: (DateFilter) -> Unit
) {
    // Type filter chips
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
    ) {
        TRANSACTION_TYPE_FILTERS.forEach { label ->
            FilterChip(
                selected = filterType == label,
                onClick = { onFilterTypeChange(label) },
                label = { Text(label, fontSize = 11.sp) }
            )
        }
    }
    // Date filter chips
    DateFilterChips(selected = dateFilter, onSelect = onDateFilterChange)
    Spacer(modifier = Modifier.height(4.dp))
}
