# Phase A: Critical Improvements — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add 6 critical improvements to CIGShop: delete confirmation, edit transactions/expenses, product-transaction linking, customer/supplier statements, empty states, and date filtering.

**Architecture:** Reusable UI components (ConfirmDeleteDialog, EmptyState, DateFilterChips) created first as shared composables, then wired into all screens. Store objects get `update()` and `filteredByDate()` methods. A `TxLineItem` data class links products to transactions with auto-inventory adjustment. New `PartyStatementScreen` with navigation route.

**Tech Stack:** Jetpack Compose, Material3, Kotlin, in-memory singleton stores

**Build Command:** `cd c:\test2\cig4; $env:GRADLE_USER_HOME = "c:\test2\cig4\gradle-home"; .\gradlew.bat --no-daemon assembleDebug`

**Important Conventions:**
- RTL layout: `TextAlign.Start` = right side, `Alignment.Start` = right
- Status labels: مسدد (green #2E7D32), جزئي (orange #E65100), آجل (red #C62828)
- Arabic locale, ILS/₪ currency
- `@OptIn(ExperimentalMaterial3Api::class)` required for `ExposedDropdownMenuBox`
- Use `MaterialTheme.colorScheme.secondary` for action buttons
- Package root: `com.cigshop.accounting`

---

## File Structure

### New Files
| File | Responsibility |
|------|---------------|
| `.../ui/components/ConfirmDeleteDialog.kt` | Reusable delete confirmation AlertDialog |
| `.../ui/components/EmptyState.kt` | Empty state with emoji, message, and action button |
| `.../ui/components/DateFilterChips.kt` | `DateFilter` enum + `DateFilterChips` composable row |
| `.../feature/parties/PartyStatementScreen.kt` | Customer/supplier account statement screen |

### Modified Files
| File | Changes |
|------|---------|
| `TransactionStore.kt` | Add `TxLineItem` data class, `lineItems` field to `TxItem`, `update()`, `filteredByDate()`, `forParty()` methods |
| `ExpenseStore.kt` | Add `update()`, `filteredByDate()` methods |
| `InventoryStore.kt` | Add `adjustStock(id, delta)` method |
| `TransactionsScreen.kt` | Delete confirmation, empty state, date filter, edit dialog, product line items in add/edit |
| `ExpensesScreen.kt` | Delete confirmation, empty state, date filter, edit dialog |
| `InventoryScreen.kt` | Delete confirmation, empty state |
| `PartiesScreen.kt` | Delete confirmation, empty state, `onNavigateToStatement` callback |
| `Screen.kt` | Add `PartyStatement` route + `partyStatementRoute()` helper |
| `AppNavigation.kt` | Add `PartyStatementScreen` composable, pass `onNavigateToStatement` to `PartiesScreen` |

All paths are relative to: `app/src/main/java/com/cigshop/accounting/`

---

## Task 1: Reusable UI Components

**Files:**
- Create: `app/src/main/java/com/cigshop/accounting/ui/components/ConfirmDeleteDialog.kt`
- Create: `app/src/main/java/com/cigshop/accounting/ui/components/EmptyState.kt`
- Create: `app/src/main/java/com/cigshop/accounting/ui/components/DateFilterChips.kt`

- [ ] **Step 1: Create the components directory**

Run: `New-Item -ItemType Directory -Path "app/src/main/java/com/cigshop/accounting/ui/components" -Force`

- [ ] **Step 2: Create ConfirmDeleteDialog.kt**

```kotlin
package com.cigshop.accounting.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign

@Composable
fun ConfirmDeleteDialog(
    itemName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                "تأكيد الحذف",
                textAlign = TextAlign.Start,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            Text(
                "هل أنت متأكد من حذف \"$itemName\"؟\nلا يمكن التراجع عن هذا الإجراء.",
                textAlign = TextAlign.Start,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                )
            ) { Text("حذف") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}
```

- [ ] **Step 3: Create EmptyState.kt**

```kotlin
package com.cigshop.accounting.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun EmptyState(
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("📭", fontSize = 48.sp)
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            message,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onAction,
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary
                )
            ) { Text(actionLabel) }
        }
    }
}
```

- [ ] **Step 4: Create DateFilterChips.kt**

```kotlin
package com.cigshop.accounting.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Locale

enum class DateFilter(val label: String) {
    ALL("الكل"),
    TODAY("اليوم"),
    WEEK("الأسبوع"),
    MONTH("الشهر")
}

fun isWithinDays(dateStr: String, days: Int): Boolean {
    val sdf = SimpleDateFormat("dd/MM/yyyy", Locale("ar"))
    return try {
        val date = sdf.parse(dateStr) ?: return false
        val diff = System.currentTimeMillis() - date.time
        diff >= 0 && diff <= days.toLong() * 24 * 60 * 60 * 1000
    } catch (_: Exception) { false }
}

@Composable
fun DateFilterChips(
    selected: DateFilter,
    onSelect: (DateFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.Start)
    ) {
        DateFilter.entries.forEach { filter ->
            FilterChip(
                selected = filter == selected,
                onClick = { onSelect(filter) },
                label = { Text(filter.label) }
            )
        }
    }
}
```

- [ ] **Step 5: Build to verify components compile**

Run: `cd c:\test2\cig4; $env:GRADLE_USER_HOME = "c:\test2\cig4\gradle-home"; .\gradlew.bat --no-daemon assembleDebug`
Expected: BUILD SUCCESSFUL

- [ ] **Step 6: Commit**

```
git add app/src/main/java/com/cigshop/accounting/ui/components/
git commit -m "feat: add reusable ConfirmDeleteDialog, EmptyState, DateFilterChips components"
```

---

## Task 2: Store Enhancements (update, filter, adjustStock)

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/core/data/TransactionStore.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/core/data/ExpenseStore.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/core/data/InventoryStore.kt`

- [ ] **Step 1: Add TxLineItem and update TransactionStore**

Replace the entire `TransactionStore.kt` with:

```kotlin
package com.cigshop.accounting.core.data

import androidx.compose.runtime.mutableStateListOf
import com.cigshop.accounting.ui.components.DateFilter
import com.cigshop.accounting.ui.components.isWithinDays
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class TxLineItem(
    val productId: String,
    val productName: String,
    val quantity: Int,
    val unitPrice: BigDecimal,
    val lineTotal: BigDecimal
)

data class TxItem(
    val id: String,
    val date: String,
    val party: String,
    val type: String,       // "بيع" or "شراء"
    val total: BigDecimal,
    val paid: BigDecimal,
    val due: BigDecimal,
    val status: String,     // "FULL", "PARTIAL", "CREDIT"
    val statusLabel: String, // "مسدد", "جزئي", "آجل"
    val lineItems: List<TxLineItem> = emptyList()
)

object TransactionStore {
    private var nextId = 20

    val transactions = mutableStateListOf(
        TxItem("1", "08/04/2026", "أحمد محمد", "بيع", BigDecimal("3200.00"), BigDecimal("1500.00"), BigDecimal("1700.00"), "PARTIAL", "جزئي"),
        TxItem("2", "08/04/2026", "شركة التبغ الشرقية", "شراء", BigDecimal("8500.00"), BigDecimal("8500.00"), BigDecimal.ZERO, "FULL", "مسدد"),
        TxItem("3", "07/04/2026", "خالد إبراهيم", "بيع", BigDecimal("450.00"), BigDecimal("450.00"), BigDecimal.ZERO, "FULL", "مسدد"),
        TxItem("4", "07/04/2026", "سمير حسن", "بيع", BigDecimal("1800.00"), BigDecimal.ZERO, BigDecimal("1800.00"), "CREDIT", "آجل"),
        TxItem("5", "06/04/2026", "مورد الغلايين", "شراء", BigDecimal("4400.00"), BigDecimal("2200.00"), BigDecimal("2200.00"), "PARTIAL", "جزئي"),
        TxItem("6", "06/04/2026", "يوسف عمر", "بيع", BigDecimal("620.00"), BigDecimal("620.00"), BigDecimal.ZERO, "FULL", "مسدد"),
    )

    fun todayStr(): String {
        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale("ar"))
        return sdf.format(Date())
    }

    private fun computeStatus(total: BigDecimal, paid: BigDecimal): Pair<String, String> {
        val due = (total - paid).coerceAtLeast(BigDecimal.ZERO)
        val status = when {
            due <= BigDecimal.ZERO -> "FULL"
            paid <= BigDecimal.ZERO -> "CREDIT"
            else -> "PARTIAL"
        }
        val statusLabel = when (status) { "FULL" -> "مسدد"; "CREDIT" -> "آجل"; else -> "جزئي" }
        return status to statusLabel
    }

    fun add(party: String, type: String, total: BigDecimal, paid: BigDecimal, lineItems: List<TxLineItem> = emptyList()): TxItem {
        val due = (total - paid).coerceAtLeast(BigDecimal.ZERO)
        val (status, statusLabel) = computeStatus(total, paid)
        val tx = TxItem(nextId.toString(), todayStr(), party, type, total, paid, due, status, statusLabel, lineItems)
        nextId++
        transactions.add(0, tx)
        return tx
    }

    fun update(id: String, party: String, type: String, total: BigDecimal, paid: BigDecimal, lineItems: List<TxLineItem>? = null) {
        val idx = transactions.indexOfFirst { it.id == id }
        if (idx >= 0) {
            val due = (total - paid).coerceAtLeast(BigDecimal.ZERO)
            val (status, statusLabel) = computeStatus(total, paid)
            transactions[idx] = transactions[idx].copy(
                party = party, type = type, total = total, paid = paid,
                due = due, status = status, statusLabel = statusLabel,
                lineItems = lineItems ?: transactions[idx].lineItems
            )
        }
    }

    fun recordPayment(id: String, additionalPayment: BigDecimal) {
        val idx = transactions.indexOfFirst { it.id == id }
        if (idx >= 0) {
            val tx = transactions[idx]
            val newPaid = tx.paid + additionalPayment
            update(id, tx.party, tx.type, tx.total, newPaid)
        }
    }

    fun remove(id: String) { transactions.removeAll { it.id == id } }

    fun filteredByDate(filter: DateFilter): List<TxItem> {
        return when (filter) {
            DateFilter.ALL -> transactions.toList()
            DateFilter.TODAY -> transactions.filter { it.date == todayStr() }
            DateFilter.WEEK -> transactions.filter { isWithinDays(it.date, 7) }
            DateFilter.MONTH -> transactions.filter { isWithinDays(it.date, 30) }
        }
    }

    fun forParty(partyName: String): List<TxItem> =
        transactions.filter { it.party == partyName }

    fun partyBalance(partyName: String): BigDecimal =
        forParty(partyName).fold(BigDecimal.ZERO) { acc, t -> acc + t.due }

    // Dashboard computed values
    fun todaySales(): BigDecimal {
        val today = todayStr()
        return transactions.filter { it.type == "بيع" && it.date == today }.fold(BigDecimal.ZERO) { acc, t -> acc + t.total }
    }

    fun todayPurchases(): BigDecimal {
        val today = todayStr()
        return transactions.filter { it.type == "شراء" && it.date == today }.fold(BigDecimal.ZERO) { acc, t -> acc + t.total }
    }

    fun todayCollections(): BigDecimal {
        val today = todayStr()
        return transactions.filter { it.date == today }.fold(BigDecimal.ZERO) { acc, t -> acc + t.paid }
    }

    fun customerDebt(): BigDecimal =
        transactions.filter { it.type == "بيع" }.fold(BigDecimal.ZERO) { acc, t -> acc + t.due }

    fun customerDebtCount(): Int =
        transactions.filter { it.type == "بيع" && it.due > BigDecimal.ZERO }.map { it.party }.distinct().size

    fun supplierDebt(): BigDecimal =
        transactions.filter { it.type == "شراء" }.fold(BigDecimal.ZERO) { acc, t -> acc + t.due }

    fun supplierDebtCount(): Int =
        transactions.filter { it.type == "شراء" && it.due > BigDecimal.ZERO }.map { it.party }.distinct().size

    fun overdueAlerts(): List<Pair<String, BigDecimal>> =
        transactions.filter { it.type == "بيع" && it.due > BigDecimal.ZERO }
            .groupBy { it.party }
            .map { (party, txs) -> party to txs.fold(BigDecimal.ZERO) { acc, t -> acc + t.due } }
            .sortedByDescending { it.second }
}
```

- [ ] **Step 2: Add update and filteredByDate to ExpenseStore**

Replace the entire `ExpenseStore.kt` with:

```kotlin
package com.cigshop.accounting.core.data

