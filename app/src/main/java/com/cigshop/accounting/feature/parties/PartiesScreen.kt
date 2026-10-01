package com.cigshop.accounting.feature.parties

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.cigshop.accounting.ui.components.GradientHeader
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import com.cigshop.accounting.core.auth.CurrentUser
import com.cigshop.accounting.core.data.Party
import com.cigshop.accounting.core.data.PartyKind
import com.cigshop.accounting.core.data.PartyStore
import com.cigshop.accounting.core.data.TransactionStore
import com.cigshop.accounting.core.i18n.MoneyFormatter
import com.cigshop.accounting.ui.components.ConfirmDeleteDialog
import com.cigshop.accounting.ui.components.EmptyState
import com.cigshop.accounting.ui.navigation.Screen
import java.math.BigDecimal
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import com.cigshop.accounting.ui.components.animateListItem
import com.cigshop.accounting.ui.components.pressEffect
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import com.cigshop.accounting.core.subscription.FeatureFlagManager

@Composable
fun PartiesScreen(
    modifier: Modifier = Modifier,
    autoOpenAdd: Boolean = false,
    onNavigate: (String) -> Unit = {},
    onNavigateToStatement: (String) -> Unit = {}
){
    // "all" | "customers" | "suppliers"
    var filter by remember { mutableStateOf("all") }
    var showAddDialog by remember { mutableStateOf(autoOpenAdd) }
    var addAsCustomer by remember { mutableStateOf(true) }
    var editingParty by remember { mutableStateOf<Party?>(null) }
    var deletingParty by remember { mutableStateOf<Party?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var deleteFailedMessage by remember { mutableStateOf<String?>(null) }
    var displayCount by remember { mutableIntStateOf(50) }
    val context = LocalContext.current

    val allItems= when (filter) {
        "customers" -> PartyStore.customers
        "suppliers" -> PartyStore.suppliers
        else -> PartyStore.customers + PartyStore.suppliers
    }
    val items = allItems.filter { it.name.contains(searchQuery, true) || it.phone.contains(searchQuery) }
    val title = "العملاء"

    Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        GradientHeader(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f), textAlign = TextAlign.Start)
                IconButton(onClick = { onNavigate(Screen.Search.route) }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.Search, contentDescription = "بحث", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = { onNavigate(Screen.Settings.route) }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.Settings, contentDescription = "الإعدادات", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                }
            }

            // Toggle all/customers/suppliers
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.Start)) {
                FilterChip(selected = filter == "all", onClick = { filter = "all" }, label = { Text("الكل (${PartyStore.customers.size + PartyStore.suppliers.size})", fontSize = 11.sp) })
                FilterChip(selected = filter == "customers", onClick = { filter = "customers" }, label = { Text("الزبائن (${PartyStore.customers.size})", fontSize = 11.sp) })
                FilterChip(selected = filter == "suppliers", onClick = { filter = "suppliers" }, label = { Text("الموردين (${PartyStore.suppliers.size})", fontSize = 11.sp) })
            }
            Spacer(modifier = Modifier.height(4.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("بحث بالاسم أو رقم الهاتف...", style = MaterialTheme.typography.bodyMedium) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "بحث", modifier = Modifier.size(18.dp)) },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium,
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                )
            )
            Spacer(modifier = Modifier.height(4.dp))

            if (CurrentUser.canEditData) {
                if (filter == "all") {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = { addAsCustomer = true; showAddDialog = true },
                            modifier = Modifier.weight(1f).height(36.dp),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(0.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                        ) { Text("+ زبون", fontSize = 13.sp) }
                        Button(
                            onClick = { addAsCustomer = false; showAddDialog = true },
                            modifier = Modifier.weight(1f).height(36.dp),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(0.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1565C0))
                        ) { Text("+ مورد", fontSize = 13.sp) }
                    }
                } else {
                    Button(
                        onClick = { addAsCustomer = filter == "customers"; showAddDialog = true },
                        modifier = Modifier.fillMaxWidth().height(36.dp),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(0.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = if (filter == "customers") MaterialTheme.colorScheme.secondary else Color(0xFF1565C0))
                    ) {
                        Text(if (filter == "customers") "+ إضافة زبون" else "+ إضافة مورد", fontSize = 13.sp)
                    }
                }
            }
        }

        if (items.isEmpty()) {
            val msg = when (filter) {
                "customers" -> "لا يوجد زبائن بعد"
                "suppliers" -> "لا يوجد موردين بعد"
                else -> "لا يوجد زبائن أو موردين بعد"
            }
            EmptyState(
                message = msg,
                actionLabel = if (CurrentUser.canEditData) "إضافة" else "",
                onAction = { if (CurrentUser.canEditData) showAddDialog = true }
            )
        } else {
            val paginatedItems = items.take(displayCount)
            val hasMore = displayCount < items.size
            LaunchedEffect(filter, searchQuery) { displayCount = 50 }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                itemsIndexed(paginatedItems, key = { _, p -> p.id }) { idx, party ->
                    val isCashCustomer = party.id == "c0"
                    val balance = TransactionStore.partyBalance(party.name)
                    val lastTxDate = TransactionStore.forParty(party.name).maxByOrNull { it.date }?.date ?: ""
                    val isCustomer = party.type == PartyKind.CUSTOMER
                    PartyRow(
                        party = party,
                        balance = balance,
                        lastTxDate = lastTxDate,
                        isCustomer = isCustomer,
                        showType = filter == "all",
                        onTap = {
                            when {
                                FeatureFlagManager.isHidden("party_statements") -> { }
                                !FeatureFlagManager.isEnabled("party_statements") -> {
                                    Toast.makeText(context, "هذه الميزة غير متاحة في خطتك الحالية", Toast.LENGTH_SHORT).show()
                                }
                                else -> onNavigateToStatement(party.name)
                            }
                        },
                        onEdit = { if (CurrentUser.canEditData && !isCashCustomer) editingParty = party },
                        onDelete = { if (CurrentUser.canEditData && !isCashCustomer) deletingParty = party },
                        showEditDelete = CurrentUser.canEditData && !isCashCustomer,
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
        PartyDialog(
            title = if (addAsCustomer) "إضافة زبون جديد" else "إضافة مورد جديد",
            initialName = "",
            initialPhone = "",
            initialAddress = "",
            showCreditLimit = addAsCustomer,
            onDismiss = { showAddDialog = false },
            onConfirm = { name, phone, address, creditLimit ->
                if (addAsCustomer) PartyStore.addCustomer(name, phone, address, creditLimit)
                else PartyStore.addSupplier(name, phone, address)
                showAddDialog = false
            }
        )
    }

    editingParty?.let { party ->
        val isEditCustomer = party.type == PartyKind.CUSTOMER
        PartyDialog(
            title = "تعديل ${party.name}",
            initialName = party.name,
            initialPhone = party.phone,
            initialAddress = party.address,
            initialCreditLimit = if (isEditCustomer && party.safeCreditLimit > BigDecimal.ZERO) party.safeCreditLimit.toPlainString() else "",
            showCreditLimit = isEditCustomer,
            onDismiss = { editingParty = null },
            onConfirm = { name, phone, address, creditLimit ->
                if (isEditCustomer) PartyStore.updateCustomer(party.id, name, phone, address, creditLimit)
                else PartyStore.updateSupplier(party.id, name, phone, address)
                editingParty = null
            }
        )
    }

    deletingParty?.let { party ->
        val isDelCustomer = party.type == PartyKind.CUSTOMER
        ConfirmDeleteDialog(
            itemName = party.name,
            onConfirm = {
                val removed = if (isDelCustomer) PartyStore.removeCustomer(party.id)
                             else PartyStore.removeSupplier(party.id)
                if (!removed) {
                    deleteFailedMessage = "لا يمكن حذف \"${party.name}\" لوجود معاملات مرتبطة"
                }
                deletingParty = null
            },
            onDismiss = { deletingParty = null }
        )
    }

    deleteFailedMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { deleteFailedMessage = null },
            confirmButton = { TextButton(onClick = { deleteFailedMessage = null }) { Text("حسناً") } },
            title = { Text("تعذر الحذف") },
            text = { Text(msg) }
        )
    }
}

