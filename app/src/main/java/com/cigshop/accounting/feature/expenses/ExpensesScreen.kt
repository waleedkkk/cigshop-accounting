package com.cigshop.accounting.feature.expenses

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import com.cigshop.accounting.ui.components.GradientHeader
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cigshop.accounting.core.auth.CurrentUser
import com.cigshop.accounting.core.subscription.FeatureFlagManager
import com.cigshop.accounting.core.data.AuditLogStore
import com.cigshop.accounting.core.data.ExpItem
import com.cigshop.accounting.ui.navigation.Screen
import com.cigshop.accounting.core.data.ExpenseStore
import com.cigshop.accounting.core.i18n.CurrencyConverter
import com.cigshop.accounting.core.i18n.MoneyFormatter
import com.cigshop.accounting.ui.components.ConfirmDeleteDialog
import com.cigshop.accounting.ui.components.EmptyState
import com.cigshop.accounting.ui.components.DateFilter
import com.cigshop.accounting.ui.components.DateFilterChips
import com.cigshop.accounting.ui.components.animateListItem
import com.cigshop.accounting.ui.components.pressEffect
import com.cigshop.accounting.feature.settings.SettingsStore
import java.math.BigDecimal

@Composable
fun ExpensesScreen(
    modifier: Modifier = Modifier,
    autoOpenAdd: Boolean = false,
    onNavigate: (String) -> Unit = {}
){
    var showAddDialog by remember { mutableStateOf(autoOpenAdd) }
    var dateFilter by remember { mutableStateOf(DateFilter.ALL) }
    var deletingExp by remember { mutableStateOf<ExpItem?>(null) }
    var editingExp by remember { mutableStateOf<ExpItem?>(null) }
    var payingExp by remember { mutableStateOf<ExpItem?>(null) }
    var deleteFailedMessage by remember { mutableStateOf<String?>(null) }
    var displayCount by remember { mutableIntStateOf(50) }

    val monthTotal = ExpenseStore.monthTotal()

    Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        GradientHeader(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("المصروفات", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f), textAlign = TextAlign.Start)
                IconButton(onClick = { onNavigate(Screen.Search.route) }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.Search, contentDescription = "بحث", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = { onNavigate(Screen.Settings.route) }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.Settings, contentDescription = "الإعدادات", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalAlignment = Alignment.Start) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("إجمالي هذا الشهر", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(8.dp))
                        Text(MoneyFormatter.format(monthTotal), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface)
                        val lastMonthTotal = ExpenseStore.lastMonthTotal()
                        val diff = monthTotal - lastMonthTotal
                        val diffPercent = if (lastMonthTotal > BigDecimal.ZERO) diff.multiply(BigDecimal(100)).divide(lastMonthTotal, 0, java.math.RoundingMode.HALF_UP) else BigDecimal.ZERO
                        val diffColor = if (diff > BigDecimal.ZERO) Color(0xFFC62828) else Color(0xFF2E7D32)
                        val diffIcon = if (diff > BigDecimal.ZERO) "📈" else "📉"
                        if (lastMonthTotal > BigDecimal.ZERO) {
                            Spacer(Modifier.width(6.dp))
                            Text("$diffIcon ${diffPercent}%", style = MaterialTheme.typography.labelSmall, color = diffColor)
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.Start)) {
                        val byCat = ExpenseStore.filteredByDate(dateFilter).groupBy { it.category }.mapValues { (_, v) -> v.fold(BigDecimal.ZERO) { a, e -> a + e.amount } }
                        byCat.entries.take(3).forEach { (cat, total) ->
                            CategoryChip(cat, MoneyFormatter.format(total))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            DateFilterChips(selected = dateFilter, onSelect = { dateFilter = it })
            Spacer(modifier = Modifier.height(4.dp))
            if (CurrentUser.canEditData) {
                Button(
                    onClick = { showAddDialog = true },
                    modifier = Modifier.fillMaxWidth().height(36.dp),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(0.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                ) { Text("+ تسجيل مصروف", fontSize = 13.sp) }
            }
        }

        val displayedList = ExpenseStore.filteredByDate(dateFilter)
        if (displayedList.isEmpty()) {
            EmptyState(
                message = "لا توجد مصروفات بعد",
                actionLabel = if (CurrentUser.canEditData) "سجّل أول مصروف" else "",
                onAction = { if (CurrentUser.canEditData) showAddDialog = true }
            )
        } else {
            val paginatedExp = displayedList.take(displayCount)
            val hasMore = displayCount < displayedList.size
            LaunchedEffect(dateFilter) { displayCount = 50 }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(paginatedExp, key = { _, e -> e.id }) { idx, expense ->
                    ExpenseRow(
                        expense,
                        onEdit = { if (CurrentUser.canEditData) editingExp = expense },
                        onDelete = { if (CurrentUser.canEditData) deletingExp = expense },
                        onPay = { if (CurrentUser.canEditData) payingExp = expense },
                        showDelete = CurrentUser.canEditData,
                        index = idx
                    )
                }
                if (hasMore) {
                    item {
                        LaunchedEffect(Unit) { displayCount += 50 }
                        Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddExpenseDialog(
            onDismiss = { showAddDialog = false },
            onConfirm = { category, notes, amount, paid, dueDate, paymentMethod, isRecurring, recurringFrequency, isVariableAmount, currencyCode, exchangeRate, originalAmount ->
                ExpenseStore.add(category, notes, amount, paid, dueDate, paymentMethod, isRecurring, recurringFrequency, isVariableAmount, currencyCode, exchangeRate, originalAmount)
                AuditLogStore.log("إضافة", "مصروف $category", "${MoneyFormatter.format(amount)}")
                showAddDialog = false
            }
        )
    }

    deletingExp?.let { exp ->
        ConfirmDeleteDialog(
            itemName = "${exp.category} — ${exp.notes}",
            onConfirm = {
                try {
                    ExpenseStore.remove(exp.id)
                    AuditLogStore.log("حذف", "مصروف", exp.category)
                } catch (e: Exception) {
                    deleteFailedMessage = "فشل حذف المصروف: ${e.message}"
                }
                deletingExp = null
            },
            onDismiss = { deletingExp = null }
        )
    }

    deleteFailedMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { deleteFailedMessage = null },
            confirmButton = { TextButton(onClick = { deleteFailedMessage = null }) { Text("حسناً") } },
            title = { Text("فشل الحذف") },
            text = { Text(msg) }
        )
    }

    editingExp?.let { exp ->
        EditExpenseDialog(
            expense = exp,
            onDismiss = { editingExp = null },
            onSave = { category, notes, amount, paid, dueDate, paymentMethod, isRecurring, recurringFrequency, isVariableAmount ->
                ExpenseStore.update(exp.id, category, notes, amount, paid, dueDate, paymentMethod, isRecurring, recurringFrequency, isVariableAmount)
                editingExp = null
            }
        )
    }

    payingExp?.let { exp ->
        AddPaymentDialog(
            expense = exp,
            onDismiss = { payingExp = null },
            onPay = { paymentAmount ->
                ExpenseStore.addPayment(exp.id, paymentAmount)
                AuditLogStore.log("دفعة", "مصروف ${exp.category}", MoneyFormatter.format(paymentAmount))
                payingExp = null
            }
        )
    }
}

@Composable
private fun CategoryChip(label: String, value: String) {
    Row(
        modifier = Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ExpenseRow(expense: ExpItem, onEdit: () -> Unit, onDelete: () -> Unit, onPay: () -> Unit, showDelete: Boolean = true, index: Int = 0) {
    val statusColor = when (expense.status) {
        "FULL" -> Color(0xFF2E7D32)
        "PARTIAL" -> Color(0xFFE65100)
        else -> Color(0xFFC62828)
    }

    val categoryEmoji = when (expense.category) {
        "إيجار" -> "🏠"; "رواتب" -> "👷"; "كهرباء" -> "⚡"
        "مواصلات" -> "🚗"; "صيانة" -> "🔧"; else -> "📋"
    }

    val remainingDaysText = if (expense.safeDueDate.isNotEmpty() && expense.status != "FULL") {
        try {
            val sdf = java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.US)
            val dueDate = sdf.parse(expense.safeDueDate)
            if (dueDate != null) {
                val today = java.util.Calendar.getInstance().apply {
                    set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
                    set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
                }
                val diff = ((dueDate.time - today.timeInMillis) / (1000 * 60 * 60 * 24)).toInt()
                when {
                    diff < 0 -> "متأخر ${-diff} يوم"; diff == 0 -> "مستحق اليوم"
                    diff == 1 -> "متبقي يوم واحد"; else -> "متبقي $diff يوم"
                }
            } else null
        } catch (_: Exception) { null }
    } else null

    Card(
        modifier = Modifier.fillMaxWidth().animateListItem(index).pressEffect().let { if (showDelete) it.clickable(onClick = onEdit) else it }.shadow(2.dp, RoundedCornerShape(10.dp)),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
    ) {
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            Box(modifier = Modifier.width(4.dp).fillMaxHeight().background(statusColor, RoundedCornerShape(topStart = 10.dp, bottomStart = 10.dp)))
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)) {
                // Row 1: Category + Amount + Status badge + Date + Delete
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("$categoryEmoji ${expense.category}", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = MaterialTheme.colorScheme.onSurface)
                    if (expense.safePaymentMethod.isNotBlank()) {
                        Text(" (${expense.safePaymentMethod})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                    }
                    if (expense.isRecurring) Text(" 🔄 ${expense.safeRecurringFrequency}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    if (expense.isVariableAmount) Text(" 📊", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                    Spacer(modifier = Modifier.weight(1f))
                    Text(MoneyFormatter.formatWithOriginal(expense.amount, expense.safeCurrencyCode, expense.originalAmount), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(expense.statusLabel, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 10.sp), color = Color.White,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(statusColor).padding(horizontal = 8.dp, vertical = 2.dp))
                }
                // Row 2: Date + Notes + Remaining + Due days + Delete + Pay button
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(expense.date, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                    if (expense.notes.isNotBlank()) {
                        Text("· ${expense.notes}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
                    }
                    if (expense.status != "FULL" && expense.due > java.math.BigDecimal.ZERO) {
                        Text("متبقي: ${MoneyFormatter.format(expense.due)}", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium), color = statusColor)
                    }
                    if (remainingDaysText != null) {
                        Text(remainingDaysText, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = if (remainingDaysText.startsWith("متأخر") || remainingDaysText.startsWith("مستحق")) Color(0xFFC62828) else MaterialTheme.colorScheme.outline)
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    if (showDelete && expense.status != "FULL" && expense.due > java.math.BigDecimal.ZERO) {
                        TextButton(onClick = onPay, modifier = Modifier.height(24.dp), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                            Text("+ دفعة", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 10.sp), color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                    if (showDelete) {
                        IconButton(onClick = onDelete, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Default.Delete, "حذف", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddExpenseDialog(onDismiss: () -> Unit, onConfirm: (String, String, BigDecimal, BigDecimal, String, String, Boolean, String, Boolean, String, BigDecimal, BigDecimal?) -> Unit) {
    var selectedCategory by remember { mutableStateOf(ExpenseStore.categories[0]) }
    var notes by remember { mutableStateOf("") }
    var amountStr by remember { mutableStateOf("") }
    var paymentMode by remember { mutableStateOf("مدفوع") } // مدفوع | جزئي | آجل
    var partialPaidStr by remember { mutableStateOf("") }
    var dueDaysStr by remember { mutableStateOf(if (SettingsStore.defaultPaymentDays > 0) SettingsStore.defaultPaymentDays.toString() else "7") }
    var selectedPaymentMethod by remember { mutableStateOf("نقدي") }
    var isRecurring by remember { mutableStateOf(false) }
    var recurringFrequency by remember { mutableStateOf("شهري") }
    var isVariableAmount by remember { mutableStateOf(false) }
    val baseCurrency = MoneyFormatter.currencyCode
    var entryCurrency by remember { mutableStateOf(baseCurrency) }
    var exchangeRateStr by remember { mutableStateOf("1") }
    val isForeign = entryCurrency != baseCurrency
    val parsedRate = (try { BigDecimal(exchangeRateStr) } catch (_: Exception) { BigDecimal.ONE }).let {
        if (it > BigDecimal.ZERO) it else BigDecimal.ONE
    }
    val enteredAmount = try { BigDecimal(amountStr) } catch (_: Exception) { BigDecimal.ZERO }
    val baseAmountPreview = if (isForeign) CurrencyConverter.toBase(enteredAmount, parsedRate) else enteredAmount

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تسجيل مصروف جديد", textAlign = TextAlign.Start, modifier = Modifier.fillMaxWidth()) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("📂 الفئة:", style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    ExpenseStore.categories.take(3).forEach { cat ->
                        FilterChip(selected = selectedCategory == cat, onClick = { selectedCategory = cat }, label = { Text(cat, style = MaterialTheme.typography.labelSmall) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    ExpenseStore.categories.drop(3).forEach { cat ->
                        FilterChip(selected = selectedCategory == cat, onClick = { selectedCategory = cat }, label = { Text(cat, style = MaterialTheme.typography.labelSmall) })
                    }
                }
                Text("💱 العملة:", style = MaterialTheme.typography.bodyMedium)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CurrencyConverter.supportedCurrencies.forEach { info ->
                        FilterChip(
                            selected = entryCurrency == info.code,
                            onClick = {
                                entryCurrency = info.code
                                val defaultRate = CurrencyConverter.rateToBase(info.code, baseCurrency, SettingsStore.exchangeRatesMap())
                                exchangeRateStr = defaultRate.stripTrailingZeros().toPlainString()
                            },
                            label = { Text("${info.symbol} ${info.code}", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                if (isForeign) {
                    OutlinedTextField(
                        value = exchangeRateStr,
                        onValueChange = { exchangeRateStr = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("سعر الصرف (1 $entryCurrency = ? ${MoneyFormatter.currencySymbol})") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                }
                OutlinedTextField(value = amountStr, onValueChange = { amountStr = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("💰 المبلغ (${CurrencyConverter.symbolFor(entryCurrency)})") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                if (isForeign && enteredAmount > BigDecimal.ZERO) {
                    Text("المعادل: ${MoneyFormatter.format(baseAmountPreview)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("📝 ملاحظات") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Text("💳 حالة الدفع:", style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf("مدفوع", "جزئي", "آجل").forEach { mode ->
                        FilterChip(selected = paymentMode == mode, onClick = { paymentMode = mode }, label = { Text(mode) })
                    }
                }
                if (paymentMode == "جزئي") {
                    val partialAmount = try { java.math.BigDecimal(partialPaidStr) } catch (_: Exception) { java.math.BigDecimal.ZERO }
                    OutlinedTextField(value = partialPaidStr, onValueChange = { partialPaidStr = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("💵 المبلغ المدفوع (${CurrencyConverter.symbolFor(entryCurrency)})") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), isError = partialAmount > enteredAmount && enteredAmount > java.math.BigDecimal.ZERO)
                    if (partialAmount > enteredAmount && enteredAmount > java.math.BigDecimal.ZERO) {
                        Text("⚠️ المبلغ المدفوع أكبر من الإجمالي — سيتم تعديله تلقائياً", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
                if (paymentMode != "مدفوع") {
                    OutlinedTextField(
                        value = dueDaysStr,
                        onValueChange = { dueDaysStr = it.filter { c -> c.isDigit() } },
                        label = { Text("موعد الاستحقاق (بعد كم يوم)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
                // Payment method
                if (paymentMode != "آجل") {
                    Text("🏦 طريقة الدفع:", style = MaterialTheme.typography.bodyMedium)
                    val paymentMethods = if (SettingsStore.customPaymentMethods.isNotEmpty()) SettingsStore.customPaymentMethods else listOf("نقدي", "تحويل", "شيك")
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        paymentMethods.take(4).forEach { method ->
                            FilterChip(
                                selected = selectedPaymentMethod == method,
                                onClick = { selectedPaymentMethod = method },
                                label = { Text(method, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
                // Recurring expense
                HorizontalDivider()
                if (FeatureFlagManager.isEnabled("recurring_expenses")) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("🔄 مصروف متكرر؟", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = isRecurring, onCheckedChange = { isRecurring = it })
                    }
                    if (isRecurring) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("أسبوعي", "شهري", "سنوي").forEach { freq ->
                                FilterChip(
                                    selected = recurringFrequency == freq,
                                    onClick = { recurringFrequency = freq },
                                    label = { Text(freq) }
                                )
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("📊 متغير القيمة؟", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Switch(checked = isVariableAmount, onCheckedChange = { isVariableAmount = it })
                        }
                        if (isVariableAmount) {
                            Text("المبلغ أعلاه تقديري — سيتم إشعارك لتعديله عند التوليد", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amountEntered = try { BigDecimal(amountStr) } catch (_: Exception) { BigDecimal.ZERO }
                    val amountBase = if (isForeign) CurrencyConverter.toBase(amountEntered, parsedRate) else amountEntered
                    val partialEntered = try { BigDecimal(partialPaidStr) } catch (_: Exception) { BigDecimal.ZERO }
                    val partialBase = if (isForeign) CurrencyConverter.toBase(partialEntered, parsedRate) else partialEntered
                    val paidBase = when (paymentMode) {
                        "مدفوع" -> amountBase
                        "جزئي" -> partialBase
                        else -> BigDecimal.ZERO
                    }.min(amountBase)
                    val dueDateStr = if (paymentMode != "مدفوع") {
                        val days = dueDaysStr.toIntOrNull() ?: 7
                        val cal = java.util.Calendar.getInstance()
                        cal.add(java.util.Calendar.DAY_OF_MONTH, days)
                        java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.US).format(cal.time)
                    } else ""
                    if (amountBase > BigDecimal.ZERO) {
                        onConfirm(
                            selectedCategory,
                            notes,
                            amountBase,
                            paidBase,
                            dueDateStr,
                            selectedPaymentMethod,
                            isRecurring,
                            recurringFrequency,
                            isVariableAmount,
                            if (isForeign) entryCurrency else "",
                            if (isForeign) parsedRate else BigDecimal.ONE,
                            if (isForeign) amountEntered else null
                        )
                    }
                },
                enabled = amountStr.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
            ) { Text("حفظ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
private fun EditExpenseDialog(
    expense: ExpItem,
    onDismiss: () -> Unit,
    onSave: (String, String, BigDecimal, BigDecimal, String, String, Boolean, String, Boolean) -> Unit
) {
    var selectedCategory by remember { mutableStateOf(expense.category) }
    var notes by remember { mutableStateOf(expense.notes) }
    var amountStr by remember { mutableStateOf(expense.amount.toPlainString()) }
    val initialMode = when {
        expense.paid >= expense.amount -> "مدفوع"
        expense.paid <= BigDecimal.ZERO -> "آجل"
        else -> "جزئي"
    }
    var paymentMode by remember { mutableStateOf(initialMode) }
    var partialPaidStr by remember { mutableStateOf(if (initialMode == "جزئي") expense.paid.toPlainString() else "") }
    var dueDaysStr by remember { mutableStateOf(if (SettingsStore.defaultPaymentDays > 0) SettingsStore.defaultPaymentDays.toString() else "7") }
    var selectedPaymentMethod by remember { mutableStateOf(expense.safePaymentMethod.ifBlank { "نقدي" }) }
    var isRecurring by remember { mutableStateOf(expense.isRecurring) }
    var recurringFrequency by remember { mutableStateOf(expense.safeRecurringFrequency.ifBlank { "شهري" }) }
    var isVariableAmount by remember { mutableStateOf(expense.isVariableAmount) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تعديل المصروف", textAlign = TextAlign.Start, modifier = Modifier.fillMaxWidth()) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("📂 الفئة:", style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    ExpenseStore.categories.take(3).forEach { cat ->
                        FilterChip(selected = selectedCategory == cat, onClick = { selectedCategory = cat }, label = { Text(cat, style = MaterialTheme.typography.labelSmall) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    ExpenseStore.categories.drop(3).forEach { cat ->
                        FilterChip(selected = selectedCategory == cat, onClick = { selectedCategory = cat }, label = { Text(cat, style = MaterialTheme.typography.labelSmall) })
                    }
                }
                OutlinedTextField(value = amountStr, onValueChange = { amountStr = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("💰 المبلغ (₪)") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("📝 ملاحظات") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Text("💳 حالة الدفع:", style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf("مدفوع", "جزئي", "آجل").forEach { mode ->
                        FilterChip(selected = paymentMode == mode, onClick = { paymentMode = mode }, label = { Text(mode) })
                    }
                }
                if (paymentMode == "جزئي") {
                    val partialAmount = try { java.math.BigDecimal(partialPaidStr) } catch (_: Exception) { java.math.BigDecimal.ZERO }
                    val totalAmount = try { java.math.BigDecimal(amountStr) } catch (_: Exception) { java.math.BigDecimal.ZERO }
                    OutlinedTextField(value = partialPaidStr, onValueChange = { partialPaidStr = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("💵 المبلغ المدفوع (₪)") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), isError = partialAmount > totalAmount && totalAmount > java.math.BigDecimal.ZERO)
                    if (partialAmount > totalAmount && totalAmount > java.math.BigDecimal.ZERO) {
                        Text("⚠️ المبلغ المدفوع أكبر من الإجمالي — سيتم تعديله تلقائياً", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
                if (paymentMode != "مدفوع") {
                    OutlinedTextField(
                        value = dueDaysStr,
                        onValueChange = { dueDaysStr = it.filter { c -> c.isDigit() } },
                        label = { Text("موعد الاستحقاق (بعد كم يوم)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
                // Payment method
                if (paymentMode != "آجل") {
                    Text("🏦 طريقة الدفع:", style = MaterialTheme.typography.bodyMedium)
                    val paymentMethods = if (SettingsStore.customPaymentMethods.isNotEmpty()) SettingsStore.customPaymentMethods else listOf("نقدي", "تحويل", "شيك")
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        paymentMethods.take(4).forEach { method ->
                            FilterChip(
                                selected = selectedPaymentMethod == method,
                                onClick = { selectedPaymentMethod = method },
                                label = { Text(method, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
                // Recurring expense
                HorizontalDivider()
                if (FeatureFlagManager.isEnabled("recurring_expenses")) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("🔄 مصروف متكرر؟", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = isRecurring, onCheckedChange = { isRecurring = it })
                    }
                    if (isRecurring) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("أسبوعي", "شهري", "سنوي").forEach { freq ->
                                FilterChip(
                                    selected = recurringFrequency == freq,
                                    onClick = { recurringFrequency = freq },
                                    label = { Text(freq) }
                                )
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("📊 متغير القيمة؟", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Switch(checked = isVariableAmount, onCheckedChange = { isVariableAmount = it })
                        }
                        if (isVariableAmount) {
                            Text("المبلغ أعلاه تقديري — سيتم إشعارك لتعديله عند التوليد", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amount = try { BigDecimal(amountStr) } catch (_: Exception) { BigDecimal.ZERO }
                    val paid = when (paymentMode) {
                        "مدفوع" -> amount
                        "جزئي" -> try { BigDecimal(partialPaidStr) } catch (_: Exception) { BigDecimal.ZERO }
                        else -> BigDecimal.ZERO
                    }.min(amount)
                    val dueDateStr = if (paymentMode != "مدفوع") {
                        val days = dueDaysStr.toIntOrNull() ?: 7
                        val cal = java.util.Calendar.getInstance()
                        cal.add(java.util.Calendar.DAY_OF_MONTH, days)
                        java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.US).format(cal.time)
                    } else ""
                    if (amount > BigDecimal.ZERO) onSave(selectedCategory, notes, amount, paid, dueDateStr, selectedPaymentMethod, isRecurring, recurringFrequency, isVariableAmount)
                },
                enabled = amountStr.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
            ) { Text("حفظ التعديلات") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
private fun AddPaymentDialog(expense: ExpItem, onDismiss: () -> Unit, onPay: (BigDecimal) -> Unit) {
    var amountStr by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إضافة دفعة", textAlign = TextAlign.Start, modifier = Modifier.fillMaxWidth()) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("${expense.category} — المبلغ الكلي: ${MoneyFormatter.format(expense.amount)}", style = MaterialTheme.typography.bodyMedium)
                Text("المدفوع: ${MoneyFormatter.format(expense.paid)}   |   المتبقي: ${MoneyFormatter.format(expense.due)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it; error = "" },
                    label = { Text("مبلغ الدفعة (₪)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = error.isNotEmpty(),
                    supportingText = if (error.isNotEmpty()) {{ Text(error) }} else null
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val payment = try { BigDecimal(amountStr) } catch (_: Exception) { BigDecimal.ZERO }
                    when {
                        payment <= BigDecimal.ZERO -> error = "أدخل مبلغ صحيح"
                        payment > expense.due -> error = "المبلغ أكبر من المتبقي (${MoneyFormatter.format(expense.due)})"
                        else -> onPay(payment)
                    }
                },
                enabled = amountStr.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
            ) { Text("تأكيد الدفع") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}
