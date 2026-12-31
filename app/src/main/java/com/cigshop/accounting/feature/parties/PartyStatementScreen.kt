package com.cigshop.accounting.feature.parties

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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cigshop.accounting.core.data.CheckStore
import com.cigshop.accounting.core.data.TransactionStore
import com.cigshop.accounting.core.data.TxItem
import com.cigshop.accounting.core.data.PaymentStore
import com.cigshop.accounting.core.data.PaymentRecord
import com.cigshop.accounting.core.data.PartyStore
import com.cigshop.accounting.core.i18n.CurrencyConverter
import com.cigshop.accounting.core.i18n.MoneyFormatter
import com.cigshop.accounting.ui.components.EmptyState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.window.PopupProperties
import androidx.compose.material.icons.filled.Share
import android.content.Intent
import android.graphics.pdf.PdfDocument
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.content.FileProvider
import java.io.File
import com.cigshop.accounting.core.notifications.DebtReminderHelper
import com.cigshop.accounting.feature.settings.SettingsStore
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun PartyStatementScreen(
    partyName: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val partyTransactions = TransactionStore.forParty(partyName)
    val totalAmount = partyTransactions.fold(BigDecimal.ZERO) { acc, t -> acc + t.total }
    val totalPaid = partyTransactions.fold(BigDecimal.ZERO) { acc, t -> acc + t.paid }
    val totalDue = partyTransactions.fold(BigDecimal.ZERO) { acc, t -> acc + t.due }

    val standalonePayments = PaymentStore.forParty(partyName)
    val standaloneTotal = PaymentStore.totalForParty(partyName)

    var showPaymentDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current

    Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "رجوع")
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("كشف حساب", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
                Text(partyName, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            // Share button
            IconButton(onClick = {
                val sb = StringBuilder()
                sb.appendLine("كشف حساب: $partyName")
                sb.appendLine("إجمالي: ${MoneyFormatter.format(totalAmount)}")
                sb.appendLine("المدفوع: ${MoneyFormatter.format(totalPaid)}")
                sb.appendLine("المتبقي: ${MoneyFormatter.format(totalDue)}")
                sb.appendLine("---")
                partyTransactions.forEach { tx ->
                    sb.appendLine("${tx.type} | ${tx.date} | ${MoneyFormatter.format(tx.total)} | متبقي: ${MoneyFormatter.format(tx.due)}")
                }
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, sb.toString())
                }
                context.startActivity(Intent.createChooser(intent, "مشاركة كشف حساب"))
            }) {
                Icon(Icons.Default.Share, "مشاركة", tint = Color(0xFF8D6E63))
            }
            // PDF button
            IconButton(onClick = {
                try {
                    val doc = PdfDocument()
                    val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
                    val page = doc.startPage(pageInfo)
                    val canvas = page.canvas
                    val paint = Paint().apply { textSize = 14f; isAntiAlias = true; textAlign = Paint.Align.RIGHT }
                    val boldPaint = Paint().apply { textSize = 18f; isAntiAlias = true; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.RIGHT }
                    val smallPaint = Paint().apply { textSize = 12f; isAntiAlias = true; textAlign = Paint.Align.RIGHT; color = 0xFF666666.toInt() }
                    val rightX = 560f
                    var y = 50f

                    canvas.drawText("كشف حساب", rightX, y, boldPaint); y += 28f
                    canvas.drawText(partyName, rightX, y, boldPaint); y += 35f

                    canvas.drawText("إجمالي المعاملات: ${MoneyFormatter.format(totalAmount)}", rightX, y, paint); y += 22f
                    canvas.drawText("المدفوع: ${MoneyFormatter.format(totalPaid)}", rightX, y, paint); y += 22f
                    canvas.drawText("المتبقي: ${MoneyFormatter.format(totalDue)}", rightX, y, paint); y += 30f

                    val linePaint = Paint().apply { strokeWidth = 1f; color = 0xFFCCCCCC.toInt() }
                    canvas.drawLine(30f, y, 565f, y, linePaint); y += 20f

                    partyTransactions.forEach { tx ->
                        if (y > 800f) return@forEach
                        canvas.drawText("${tx.type}  —  ${tx.date}", rightX, y, paint); y += 20f
                        canvas.drawText("المبلغ: ${MoneyFormatter.format(tx.total)}  |  المدفوع: ${MoneyFormatter.format(tx.paid)}  |  المتبقي: ${MoneyFormatter.format(tx.due)}", rightX, y, smallPaint); y += 25f
                    }

                    doc.finishPage(page)
                    val file = File(context.cacheDir, "كشف_حساب_${partyName}.pdf")
                    file.outputStream().use { doc.writeTo(it) }
                    doc.close()
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/pdf"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        putExtra(Intent.EXTRA_SUBJECT, "كشف حساب — $partyName")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(intent, "مشاركة كشف حساب PDF"))
                } catch (_: Exception) { }
            }) {
                Text("PDF", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = Color(0xFFC62828))
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    StatColumn("إجمالي المعاملات", MoneyFormatter.format(totalAmount))
                    StatColumn("المدفوع", MoneyFormatter.format(totalPaid))
                    StatColumn("المتبقي", MoneyFormatter.format(totalDue))
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "${partyTransactions.size} معاملة",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Start
                )
                // Credit limit info
                val party = PartyStore.customers.find { it.name == partyName }
                    ?: PartyStore.suppliers.find { it.name == partyName }
                if (party != null && party.safeCreditLimit > BigDecimal.ZERO) {
                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        StatColumn("حد الائتمان", MoneyFormatter.format(party.safeCreditLimit))
                        val usagePercent = if (party.safeCreditLimit > BigDecimal.ZERO && totalDue > BigDecimal.ZERO) {
                            totalDue.multiply(BigDecimal(100)).divide(party.safeCreditLimit, 0, java.math.RoundingMode.HALF_UP).toInt().coerceAtMost(999)
                        } else 0
                        val usageColor = when {
                            usagePercent >= 100 -> MaterialTheme.colorScheme.error
                            usagePercent >= 80 -> MaterialTheme.colorScheme.tertiary
                            else -> MaterialTheme.colorScheme.secondary
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("نسبة الاستخدام", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("$usagePercent%", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = usageColor)
                        }
                    }
                }
                if (totalDue > BigDecimal.ZERO) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { showPaymentDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                    ) { Text("تسجيل دفعة") }
                    val isCustomer = PartyStore.customers.any { it.name == partyName }
                    if (isCustomer && (SettingsStore.whatsappReminder || SettingsStore.smsReminder)) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (SettingsStore.whatsappReminder) {
                                Button(
                                    onClick = {
                                        val phone = party?.phone ?: ""
                                        DebtReminderHelper.sendWhatsApp(context, phone, partyName, totalDue)
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366))
                                ) { Text("تذكير واتساب") }
                            }
                            if (SettingsStore.smsReminder) {
                                Button(
                                    onClick = {
                                        val phone = party?.phone ?: ""
                                        DebtReminderHelper.sendSms(context, phone, partyName, totalDue)
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1976D2))
                                ) { Text("تذكير SMS") }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (partyTransactions.isEmpty()) {
            EmptyState(message = "لا توجد معاملات مع $partyName")
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(partyTransactions, key = { it.id }) { tx ->
                    StatementRow(tx)
                }
                if (standalonePayments.isNotEmpty()) {
                    item {
                        Text("سجل الدفعات", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), 
                            color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), textAlign = TextAlign.Start)
                    }
                    items(standalonePayments) { payment ->
                        PaymentRecordRow(payment)
                    }
                }
            }
        }
    }

    if (showPaymentDialog) {
        RecordPaymentDialog(
            partyName = partyName,
            unpaidTransactions = partyTransactions.filter { it.due > BigDecimal.ZERO },
            onDismiss = { showPaymentDialog = false },
            onConfirm = { txId, amount, method, notes, extras ->
                TransactionStore.recordPayment(
                    id = txId,
                    additionalPayment = amount,
                    paymentMethod = method,
                    notes = notes,
                    currencyCode = extras.currencyCode,
                    exchangeRate = extras.exchangeRate,
                    originalAmount = extras.originalAmount
                )
                if (method == "شيك" && amount > BigDecimal.ZERO) {
                    val cal = Calendar.getInstance()
                    cal.add(Calendar.DAY_OF_MONTH, extras.checkDueDays.coerceAtLeast(0))
                    val checkDue = SimpleDateFormat("dd/MM/yyyy", Locale.US).format(cal.time)
                    val direction = if (PartyStore.suppliers.any { it.name == partyName }) "OUTGOING" else "INCOMING"
                    CheckStore.add(
                        direction = direction,
                        checkNumber = extras.checkNumber,
                        bankName = extras.checkBankName,
                        partyName = partyName,
                        amount = amount,
                        dueDate = checkDue,
                        currencyCode = extras.currencyCode,
                        exchangeRate = extras.exchangeRate,
                        originalAmount = extras.originalAmount,
                        txId = txId,
                        paymentId = "tx:$txId",
                        notes = notes
                    )
                }
                showPaymentDialog = false
            }
        )
    }
}

