package com.cigshop.accounting.feature.shifts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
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
import com.cigshop.accounting.core.data.AuditLogStore
import com.cigshop.accounting.core.data.ShiftItem
import com.cigshop.accounting.core.data.ShiftStore
import com.cigshop.accounting.core.data.ShiftSummary
import com.cigshop.accounting.core.i18n.MoneyFormatter
import com.cigshop.accounting.core.preferences.UserPreferencesRepository
import com.cigshop.accounting.core.printing.ThermalPrinterManager
import com.cigshop.accounting.feature.settings.PrinterPickerDialog
import com.cigshop.accounting.feature.settings.SettingsStore
import com.cigshop.accounting.ui.components.EmptyState
import com.cigshop.accounting.ui.components.GradientHeader
import kotlinx.coroutines.launch
import java.math.BigDecimal

@Composable
fun ShiftsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val prefsRepo = remember { UserPreferencesRepository(context.applicationContext) }
    val shifts = ShiftStore.shifts
    val openShift = ShiftStore.currentOpenShift

    var showOpenDialog by remember { mutableStateOf(false) }
    var closingTarget by remember { mutableStateOf<ShiftItem?>(null) }
    var pendingPrint by remember { mutableStateOf<Pair<ShiftItem, ShiftSummary?>?>(null) }
    var showPrinterPicker by remember { mutableStateOf(false) }
    val openSummary = openShift?.let { ShiftStore.computeSummary(it) }

    fun triggerPrintShift(shift: ShiftItem, summary: ShiftSummary?) {
        if (SettingsStore.printerMac.isBlank()) {
            pendingPrint = shift to summary
            showPrinterPicker = true
            return
        }
        scope.launch {
            val res = ThermalPrinterManager.printShiftZReport(context, shift, summary)
            snackbarHostState.showSnackbar(
                if (res.isSuccess) "تم إرسال تقرير Z-Report للطابعة ✓"
                else res.exceptionOrNull()?.message ?: "تعذرت الطباعة"
            )
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = modifier
    ) { scaffoldPadding ->
    Column(modifier = Modifier.fillMaxSize().padding(scaffoldPadding).background(MaterialTheme.colorScheme.surface)) {
        GradientHeader(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    "الورديات وإقفال الصندوق",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Start
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (openShift != null && openSummary != null) {
                val summary = openSummary
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("🟢 وردية مفتوحة", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color(0xFF2E7D32))
                                Text(ShiftReportExporter.formatDateTime(openShift.openedAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text("الكاشير: ${openShift.cashierName.ifBlank { "—" }}", style = MaterialTheme.typography.bodyMedium)
                            HorizontalDivider()
                            ShiftRow("الرصيد الافتتاحي", MoneyFormatter.format(summary.openingCash))
                            ShiftRow("إجمالي المبيعات (${summary.txCount} معاملة)", MoneyFormatter.format(summary.totalSales), bold = true)
                            ShiftRow("مبيعات نقدية", MoneyFormatter.format(summary.cashSales), color = Color(0xFF2E7D32))
                            ShiftRow("مبيعات تحويل / شيك", MoneyFormatter.format(summary.nonCashSales))
                            ShiftRow("مبيعات آجلة", MoneyFormatter.format(summary.creditSales), color = Color(0xFFE65100))
                            ShiftRow("تحصيلات ديون نقدية", MoneyFormatter.format(summary.cashCollections), color = Color(0xFF2E7D32))
                            if (summary.cashCustomerReturns > BigDecimal.ZERO) {
                                ShiftRow("مرتجعات زبائن نقدية", "- ${MoneyFormatter.format(summary.cashCustomerReturns)}", color = MaterialTheme.colorScheme.error)
                            }
                            if (summary.cashPurchases > BigDecimal.ZERO) {
                                ShiftRow("مشتريات/دفعات موردين نقدية", "- ${MoneyFormatter.format(summary.cashPurchases)}", color = MaterialTheme.colorScheme.error)
                            }
                            if (summary.cashExpenses > BigDecimal.ZERO) {
                                ShiftRow("مصروفات نقدية", "- ${MoneyFormatter.format(summary.cashExpenses)}", color = MaterialTheme.colorScheme.error)
                            }
                            HorizontalDivider()
                            ShiftRow("النقد المتوقع بالدرج", MoneyFormatter.format(summary.expectedCash), bold = true, color = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.height(4.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { closingTarget = openShift },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                                ) { Text("إغلاق الوردية (Z-Report)", fontSize = 12.sp) }
                                IconButton(onClick = { triggerPrintShift(openShift, summary) }) {
                                    Icon(Icons.Default.Print, "طباعة حرارية", tint = MaterialTheme.colorScheme.primary)
                                }
                                IconButton(onClick = { ShiftReportExporter.shareText(context, openShift, summary) }) {
                                    Icon(Icons.Default.Share, "مشاركة نص")
                                }
                                IconButton(onClick = { ShiftReportExporter.sharePdf(context, openShift, summary) }) {
                                    Icon(Icons.Default.PictureAsPdf, "مشاركة PDF", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            } else {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("⏱️ لا توجد وردية مفتوحة حالياً", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                            Text("افتح وردية لتتبع النقد في الدرج وإصدار تقرير الإقفال (Z-Report) تلقائياً.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                            Button(
                                onClick = { showOpenDialog = true },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
                            ) { Text("فتح وردية جديدة") }
                        }
                    }
                }
            }

            val closedShifts = shifts.filter { !it.isOpen }
            if (closedShifts.isNotEmpty()) {
                item {
                    Text(
                        "سجل الورديات السابقة (${closedShifts.size})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                items(closedShifts, key = { it.id }) { shift ->
                    val diff = shift.cashDifference ?: BigDecimal.ZERO
                    val diffColor = when {
                        diff.compareTo(BigDecimal.ZERO) > 0 -> Color(0xFF2E7D32)
                        diff.compareTo(BigDecimal.ZERO) < 0 -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.secondary
                    }
                    val diffLabel = when {
                        diff.compareTo(BigDecimal.ZERO) > 0 -> "فائض ${MoneyFormatter.format(diff)}"
                        diff.compareTo(BigDecimal.ZERO) < 0 -> "عجز ${MoneyFormatter.format(diff.abs())}"
                        else -> "مطابق تماماً"
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("👤 ${shift.cashierName.ifBlank { "—" }}", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                                Text(diffLabel, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = diffColor)
                            }
                            Text(
                                "${ShiftReportExporter.formatDateTime(shift.openedAt)}  ←  ${ShiftReportExporter.formatDateTime(shift.closedAt)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            ShiftRow("المبيعات (${shift.txCount})", MoneyFormatter.format(shift.totalSales))
                            ShiftRow("المتوقع / المعدود", "${MoneyFormatter.format(shift.expectedCash)} / ${MoneyFormatter.format(shift.closingCash ?: BigDecimal.ZERO)}")
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                TextButton(onClick = { triggerPrintShift(shift, null) }) { Text("طباعة", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary) }
                                TextButton(onClick = { ShiftReportExporter.shareText(context, shift, null) }) { Text("مشاركة نص", fontSize = 12.sp) }
                                TextButton(onClick = { ShiftReportExporter.sharePdf(context, shift, null) }) { Text("PDF", fontSize = 12.sp, color = MaterialTheme.colorScheme.error) }
                            }
                        }
                    }
                }
            } else if (openShift == null) {
                item {
                    EmptyState(message = "لا توجد ورديات سابقة بعد")
                }
            }
        }
    }
    }

    if (showPrinterPicker) {
        PrinterPickerDialog(
            onDismiss = { showPrinterPicker = false; pendingPrint = null },
            onSelected = { printer ->
                SettingsStore.printerMac = printer.mac
                SettingsStore.printerName = printer.name
                scope.launch {
                    prefsRepo.setPrinterMac(printer.mac)
                    prefsRepo.setPrinterName(printer.name)
                }
                showPrinterPicker = false
                pendingPrint?.let { (s, sum) -> triggerPrintShift(s, sum) }
                pendingPrint = null
            }
        )
    }

    if (showOpenDialog) {
        OpenShiftDialog(
            onDismiss = { showOpenDialog = false },
            onConfirm = { openingCash, notes ->
                val created = ShiftStore.openShift(openingCash, notes)
                AuditLogStore.log("فتح", "وردية", "كاشير: ${created.cashierName} — افتتاحي: ${MoneyFormatter.format(openingCash)}")
                showOpenDialog = false
            }
        )
    }

    closingTarget?.let { shift ->
        val summary = ShiftStore.computeSummary(shift)
        CloseShiftDialog(
            expectedCash = summary.expectedCash,
            onDismiss = { closingTarget = null },
            onConfirm = { countedCash, notes ->
                val closed = ShiftStore.closeShift(shift.id, countedCash, notes)
                if (closed != null) {
                    AuditLogStore.log(
                        "إغلاق",
                        "وردية",
                        "متوقع: ${MoneyFormatter.format(closed.expectedCash)} | معدود: ${MoneyFormatter.format(countedCash)} | فرق: ${MoneyFormatter.format(closed.cashDifference ?: BigDecimal.ZERO)}"
                    )
                }
                closingTarget = null
            }
        )
    }
}

@Composable
private fun ShiftRow(label: String, value: String, bold: Boolean = false, color: Color = MaterialTheme.colorScheme.onSurface) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            style = if (bold) MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = color
        )
    }
}