import androidx.compose.runtime.mutableStateListOf
import com.cigshop.accounting.ui.components.DateFilter
import com.cigshop.accounting.ui.components.isWithinDays
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ExpItem(
    val id: String,
    val date: String,
    val category: String,
    val notes: String,
    val amount: BigDecimal,
    val paid: BigDecimal,
    val due: BigDecimal,
    val status: String,
    val statusLabel: String
)

object ExpenseStore {
    private var nextId = 20

    val categories = listOf("كهرباء", "رواتب", "نقل", "إيجار", "صيانة", "أخرى")

    val expenses = mutableStateListOf(
        ExpItem("1", "08/04/2026", "كهرباء", "فاتورة كهرباء شهر مارس", BigDecimal("850.00"), BigDecimal("850.00"), BigDecimal.ZERO, "FULL", "مسدد"),
        ExpItem("2", "07/04/2026", "رواتب", "راتب الموظف أحمد", BigDecimal("4500.00"), BigDecimal("4500.00"), BigDecimal.ZERO, "FULL", "مسدد"),
        ExpItem("3", "06/04/2026", "نقل", "شحن بضاعة من حيفا", BigDecimal("320.00"), BigDecimal("320.00"), BigDecimal.ZERO, "FULL", "مسدد"),
        ExpItem("4", "05/04/2026", "إيجار", "إيجار المحل شهر أبريل", BigDecimal("3200.00"), BigDecimal("1600.00"), BigDecimal("1600.00"), "PARTIAL", "جزئي"),
        ExpItem("5", "04/04/2026", "صيانة", "إصلاح تكييف المحل", BigDecimal("450.00"), BigDecimal.ZERO, BigDecimal("450.00"), "CREDIT", "مستحق"),
        ExpItem("6", "03/04/2026", "أخرى", "لوازم تغليف", BigDecimal("180.00"), BigDecimal("180.00"), BigDecimal.ZERO, "FULL", "مسدد"),
    )

