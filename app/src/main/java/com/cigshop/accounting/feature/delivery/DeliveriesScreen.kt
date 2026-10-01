package com.cigshop.accounting.feature.delivery

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cigshop.accounting.core.auth.CurrentUser
import com.cigshop.accounting.core.data.DeliveryItem
import com.cigshop.accounting.core.data.DeliveryStore
import com.cigshop.accounting.core.i18n.MoneyFormatter
import com.cigshop.accounting.ui.components.ConfirmDeleteDialog
import com.cigshop.accounting.ui.components.EmptyState
import com.cigshop.accounting.ui.components.GradientHeader
import com.cigshop.accounting.ui.components.animateListItem
import com.cigshop.accounting.ui.components.pressEffect
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private val StatusPending = "معلق"
private val StatusDone = "تم"
private val StatusCancelled = "ملغي"

private val AmberColor = Color(0xFFF57C00)
private val GreenColor = Color(0xFF2E7D32)
private val RedColor = Color(0xFFC62828)

@Composable
fun DeliveriesScreen(onNavigate: (String) -> Unit) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("الكل") }
    var showCalendarView by remember { mutableStateOf(false) }
    var deletingItem by remember { mutableStateOf<DeliveryItem?>(null) }
    var calendarSelectedDate by remember { mutableStateOf<String?>(null) }
    var calendarMonth by remember { mutableStateOf(Calendar.getInstance()) }

    val filterOptions = listOf("الكل", StatusPending, StatusDone, StatusCancelled)
    val sdf = remember { SimpleDateFormat("dd/MM/yyyy", Locale.US) }

    val filteredList = remember(
        DeliveryStore.deliveries.toList(),
        searchQuery,
        selectedFilter,
        calendarSelectedDate
    ) {
        DeliveryStore.deliveries.filter { item ->
            val matchesSearch = searchQuery.isBlank() ||
                item.partyName.contains(searchQuery, ignoreCase = true) ||
                item.address.contains(searchQuery, ignoreCase = true) ||
                item.driverName.contains(searchQuery, ignoreCase = true)
            val matchesFilter = selectedFilter == "الكل" || item.status == selectedFilter
            val matchesDate = calendarSelectedDate == null || item.date == calendarSelectedDate
            matchesSearch && matchesFilter && matchesDate
        }
    }

    val pendingCount = DeliveryStore.pendingCount()
    val overdueCount = DeliveryStore.overdueCount()
    val todayCount = DeliveryStore.pendingToday().size
    val doneCount = DeliveryStore.deliveries.count { it.status == "تم" }
    val cancelledCount = DeliveryStore.deliveries.count { it.status == "ملغي" }

    Scaffold(
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.surface)
        ) {
            GradientHeader {
                // Title row with count badge and calendar toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "التوصيلات",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Start
                    )
                    Badge(
                        containerColor = MaterialTheme.colorScheme.secondary
                    ) {
                        Text(
                            "${DeliveryStore.deliveries.size}",
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(onClick = {
                        showCalendarView = !showCalendarView
                        if (!showCalendarView) calendarSelectedDate = null
                    }) {
                        Icon(
                            if (showCalendarView) Icons.Default.List else Icons.Default.CalendarMonth,
                            contentDescription = if (showCalendarView) "عرض القائمة" else "عرض التقويم",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Summary header
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        SummaryChip("معلّقة", pendingCount.toString(), AmberColor)
                        SummaryChip("متأخرة", overdueCount.toString(), RedColor)
                        SummaryChip("تمت", doneCount.toString(), GreenColor)
                        SummaryChip("ملغية", cancelledCount.toString(), Color.Gray)
                        SummaryChip("اليوم", todayCount.toString(), Color(0xFF1565C0))
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Search bar
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("بحث بالاسم أو العنوان أو السائق...") },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = "بحث")
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search)
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Filter chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    filterOptions.forEach { filter ->
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = {
                                selectedFilter = filter
                                calendarSelectedDate = null
                            },
                            label = { Text(filter, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                // Add delivery button in header
                if (CurrentUser.canManageDeliveries) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { onNavigate("delivery_form") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("إضافة توصيل جديد", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                    }
                }
            }

            // Calendar view or list view
            if (showCalendarView) {
                CalendarView(
                    calendarMonth = calendarMonth,
                    onMonthChange = { calendarMonth = it },
                    deliveries = DeliveryStore.deliveries,
                    selectedDate = calendarSelectedDate,
                    onDateSelected = { dateStr ->
                        calendarSelectedDate = if (calendarSelectedDate == dateStr) null else dateStr
                    },
                    sdf = sdf
                )
            }

            // Show filtered date label when a calendar date is selected
            if (calendarSelectedDate != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "توصيلات يوم $calendarSelectedDate",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    TextButton(onClick = { calendarSelectedDate = null }) {
                        Text("عرض الكل", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            // List
            if (filteredList.isEmpty()) {
                EmptyState(
                    message = "لا توجد توصيلات",
                    actionLabel = if (CurrentUser.canManageDeliveries) "إضافة توصيل" else null,
                    onAction = if (CurrentUser.canManageDeliveries) {
                        { onNavigate("delivery_form") }
                    } else null
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(filteredList, key = { _, item -> item.id }) { idx, item ->
                        DeliveryRow(
                            delivery = item,
                            onClick = { onNavigate("delivery_form?deliveryId=${item.id}") },
                            onDelete = {
                                if (CurrentUser.canDeleteDelivery) deletingItem = item
                            },
                            showDelete = CurrentUser.canDeleteDelivery,
                            index = idx
                        )
                    }
                }
            }
        }
    }

    // Delete confirmation dialog
    deletingItem?.let { item ->
        ConfirmDeleteDialog(
            itemName = "${item.partyName} — ${item.address}",
            onConfirm = {
                DeliveryStore.remove(item.id)
                deletingItem = null
            },
            onDismiss = { deletingItem = null }
        )
    }
}

@Composable
private fun SummaryChip(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = color
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun DeliveryRow(
    delivery: DeliveryItem,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    showDelete: Boolean,
    index: Int
) {
    val statusColor = when (delivery.status) {
        StatusPending -> AmberColor
        StatusDone -> GreenColor
        StatusCancelled -> RedColor
        else -> MaterialTheme.colorScheme.outline
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateListItem(index)
            .pressEffect()
            .clickable(onClick = onClick)
            .shadow(2.dp, RoundedCornerShape(10.dp)),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
    ) {
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            // Status color bar
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(statusColor, RoundedCornerShape(topStart = 10.dp, bottomStart = 10.dp))
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                // Row 1: Party name + Cost + Status badge
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "🚚 ${delivery.partyName}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    // Transaction/product total
                    val txAmount = if (delivery.safeItems.isNotEmpty()) {
                        delivery.safeItems.fold(java.math.BigDecimal.ZERO) { acc, li ->
                            val product = com.cigshop.accounting.core.data.InventoryStore.products.find { it.id == li.productId }
                            val unitPrice = product?.price ?: java.math.BigDecimal.ZERO
                            acc + unitPrice.multiply(java.math.BigDecimal(li.quantity))
                        }
                    } else if (delivery.safeTransactionId.isNotBlank()) {
                        com.cigshop.accounting.core.data.TransactionStore.transactions
                            .find { it.id == delivery.safeTransactionId }?.subtotal
                    } else null
                    if (txAmount != null && txAmount > java.math.BigDecimal.ZERO) {
                        Text(
                            MoneyFormatter.format(txAmount),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    // Delivery cost
                    if (delivery.deliveryCost > java.math.BigDecimal.ZERO) {
                        Text(
                            "🚚 ${MoneyFormatter.format(delivery.deliveryCost)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.outline
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    Text(
                        delivery.status,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.sp
                        ),
                        color = Color.White,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(statusColor)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
                // Row 2: Date + Address + Driver + Delete
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (showDelete) {
                        IconButton(onClick = onDelete, modifier = Modifier.size(20.dp)) {
                            Icon(
                                Icons.Default.Delete,
                                "حذف",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    Text(
                        delivery.date,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                    if (delivery.address.isNotBlank()) {
                        Text(
                            "· ${delivery.address}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                    if (delivery.driverName.isNotBlank()) {
                        Text(
                            "🚗 ${delivery.driverName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    if (delivery.isOverdue) {
                        Text(
                            "متأخر",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = RedColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarView(
    calendarMonth: Calendar,
    onMonthChange: (Calendar) -> Unit,
    deliveries: List<DeliveryItem>,
    selectedDate: String?,
    onDateSelected: (String) -> Unit,
    sdf: SimpleDateFormat
) {
    val dayNames = listOf("سبت", "أحد", "إثن", "ثلا", "أرب", "خمي", "جمع")

    // Build delivery counts per day string for the current month
    val year = calendarMonth.get(Calendar.YEAR)
    val month = calendarMonth.get(Calendar.MONTH)

    val deliveryCountByDay = remember(deliveries.toList(), year, month) {
        val counts = mutableMapOf<Int, Int>()
        deliveries.forEach { item ->
            try {
                val parsed = sdf.parse(item.date)
                if (parsed != null) {
                    val cal = Calendar.getInstance().apply { time = parsed }
                    if (cal.get(Calendar.YEAR) == year && cal.get(Calendar.MONTH) == month) {
                        val day = cal.get(Calendar.DAY_OF_MONTH)
                        counts[day] = (counts[day] ?: 0) + 1
                    }
                }
            } catch (_: Exception) { }
        }
        counts
    }

    val cal = remember(year, month) {
        Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, 1)
        }
    }
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    // Saturday = 7, Sunday = 1, Monday = 2, ...
    val firstDayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
    // Map to our grid: Saturday=0, Sunday=1, Monday=2, ..., Friday=6
    val startOffset = when (firstDayOfWeek) {
        Calendar.SATURDAY -> 0
        Calendar.SUNDAY -> 1
        Calendar.MONDAY -> 2
        Calendar.TUESDAY -> 3
        Calendar.WEDNESDAY -> 4
        Calendar.THURSDAY -> 5
        Calendar.FRIDAY -> 6
        else -> 0
    }

    val monthNames = listOf(
        "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
        "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
    )

    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        // Month navigation
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = {
                val newCal = calendarMonth.clone() as Calendar
                newCal.add(Calendar.MONTH, 1)
                onMonthChange(newCal)
            }) { Text("→") }
            Text(
                "${monthNames[month]} $year",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            TextButton(onClick = {
                val newCal = calendarMonth.clone() as Calendar
                newCal.add(Calendar.MONTH, -1)
                onMonthChange(newCal)
            }) { Text("←") }
        }

        // Day name headers
        Row(modifier = Modifier.fillMaxWidth()) {
            dayNames.forEach { name ->
                Text(
                    name,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))

        // Calendar grid
        val totalCells = startOffset + daysInMonth
        val rows = (totalCells + 6) / 7
        for (row in 0 until rows) {
            Row(modifier = Modifier.fillMaxWidth()) {
                for (col in 0 until 7) {
                    val cellIndex = row * 7 + col
                    val day = cellIndex - startOffset + 1
                    if (day in 1..daysInMonth) {
                        val dateStr = sdf.format(
                            Calendar.getInstance().apply {
                                set(Calendar.YEAR, year)
                                set(Calendar.MONTH, month)
                                set(Calendar.DAY_OF_MONTH, day)
                            }.time
                        )
                        val count = deliveryCountByDay[day] ?: 0
                        val isSelected = dateStr == selectedDate
                        val todayCal = Calendar.getInstance()
                        val isToday = todayCal.get(Calendar.YEAR) == year &&
                            todayCal.get(Calendar.MONTH) == month &&
                            todayCal.get(Calendar.DAY_OF_MONTH) == day

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .padding(2.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    when {
                                        isSelected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                        isToday -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.3f)
                                        else -> Color.Transparent
                                    }
                                )
                                .clickable { onDateSelected(dateStr) },
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    "$day",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Normal
                                    ),
                                    color = if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface
                                )
                                if (count > 0) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (count > 2) RedColor
                                                else if (count > 0) AmberColor
                                                else Color.Transparent
                                            )
                                    )
                                }
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
