package com.cigshop.accounting.feature.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.cigshop.accounting.core.data.InventoryStore
import com.cigshop.accounting.ui.barcode.BarcodeExportManager
import androidx.compose.ui.window.PopupProperties
import androidx.activity.compose.BackHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BarcodeExportDialog(
    onDismiss: () -> Unit,
    onSuccess: (fileName: String) -> Unit = {},
    onError: (error: String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedMode by remember { mutableStateOf("existing") } // "existing" or "custom"
    var selectedProduct by remember { mutableStateOf(if (InventoryStore.products.isNotEmpty()) InventoryStore.products[0].name else "") }
    var customProductName by remember { mutableStateOf("") }
    var customSku by remember { mutableStateOf("") }
    var quantityStr by remember { mutableStateOf("40") }
    var isGenerating by remember { mutableStateOf(false) }
    var expandedProducts by remember { mutableStateOf(false) }
    var productSearchText by remember { mutableStateOf(selectedProduct) }
    var generatedFile by remember { mutableStateOf<File?>(null) }

    val productName = if (selectedMode == "existing") selectedProduct else customProductName
    val quantity = quantityStr.toIntOrNull() ?: 40
    val selectedProductData = InventoryStore.products.find { it.name == selectedProduct }
    val barcodeSku = when {
        selectedMode == "custom" -> customSku.ifBlank { customProductName }
        selectedProductData != null -> selectedProductData.sku.ifBlank { selectedProduct }
        else -> selectedProduct
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("📊 توليد ملصقات باركود", textAlign = TextAlign.Start, modifier = Modifier.fillMaxWidth()) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .fillMaxWidth()
            ) {
                if (generatedFile != null) {
                    // Success state - show file info and share button
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                "✅ تم التوليد بنجاح!",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                "الملف: ${generatedFile!!.name}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                "الموقع: ${generatedFile!!.absolutePath}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                } else {
                    // Input state
                    Text("اختر المصدر:", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedMode == "existing",
                            onClick = { selectedMode = "existing" },
                            label = { Text("منتج موجود") },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = selectedMode == "custom",
                            onClick = { selectedMode = "custom" },
                            label = { Text("مخصص") },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Product selector or custom input
                    if (selectedMode == "existing") {
                        Text("اختر المنتج:", style = MaterialTheme.typography.labelMedium)
                        if (InventoryStore.products.isNotEmpty()) {
                            BackHandler(enabled = expandedProducts) { expandedProducts = false }
                            ExposedDropdownMenuBox(
                                expanded = expandedProducts,
                                onExpandedChange = { expandedProducts = it }
                            ) {
                                OutlinedTextField(
                                    value = productSearchText,
                                    onValueChange = { typed ->
                                        productSearchText = typed
                                        expandedProducts = typed.isNotBlank()
                                    },
                                    label = { Text("📦 اختر منتج") },
                                    modifier = Modifier.fillMaxWidth().menuAnchor(),
                                    singleLine = true,
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedProducts) }
                                )
                                val filtered = InventoryStore.products.filter {
                                    it.name.contains(productSearchText, ignoreCase = true)
                                }
                                if (filtered.isNotEmpty()) {
                                    DropdownMenu(
                                        expanded = expandedProducts,
                                        onDismissRequest = { expandedProducts = false },
                                        modifier = Modifier.exposedDropdownSize(),
                                        properties = PopupProperties(focusable = false)
                                    ) {
                                        filtered.forEach { product ->
                                            DropdownMenuItem(
                                                text = { Text("${product.name} (${product.sku})") },
                                                onClick = {
                                                    selectedProduct = product.name
                                                    productSearchText = product.name
                                                    expandedProducts = false
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Text(
                                "لا توجد منتجات. أضف منتجات في المخزون أولاً.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    } else {
                        Text("اسم المنتج:", style = MaterialTheme.typography.labelMedium)
                        OutlinedTextField(
                            value = customProductName,
                            onValueChange = { customProductName = it },
                            label = { Text("أدخل اسم المنتج") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )

                        Spacer(modifier = Modifier.height(8.dp))
                        Text("رقم الباركود (SKU):", style = MaterialTheme.typography.labelMedium)
                        OutlinedTextField(
                            value = customSku,
                            onValueChange = { customSku = it.filter { c -> c.isLetterOrDigit() || c in "-_" }.take(20) },
                            label = { Text("أرقام وأحرف إنجليزية فقط") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        Text(
                            "ترك هذا الحقل فارغاً سيولد رقماً تلقائياً من اسم المنتج",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Quantity input
                    Text("عدد الملصقات:", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = quantityStr,
                            onValueChange = { quantityStr = it.filter { c -> c.isDigit() }.take(3) },
                            modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true
                        )
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Button(
                                onClick = { quantityStr = (quantity + 40).coerceAtMost(500).toString() },
                                modifier = Modifier.height(36.dp),
                                contentPadding = PaddingValues(4.dp)
                            ) {
                                Text("➕", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    // Info
                    Text(
                        "سيتم توليد ${(quantity + 39) / 40} صفحة A4 (كل صفحة تحتوي 40 ملصق)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (isGenerating) {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(40.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (generatedFile != null) {
                // Share button when file is generated
                Button(
                    onClick = {
                        try {
                            val fileUri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                generatedFile!!
                            )
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "application/pdf"
                                putExtra(Intent.EXTRA_STREAM, fileUri)
                                putExtra(Intent.EXTRA_SUBJECT, "ملصقات باركود - ${generatedFile!!.nameWithoutExtension}")
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "مشاركة الملف"))
                            onDismiss()
                        } catch (e: Exception) {
                            onError("خطأ في المشاركة: ${e.message}")
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("📤 مشاركة الملف")
                }
            } else {
                // Generate button
                Button(
                    onClick = {
                        if (productName.isBlank()) {
                            onError("يرجى إدخال اسم المنتج")
                            return@Button
                        }
                        if (quantity <= 0) {
                            onError("الكمية يجب أن تكون أكبر من 0")
                            return@Button
                        }

                        if (barcodeSku.isBlank()) {
                            onError("خطأ: لا يمكن توليد باركود - SKU فارغ")
                            return@Button
                        }

                        isGenerating = true
                        scope.launch {
                            try {
                                val pdfFile = withContext(Dispatchers.IO) {
                                    BarcodeExportManager.generatePdfWithBarcodes(
                                        productName = productName,
                                        barcodeSku = barcodeSku,
                                        quantity = quantity,
                                        context = context
                                    )
                                }
                                generatedFile = pdfFile
                                onSuccess(pdfFile.name)
                                isGenerating = false
                            } catch (e: Exception) {
                                onError(e.message ?: "خطأ غير معروف")
                                isGenerating = false
                            }
                        }
                    },
                    enabled = !isGenerating && productName.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("📝 توليد PDF")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isGenerating
            ) {
                Text("إلغاء")
            }
        }
    )
}