    fun todayStr(): String {
        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale("ar"))
        return sdf.format(Date())
    }

    private fun computeStatus(amount: BigDecimal, paid: BigDecimal): Pair<String, String> {
        val due = (amount - paid).coerceAtLeast(BigDecimal.ZERO)
        val status = when {
            due <= BigDecimal.ZERO -> "FULL"
            paid <= BigDecimal.ZERO -> "CREDIT"
            else -> "PARTIAL"
        }
        val statusLabel = when (status) { "FULL" -> "مسدد"; "CREDIT" -> "مستحق"; else -> "جزئي" }
        return status to statusLabel
    }

    fun add(category: String, notes: String, amount: BigDecimal, paid: BigDecimal): ExpItem {
        val due = (amount - paid).coerceAtLeast(BigDecimal.ZERO)
        val (status, statusLabel) = computeStatus(amount, paid)
        val exp = ExpItem(nextId.toString(), todayStr(), category, notes, amount, paid, due, status, statusLabel)
        nextId++
        expenses.add(0, exp)
        return exp
    }

    fun update(id: String, category: String, notes: String, amount: BigDecimal, paid: BigDecimal) {
        val idx = expenses.indexOfFirst { it.id == id }
        if (idx >= 0) {
            val due = (amount - paid).coerceAtLeast(BigDecimal.ZERO)
            val (status, statusLabel) = computeStatus(amount, paid)
            expenses[idx] = expenses[idx].copy(
                category = category, notes = notes,
                amount = amount, paid = paid, due = due,
                status = status, statusLabel = statusLabel
            )
        }
    }

    fun remove(id: String) { expenses.removeAll { it.id == id } }

    fun filteredByDate(filter: DateFilter): List<ExpItem> {
        return when (filter) {
            DateFilter.ALL -> expenses.toList()
            DateFilter.TODAY -> expenses.filter { it.date == todayStr() }
            DateFilter.WEEK -> expenses.filter { isWithinDays(it.date, 7) }
            DateFilter.MONTH -> expenses.filter { isWithinDays(it.date, 30) }
        }
    }

    fun todayExpenses(): BigDecimal {
        val today = todayStr()
        return expenses.filter { it.date == today }.fold(BigDecimal.ZERO) { acc, e -> acc + e.amount }
    }

    fun monthTotal(): BigDecimal =
        expenses.fold(BigDecimal.ZERO) { acc, e -> acc + e.amount }

    fun pendingExpenses(): List<ExpItem> =
        expenses.filter { it.due > BigDecimal.ZERO }.sortedByDescending { it.due }
}
```

- [ ] **Step 3: Add adjustStock to InventoryStore**

Add the following method to `InventoryStore` object, right after the `remove()` method (after line 59):

```kotlin
    fun adjustStock(productId: String, delta: Int) {
        val idx = products.indexOfFirst { it.id == productId }
        if (idx >= 0) {
            val p = products[idx]
            val newStock = (p.stock + delta).coerceAtLeast(0)
            products[idx] = p.copy(stock = newStock, isLow = newStock < LOW_STOCK_THRESHOLD)
        }
    }
```

- [ ] **Step 4: Build to verify store changes compile**

Run: `cd c:\test2\cig4; $env:GRADLE_USER_HOME = "c:\test2\cig4\gradle-home"; .\gradlew.bat --no-daemon assembleDebug`
Expected: BUILD SUCCESSFUL

- [ ] **Step 5: Commit**

```
git add app/src/main/java/com/cigshop/accounting/core/data/
git commit -m "feat: add update/filter/adjustStock methods to stores, add TxLineItem"
```

---

## Task 3: Delete Confirmation in All Screens

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/feature/transactions/TransactionsScreen.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/feature/expenses/ExpensesScreen.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/feature/inventory/InventoryScreen.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/feature/parties/PartiesScreen.kt`

- [ ] **Step 1: Add delete confirmation to TransactionsScreen**

In `TransactionsScreen.kt`, add the import:
```kotlin
import com.cigshop.accounting.ui.components.ConfirmDeleteDialog
```

Inside the `TransactionsScreen` composable, after `var filterType`, add:
```kotlin
    var deletingTx by remember { mutableStateOf<TxItem?>(null) }
```

Change the `TransactionRow` call in the `LazyColumn` from:
```kotlin
TransactionRow(tx, onDelete = { TransactionStore.remove(tx.id) })
```
to:
```kotlin
TransactionRow(tx, onDelete = { deletingTx = tx })
```

After the `if (showAddDialog)` block (after closing brace at the end), add:
```kotlin
    deletingTx?.let { tx ->
        ConfirmDeleteDialog(
            itemName = "${tx.type} — ${tx.party}",
            onConfirm = { TransactionStore.remove(tx.id); deletingTx = null },
            onDismiss = { deletingTx = null }
        )
    }
```

- [ ] **Step 2: Add delete confirmation to ExpensesScreen**

In `ExpensesScreen.kt`, add the import:
```kotlin
import com.cigshop.accounting.ui.components.ConfirmDeleteDialog
```

Inside the `ExpensesScreen` composable, after `var showAddDialog`, add:
```kotlin
    var deletingExp by remember { mutableStateOf<ExpItem?>(null) }
```

Change the `ExpenseRow` call from:
```kotlin
ExpenseRow(expense, onDelete = { ExpenseStore.remove(expense.id) })
```
to:
```kotlin
ExpenseRow(expense, onDelete = { deletingExp = expense })
```

After the `if (showAddDialog)` block, add:
```kotlin
    deletingExp?.let { exp ->
        ConfirmDeleteDialog(
            itemName = "${exp.category} — ${exp.notes}",
            onConfirm = { ExpenseStore.remove(exp.id); deletingExp = null },
            onDismiss = { deletingExp = null }
        )
    }
```

- [ ] **Step 3: Add delete confirmation to InventoryScreen**

In `InventoryScreen.kt`, add the import:
```kotlin
import com.cigshop.accounting.ui.components.ConfirmDeleteDialog
```

Inside the `InventoryScreen` composable, after `var editingProduct`, add:
```kotlin
    var deletingProduct by remember { mutableStateOf<ProductItem?>(null) }
```

Change the `ProductRow` `onDelete` from:
```kotlin
onDelete = { InventoryStore.remove(product.id) }
```
to:
```kotlin
onDelete = { deletingProduct = product }
```

