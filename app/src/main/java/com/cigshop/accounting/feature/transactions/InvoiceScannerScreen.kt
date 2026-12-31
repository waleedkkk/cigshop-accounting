package com.cigshop.accounting.feature.transactions

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cigshop.accounting.core.ai.InvoiceOcrService
import com.cigshop.accounting.core.ai.ParsedSupplierInvoice
import com.cigshop.accounting.core.data.AuditLogStore
import com.cigshop.accounting.core.data.InventoryStore
import com.cigshop.accounting.core.data.TransactionStore
import com.cigshop.accounting.core.data.TxLineItem
import com.cigshop.accounting.core.i18n.CurrencyConverter
import com.cigshop.accounting.core.i18n.MoneyFormatter
import com.cigshop.accounting.feature.settings.SettingsStore
import kotlinx.coroutines.launch
import java.math.BigDecimal

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InvoiceScannerScreen(
    onBack: () -> Unit,
    onSavedInvoice: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var isScanning by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var parsedInvoice by remember { mutableStateOf<ParsedSupplierInvoice?>(null) }
    var supplierName by remember { mutableStateOf("") }

    fun handleResult(res: Result<ParsedSupplierInvoice>) {
        isScanning = false
        res.onSuccess { inv ->
            parsedInvoice = inv
            supplierName = inv.supplierName.ifBlank { "مورد نقدي" }
            errorMessage = null
        }.onFailure { err ->
            errorMessage = err.message ?: "تعذر قراءة الفاتورة"
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            isScanning = true
            errorMessage = null
            scope.launch { handleResult(InvoiceOcrService.scanUri(context, uri)) }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            isScanning = true
            errorMessage = null
            scope.launch { handleResult(InvoiceOcrService.scanBitmap(bitmap)) }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("🤖 مسح فاتورة مورد (AI)", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "رجوع")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = modifier.fillMaxSize().padding(padding).background(MaterialTheme.colorScheme.surface).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "التقط صورة أو اختر فاتورة مورد لاستخراج الأصناف والأسعار وتحويلها مباشرة إلى فاتورة شراء.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { cameraLauncher.launch(null) },
                            enabled = !isScanning,
                            modifier = Modifier.weight(1f)
                        ) { Text("📷 تصوير") }
                        OutlinedButton(
                            onClick = { galleryLauncher.launch("image/*") },
                            enabled = !isScanning,
                            modifier = Modifier.weight(1f)
                        ) { Text("🖼️ من المعرض") }
                    }
                }
            }

            if (isScanning) {
                Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator()
                        Text("جارٍ تحليل الفاتورة عبر Gemini AI...", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            errorMessage?.let { msg ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        msg,
                        modifier = Modifier.padding(12.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            parsedInvoice?.let { inv ->
                OutlinedTextField(
                    value = supplierName,
                    onValueChange = { supplierName = it },
                    label = { Text("اسم المورد") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                val baseCurrency = MoneyFormatter.currencyCode
                val ocrCurrency = CurrencyConverter.normalizeCode(inv.currencyCode).ifBlank { baseCurrency }
                val rate = CurrencyConverter.rateToBase(ocrCurrency, baseCurrency, SettingsStore.exchangeRatesMap())
                val isForeign = ocrCurrency != baseCurrency
                val totalInBase = if (isForeign) CurrencyConverter.toBase(inv.totalAmount, rate) else inv.totalAmount

                Text(
                    "الأصناف المستخرجة (${inv.items.size}) — الإجمالي: ${MoneyFormatter.format(totalInBase)}" +
                        (if (isForeign) " (${MoneyFormatter.formatInCurrency(inv.totalAmount, ocrCurrency)})" else ""),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )

                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(inv.items) { idx, item ->
                        val matched = if (item.barcode.isNotBlank()) {
                            InventoryStore.findByBarcode(item.barcode)
                        } else {
                            InventoryStore.products.firstOrNull { it.name.contains(item.name, ignoreCase = true) || item.name.contains(it.name, ignoreCase = true) }
                        }
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${idx + 1}. ${item.name}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        if (matched != null) "✅ مطابق في المخزون: ${matched.name}" else "⚠️ صنف جديد (سيُسجل بدون تعديل مخزون)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (matched != null) Color(0xFF2E7D32) else Color(0xFFE65100)
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("${item.quantity} × ${MoneyFormatter.formatInCurrency(item.unitPrice, ocrCurrency)}", style = MaterialTheme.typography.labelSmall)
                                    Text(MoneyFormatter.formatInCurrency(item.lineTotal, ocrCurrency), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        val lineItems = inv.items.map { item ->
                            val matched = if (item.barcode.isNotBlank()) {
                                InventoryStore.findByBarcode(item.barcode)
                            } else {
                                InventoryStore.products.firstOrNull { it.name.contains(item.name, ignoreCase = true) || item.name.contains(it.name, ignoreCase = true) }
                            }
                            val unitBase = if (isForeign) CurrencyConverter.toBase(item.unitPrice, rate) else item.unitPrice
                            val lineBase = if (isForeign) CurrencyConverter.toBase(item.lineTotal, rate) else item.lineTotal
                            TxLineItem(
                                productId = matched?.id ?: "",
                                productName = matched?.name ?: item.name,
                                quantity = item.quantity,
                                unitPrice = unitBase,
                                lineTotal = lineBase,
                                costAtSale = unitBase
                            )
                        }
                        val subtotal = lineItems.fold(BigDecimal.ZERO) { acc, li -> acc + li.lineTotal }
                        if (subtotal <= BigDecimal.ZERO) {
                            errorMessage = "لا توجد مبالغ صالحة لحفظ الفاتورة"
                            return@Button
                        }
                        val tx = TransactionStore.add(
                            party = supplierName.ifBlank { "مورد نقدي" },
                            type = "شراء",
                            subtotal = subtotal,
                            paid = BigDecimal.ZERO,
                            lineItems = lineItems,
                            paymentMethod = "",
                            currencyCode = if (isForeign) ocrCurrency else "",
                            exchangeRate = if (isForeign) rate else BigDecimal.ONE,
                            originalTotal = if (isForeign) inv.totalAmount else null
                        )
                        AuditLogStore.log("إضافة", "شراء (مسح AI)", "${tx.party} — ${MoneyFormatter.format(tx.total)}")
                        onSavedInvoice(tx.id)
                    },
                    enabled = inv.items.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
                ) {
                    Text("✅ اعتماد وحفظ كفاتورة شراء", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