@Composable
private fun PartyRow(party: Party, balance: BigDecimal, lastTxDate: String, isCustomer: Boolean = true, showType: Boolean = false, onTap: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit, showEditDelete: Boolean = true, index: Int = 0) {
    val avatarColor = if (isCustomer) Color(0xFFE65100) else Color(0xFF1565C0)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateListItem(index)
            .pressEffect()
            .shadow(2.dp, RoundedCornerShape(10.dp))
            .clickable(onClick = onTap),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Compact avatar with different color
            Box(
                modifier = Modifier.size(34.dp).clip(CircleShape)
                    .background(avatarColor.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Text(party.name.firstOrNull()?.toString() ?: "?", fontWeight = FontWeight.Bold, color = avatarColor, fontSize = 14.sp)
            }

            // Info
            Column(modifier = Modifier.weight(1f)) {
                // Row 1: Name + Debt badge
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(party.name, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (balance > BigDecimal.ZERO && !FeatureFlagManager.isHidden("debt_management")) {
                        Text(
                            text = if (FeatureFlagManager.isEnabled("debt_management")) "دين: ${MoneyFormatter.format(balance)}" else "🔒",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 10.sp),
                            color = Color.White,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFD32F2F)).padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
                // Row 2: Phone + Address + Last tx
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (party.phone.isNotBlank()) Text("📱${party.phone}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    if (party.address.isNotBlank()) Text("· ${party.address}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (lastTxDate.isNotEmpty()) Text("· $lastTxDate", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline, maxLines = 1)
                }
            }

            // Actions
            if (showEditDelete) {
                IconButton(onClick = onEdit, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.Edit, "تعديل", tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.Delete, "حذف", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun PartyDialog(
    title: String,
    initialName: String,
    initialPhone: String,
    initialAddress: String,
    initialCreditLimit: String = "",
    showCreditLimit: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, BigDecimal) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var phone by remember { mutableStateOf(initialPhone) }
    var address by remember { mutableStateOf(initialAddress) }
    var creditLimitStr by remember { mutableStateOf(initialCreditLimit) }
    var error by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, textAlign = TextAlign.Start, modifier = Modifier.fillMaxWidth()) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = "" },
                    label = { Text("👤 الاسم") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    isError = error.contains("الاسم")
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { if (it.all { c -> c.isDigit() } && it.length <= 10) { phone = it; error = "" } },
                    label = { Text("📱 رقم الهاتف") },
                    placeholder = { Text("0591234567") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    isError = error.contains("الهاتف"),
                    supportingText = { Text("يجب أن يبدأ بـ 0 ويتكون من 10 أرقام") }
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("📍 العنوان") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                if (showCreditLimit) {
                    OutlinedTextField(
                        value = creditLimitStr,
                        onValueChange = { creditLimitStr = it },
                        label = { Text("💳 حد الائتمان (₪)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        supportingText = { Text("اتركه فارغاً لعدم تحديد حد") }
                    )
                }
                if (error.isNotEmpty()) {
                    Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        name.isBlank() -> error = "أدخل الاسم"
                        phone.trim().length != 10 || !phone.trim().startsWith("0") -> error = "رقم الهاتف يجب أن يكون 10 أرقام ويبدأ بـ 0"
                        else -> {
                            val creditLimit = try { BigDecimal(creditLimitStr) } catch (_: Exception) { BigDecimal.ZERO }
                            onConfirm(name, phone, address, creditLimit)
                        }
                    }
                },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
            ) { Text("حفظ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}