@Composable
private fun StatColumn(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun StatementRow(tx: TxItem) {
    val statusColor = when (tx.status) {
        "FULL" -> androidx.compose.ui.graphics.Color(0xFF2E7D32)
        "PARTIAL" -> androidx.compose.ui.graphics.Color(0xFFE65100)
        else -> androidx.compose.ui.graphics.Color(0xFFC62828)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tx.type, style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 6.dp, vertical = 2.dp))
                Text(tx.statusLabel, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = statusColor,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(statusColor.copy(alpha = 0.12f)).padding(horizontal = 8.dp, vertical = 3.dp))
                val methodLabel = tx.safePaymentMethod.ifBlank { "نقدي" }
                Text(methodLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)).padding(horizontal = 6.dp, vertical = 2.dp))
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(MoneyFormatter.format(tx.total), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                if (tx.due > BigDecimal.ZERO) {
                    Text("متبقي: ${MoneyFormatter.format(tx.due)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                }
                Text(tx.date, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
            }
        }
    }
}

private data class PaymentExtras(
    val currencyCode: String = "",
    val exchangeRate: BigDecimal = BigDecimal.ONE,
    val originalAmount: BigDecimal? = null,
    val checkNumber: String = "",
    val checkBankName: String = "",
    val checkDueDays: Int = 30
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecordPaymentDialog(
    partyName: String,
    unpaidTransactions: List<TxItem>,
    onDismiss: () -> Unit,
    onConfirm: (String, BigDecimal, String, String, PaymentExtras) -> Unit
){
    var selectedTxId by remember { mutableStateOf(unpaidTransactions.firstOrNull()?.id ?: "") }
    var amountStr by remember { mutableStateOf("") }
    var dropdownExpanded by remember { mutableStateOf(false) }
    var selectedMethod by remember { mutableStateOf("نقدي") }
    var notes by remember { mutableStateOf("") }
    val baseCurrency = MoneyFormatter.currencyCode
    var entryCurrency by remember { mutableStateOf(baseCurrency) }
    var exchangeRateStr by remember { mutableStateOf("1") }
    var checkNumber by remember { mutableStateOf("") }
    var checkBankName by remember { mutableStateOf(CheckStore.regionalBanks.firstOrNull().orEmpty()) }
    var checkDueDaysStr by remember { mutableStateOf("30") }
    val selectedTx = unpaidTransactions.find { it.id == selectedTxId }
    val isForeign = entryCurrency != baseCurrency
    val parsedRate = (try { BigDecimal(exchangeRateStr) } catch (_: Exception) { BigDecimal.ONE }).let {
        if (it > BigDecimal.ZERO) it else BigDecimal.ONE
    }
    val enteredAmount = try { BigDecimal(amountStr) } catch (_: Exception) { BigDecimal.ZERO }
    val amountBase = if (isForeign) CurrencyConverter.toBase(enteredAmount, parsedRate) else enteredAmount

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تسجيل دفعة لـ $partyName", textAlign = TextAlign.Start, modifier = Modifier.fillMaxWidth()) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ExposedDropdownMenuBox(expanded = dropdownExpanded, onExpandedChange = { dropdownExpanded = it }) {
                    OutlinedTextField(
                        value = selectedTx?.let { "${it.type} — ${MoneyFormatter.format(it.total)} (متبقي: ${MoneyFormatter.format(it.due)})" } ?: "",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("اختر المعاملة") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(),
                        singleLine = true
                    )
                    DropdownMenu(expanded = dropdownExpanded, onDismissRequest = { dropdownExpanded = false }, modifier = Modifier.exposedDropdownSize(), properties = PopupProperties(focusable = false)) {
                        unpaidTransactions.forEach { tx ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text("${tx.type} — ${tx.date}", style = MaterialTheme.typography.bodyMedium)
                                        Text("متبقي: ${MoneyFormatter.format(tx.due)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                    }
                                },
                                onClick = { selectedTxId = tx.id; dropdownExpanded = false }
                            )
                        }
                    }
                }
                Text("العملة", style = MaterialTheme.typography.labelMedium)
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
                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("مبلغ الدفعة (${CurrencyConverter.symbolFor(entryCurrency)})") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                if (isForeign && enteredAmount > BigDecimal.ZERO) {
                    Text("المعادل: ${MoneyFormatter.format(amountBase)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
                // Payment method chips
                Text("طريقة الدفع", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PaymentStore.methods.forEach { method ->
                        FilterChip(
                            selected = selectedMethod == method,
                            onClick = { selectedMethod = method },
                            label = { Text(method) }
                        )
                    }
                }
                if (selectedMethod == "شيك") {
                    OutlinedTextField(
                        value = checkNumber,
                        onValueChange = { checkNumber = it },
                        label = { Text("رقم الشيك") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = checkBankName,
                            onValueChange = { checkBankName = it },
                            label = { Text("اسم البنك") },
                            modifier = Modifier.weight(1.3f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = checkDueDaysStr,
                            onValueChange = { checkDueDaysStr = it.filter { c -> c.isDigit() } },
                            label = { Text("الاستحقاق (أيام)") },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                    }
                }
                // Notes
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("ملاحظات") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val maxDue = selectedTx?.due ?: BigDecimal.ZERO
                    val clamped = amountBase.min(maxDue)
                    if (clamped > BigDecimal.ZERO && selectedTxId.isNotBlank()) {
                        val origAmt = if (isForeign) {
                            if (clamped < amountBase) CurrencyConverter.fromBase(clamped, parsedRate) else enteredAmount
                        } else null
                        val extras = PaymentExtras(
                            currencyCode = if (isForeign) entryCurrency else "",
                            exchangeRate = if (isForeign) parsedRate else BigDecimal.ONE,
                            originalAmount = origAmt,
                            checkNumber = checkNumber,
                            checkBankName = checkBankName,
                            checkDueDays = checkDueDaysStr.toIntOrNull() ?: 30
                        )
                        onConfirm(selectedTxId, clamped, selectedMethod, notes, extras)
                    }
                },
                enabled = amountStr.isNotBlank() && selectedTxId.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
            ) { Text("تسجيل الدفعة") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
private fun PaymentRecordRow(payment: PaymentRecord) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(horizontalAlignment = Alignment.End) {
                Text(MoneyFormatter.formatWithOriginal(payment.amount, payment.safeCurrencyCode, payment.originalAmount), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = androidx.compose.ui.graphics.Color(0xFF2E7D32))
                Text(payment.date, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (payment.notes.isNotBlank()) {
                    Text(payment.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (payment.method.isNotBlank()) {
                    Text(payment.method, style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 6.dp, vertical = 2.dp),
                        color = MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }
        }
    }
}