After the `if (editingProduct != null)` block, add:
```kotlin
    deletingProduct?.let { p ->
        ConfirmDeleteDialog(
            itemName = p.name,
            onConfirm = { InventoryStore.remove(p.id); deletingProduct = null },
            onDismiss = { deletingProduct = null }
        )
    }
```

- [ ] **Step 4: Add delete confirmation to PartiesScreen**

In `PartiesScreen.kt`, add the import:
```kotlin
import com.cigshop.accounting.ui.components.ConfirmDeleteDialog
```

Inside the `PartiesScreen` composable, after `var editingParty`, add:
```kotlin
    var deletingParty by remember { mutableStateOf<Party?>(null) }
```

Change the `PartyRow` `onDelete` from:
```kotlin
onDelete = {
    if (showCustomers) PartyStore.removeCustomer(party.id)
    else PartyStore.removeSupplier(party.id)
}
```
to:
```kotlin
onDelete = { deletingParty = party }
```

After the `editingParty?.let` block, add:
```kotlin
    deletingParty?.let { party ->
        ConfirmDeleteDialog(
            itemName = party.name,
            onConfirm = {
                if (showCustomers) PartyStore.removeCustomer(party.id)
                else PartyStore.removeSupplier(party.id)
                deletingParty = null
            },
            onDismiss = { deletingParty = null }
        )
    }
```

- [ ] **Step 5: Build to verify**

Run: `cd c:\test2\cig4; $env:GRADLE_USER_HOME = "c:\test2\cig4\gradle-home"; .\gradlew.bat --no-daemon assembleDebug`
Expected: BUILD SUCCESSFUL

- [ ] **Step 6: Commit**

```
git add app/src/
git commit -m "feat: add delete confirmation dialogs to all screens (A1)"
```

---

## Task 4: Empty States in All Screens

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/feature/transactions/TransactionsScreen.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/feature/expenses/ExpensesScreen.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/feature/inventory/InventoryScreen.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/feature/parties/PartiesScreen.kt`

- [ ] **Step 1: Add empty state to TransactionsScreen**

Add import:
```kotlin
import com.cigshop.accounting.ui.components.EmptyState
```

In `TransactionsScreen`, replace the `LazyColumn` block (the one showing `filtered` items) with:

```kotlin
        if (filtered.isEmpty()) {
            EmptyState(
                message = "لا توجد معاملات بعد",
                actionLabel = "ابدأ ببيعة جديدة!",
                onAction = { initialType = "بيع"; showAddDialog = true }
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(filtered, key = { _, t -> t.id }) { _, tx ->
                    TransactionRow(tx, onDelete = { deletingTx = tx })
                }
            }
        }
```

- [ ] **Step 2: Add empty state to ExpensesScreen**

Add import:
```kotlin
import com.cigshop.accounting.ui.components.EmptyState
```

Replace the `LazyColumn` block with:

```kotlin
        if (ExpenseStore.expenses.isEmpty()) {
            EmptyState(
                message = "لا توجد مصروفات بعد",
                actionLabel = "سجّل أول مصروف",
                onAction = { showAddDialog = true }
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(ExpenseStore.expenses, key = { _, e -> e.id }) { _, expense ->
                    ExpenseRow(expense, onDelete = { deletingExp = expense })
                }
            }
        }
```

- [ ] **Step 3: Add empty state to InventoryScreen**

Add import:
```kotlin
import com.cigshop.accounting.ui.components.EmptyState
```

Replace the `LazyColumn` block with:

```kotlin
        if (InventoryStore.products.isEmpty()) {
            EmptyState(
                message = "المخزون فارغ",
                actionLabel = "أضف أول منتج",
                onAction = { showAddDialog = true }
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                itemsIndexed(InventoryStore.products, key = { _, p -> p.id }) { index, product ->
                    val bgColor = if (index % 2 == 0)
                        MaterialTheme.colorScheme.surfaceContainerLowest
                    else
                        MaterialTheme.colorScheme.surfaceContainerLow
                    ProductRow(
                        product = product,
                        bgColor = bgColor,
                        onEdit = { editingProduct = product },
                        onDelete = { deletingProduct = product }
                    )
                }
            }
        }
```

- [ ] **Step 4: Add empty state to PartiesScreen**

Add import:
```kotlin
import com.cigshop.accounting.ui.components.EmptyState
```

Replace the `LazyColumn` block with:

```kotlin
        if (items.isEmpty()) {
            EmptyState(
                message = if (showCustomers) "لا يوجد عملاء بعد" else "لا يوجد موردين بعد",
                actionLabel = if (showCustomers) "أضف أول عميل" else "أضف أول مورد",
                onAction = { showAddDialog = true }
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(items, key = { it.id }) { party ->
                    PartyRow(
                        party = party,
                        onEdit = { editingParty = party },
                        onDelete = { deletingParty = party }
                    )
                }
            }
        }
```

- [ ] **Step 5: Build to verify**

Run: `cd c:\test2\cig4; $env:GRADLE_USER_HOME = "c:\test2\cig4\gradle-home"; .\gradlew.bat --no-daemon assembleDebug`
Expected: BUILD SUCCESSFUL

- [ ] **Step 6: Commit**

```
git add app/src/
git commit -m "feat: add empty state messages with action buttons to all screens (A5)"
```

---

## Task 5: Date Filtering in Transactions and Expenses

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/feature/transactions/TransactionsScreen.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/feature/expenses/ExpensesScreen.kt`

- [ ] **Step 1: Add date filtering to TransactionsScreen**

Add imports:
```kotlin
import com.cigshop.accounting.ui.components.DateFilter
import com.cigshop.accounting.ui.components.DateFilterChips
```

Inside `TransactionsScreen`, after `var filterType`, add:
```kotlin
    var dateFilter by remember { mutableStateOf(DateFilter.ALL) }
```

Change the `filtered` computation from:
```kotlin
    val filtered = when (filterType) {
        "مبيعات" -> TransactionStore.transactions.filter { it.type == "بيع" }
        "مشتريات" -> TransactionStore.transactions.filter { it.type == "شراء" }
        else -> TransactionStore.transactions.toList()
    }
```
to:
```kotlin
    val dateFiltered = TransactionStore.filteredByDate(dateFilter)
    val filtered = when (filterType) {
        "مبيعات" -> dateFiltered.filter { it.type == "بيع" }
        "مشتريات" -> dateFiltered.filter { it.type == "شراء" }
        else -> dateFiltered
    }
```

After the type filter chips Row and before the Spacer, add:
```kotlin
            Spacer(modifier = Modifier.height(4.dp))
            DateFilterChips(selected = dateFilter, onSelect = { dateFilter = it })
```

- [ ] **Step 2: Add date filtering to ExpensesScreen**

Add imports:
```kotlin
import com.cigshop.accounting.ui.components.DateFilter
import com.cigshop.accounting.ui.components.DateFilterChips
```

Inside `ExpensesScreen`, after `var showAddDialog`, add:
```kotlin
    var dateFilter by remember { mutableStateOf(DateFilter.ALL) }
```

