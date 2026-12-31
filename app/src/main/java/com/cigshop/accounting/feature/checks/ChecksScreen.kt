package com.cigshop.accounting.feature.checks

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cigshop.accounting.core.auth.CurrentUser
import com.cigshop.accounting.core.data.AuditLogStore
import com.cigshop.accounting.core.data.CheckCalculator
import com.cigshop.accounting.core.data.CheckItem
import com.cigshop.accounting.core.data.CheckStore
import com.cigshop.accounting.core.data.PartyStore
import com.cigshop.accounting.core.i18n.CurrencyConverter
import com.cigshop.accounting.core.i18n.MoneyFormatter
import com.cigshop.accounting.core.notifications.WhatsAppShareHelper
import com.cigshop.accounting.feature.settings.SettingsStore
import com.cigshop.accounting.ui.components.ConfirmDeleteDialog
import com.cigshop.accounting.ui.components.EmptyState
import com.cigshop.accounting.ui.components.GradientHeader
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun ChecksScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val allChecks = CheckStore.checks.toList()
    var directionFilter by remember { mutableStateOf("ALL") } // ALL | INCOMING | OUTGOING
    var statusFilter by remember { mutableStateOf("ALL") }    // ALL | PENDING | CLEARED | BOUNCED
    var searchQuery by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var clearingTarget by remember { mutableStateOf<CheckItem?>(null) }
    var bouncingTarget by remember { mutableStateOf<CheckItem?>(null) }
    var deletingTarget by remember { mutableStateOf<CheckItem?>(null) }

    val summary = CheckCalculator.summarize(allChecks, SettingsStore.debtReminderDays)
    val filtered = allChecks.filter { c ->
        val dirOk = directionFilter == "ALL" || c.direction == directionFilter
        val statusOk = statusFilter == "ALL" || c.status == statusFilter
        val searchOk = searchQuery.isBlank() ||
            c.partyName.contains(searchQuery, true) ||
            c.checkNumber.contains(searchQuery, true) ||
            c.bankName.contains(searchQuery, true)
        dirOk && statusOk && searchOk
    }

    Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        GradientHeader(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "رجوع")
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    "الشيكات المؤجلة",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Start
                )
                if (CurrentUser.canEditData) {
                    FilledTonalButton(
                        onClick = { showAddDialog = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("إضافة شيك", fontSize = 12.sp)
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CheckSummaryCard("واردة معلقة (${summary.pendingIncomingCount})", MoneyFormatter.format(summary.pendingIncomingTotal), Color(0xFF2E7D32), Modifier.weight(1f))
                CheckSummaryCard("صادرة معلقة (${summary.pendingOutgoingCount})", MoneyFormatter.format(summary.pendingOutgoingTotal), Color(0xFFE65100), Modifier.weight(1f))
                CheckSummaryCard("قريب/راجع", "${summary.dueSoonOrOverdueCount} / ${summary.bouncedCount}", MaterialTheme.colorScheme.error, Modifier.weight(0.9f))
            }

            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("بحث برقم الشيك، البنك، أو الطرف...", style = MaterialTheme.typography.bodySmall) },
                leadingIcon = { Icon(Icons.Default.Search, null, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("ALL" to "الكل", "INCOMING" to "وارد", "OUTGOING" to "صادر").forEach { (k, label) ->
                    FilterChip(selected = directionFilter == k, onClick = { directionFilter = k }, label = { Text(label, fontSize = 11.sp) })
                }
                VerticalDivider(modifier = Modifier.height(24.dp).align(Alignment.CenterVertically))
                listOf("ALL" to "كل الحالات", "PENDING" to "معلق", "CLEARED" to "مصروف", "BOUNCED" to "راجع").forEach { (k, label) ->
                    FilterChip(selected = statusFilter == k, onClick = { statusFilter = k }, label = { Text(label, fontSize = 11.sp) })
                }
            }
        }

        if (filtered.isEmpty()) {
            EmptyState(
                message = "لا توجد شيكات مطابقة",
                actionLabel = if (CurrentUser.canEditData) "تسجيل أول شيك" else "",
                onAction = { if (CurrentUser.canEditData) showAddDialog = true }
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }) { check ->
                    val partyPhone = if (check.isIncoming) {
                        PartyStore.customers.find { it.name == check.partyName }?.phone.orEmpty()
                    } else {
                        PartyStore.suppliers.find { it.name == check.partyName }?.phone.orEmpty()
                    }
                    CheckCard(
                        check = check,
                        onClear = { clearingTarget = check },
                        onBounce = { bouncingTarget = check },
                        onRestorePending = {
                            CheckStore.markPending(check.id)
                            AuditLogStore.log("تعديل", "شيك", "إعادة الشيك #${check.checkNumber} إلى معلق")
                        },
                        onWhatsApp = { WhatsAppShareHelper.shareCheckReminderWhatsApp(context, check, partyPhone) },
                        onDelete = { deletingTarget = check }
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        AddCheckDialog(
            onDismiss = { showAddDialog = false },
            onConfirm = { created ->
                AuditLogStore.log(
                    "إضافة",
                    "شيك",
                    "${if (created.isIncoming) "وارد" else "صادر"} #${created.checkNumber} — ${created.partyName} — ${MoneyFormatter.format(created.amount)}"
                )
                showAddDialog = false
            }
        )
    }

    clearingTarget?.let { chk ->
        var recordPayment by remember(chk.id) { mutableStateOf(chk.paymentId.isNullOrBlank()) }
        AlertDialog(
            onDismissRequest = { clearingTarget = null },
            title = { Text("تأكيد صرف الشيك") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("شيك #${chk.checkNumber.ifBlank { chk.id.takeLast(4) }} — ${chk.partyName}")
                    Text(
                        MoneyFormatter.formatWithOriginal(chk.amount, chk.safeCurrencyCode, chk.originalAmount),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFF2E7D32)
                    )
                    if (chk.paymentId.isNullOrBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Checkbox(checked = recordPayment, onCheckedChange = { recordPayment = it })
                            Text("تسجيل المبلغ تلقائياً كدفعة في كشف الحساب", style = MaterialTheme.typography.bodySmall)
                        }
                    } else {
                        Text("هذا الشيك مرتبط بدفعة مسجلة مسبقاً ولن يُحسب مرتين.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        CheckStore.markCleared(chk.id, recordAsPayment = recordPayment && chk.paymentId.isNullOrBlank())
                        AuditLogStore.log("صرف", "شيك", "شيك #${chk.checkNumber} — ${chk.partyName}")
                        clearingTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
                ) { Text("تأكيد الصرف") }
            },
            dismissButton = { TextButton(onClick = { clearingTarget = null }) { Text("إلغاء") } }
        )
    }

    bouncingTarget?.let { chk ->
        var reason by remember(chk.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { bouncingTarget = null },
            title = { Text("تسجيل شيك راجع") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("سيتم تمييز الشيك #${chk.checkNumber} باسم ${chk.partyName} كشيك راجع.")
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("سبب الإرجاع (اختياري)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        CheckStore.markBounced(chk.id, reason)
                        AuditLogStore.log("راجع", "شيك", "شيك #${chk.checkNumber} — ${chk.partyName}")
                        bouncingTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("تأكيد") }
            },
            dismissButton = { TextButton(onClick = { bouncingTarget = null }) { Text("إلغاء") } }
        )
    }

    deletingTarget?.let { chk ->
        ConfirmDeleteDialog(
            title = "حذف الشيك",
            message = "هل تريد حذف الشيك #${chk.checkNumber.ifBlank { chk.id.takeLast(4) }} (${chk.partyName})؟",
            onDismiss = { deletingTarget = null },
            onConfirm = {
                CheckStore.remove(chk.id)
                AuditLogStore.log("حذف", "شيك", "شيك #${chk.checkNumber} — ${chk.partyName}")
                deletingTarget = null
            }
        )
    }
}

