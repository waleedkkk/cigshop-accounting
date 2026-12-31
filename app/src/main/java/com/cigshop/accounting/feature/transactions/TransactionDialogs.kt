package com.cigshop.accounting.feature.transactions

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
import androidx.compose.material.icons.automirrored.filled.List
import com.cigshop.accounting.ui.components.GradientHeader
import com.cigshop.accounting.ui.components.ProductImage
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import com.cigshop.accounting.ui.navigation.Screen
import androidx.compose.material3.*
import androidx.compose.ui.window.Dialog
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cigshop.accounting.core.data.Party
import com.cigshop.accounting.core.data.PartyKind
import com.cigshop.accounting.core.data.PartyStore
import com.cigshop.accounting.core.data.TransactionStore
import com.cigshop.accounting.core.data.TxItem
import com.cigshop.accounting.core.data.InventoryStore
import com.cigshop.accounting.core.data.ProductItem
import com.cigshop.accounting.core.data.TxLineItem
import com.cigshop.accounting.core.i18n.MoneyFormatter
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableStateListOf
import com.cigshop.accounting.ui.components.ConfirmDeleteDialog
import com.cigshop.accounting.ui.components.EmptyState
import com.cigshop.accounting.ui.components.DateFilter
import com.cigshop.accounting.ui.components.DateFilterChips
import com.cigshop.accounting.ui.components.CustomDateHolder
import com.cigshop.accounting.core.auth.CurrentUser
import com.cigshop.accounting.core.subscription.FeatureFlagManager
import com.cigshop.accounting.core.subscription.SubscriptionManager
import com.cigshop.accounting.core.data.AuditLogStore
import com.cigshop.accounting.core.data.PaymentStore
import com.cigshop.accounting.feature.settings.SettingsStore
import com.cigshop.accounting.ui.components.animateListItem
import com.cigshop.accounting.ui.components.pressEffect
import androidx.compose.ui.window.PopupProperties
import androidx.activity.compose.BackHandler
import java.math.BigDecimal