The expense list currently uses `ExpenseStore.expenses` directly. Change to use `filteredByDate`. Replace:
```kotlin
                    val byCat = ExpenseStore.expenses.groupBy { it.category }.mapValues { (_, v) -> v.fold(BigDecimal.ZERO) { a, e -> a + e.amount } }
```
with:
```kotlin
                    val displayedExpenses = ExpenseStore.filteredByDate(dateFilter)
                    val byCat = displayedExpenses.groupBy { it.category }.mapValues { (_, v) -> v.fold(BigDecimal.ZERO) { a, e -> a + e.amount } }
```

After the monthly summary card and before the add button, add:
```kotlin
            Spacer(modifier = Modifier.height(4.dp))
            DateFilterChips(selected = dateFilter, onSelect = { dateFilter = it })
```

Also update the LazyColumn to use filtered data. Replace:
```kotlin
        if (ExpenseStore.expenses.isEmpty()) {
```
with:
```kotlin
        val displayedList = ExpenseStore.filteredByDate(dateFilter)
        if (displayedList.isEmpty()) {
```

And in the LazyColumn, replace `ExpenseStore.expenses` with `displayedList`:
```kotlin
            itemsIndexed(displayedList, key = { _, e -> e.id }) { _, expense ->
```

- [ ] **Step 3: Build to verify**

Run: `cd c:\test2\cig4; $env:GRADLE_USER_HOME = "c:\test2\cig4\gradle-home"; .\gradlew.bat --no-daemon assembleDebug`
Expected: BUILD SUCCESSFUL

- [ ] **Step 4: Commit**

```
git add app/src/
git commit -m "feat: add date range filtering to transactions and expenses screens (A6)"
```

---

## Task 6: Edit Transactions

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/feature/transactions/TransactionsScreen.kt`

- [ ] **Step 1: Add edit capability to TransactionsScreen**

Add `clickable` import at the top:
```kotlin
import androidx.compose.foundation.clickable
```

Inside `TransactionsScreen`, after `var deletingTx`, add:
```kotlin
    var editingTx by remember { mutableStateOf<TxItem?>(null) }