@Composable
private fun CheckSummaryCard(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = RoundedCornerShape(10.dp), color = color.copy(alpha = 0.1f)) {
        Column(modifier = Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1)
            Text(value, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = color, maxLines = 1)
        }
    }
}

@Composable
private fun CheckCard(
    check: CheckItem,
    onClear: () -> Unit,
    onBounce: () -> Unit,
    onRestorePending: () -> Unit,
    onWhatsApp: () -> Unit,
    onDelete: () -> Unit
) {
    val days = if (check.isPending) CheckCalculator.daysUntilDue(check.dueDate) else null
    val statusText = when (check.status) {
        "CLEARED" -> "مصروف"
        "BOUNCED" -> "راجع"
        "CANCELLED" -> "ملغى"
        else -> "معلق"
    }
    val statusColor = when (check.status) {
        "CLEARED" -> Color(0xFF2E7D32)
        "BOUNCED" -> Color(0xFFC62828)
        "CANCELLED" -> Color.Gray
        else -> Color(0xFFE65100)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (check.isIncoming) "📥 وارد" else "📤 صادر",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (check.isIncoming) Color(0xFF1565C0) else Color(0xFF6A1B9A)
                    )
                    Text("#${check.checkNumber.ifBlank { "—" }}", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
                }
                Surface(shape = RoundedCornerShape(6.dp), color = statusColor.copy(alpha = 0.14f)) {
                    Text(statusText, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = statusColor)
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(check.partyName.ifBlank { "—" }, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                    if (check.bankName.isNotBlank()) {
                        Text("🏦 ${check.bankName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text(
                    MoneyFormatter.formatWithOriginal(check.amount, check.safeCurrencyCode, check.originalAmount),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("الاستحقاق: ${check.dueDate}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (days != null) {
                    val dueText = when {
                        days < 0L -> "متأخر ${-days} يوم"
                        days == 0L -> "اليوم"
                        days == 1L -> "غداً"
                        else -> "بعد $days أيام"
                    }
                    val dueColor = when {
                        days <= 0L -> Color(0xFFC62828)
                        days <= 3L -> Color(0xFFE65100)
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Text(dueText, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = dueColor)
                }
            }

            if (check.notes.isNotBlank() || check.safeCreatedByName.isNotBlank()) {
                Text(
                    listOfNotNull(
                        check.notes.takeIf { it.isNotBlank() },
                        check.safeCreatedByName.takeIf { it.isNotBlank() }?.let { "👤 $it" }
                    ).joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (CurrentUser.canEditData) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (check.isPending) {
                        Button(
                            onClick = onClear,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32)),
                            modifier = Modifier.height(32.dp)
                        ) { Text("✓ صرف", fontSize = 11.sp) }
                        OutlinedButton(
                            onClick = onBounce,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp)
                        ) { Text("✕ راجع", fontSize = 11.sp, color = MaterialTheme.colorScheme.error) }
                        if (check.isIncoming) {
                            TextButton(onClick = onWhatsApp, modifier = Modifier.height(32.dp)) {
                                Text("واتساب", fontSize = 11.sp, color = Color(0xFF25D366))
                            }
                        }
                    } else if (check.isBounced) {
                        if (check.isIncoming) {
                            Button(
                                onClick = onWhatsApp,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366)),
                                modifier = Modifier.height(32.dp)
                            ) { Text("متابعة واتساب", fontSize = 11.sp) }
                        }
                        TextButton(onClick = onRestorePending, modifier = Modifier.height(32.dp)) {
                            Text("إعادة لمعلق", fontSize = 11.sp)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.Delete, "حذف", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun AddCheckDialog(
    onDismiss: () -> Unit,
    onConfirm: (CheckItem) -> Unit
) {
    val baseCode = MoneyFormatter.currencyCode
    var direction by remember { mutableStateOf("INCOMING") }
    var partyName by remember { mutableStateOf("") }
    var checkNumber by remember { mutableStateOf("") }
    var bankName by remember { mutableStateOf("") }
    var amountStr by remember { mutableStateOf("") }
    var selectedCurrency by remember { mutableStateOf(baseCode) }
    var rateStr by remember { mutableStateOf("1") }
    var dueDateStr by remember {
        val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, 30) }
        mutableStateOf(SimpleDateFormat("dd/MM/yyyy", Locale.US).format(cal.time))
    }
    var notes by remember { mutableStateOf("") }
    var showPartyMenu by remember { mutableStateOf(false) }

    val parties = if (direction == "INCOMING") PartyStore.customers else PartyStore.suppliers
    val customRates = SettingsStore.exchangeRatesMap()

    val enteredAmount = try { BigDecimal(amountStr.ifBlank { "0" }) } catch (_: Exception) { BigDecimal.ZERO }
    val rate = if (selectedCurrency == baseCode) BigDecimal.ONE else try { BigDecimal(rateStr.ifBlank { "1" }) } catch (_: Exception) { BigDecimal.ONE }
    val baseAmount = CurrencyConverter.toBase(enteredAmount, rate)

    fun setDueDays(days: Int) {
        val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, days) }
        dueDateStr = SimpleDateFormat("dd/MM/yyyy", Locale.US).format(cal.time)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تسجيل شيك مؤجل") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = direction == "INCOMING", onClick = { direction = "INCOMING" }, label = { Text("📥 وارد (من زبون)") }, modifier = Modifier.weight(1f))
                    FilterChip(selected = direction == "OUTGOING", onClick = { direction = "OUTGOING" }, label = { Text("📤 صادر (لمورد)") }, modifier = Modifier.weight(1f))
                }
                Box {
                    OutlinedTextField(
                        value = partyName,
                        onValueChange = { partyName = it },
                        label = { Text(if (direction == "INCOMING") "الزبون" else "المورد") },
                        singleLine = true,
                        trailingIcon = {
                            TextButton(onClick = { showPartyMenu = true }) { Text("اختيار", fontSize = 11.sp) }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    DropdownMenu(expanded = showPartyMenu, onDismissRequest = { showPartyMenu = false }) {
                        parties.forEach { p ->
                            DropdownMenuItem(text = { Text(p.name) }, onClick = { partyName = p.name; showPartyMenu = false })
                        }
                    }
                }
                OutlinedTextField(
                    value = checkNumber,
                    onValueChange = { checkNumber = it },
                    label = { Text("رقم الشيك") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = bankName,
                    onValueChange = { bankName = it },
                    label = { Text("البنك") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    CheckStore.regionalBanks.forEach { b ->
                        AssistChip(onClick = { bankName = b }, label = { Text(b.replace("بنك ", ""), fontSize = 10.sp) })
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CurrencyConverter.supportedCurrencies.forEach { c ->
                        FilterChip(
                            selected = selectedCurrency == c.code,
                            onClick = {
                                selectedCurrency = c.code
                                rateStr = CurrencyConverter.rateToBase(c.code, baseCode, customRates).stripTrailingZeros().toPlainString()
                            },
                            label = { Text(c.symbol, fontSize = 11.sp) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("المبلغ (${CurrencyConverter.symbolFor(selectedCurrency)})") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                if (selectedCurrency != baseCode) {
                    OutlinedTextField(
                        value = rateStr,
                        onValueChange = { rateStr = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("سعر الصرف (1 $selectedCurrency = ? $baseCode)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("المعادل بالعملة الأساسية: ${MoneyFormatter.format(baseAmount)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
                OutlinedTextField(
                    value = dueDateStr,
                    onValueChange = { dueDateStr = it },
                    label = { Text("تاريخ الاستحقاق (dd/MM/yyyy)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(7, 15, 30, 60).forEach { days ->
                        AssistChip(onClick = { setDueDays(days) }, label = { Text("+$days ي", fontSize = 10.sp) })
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("ملاحظات (اختياري)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val created = CheckStore.add(
                        direction = direction,
                        checkNumber = checkNumber,
                        bankName = bankName,
                        partyName = partyName,
                        amount = baseAmount,
                        dueDate = dueDateStr,
                        currencyCode = if (selectedCurrency != baseCode) selectedCurrency else "",
                        exchangeRate = rate,
                        originalAmount = if (selectedCurrency != baseCode) enteredAmount else null,
                        notes = notes
                    )
                    onConfirm(created)
                },
                enabled = partyName.isNotBlank() && enteredAmount > BigDecimal.ZERO && dueDateStr.isNotBlank()
            ) { Text("حفظ الشيك") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}