@Composable
fun OpenShiftDialog(
    onDismiss: () -> Unit,
    onConfirm: (BigDecimal, String) -> Unit
) {
    var openingStr by remember { mutableStateOf("0") }
    var notes by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("فتح وردية جديدة") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = openingStr,
                    onValueChange = { openingStr = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("الرصيد الافتتاحي للدرج") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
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
                    val amount = try { BigDecimal(openingStr.ifBlank { "0" }) } catch (_: Exception) { BigDecimal.ZERO }
                    onConfirm(amount.coerceAtLeast(BigDecimal.ZERO), notes)
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
            ) { Text("فتح الوردية") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
private fun CloseShiftDialog(
    expectedCash: BigDecimal,
    onDismiss: () -> Unit,
    onConfirm: (BigDecimal, String) -> Unit
) {
    var countedStr by remember { mutableStateOf(expectedCash.stripTrailingZeros().toPlainString()) }
    var notes by remember { mutableStateOf("") }
    val counted = try { BigDecimal(countedStr.ifBlank { "0" }) } catch (_: Exception) { BigDecimal.ZERO }
    val diff = counted - expectedCash
    val diffColor = when {
        diff.compareTo(BigDecimal.ZERO) > 0 -> Color(0xFF2E7D32)
        diff.compareTo(BigDecimal.ZERO) < 0 -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.secondary
    }
    val diffText = when {
        diff.compareTo(BigDecimal.ZERO) > 0 -> "فائض: ${MoneyFormatter.format(diff)}"
        diff.compareTo(BigDecimal.ZERO) < 0 -> "عجز: ${MoneyFormatter.format(diff.abs())}"
        else -> "الصندوق مطابق تماماً ✓"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إغلاق الوردية (Z-Report)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("النقد المتوقع بالدرج: ${MoneyFormatter.format(expectedCash)}", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
                OutlinedTextField(
                    value = countedStr,
                    onValueChange = { countedStr = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("المبلغ المعدود فعلياً") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(diffText, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = diffColor)
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("ملاحظات الإغلاق (اختياري)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(counted.coerceAtLeast(BigDecimal.ZERO), notes) },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) { Text("تأكيد الإغلاق") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}