```

Change the `TransactionRow` call to add `onEdit`:

First, update the `TransactionRow` signature from:
```kotlin
@Composable
private fun TransactionRow(tx: TxItem, onDelete: () -> Unit) {
```
to:
```kotlin
@Composable
private fun TransactionRow(tx: TxItem, onEdit: () -> Unit, onDelete: () -> Unit) {
```

In the `TransactionRow`, make the Card clickable by changing:
```kotlin
    Card(
        modifier = Modifier.fillMaxWidth(),
```
to:
```kotlin
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onEdit),
```

Update the `TransactionRow` call in the LazyColumn:
```kotlin
TransactionRow(tx, onEdit = { editingTx = tx }, onDelete = { deletingTx = tx })
```

- [ ] **Step 2: Create the EditTransactionDialog**

After the `AddTransactionDialog` composable, add a new composable `EditTransactionDialog`:

```kotlin
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditTransactionDialog(
    tx: TxItem,
    onDismiss: () -> Unit,
    onSave: (String, String, BigDecimal, BigDecimal) -> Unit
) {
    var isSale by remember { mutableStateOf(tx.type == "بيع") }
    var totalStr by remember { mutableStateOf(tx.total.toPlainString()) }
    var paidStr by remember { mutableStateOf(tx.paid.toPlainString()) }

    val partyList = if (isSale) PartyStore.customers else PartyStore.suppliers
    var selectedParty by remember { mutableStateOf(partyList.find { it.name == tx.party }) }
    var dropdownExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(isSale) {
        val newList = if (isSale) PartyStore.customers else PartyStore.suppliers
        selectedParty = newList.find { it.name == tx.party }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تعديل المعاملة", textAlign = TextAlign.Start, modifier = Modifier.fillMaxWidth()) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("النوع:", style = MaterialTheme.typography.bodyMedium)
                    Spacer(modifier = Modifier.width(12.dp))
                    FilterChip(selected = isSale, onClick = { isSale = true }, label = { Text("بيع") })
                    Spacer(modifier = Modifier.width(8.dp))
                    FilterChip(selected = !isSale, onClick = { isSale = false }, label = { Text("شراء") })
                }

                ExposedDropdownMenuBox(
                    expanded = dropdownExpanded,
                    onExpandedChange = { dropdownExpanded = it }
                ) {
                    OutlinedTextField(
                        value = selectedParty?.name ?: tx.party,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(if (isSale) "العميل" else "المورد") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(),
                        singleLine = true
                    )
                    ExposedDropdownMenu(expanded = dropdownExpanded, onDismissRequest = { dropdownExpanded = false }) {
                        partyList.forEach { party ->
                            DropdownMenuItem(
                                text = { Text(party.name) },
                                onClick = { selectedParty = party; dropdownExpanded = false }
                            )
                        }
                    }
                }

                OutlinedTextField(value = totalStr, onValueChange = { totalStr = it }, label = { Text("المبلغ الإجمالي (₪)") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(value = paidStr, onValueChange = { paidStr = it }, label = { Text("المبلغ المدفوع (₪)") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val total = try { BigDecimal(totalStr) } catch (_: Exception) { BigDecimal.ZERO }
                    val paid = try { BigDecimal(paidStr) } catch (_: Exception) { BigDecimal.ZERO }
                    val name = selectedParty?.name ?: tx.party
                    if (name.isNotBlank() && total > BigDecimal.ZERO) onSave(name, if (isSale) "بيع" else "شراء", total, paid)
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
            ) { Text("حفظ التعديلات") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}
```

- [ ] **Step 3: Wire the edit dialog in TransactionsScreen**

After the `deletingTx?.let` block, add:

```kotlin
    editingTx?.let { tx ->
        EditTransactionDialog(
            tx = tx,
            onDismiss = { editingTx = null },
            onSave = { party, type, total, paid ->
                TransactionStore.update(tx.id, party, type, total, paid)
                editingTx = null
            }
        )
    }
```

- [ ] **Step 4: Build to verify**

Run: `cd c:\test2\cig4; $env:GRADLE_USER_HOME = "c:\test2\cig4\gradle-home"; .\gradlew.bat --no-daemon assembleDebug`
Expected: BUILD SUCCESSFUL

- [ ] **Step 5: Commit**

```
git add app/src/
git commit -m "feat: add edit transaction dialog with tap-to-edit (A2)"
```

---

## Task 7: Edit Expenses

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/feature/expenses/ExpensesScreen.kt`

- [ ] **Step 1: Add edit state and make rows clickable**

Add `clickable` import:
```kotlin
import androidx.compose.foundation.clickable
```

Inside `ExpensesScreen`, after `var deletingExp`, add:
```kotlin
    var editingExp by remember { mutableStateOf<ExpItem?>(null) }
```

Update `ExpenseRow` signature from:
```kotlin
@Composable
private fun ExpenseRow(expense: ExpItem, onDelete: () -> Unit) {
```
to:
```kotlin
@Composable
private fun ExpenseRow(expense: ExpItem, onEdit: () -> Unit, onDelete: () -> Unit) {
```

Make the Card clickable by changing:
```kotlin
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp),
```
to:
```kotlin
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onEdit), shape = RoundedCornerShape(8.dp),
```

Update the `ExpenseRow` call in the LazyColumn:
```kotlin
ExpenseRow(expense, onEdit = { editingExp = expense }, onDelete = { deletingExp = expense })
```

- [ ] **Step 2: Create EditExpenseDialog**

After the `AddExpenseDialog` composable, add:

```kotlin
@Composable
private fun EditExpenseDialog(
    expense: ExpItem,
    onDismiss: () -> Unit,
    onSave: (String, String, BigDecimal, BigDecimal) -> Unit
) {
    var selectedCategory by remember { mutableStateOf(expense.category) }
    var notes by remember { mutableStateOf(expense.notes) }
    var amountStr by remember { mutableStateOf(expense.amount.toPlainString()) }
    var paidStr by remember { mutableStateOf(expense.paid.toPlainString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تعديل المصروف", textAlign = TextAlign.Start, modifier = Modifier.fillMaxWidth()) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("الفئة:", style = MaterialTheme.typography.bodyMedium)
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
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("ملاحظات") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = amountStr, onValueChange = { amountStr = it }, label = { Text("المبلغ (₪)") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(value = paidStr, onValueChange = { paidStr = it }, label = { Text("المدفوع (₪)") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amount = try { BigDecimal(amountStr) } catch (_: Exception) { BigDecimal.ZERO }
                    val paid = try { BigDecimal(paidStr) } catch (_: Exception) { BigDecimal.ZERO }
                    if (amount > BigDecimal.ZERO) onSave(selectedCategory, notes, amount, paid)
                },
                enabled = amountStr.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
            ) { Text("حفظ التعديلات") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}
```

- [ ] **Step 3: Wire the edit dialog in ExpensesScreen**

After the `deletingExp?.let` block, add:

```kotlin
    editingExp?.let { exp ->
        EditExpenseDialog(
            expense = exp,
            onDismiss = { editingExp = null },
            onSave = { category, notes, amount, paid ->
                ExpenseStore.update(exp.id, category, notes, amount, paid)
                editingExp = null
            }
        )
    }
```

- [ ] **Step 4: Build to verify**

Run: `cd c:\test2\cig4; $env:GRADLE_USER_HOME = "c:\test2\cig4\gradle-home"; .\gradlew.bat --no-daemon assembleDebug`
Expected: BUILD SUCCESSFUL

- [ ] **Step 5: Commit**

```
git add app/src/
git commit -m "feat: add edit expense dialog with tap-to-edit (A2)"
```

---

## Task 8: Product-Transaction Linking

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/feature/transactions/TransactionsScreen.kt`

This task modifies the `AddTransactionDialog` to include product selection with quantity and auto-calculates the total. It also adjusts inventory on save.

- [ ] **Step 1: Add product imports to TransactionsScreen**

Add these imports:
```kotlin
import com.cigshop.accounting.core.data.InventoryStore
import com.cigshop.accounting.core.data.ProductItem
import com.cigshop.accounting.core.data.TxLineItem
import androidx.compose.foundation.lazy.LazyColumn as LazyCol
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
```

Actually, since `LazyColumn` is already imported, we need a different approach for the dialog (which is inside `AlertDialog` and can't easily nest a `LazyColumn`). We'll use a `Column` with `verticalScroll` for the product list.

Add only these imports (remove duplicate LazyColumn import):
```kotlin
import com.cigshop.accounting.core.data.InventoryStore
import com.cigshop.accounting.core.data.TxLineItem
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
```

- [ ] **Step 2: Rewrite AddTransactionDialog with product selection**

Replace the entire `AddTransactionDialog` composable with:

```kotlin
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddTransactionDialog(
    preselectedType: String,
    onDismiss: () -> Unit,
    onConfirm: (String, String, BigDecimal, BigDecimal, List<TxLineItem>) -> Unit
) {
    var isSale by remember { mutableStateOf(preselectedType != "شراء") }
    var paidStr by remember { mutableStateOf("") }
    val lineItems = remember { mutableStateListOf<TxLineItem>() }

    val partyList = if (isSale) PartyStore.customers else PartyStore.suppliers
    var selectedParty by remember { mutableStateOf<Party?>(null) }
    var dropdownExpanded by remember { mutableStateOf(false) }

    // Product selection state
    var productDropdownExpanded by remember { mutableStateOf(false) }
    var selectedProduct by remember { mutableStateOf<ProductItem?>(null) }
    var qtyStr by remember { mutableStateOf("") }

    LaunchedEffect(isSale) { selectedParty = null }

    val computedTotal = if (lineItems.isNotEmpty()) lineItems.fold(BigDecimal.ZERO) { acc, li -> acc + li.lineTotal } else BigDecimal.ZERO
    var manualTotalStr by remember { mutableStateOf("") }
    val effectiveTotal = if (lineItems.isNotEmpty()) computedTotal else {
        try { BigDecimal(manualTotalStr) } catch (_: Exception) { BigDecimal.ZERO }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("معاملة جديدة", textAlign = TextAlign.Start, modifier = Modifier.fillMaxWidth()) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Type toggle
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("النوع:", style = MaterialTheme.typography.bodyMedium)
                    Spacer(modifier = Modifier.width(12.dp))
                    FilterChip(selected = isSale, onClick = { isSale = true }, label = { Text("بيع") })
                    Spacer(modifier = Modifier.width(8.dp))
                    FilterChip(selected = !isSale, onClick = { isSale = false }, label = { Text("شراء") })
                }

                // Party dropdown
                ExposedDropdownMenuBox(
                    expanded = dropdownExpanded,
                    onExpandedChange = { dropdownExpanded = it }
                ) {
                    OutlinedTextField(
                        value = selectedParty?.name ?: "",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(if (isSale) "اختر العميل" else "اختر المورد") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(),
                        singleLine = true
                    )
                    ExposedDropdownMenu(expanded = dropdownExpanded, onDismissRequest = { dropdownExpanded = false }) {
                        partyList.forEach { party ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(party.name, style = MaterialTheme.typography.bodyMedium)
                                        Text(party.phone, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                },
                                onClick = { selectedParty = party; dropdownExpanded = false }
                            )
                        }
                        if (partyList.isEmpty()) {
                            DropdownMenuItem(
                                text = { Text("لا يوجد — أضف من شاشة العملاء", style = MaterialTheme.typography.bodySmall) },
                                onClick = { dropdownExpanded = false }
                            )
                        }
                    }
                }

                // Product selection section
                if (InventoryStore.products.isNotEmpty()) {
                    Divider()
                    Text("المنتجات (اختياري)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    // Product dropdown
                    ExposedDropdownMenuBox(
                        expanded = productDropdownExpanded,
                        onExpandedChange = { productDropdownExpanded = it }
                    ) {
                        OutlinedTextField(
                            value = selectedProduct?.name ?: "",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("اختر منتج") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = productDropdownExpanded) },
                            modifier = Modifier.fillMaxWidth().menuAnchor(),
                            singleLine = true
                        )
                        ExposedDropdownMenu(expanded = productDropdownExpanded, onDismissRequest = { productDropdownExpanded = false }) {
                            InventoryStore.products.forEach { product ->
                                DropdownMenuItem(
                                    text = {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(product.name, style = MaterialTheme.typography.bodyMedium)
                                            Text(MoneyFormatter.format(product.price) + product.priceUnit, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    },
                                    onClick = { selectedProduct = product; productDropdownExpanded = false }
                                )
                            }
                        }
                    }

                    // Quantity + Add button
                    if (selectedProduct != null) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = qtyStr,
                                onValueChange = { qtyStr = it.filter { c -> c.isDigit() } },
                                label = { Text("الكمية") },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                            )
                            Button(
                                onClick = {
                                    val qty = qtyStr.toIntOrNull() ?: 0
                                    if (qty > 0 && selectedProduct != null) {
                                        val p = selectedProduct!!
                                        val lineTotal = p.price * BigDecimal(qty)
                                        lineItems.add(TxLineItem(p.id, p.name, qty, p.price, lineTotal))
                                        selectedProduct = null
                                        qtyStr = ""
                                    }
                                },
                                enabled = (qtyStr.toIntOrNull() ?: 0) > 0,
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                            ) { Text("إضافة") }
                        }
                    }

                    // Line items list
                    lineItems.forEachIndexed { index, li ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(li.productName, style = MaterialTheme.typography.bodySmall)
                                Text("${li.quantity} × ${MoneyFormatter.format(li.unitPrice)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(MoneyFormatter.format(li.lineTotal), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
                                IconButton(onClick = { lineItems.removeAt(index) }, modifier = Modifier.size(24.dp)) {
                                    Icon(Icons.Default.Delete, "إزالة", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }

                    if (lineItems.isNotEmpty()) {
                        Text(
                            "الإجمالي: ${MoneyFormatter.format(computedTotal)}",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Start
                        )
                    }
                }

                // Manual total (only when no line items)
                if (lineItems.isEmpty()) {
                    OutlinedTextField(value = manualTotalStr, onValueChange = { manualTotalStr = it }, label = { Text("المبلغ الإجمالي (₪)") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                }

                OutlinedTextField(value = paidStr, onValueChange = { paidStr = it }, label = { Text("المبلغ المدفوع (₪)") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val paid = try { BigDecimal(paidStr) } catch (_: Exception) { BigDecimal.ZERO }
                    val name = selectedParty?.name ?: ""
                    if (name.isNotBlank() && effectiveTotal > BigDecimal.ZERO) {
                        onConfirm(name, if (isSale) "بيع" else "شراء", effectiveTotal, paid, lineItems.toList())
                    }
                },
                enabled = selectedParty != null && (lineItems.isNotEmpty() || manualTotalStr.isNotBlank()),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
            ) { Text("حفظ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}
```

- [ ] **Step 3: Update the onConfirm callback in TransactionsScreen**

Change the `showAddDialog` block from:
```kotlin
    if (showAddDialog) {
        AddTransactionDialog(
            preselectedType = initialType,
            onDismiss = { showAddDialog = false; initialType = "" },
            onConfirm = { party, type, total, paid ->
                TransactionStore.add(party, type, total, paid)
                showAddDialog = false
                initialType = ""
            }
        )
    }
```
to:
```kotlin
    if (showAddDialog) {
        AddTransactionDialog(
            preselectedType = initialType,
            onDismiss = { showAddDialog = false; initialType = "" },
            onConfirm = { party, type, total, paid, lineItems ->
                TransactionStore.add(party, type, total, paid, lineItems)
                // Auto-adjust inventory
                lineItems.forEach { li ->
                    val delta = if (type == "بيع") -li.quantity else li.quantity
                    InventoryStore.adjustStock(li.productId, delta)
                }
                showAddDialog = false
                initialType = ""
            }
        )
    }
```

- [ ] **Step 4: Add missing imports for mutableStateListOf**

Ensure these imports are present:
```kotlin
import androidx.compose.runtime.mutableStateListOf
import com.cigshop.accounting.core.data.InventoryStore
import com.cigshop.accounting.core.data.TxLineItem
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.cigshop.accounting.core.data.ProductItem
```

Note: `Divider` should be imported too. If using Material3, it's `HorizontalDivider`:
```kotlin
import androidx.compose.material3.HorizontalDivider
```
Replace `Divider()` with `HorizontalDivider()` in the dialog code above.

- [ ] **Step 5: Build to verify**

Run: `cd c:\test2\cig4; $env:GRADLE_USER_HOME = "c:\test2\cig4\gradle-home"; .\gradlew.bat --no-daemon assembleDebug`
Expected: BUILD SUCCESSFUL

- [ ] **Step 6: Commit**

```
git add app/src/
git commit -m "feat: add product-transaction linking with auto-inventory adjustment (A3)"
```

---

## Task 9: Party Statement Screen

**Files:**
- Create: `app/src/main/java/com/cigshop/accounting/feature/parties/PartyStatementScreen.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/ui/navigation/Screen.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/ui/navigation/AppNavigation.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/feature/parties/PartiesScreen.kt`

- [ ] **Step 1: Add PartyStatement route to Screen.kt**

Replace the entire `Screen.kt` with:

```kotlin
package com.cigshop.accounting.ui.navigation

sealed class Screen(val route: String, val label: String) {
    data object Dashboard : Screen("dashboard", "لوحة التحكم")
    data object Inventory : Screen("inventory", "المخزون")
    data object Transactions : Screen("transactions", "المعاملات")
    data object Expenses : Screen("expenses", "المصروفات")
    data object Parties : Screen("parties", "العملاء")
    data object Settings : Screen("settings", "الإعدادات")
    data object PartyStatement : Screen("party_statement", "كشف حساب")
}

fun transactionsRoute(autoOpen: Boolean = false, type: String = "") =
    if (autoOpen) "transactions?autoOpen=true&type=$type" else "transactions"

fun expensesRoute(autoOpen: Boolean = false) =
    if (autoOpen) "expenses?autoOpen=true" else "expenses"

fun partyStatementRoute(partyName: String) =
    "party_statement?name=$partyName"
```

- [ ] **Step 2: Create PartyStatementScreen.kt**

```kotlin
package com.cigshop.accounting.feature.parties

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import com.cigshop.accounting.core.data.TransactionStore
import com.cigshop.accounting.core.data.TxItem
import com.cigshop.accounting.core.i18n.MoneyFormatter
import com.cigshop.accounting.ui.components.EmptyState
import java.math.BigDecimal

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

    var showPaymentDialog by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        // Header with back button
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "رجوع")
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text("كشف حساب", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
                Text(partyName, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        // Summary card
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
                if (totalDue > BigDecimal.ZERO) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { showPaymentDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                    ) { Text("تسجيل دفعة") }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Transactions list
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
            }
        }
    }

    if (showPaymentDialog) {
        RecordPaymentDialog(
            partyName = partyName,
            maxDue = totalDue,
            onDismiss = { showPaymentDialog = false },
            onConfirm = { txId, amount ->
                TransactionStore.recordPayment(txId, amount)
                showPaymentDialog = false
            },
            unpaidTransactions = partyTransactions.filter { it.due > BigDecimal.ZERO }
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
            // Right side: type + status
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tx.type, style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 6.dp, vertical = 2.dp))
                Text(tx.statusLabel, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = statusColor,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(statusColor.copy(alpha = 0.12f)).padding(horizontal = 8.dp, vertical = 3.dp))
            }
            // Left side: amount + date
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecordPaymentDialog(
    partyName: String,
    maxDue: BigDecimal,
    unpaidTransactions: List<TxItem>,
    onDismiss: () -> Unit,
    onConfirm: (String, BigDecimal) -> Unit
) {
    var selectedTxId by remember { mutableStateOf(unpaidTransactions.firstOrNull()?.id ?: "") }
    var amountStr by remember { mutableStateOf("") }
    var dropdownExpanded by remember { mutableStateOf(false) }
    val selectedTx = unpaidTransactions.find { it.id == selectedTxId }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تسجيل دفعة لـ $partyName", textAlign = TextAlign.Start, modifier = Modifier.fillMaxWidth()) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ExposedDropdownMenuBox(
                    expanded = dropdownExpanded,
                    onExpandedChange = { dropdownExpanded = it }
                ) {
                    OutlinedTextField(
                        value = selectedTx?.let { "${it.type} — ${MoneyFormatter.format(it.total)} (متبقي: ${MoneyFormatter.format(it.due)})" } ?: "",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("اختر المعاملة") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(),
                        singleLine = true
                    )
                    ExposedDropdownMenu(expanded = dropdownExpanded, onDismissRequest = { dropdownExpanded = false }) {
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
                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it },
                    label = { Text("مبلغ الدفعة (₪)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amount = try { BigDecimal(amountStr) } catch (_: Exception) { BigDecimal.ZERO }
                    if (amount > BigDecimal.ZERO && selectedTxId.isNotBlank()) onConfirm(selectedTxId, amount)
                },
                enabled = amountStr.isNotBlank() && selectedTxId.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
            ) { Text("تسجيل الدفعة") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}
```

- [ ] **Step 3: Add PartyStatement route to AppNavigation**

Add the import:
```kotlin
import com.cigshop.accounting.feature.parties.PartyStatementScreen
```

In the `NavHost`, after the `composable(Screen.Parties.route)` line, add:

```kotlin
            composable(
                route = "party_statement?name={name}",
                arguments = listOf(
                    navArgument("name") { type = NavType.StringType; defaultValue = "" }
                )
            ) { backStackEntry ->
                val partyName = backStackEntry.arguments?.getString("name") ?: ""
                PartyStatementScreen(
                    partyName = partyName,
                    onBack = { navController.popBackStack() }
                )
            }
```

- [ ] **Step 4: Add navigation callback to PartiesScreen**

Update `PartiesScreen` signature from:
```kotlin
@Composable
fun PartiesScreen(modifier: Modifier = Modifier) {
```
to:
```kotlin
@Composable
fun PartiesScreen(
    modifier: Modifier = Modifier,
    onNavigateToStatement: (String) -> Unit = {}
) {
```

In the `PartyRow`, make the card clickable to navigate to statement. Update the `PartyRow` call to:
```kotlin
PartyRow(
    party = party,
    onTap = { onNavigateToStatement(party.name) },
    onEdit = { editingParty = party },
    onDelete = { deletingParty = party }
)
```

Update the `PartyRow` signature to:
```kotlin
@Composable
private fun PartyRow(party: Party, onTap: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
```

Make the Card clickable:
```kotlin
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onTap),
```

Add the import:
```kotlin
import androidx.compose.foundation.clickable
```

- [ ] **Step 5: Update AppNavigation to pass callback to PartiesScreen**

In `AppNavigation.kt`, change:
```kotlin
composable(Screen.Parties.route) { PartiesScreen() }
```
to:
```kotlin
            composable(Screen.Parties.route) {
                PartiesScreen(
                    onNavigateToStatement = { partyName ->
                        navController.navigate(partyStatementRoute(partyName))
                    }
                )
            }
```

Add the import:
```kotlin
import com.cigshop.accounting.ui.navigation.partyStatementRoute
```

- [ ] **Step 6: Build to verify**

Run: `cd c:\test2\cig4; $env:GRADLE_USER_HOME = "c:\test2\cig4\gradle-home"; .\gradlew.bat --no-daemon assembleDebug`
Expected: BUILD SUCCESSFUL

- [ ] **Step 7: Commit**

```
git add app/src/
git commit -m "feat: add party statement screen with payment recording (A4)"
```

---

## Task 10: Final Build + APK + Verification

- [ ] **Step 1: Run unit tests**

Run: `cd c:\test2\cig4; $env:GRADLE_USER_HOME = "c:\test2\cig4\gradle-home"; .\gradlew.bat --no-daemon testDebugUnitTest`
Expected: All 54+ tests pass

- [ ] **Step 2: Build release APK**

Run: `cd c:\test2\cig4; $env:GRADLE_USER_HOME = "c:\test2\cig4\gradle-home"; .\gradlew.bat --no-daemon assembleDebug`
Expected: BUILD SUCCESSFUL

- [ ] **Step 3: Copy APK to project root**

Run: `Copy-Item -Path "app/build/outputs/apk/debug/app-debug.apk" -Destination "CIGShop-debug.apk" -Force`

- [ ] **Step 4: Final commit with all Phase A features**

```
git add app/src/ CIGShop-debug.apk
git commit -m "feat: Phase A complete — 6 critical improvements

- A1: Delete confirmation dialogs on all screens
- A2: Edit transactions and expenses (tap to edit)
- A3: Product-transaction linking with auto-inventory adjustment
- A4: Customer/supplier statement with payment recording
- A5: Empty state messages with action buttons
- A6: Date range filtering (today/week/month/all)"
```

---

## Summary of Changes

| Feature | Files Changed | Description |
|---------|--------------|-------------|
| A1: Delete Confirmation | All 4 list screens | `ConfirmDeleteDialog` with "تأكيد الحذف" |
| A2: Edit Tx/Exp | TransactionsScreen, ExpensesScreen, stores | Tap row → edit dialog, `update()` methods |
| A3: Product Linking | TransactionsScreen, TransactionStore, InventoryStore | `TxLineItem`, product dropdown in dialog, auto stock adjust |
| A4: Party Statement | New PartyStatementScreen, Screen.kt, AppNavigation, PartiesScreen | Full statement with payment recording |
| A5: Empty States | All 4 list screens | `EmptyState` composable with contextual messages |
| A6: Date Filtering | TransactionsScreen, ExpensesScreen, stores | `DateFilter` enum, `filteredByDate()`, chip row |