@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditTransactionDialog(
    tx: TxItem,
    onDismiss: () -> Unit,
    onSave: (String, String, BigDecimal, BigDecimal, BigDecimal, BigDecimal) -> Unit
) {
    var isSale by remember { mutableStateOf(tx.type == "بيع") }
    var totalStr by remember { mutableStateOf(tx.subtotal.toPlainString()) }
    val initialMode = when (tx.status) {
        "FULL" -> "مدفوع"
        "PARTIAL" -> "جزئي"
        else -> "آجل"
    }
    var paymentMode by remember { mutableStateOf(initialMode) }
    var partialPaidStr by remember { mutableStateOf(if (initialMode == "جزئي") tx.paid.toPlainString() else "") }
    var discountStr by remember { mutableStateOf(tx.discount.toPlainString().let { if (it == "0") "" else it }) }
    var taxPercentStr by remember {
        mutableStateOf(
            if (tx.taxPercent > BigDecimal.ZERO) tx.taxPercent.stripTrailingZeros().toPlainString()
            else if (tx.tax > BigDecimal.ZERO) {
                // fallback: back-calculate for old records without taxPercent
                val base = (tx.subtotal - tx.discount).coerceAtLeast(BigDecimal.ONE)
                tx.tax.multiply(BigDecimal("100")).divide(base, 2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
            } else ""
        )
    }

    val partyList = if (isSale) PartyStore.customers else PartyStore.suppliers
    var selectedParty by remember { mutableStateOf(partyList.find { it.name == tx.party }) }
    var dropdownExpanded by remember { mutableStateOf(false) }
    var editPartySearchText by remember { mutableStateOf(selectedParty?.name ?: tx.party) }

    LaunchedEffect(isSale) {
        val newList = if (isSale) PartyStore.customers else PartyStore.suppliers
        selectedParty = newList.find { it.name == tx.party }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تعديل المعاملة", textAlign = TextAlign.Start, modifier = Modifier.fillMaxWidth()) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("🏷️ النوع:", style = MaterialTheme.typography.bodyMedium)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = if (isSale) "بيع" else "شراء",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                BackHandler(enabled = dropdownExpanded) { dropdownExpanded = false }
                ExposedDropdownMenuBox(
                    expanded = dropdownExpanded,
                    onExpandedChange = { dropdownExpanded = it }
                ) {
                    OutlinedTextField(
                        value = editPartySearchText,
                        onValueChange = { typed ->
                            editPartySearchText = typed
                            dropdownExpanded = typed.isNotBlank()
                        },
                        label = { Text(if (isSale) "👤 الزبون" else "👤 المورد") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(),
                        singleLine = true
                    )
                    val filteredEditParties = partyList.filter {
                        it.name.contains(editPartySearchText, ignoreCase = true)
                    }
                    DropdownMenu(expanded = dropdownExpanded, onDismissRequest = { dropdownExpanded = false }, modifier = Modifier.exposedDropdownSize(), properties = PopupProperties(focusable = false)) {
                        filteredEditParties.forEach { party ->
                            DropdownMenuItem(
                                text = { Text(party.name) },
                                onClick = { selectedParty = party; editPartySearchText = party.name; dropdownExpanded = false }
                            )
                        }
                    }
                }

                OutlinedTextField(value = totalStr, onValueChange = { totalStr = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("💰 المبلغ قبل الخصم والضريبة (₪)") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))

                Text("💳 حالة الدفع:", style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf("مدفوع", "جزئي", "آجل").forEach { mode ->
                        val selected = paymentMode == mode
                        FilterChip(
                            selected = selected,
                            onClick = { paymentMode = mode; if (mode != "جزئي") partialPaidStr = "" },
                            label = { Text(mode) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = when (mode) {
                                    "مدفوع" -> MaterialTheme.colorScheme.secondary
                                    "جزئي"  -> MaterialTheme.colorScheme.tertiary
                                    else     -> MaterialTheme.colorScheme.error
                                }.copy(alpha = 0.18f)
                            )
                        )
                    }
                }
                if (paymentMode == "جزئي") {
                    OutlinedTextField(value = partialPaidStr, onValueChange = { partialPaidStr = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("💵 المبلغ المدفوع (₪)") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                }

                OutlinedTextField(value = discountStr, onValueChange = { discountStr = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("🏷️ خصم (₪)") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                if (SettingsStore.taxEnabled && FeatureFlagManager.isEnabled("tax_system")) {
                    OutlinedTextField(value = taxPercentStr, onValueChange = { taxPercentStr = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("📊 ضريبة %") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val total = try { BigDecimal(totalStr) } catch (_: Exception) { BigDecimal.ZERO }
                    val discount = try { BigDecimal(discountStr) } catch (_: Exception) { BigDecimal.ZERO }
                    val taxPercent = try { BigDecimal(taxPercentStr) } catch (_: Exception) { BigDecimal.ZERO }
                    val effectiveTotal = run {
                        val afterDiscount = (total - discount).coerceAtLeast(BigDecimal.ZERO)
                        val tax = if (taxPercent > BigDecimal.ZERO) afterDiscount * taxPercent / BigDecimal("100") else BigDecimal.ZERO
                        afterDiscount + tax
                    }
                    val paid = when (paymentMode) {
                        "مدفوع" -> effectiveTotal
                        "جزئي"  -> try { BigDecimal(partialPaidStr) } catch (_: Exception) { BigDecimal.ZERO }
                        else     -> BigDecimal.ZERO
                    }
                    val name = selectedParty?.name ?: tx.party
                    if (name.isNotBlank() && total > BigDecimal.ZERO) onSave(name, if (isSale) "بيع" else "شراء", total, paid, discount, taxPercent)
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
            ) { Text("حفظ التعديلات") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
internal fun QuickAddPartyDialog(
    isSale: Boolean,
    onDismiss: () -> Unit,
    onAdded: (Party) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isSale) "إضافة زبون جديد" else "إضافة مورد جديد", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it; error = "" },
                    label = { Text("الاسم") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    textStyle = LocalTextStyle.current.copy(textAlign = TextAlign.End)
                )
                OutlinedTextField(
                    value = phone, onValueChange = { if (it.all { c -> c.isDigit() } && it.length <= 10) { phone = it; error = "" } },
                    label = { Text("رقم الهاتف") },
                    placeholder = { Text("0590000000") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    textStyle = LocalTextStyle.current.copy(textAlign = TextAlign.End)
                )
                OutlinedTextField(
                    value = address, onValueChange = { address = it },
                    label = { Text("العنوان (اختياري)") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    textStyle = LocalTextStyle.current.copy(textAlign = TextAlign.End)
                )
                if (error.isNotEmpty()) {
                    Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    when {
                        name.isBlank() -> error = "أدخل الاسم"
                        phone.trim().length != 10 || !phone.trim().startsWith("0") -> error = "رقم الهاتف يجب أن يكون 10 أرقام ويبدأ بـ 0"
                        else -> {
                            val party = if (isSale) PartyStore.addCustomer(name.trim(), phone.trim(), address.trim())
                            else PartyStore.addSupplier(name.trim(), phone.trim(), address.trim())
                            AuditLogStore.log("إضافة", if (isSale) "زبون" else "مورد", name.trim())
                            onAdded(party)
                        }
                    }
                },
                enabled = name.isNotBlank()
            ) { Text("إضافة") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
internal fun TxPaymentHistoryDialog(tx: TxItem, onDismiss: () -> Unit, onAddPayment: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("سجل الدفعات — ${tx.party}", textAlign = TextAlign.Start, modifier = Modifier.fillMaxWidth()) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("الإجمالي: ${MoneyFormatter.format(tx.total)}   |   المدفوع: ${MoneyFormatter.format(tx.paid)}   |   المتبقي: ${MoneyFormatter.format(tx.due)}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                HorizontalDivider()
                val initialPaid = tx.paid - tx.safePaymentHistory.fold(BigDecimal.ZERO) { acc, p -> acc + p.amount }
                val hasInitial = initialPaid > BigDecimal.ZERO
                val startIndex = if (hasInitial) 2 else 1
                if (hasInitial) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("دفعة أولى (${tx.date})", style = MaterialTheme.typography.bodySmall)
                        Text(MoneyFormatter.format(initialPaid), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = Color(0xFF2E7D32))
                    }
                }
                tx.safePaymentHistory.forEachIndexed { i, record ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("دفعة ${i + startIndex} (${record.date})", style = MaterialTheme.typography.bodySmall)
                        Text(MoneyFormatter.format(record.amount), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = Color(0xFF2E7D32))
                    }
                }
                if (!hasInitial && tx.safePaymentHistory.isEmpty()) {
                    Text("لا توجد دفعات", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                }
            }
        },
        confirmButton = {
            if (tx.due > BigDecimal.ZERO) {
                Button(onClick = onAddPayment, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)) { Text("+ إضافة دفعة") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إغلاق") } }
    )
}

@Composable
internal fun TxAddPaymentDialog(tx: TxItem, onDismiss: () -> Unit, onPay: (BigDecimal, String) -> Unit) {
    var amountStr by remember { mutableStateOf("") }
    var selectedMethod by remember { mutableStateOf("نقدي") }
    var error by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إضافة دفعة", textAlign = TextAlign.Start, modifier = Modifier.fillMaxWidth()) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${tx.party} — المبلغ الكلي: ${MoneyFormatter.format(tx.total)}", style = MaterialTheme.typography.bodyMedium)
                Text("المدفوع: ${MoneyFormatter.format(tx.paid)}   |   المتبقي: ${MoneyFormatter.format(tx.due)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                OutlinedTextField(
                    value = amountStr, onValueChange = { amountStr = it.filter { c -> c.isDigit() || c == '.' }; error = "" },
                    label = { Text("مبلغ الدفعة (₪)") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                Text("طريقة الدفع", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PaymentStore.methods.forEach { method ->
                        FilterChip(
                            selected = selectedMethod == method,
                            onClick = { selectedMethod = method },
                            label = { Text(method) }
                        )
                    }
                }
                if (error.isNotEmpty()) {
                    Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amount = try { BigDecimal(amountStr) } catch (_: Exception) { null }
                    when {
                        amount == null || amount <= BigDecimal.ZERO -> error = "أدخل مبلغ صحيح"
                        amount > tx.due -> error = "المبلغ أكبر من المتبقي (${MoneyFormatter.format(tx.due)})"
                        else -> onPay(amount, selectedMethod)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
            ) { Text("دفع") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

