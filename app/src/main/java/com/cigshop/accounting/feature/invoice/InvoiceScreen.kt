package com.cigshop.accounting.feature.invoice

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.cigshop.accounting.core.data.InventoryStore
import com.cigshop.accounting.core.data.PartyStore
import com.cigshop.accounting.core.data.TransactionStore
import com.cigshop.accounting.core.data.TxItem
import com.cigshop.accounting.core.i18n.MoneyFormatter
import com.cigshop.accounting.core.notifications.WhatsAppShareHelper
import com.cigshop.accounting.core.preferences.UserPreferencesRepository
import com.cigshop.accounting.core.printing.ThermalPrinterManager
import com.cigshop.accounting.feature.settings.PrinterPickerDialog
import com.cigshop.accounting.feature.settings.SettingsStore
import com.cigshop.accounting.ui.components.EmptyState
import kotlinx.coroutines.launch
import java.math.BigDecimal

@Composable
fun InvoiceScreen(
    txId: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tx = TransactionStore.transactions.find { it.id == txId }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val prefsRepo = remember { UserPreferencesRepository(context.applicationContext) }
    var showPrinterPicker by remember { mutableStateOf(false) }
    var isPrinting by remember { mutableStateOf(false) }
    var showWhatsAppMenu by remember { mutableStateOf(false) }

    fun triggerPrint(targetTx: TxItem) {
        if (SettingsStore.printerMac.isBlank()) {
            showPrinterPicker = true
            return
        }
        isPrinting = true
        scope.launch {
            val res = ThermalPrinterManager.printInvoice(context, targetTx)
            isPrinting = false
            snackbarHostState.showSnackbar(
                if (res.isSuccess) "تم إرسال الفاتورة للطابعة ✓"
                else res.exceptionOrNull()?.message ?: "تعذرت الطباعة"
            )
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = modifier
    ) { scaffoldPadding ->
    Column(modifier = Modifier.fillMaxSize().padding(scaffoldPadding).background(MaterialTheme.colorScheme.surface)) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (tx != null) {
                Row {
                    IconButton(onClick = { triggerPrint(tx) }, enabled = !isPrinting) {
                        Icon(Icons.Default.Print, "طباعة حرارية", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = { shareInvoicePdf(context, tx) }) {
                        Icon(Icons.Default.PictureAsPdf, "PDF", tint = MaterialTheme.colorScheme.error)
                    }
                    IconButton(onClick = { shareInvoiceText(context, tx) }) {
                        Icon(Icons.Default.Share, "مشاركة", tint = MaterialTheme.colorScheme.secondary)
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("فاتورة", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
                Spacer(modifier = Modifier.width(8.dp))
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "رجوع")
                }
            }
        }

        if (tx == null) {
            EmptyState(message = "لم يتم العثور على المعاملة")
        } else {
            val partyPhone = if (tx.type == "بيع") {
                PartyStore.customers.find { it.name == tx.party }?.phone.orEmpty()
            } else {
                PartyStore.suppliers.find { it.name == tx.party }?.phone.orEmpty()
            }
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                        // Shop name & info
                        Text(SettingsStore.shopName, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                        if (SettingsStore.businessAddress.isNotEmpty()) {
                            Text(SettingsStore.businessAddress, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                        }
                        if (SettingsStore.vatNumber.isNotEmpty()) {
                            Text("الرقم الضريبي: ${SettingsStore.vatNumber}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                        }
                        if (SettingsStore.shopPhone.isNotEmpty()) {
                            Text("هاتف: ${SettingsStore.shopPhone}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(12.dp))

                        // Invoice meta
                        InvoiceRow("رقم الفاتورة", "${SettingsStore.invoicePrefix}${tx.id}")
                        InvoiceRow("التاريخ", tx.date)
                        InvoiceRow("النوع", tx.type)
                        InvoiceRow(if (tx.type == "بيع") "الزبون" else "المورد", tx.party)
                        if (tx.safeCreatedByName.isNotBlank()) {
                            InvoiceRow("الموظف", tx.safeCreatedByName)
                        }
                        if (tx.safePaymentMethod.isNotEmpty()) {
                            InvoiceRow("طريقة الدفع", tx.safePaymentMethod)
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(12.dp))

                        // Line items
                        if (tx.safeLineItems.isNotEmpty()) {
                            Text("المنتجات", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.End)
                            Spacer(modifier = Modifier.height(8.dp))
                            tx.safeLineItems.forEach { li ->
                                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                    val liProduct = InventoryStore.products.find { it.id == li.productId }
                                    val qtyDisplay = com.cigshop.accounting.core.data.UnitConversionHelper.formatLineItemQty(li, liProduct)
                                    Text("${li.productName} × $qtyDisplay", style = MaterialTheme.typography.bodyMedium)
                                    Text(MoneyFormatter.format(li.lineTotal), style = MaterialTheme.typography.bodyMedium)
                                }
                                if (li.freeQty > 0) {
                                    Text(
                                        "🎁 ${li.freeQty} مجاناً (وفّرت ${MoneyFormatter.format(li.offerSaving)})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.fillMaxWidth(),
                                        textAlign = TextAlign.End
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            HorizontalDivider()
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        // Totals
                        if (tx.discount > BigDecimal.ZERO || tx.tax > BigDecimal.ZERO) {
                            InvoiceRow("المبلغ قبل الخصم", MoneyFormatter.format(tx.subtotal))
                            if (tx.discount > BigDecimal.ZERO) {
                                val discountLabel = when (tx.discountType) {
                                    "PERCENT" -> "الخصم (${tx.discountValue}%)"
                                    else -> "الخصم"
                                }
                                InvoiceRow(discountLabel, "- ${MoneyFormatter.format(tx.discount)}")
                            }
                            if (tx.tax > BigDecimal.ZERO) {
                                InvoiceRow("الضريبة", "+ ${MoneyFormatter.format(tx.tax)}")
                            }
                        }
                        InvoiceRow("الإجمالي", MoneyFormatter.format(tx.total), bold = true)
                        if (tx.isForeignCurrency) {
                            InvoiceRow(
                                "بالعملة الأصلية (سعر الصرف ${tx.safeExchangeRate.stripTrailingZeros().toPlainString()})",
                                MoneyFormatter.formatInCurrency(tx.originalTotal ?: BigDecimal.ZERO, tx.safeCurrencyCode),
                                valueColor = MaterialTheme.colorScheme.primary
                            )
                        }
                        InvoiceRow("المدفوع", MoneyFormatter.format(tx.paid))
                        if (tx.due > BigDecimal.ZERO) {
                            InvoiceRow("المتبقي", MoneyFormatter.format(tx.due), valueColor = MaterialTheme.colorScheme.error)
                        }

                        val totalSavings = tx.safeLineItems.fold(BigDecimal.ZERO) { acc, li -> acc + li.offerSaving }
                        if (totalSavings > BigDecimal.ZERO) {
                            InvoiceRow("إجمالي التوفير من العروض", MoneyFormatter.format(totalSavings), valueColor = MaterialTheme.colorScheme.secondary)
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(8.dp))

                        // Status
                        val statusColor = when (tx.status) {
                            "FULL" -> androidx.compose.ui.graphics.Color(0xFF2E7D32)
                            "PARTIAL" -> androidx.compose.ui.graphics.Color(0xFFE65100)
                            else -> androidx.compose.ui.graphics.Color(0xFFC62828)
                        }
                        Text(tx.statusLabel, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = statusColor, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    }
                }

                // Print & WhatsApp row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { triggerPrint(tx) },
                        enabled = !isPrinting,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) { Text(if (isPrinting) "جاري الطباعة..." else "🖨️ طباعة حرارية") }

                    Box(modifier = Modifier.weight(1f)) {
                        Button(
                            onClick = { showWhatsAppMenu = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366))
                        ) { Text("💬 واتساب") }
                        DropdownMenu(expanded = showWhatsAppMenu, onDismissRequest = { showWhatsAppMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("🖼️ إرسال صورة الإيصال عبر واتساب") },
                                onClick = {
                                    showWhatsAppMenu = false
                                    WhatsAppShareHelper.shareInvoiceImage(context, tx)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("💬 إرسال نص الفاتورة للعميل") },
                                onClick = {
                                    showWhatsAppMenu = false
                                    WhatsAppShareHelper.shareInvoiceToCustomerWhatsApp(context, tx, partyPhone)
                                }
                            )
                        }
                    }
                }

                // Share buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { shareInvoicePdf(context, tx) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) { Text("📄 مشاركة PDF") }

                    Button(
                        onClick = { shareInvoiceText(context, tx) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                    ) { Text("📝 مشاركة نص") }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
    }
    } // CompositionLocalProvider

    if (showPrinterPicker && tx != null) {
        PrinterPickerDialog(
            onDismiss = { showPrinterPicker = false },
            onSelected = { printer ->
                SettingsStore.printerMac = printer.mac
                SettingsStore.printerName = printer.name
                scope.launch {
                    prefsRepo.setPrinterMac(printer.mac)
                    prefsRepo.setPrinterName(printer.name)
                }
                showPrinterPicker = false
                triggerPrint(tx)
            }
        )
    }
}

@Composable
private fun InvoiceRow(
    label: String,
    value: String,
    bold: Boolean = false,
    valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface
) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = if (bold) MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.bodyMedium, color = valueColor)
    }
}

private fun shareInvoiceText(context: Context, tx: TxItem) {
    val lines = buildString {
        appendLine("═══════════════════════")
        appendLine("       ${SettingsStore.shopName}")
        if (SettingsStore.businessAddress.isNotEmpty()) appendLine("       ${SettingsStore.businessAddress}")
        if (SettingsStore.vatNumber.isNotEmpty()) appendLine("   الرقم الضريبي: ${SettingsStore.vatNumber}")
        if (SettingsStore.shopPhone.isNotEmpty()) appendLine("   هاتف: ${SettingsStore.shopPhone}")
        appendLine("═══════════════════════")
        appendLine("فاتورة رقم: ${SettingsStore.invoicePrefix}${tx.id}")
        appendLine("التاريخ: ${tx.date}")
        appendLine("النوع: ${tx.type}")
        appendLine(if (tx.type == "بيع") "العميل: ${tx.party}" else "المورد: ${tx.party}")
        if (tx.safeCreatedByName.isNotBlank()) appendLine("الموظف: ${tx.safeCreatedByName}")
        if (tx.safePaymentMethod.isNotEmpty()) appendLine("طريقة الدفع: ${tx.safePaymentMethod}")
        appendLine("───────────────────────")
        if (tx.safeLineItems.isNotEmpty()) {
            tx.safeLineItems.forEach { li ->
                val liProd = InventoryStore.products.find { it.id == li.productId }
                val qtyDisp = com.cigshop.accounting.core.data.UnitConversionHelper.formatLineItemQty(li, liProd)
                appendLine("${li.productName} × $qtyDisp = ${MoneyFormatter.format(li.lineTotal)}")
            }
            appendLine("───────────────────────")
        }
        if (tx.discount > BigDecimal.ZERO) appendLine("خصم: ${MoneyFormatter.format(tx.discount)}")
        if (tx.tax > BigDecimal.ZERO) appendLine("ضريبة: ${MoneyFormatter.format(tx.tax)}")
        appendLine("الإجمالي: ${MoneyFormatter.formatWithOriginal(tx.total, tx.safeCurrencyCode, tx.originalTotal)}")
        appendLine("المدفوع: ${MoneyFormatter.format(tx.paid)}")
        if (tx.due > BigDecimal.ZERO) appendLine("المتبقي: ${MoneyFormatter.format(tx.due)}")
        appendLine("الحالة: ${tx.statusLabel}")
        appendLine("═══════════════════════")
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, lines)
        putExtra(Intent.EXTRA_SUBJECT, "فاتورة #${tx.id} — ${SettingsStore.shopName}")
    }
    context.startActivity(Intent.createChooser(intent, "مشاركة الفاتورة"))
}

private fun shareInvoicePdf(context: Context, tx: TxItem) {
    val pageWidth = 595  // A4 width in points
    val pageHeight = 842 // A4 height in points
    val margin = 40f

    val document = PdfDocument()
    val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
    val page = document.startPage(pageInfo)
    val canvas = page.canvas

    val titlePaint = Paint().apply {
        textSize = 22f; isFakeBoldText = true; textAlign = Paint.Align.CENTER; isAntiAlias = true
    }
    val headerPaint = Paint().apply {
        textSize = 14f; isFakeBoldText = true; textAlign = Paint.Align.RIGHT; isAntiAlias = true
    }
    val bodyPaint = Paint().apply {
        textSize = 12f; textAlign = Paint.Align.RIGHT; isAntiAlias = true
    }
    val bodyLeftPaint = Paint().apply {
        textSize = 12f; textAlign = Paint.Align.LEFT; isAntiAlias = true
    }
    val smallPaint = Paint().apply {
        textSize = 11f; textAlign = Paint.Align.CENTER; isAntiAlias = true; color = 0xFF666666.toInt()
    }
    val linePaint = Paint().apply {
        strokeWidth = 1f; color = 0xFFCCCCCC.toInt()
    }
    val boldBodyPaint = Paint().apply {
        textSize = 13f; isFakeBoldText = true; textAlign = Paint.Align.RIGHT; isAntiAlias = true
    }
    val boldLeftPaint = Paint().apply {
        textSize = 13f; isFakeBoldText = true; textAlign = Paint.Align.LEFT; isAntiAlias = true
    }

    var y = margin + 30f
    val rightX = pageWidth - margin
    val leftX = margin

    // Shop name (centered)
    canvas.drawText(SettingsStore.shopName, pageWidth / 2f, y, titlePaint)
    y += 24f

    if (SettingsStore.businessAddress.isNotEmpty()) {
        canvas.drawText(SettingsStore.businessAddress, pageWidth / 2f, y, smallPaint)
        y += 18f
    }
    if (SettingsStore.vatNumber.isNotEmpty()) {
        canvas.drawText("الرقم الضريبي: ${SettingsStore.vatNumber}", pageWidth / 2f, y, smallPaint)
        y += 18f
    }
    if (SettingsStore.shopPhone.isNotEmpty()) {
        canvas.drawText("هاتف: ${SettingsStore.shopPhone}", pageWidth / 2f, y, smallPaint)
        y += 18f
    }

    y += 8f
    canvas.drawLine(leftX, y, rightX, y, linePaint)
    y += 20f

    // Invoice meta — RTL aligned
    fun drawRow(label: String, value: String, paint: Paint = bodyPaint, valuePaint: Paint = bodyLeftPaint) {
        canvas.drawText(label, rightX, y, paint)
        canvas.drawText(value, leftX, y, valuePaint)
        y += 20f
    }

    drawRow("رقم الفاتورة", "${SettingsStore.invoicePrefix}${tx.id}", headerPaint, boldLeftPaint)
    drawRow("التاريخ", tx.date)
    drawRow("النوع", tx.type)
    drawRow(if (tx.type == "بيع") "الزبون" else "المورد", tx.party)
    if (tx.safeCreatedByName.isNotBlank()) {
        drawRow("الموظف", tx.safeCreatedByName)
    }
    if (tx.safePaymentMethod.isNotEmpty()) {
        drawRow("طريقة الدفع", tx.safePaymentMethod)
    }

    y += 4f
    canvas.drawLine(leftX, y, rightX, y, linePaint)
    y += 16f

    // Line items
    if (tx.safeLineItems.isNotEmpty()) {
        canvas.drawText("المنتجات", rightX, y, headerPaint)
        y += 20f

        // Table header
        canvas.drawText("المنتج", rightX, y, boldBodyPaint)
        canvas.drawText("الكمية", pageWidth / 2f, y, Paint().apply {
            textSize = 13f; isFakeBoldText = true; textAlign = Paint.Align.CENTER; isAntiAlias = true
        })
        canvas.drawText("المبلغ", leftX, y, boldLeftPaint)
        y += 4f
        canvas.drawLine(leftX, y, rightX, y, linePaint)
        y += 16f

        tx.safeLineItems.forEach { li ->
            val liProd = InventoryStore.products.find { it.id == li.productId }
            val qtyDisp = com.cigshop.accounting.core.data.UnitConversionHelper.formatLineItemQty(li, liProd)
            canvas.drawText(li.productName, rightX, y, bodyPaint)
            canvas.drawText(qtyDisp, pageWidth / 2f, y, Paint().apply {
                textSize = 12f; textAlign = Paint.Align.CENTER; isAntiAlias = true
            })
            canvas.drawText(MoneyFormatter.format(li.lineTotal), leftX, y, bodyLeftPaint)
            y += 18f
            if (li.freeQty > 0) {
                val offerPaint = Paint().apply {
                    textSize = 10f; textAlign = Paint.Align.RIGHT; isAntiAlias = true; color = 0xFF1565C0.toInt()
                }
                canvas.drawText("🎁 ${li.freeQty} مجاناً (وفّرت ${MoneyFormatter.format(li.offerSaving)})", rightX, y, offerPaint)
                y += 16f
            }
        }

        y += 4f
        canvas.drawLine(leftX, y, rightX, y, linePaint)
        y += 16f
    }

    // Totals
    if (tx.discount > BigDecimal.ZERO || tx.tax > BigDecimal.ZERO) {
        drawRow("المبلغ قبل الخصم", MoneyFormatter.format(tx.subtotal))
        if (tx.discount > BigDecimal.ZERO) {
            val discountLabel = when (tx.discountType) {
                "PERCENT" -> "الخصم (${tx.discountValue}%)"
                else -> "الخصم"
            }
            drawRow(discountLabel, "- ${MoneyFormatter.format(tx.discount)}")
        }
        if (tx.tax > BigDecimal.ZERO) {
            drawRow("الضريبة", "+ ${MoneyFormatter.format(tx.tax)}")
        }
    }

    drawRow("الإجمالي", MoneyFormatter.format(tx.total), headerPaint, boldLeftPaint)
    val origTotalPdf = tx.originalTotal
    if (tx.isForeignCurrency && origTotalPdf != null) {
        drawRow("بالعملة الأصلية (${tx.safeCurrencyCode})", MoneyFormatter.formatInCurrency(origTotalPdf, tx.safeCurrencyCode))
    }
    drawRow("المدفوع", MoneyFormatter.format(tx.paid))
    if (tx.due > BigDecimal.ZERO) {
        val errorPaint = Paint().apply {
            textSize = 12f; textAlign = Paint.Align.LEFT; isAntiAlias = true; color = 0xFFC62828.toInt()
        }
        drawRow("المتبقي", MoneyFormatter.format(tx.due), bodyPaint, errorPaint)
    }

    y += 8f
    canvas.drawLine(leftX, y, rightX, y, linePaint)
    y += 20f

    // Status
    val statusColor = when (tx.status) {
        "FULL" -> 0xFF2E7D32.toInt()
        "PARTIAL" -> 0xFFE65100.toInt()
        else -> 0xFFC62828.toInt()
    }
    val statusPaint = Paint().apply {
        textSize = 16f; isFakeBoldText = true; textAlign = Paint.Align.CENTER; isAntiAlias = true; color = statusColor
    }
    canvas.drawText(tx.statusLabel, pageWidth / 2f, y, statusPaint)

    document.finishPage(page)

    // Save to cache and share
    val filename = "فاتورة_${SettingsStore.invoicePrefix}${tx.id}.pdf"
    val file = java.io.File(context.cacheDir, filename)
    file.outputStream().use { document.writeTo(it) }
    document.close()

    val uri = androidx.core.content.FileProvider.getUriForFile(
        context, "${context.packageName}.fileprovider", file
    )
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, "فاتورة #${tx.id} — ${SettingsStore.shopName}")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "مشاركة فاتورة PDF"))
}

private fun formatKiloQty(grams: Int, withUnit: Boolean = true): String {
    val kg = grams / 1000.0
    val num = if (grams % 1000 == 0) "${kg.toInt()}" else String.format(java.util.Locale.US, "%.2f", kg)
    return if (withUnit) "$num كيلو" else num
}