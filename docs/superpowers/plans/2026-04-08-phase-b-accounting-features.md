# Phase B: Accounting Features — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add 6 accounting features: true dark mode, discounts/taxes, payment records, search, reports, and invoice generation.

**Architecture:** Fix dark mode by bridging SettingsStore↔UserPreferencesRepository. Add discount/tax fields to TxItem. Create PaymentStore for standalone payments. Add SearchScreen with unified search across all stores. Add ReportsScreen with computed analytics. Add InvoiceScreen that renders transaction data as a shareable Compose Canvas bitmap.

**Tech Stack:** Jetpack Compose, Material3, Canvas API (for invoice rendering), Android Sharesheet, Kotlin, in-memory singleton stores

**Build Command:** `cd c:\test2\cig4; $env:GRADLE_USER_HOME = "c:\test2\cig4\gradle-home"; .\gradlew.bat --no-daemon assembleDebug`

**Important Conventions:**
- RTL layout: `TextAlign.Start` = right side, `Alignment.Start` = right
- Status labels: مسدد (green #2E7D32), جزئي (orange #E65100), آجل (red #C62828)
- Arabic locale, ILS/₪ currency via `MoneyFormatter.format()`
- `@OptIn(ExperimentalMaterial3Api::class)` for `ExposedDropdownMenuBox`
- `MaterialTheme.colorScheme.secondary` for action buttons (orange)
- Package root: `com.cigshop.accounting`
- PowerShell: use `;` not `&&`, `$env:GRADLE_USER_HOME = "c:\test2\cig4\gradle-home"`, `--no-daemon`

---

## File Structure

### New Files
| File | Responsibility |
|------|---------------|
| `.../core/data/PaymentStore.kt` | Standalone payment records store |
| `.../feature/search/SearchScreen.kt` | Unified search across all data |
| `.../feature/reports/ReportsScreen.kt` | Analytics and reporting |
| `.../feature/invoice/InvoiceScreen.kt` | Invoice rendering and sharing |

### Modified Files
| File | Changes |
|------|---------|
| `TransactionStore.kt` | Add discount/tax fields to TxItem, update computations |
| `TransactionsScreen.kt` | Discount/tax fields in Add/Edit dialogs |
| `SettingsScreen.kt` | Bridge theme chips to UserPreferencesRepository |
| `Screen.kt` | Add Search, Reports, Invoice routes |
| `AppNavigation.kt` | Wire new screens, add search/reports to bottom nav or dashboard |
| `DashboardScreen.kt` | Add reports quick action |

All paths relative to: `app/src/main/java/com/cigshop/accounting/`

---

## Task 1: True Dark Mode (B4)

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/feature/settings/SettingsScreen.kt`

Currently `SettingsStore.theme` is set to "نظام التشغيل" / "فاتح" / "غامق" when the user taps theme chips, but this never reaches `UserPreferencesRepository.setThemeMode()`. The fix: pass a callback from `AppNavigation` → `SettingsScreen` that invokes the repository.

- [ ] **Step 1: Update SettingsScreen to accept a theme change callback**

Change the `SettingsScreen` signature from:
```kotlin
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(modifier: Modifier = Modifier) {
```
to:
```kotlin
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    onThemeChange: (String) -> Unit = {}
) {
```

In the theme chip `onClick` (around line 106-111), after `SettingsStore.theme = theme`, add:
```kotlin
onThemeChange(theme)
```

So the full onClick becomes:
```kotlin
onClick = {
    SettingsStore.theme = theme
    onThemeChange(theme)
    scope.launch {
        snackbarHostState.showSnackbar("تم تغيير المظهر إلى: $theme")
    }
},
```

- [ ] **Step 2: Wire the callback in AppNavigation**

In `AppNavigation.kt`, add imports:
```kotlin
import com.cigshop.accounting.core.preferences.UserPreferencesRepository
import com.cigshop.accounting.ui.theme.ThemeMode
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
```

Inside `AppNavigation`, before the `Scaffold`, add:
```kotlin
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefsRepo = remember { UserPreferencesRepository(context.applicationContext) }
```

Change the Settings composable from:
```kotlin
composable(Screen.Settings.route) { SettingsScreen() }
```
to:
```kotlin
            composable(Screen.Settings.route) {
                SettingsScreen(
                    onThemeChange = { themeLabel ->
                        val mode = when (themeLabel) {
                            "فاتح" -> ThemeMode.LIGHT
                            "غامق" -> ThemeMode.DARK
                            else -> ThemeMode.SYSTEM
                        }
                        scope.launch { prefsRepo.setThemeMode(mode) }
                    }
                )
            }
```

- [ ] **Step 3: Build to verify**

Run: `cd c:\test2\cig4; $env:GRADLE_USER_HOME = "c:\test2\cig4\gradle-home"; .\gradlew.bat --no-daemon assembleDebug`
Expected: BUILD SUCCESSFUL

- [ ] **Step 4: Commit**

```
git add app/src/
git commit -m "feat: connect theme settings to actual dark mode toggle (B4)

Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

## Task 2: Discounts & Taxes in Transactions (B6)

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/core/data/TransactionStore.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/feature/transactions/TransactionsScreen.kt`

- [ ] **Step 1: Add discount/tax fields to TxItem**

In `TransactionStore.kt`, update `TxItem` data class to add discount and tax fields:

```kotlin
data class TxItem(
    val id: String,
    val date: String,
    val party: String,
    val type: String,       // "بيع" or "شراء"
    val subtotal: BigDecimal,  // renamed from total — sum before discount/tax
    val discount: BigDecimal = BigDecimal.ZERO,  // discount amount
    val tax: BigDecimal = BigDecimal.ZERO,        // tax amount (VAT)
    val total: BigDecimal,     // subtotal - discount + tax
    val paid: BigDecimal,
    val due: BigDecimal,
    val status: String,     // "FULL", "PARTIAL", "CREDIT"
    val statusLabel: String, // "مسدد", "جزئي", "آجل"
    val lineItems: List<TxLineItem> = emptyList()
)
```

Update the `add()` method:
```kotlin
    fun add(party: String, type: String, subtotal: BigDecimal, paid: BigDecimal, lineItems: List<TxLineItem> = emptyList(), discount: BigDecimal = BigDecimal.ZERO, taxPercent: BigDecimal = BigDecimal.ZERO): TxItem {
        val afterDiscount = (subtotal - discount).coerceAtLeast(BigDecimal.ZERO)
        val tax = if (taxPercent > BigDecimal.ZERO) afterDiscount * taxPercent / BigDecimal("100") else BigDecimal.ZERO
        val total = afterDiscount + tax
        val due = (total - paid).coerceAtLeast(BigDecimal.ZERO)
        val (status, statusLabel) = computeStatus(total, paid)
        val tx = TxItem(nextId.toString(), todayStr(), party, type, subtotal, discount, tax, total, paid, due, status, statusLabel, lineItems)
        nextId++
        transactions.add(0, tx)
        return tx
    }
```

Update the `update()` method similarly:
```kotlin
    fun update(id: String, party: String, type: String, subtotal: BigDecimal, paid: BigDecimal, lineItems: List<TxLineItem>? = null, discount: BigDecimal = BigDecimal.ZERO, taxPercent: BigDecimal = BigDecimal.ZERO) {
        val idx = transactions.indexOfFirst { it.id == id }
        if (idx >= 0) {
            val afterDiscount = (subtotal - discount).coerceAtLeast(BigDecimal.ZERO)
            val tax = if (taxPercent > BigDecimal.ZERO) afterDiscount * taxPercent / BigDecimal("100") else BigDecimal.ZERO
            val total = afterDiscount + tax
            val due = (total - paid).coerceAtLeast(BigDecimal.ZERO)
            val (status, statusLabel) = computeStatus(total, paid)
            transactions[idx] = transactions[idx].copy(
                party = party, type = type, subtotal = subtotal, discount = discount, tax = tax, total = total, paid = paid,
                due = due, status = status, statusLabel = statusLabel,
                lineItems = lineItems ?: transactions[idx].lineItems
            )
        }
    }
```

Update existing sample data — add `subtotal` field equal to `total` (since old samples have no discount/tax), keeping `total` the same. For example:
```kotlin
TxItem("1", "08/04/2026", "أحمد محمد", "بيع", BigDecimal("3200.00"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal("3200.00"), BigDecimal("1500.00"), BigDecimal("1700.00"), "PARTIAL", "جزئي"),
```

Also update `recordPayment` to use the new field names — it should use `tx.subtotal` and keep discount/tax:
```kotlin
    fun recordPayment(id: String, additionalPayment: BigDecimal) {
        val idx = transactions.indexOfFirst { it.id == id }
        if (idx >= 0) {
            val tx = transactions[idx]
            val newPaid = tx.paid + additionalPayment
            val newDue = (tx.total - newPaid).coerceAtLeast(BigDecimal.ZERO)
            val (status, statusLabel) = computeStatus(tx.total, newPaid)
            transactions[idx] = tx.copy(paid = newPaid, due = newDue, status = status, statusLabel = statusLabel)
        }
    }
```

Update dashboard methods to use `tx.total` (which is already the net amount, so no changes needed there).

- [ ] **Step 2: Add discount/tax fields to AddTransactionDialog**

In `TransactionsScreen.kt`, inside the `AddTransactionDialog`, add state variables:
```kotlin
    var discountStr by remember { mutableStateOf("") }
    var taxPercentStr by remember { mutableStateOf("") }
```

After the paid field, add these two fields:
```kotlin
                OutlinedTextField(value = discountStr, onValueChange = { discountStr = it }, label = { Text("خصم (₪)") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(value = taxPercentStr, onValueChange = { taxPercentStr = it }, label = { Text("ضريبة %") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
```

Update the `onConfirm` callback signature from `(String, String, BigDecimal, BigDecimal, List<TxLineItem>)` to `(String, String, BigDecimal, BigDecimal, List<TxLineItem>, BigDecimal, BigDecimal)`.

In the confirm button onClick, parse discount and tax:
```kotlin
val discount = try { BigDecimal(discountStr) } catch (_: Exception) { BigDecimal.ZERO }
val taxPercent = try { BigDecimal(taxPercentStr) } catch (_: Exception) { BigDecimal.ZERO }
```

Pass them to onConfirm.

Update the calling site in `TransactionsScreen`:
```kotlin
onConfirm = { party, type, total, paid, lineItems, discount, taxPercent ->
    TransactionStore.add(party, type, total, paid, lineItems, discount, taxPercent)
    lineItems.forEach { li ->
        val delta = if (type == "بيع") -li.quantity else li.quantity
        InventoryStore.adjustStock(li.productId, delta)
    }
    showAddDialog = false
    initialType = ""
}
```

- [ ] **Step 3: Show discount/tax in TransactionRow**

In the `TransactionRow` composable, after the "الإجمالي" column, if `tx.discount > BigDecimal.ZERO` or `tx.tax > BigDecimal.ZERO`, show them:

Add between the status badge row and the total row:
```kotlin
            if (tx.discount > BigDecimal.ZERO || tx.tax > BigDecimal.ZERO) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)) {
                    if (tx.discount > BigDecimal.ZERO) {
                        Text("خصم: ${MoneyFormatter.format(tx.discount)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    }
                    if (tx.tax > BigDecimal.ZERO) {
                        Text("ضريبة: ${MoneyFormatter.format(tx.tax)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                    }
                }
            }
```

- [ ] **Step 4: Build to verify**

Run: `cd c:\test2\cig4; $env:GRADLE_USER_HOME = "c:\test2\cig4\gradle-home"; .\gradlew.bat --no-daemon assembleDebug`
Expected: BUILD SUCCESSFUL

- [ ] **Step 5: Commit**

```
git add app/src/
git commit -m "feat: add discount and tax support to transactions (B6)

Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

## Task 3: Payment Records Store (B5)

**Files:**
- Create: `app/src/main/java/com/cigshop/accounting/core/data/PaymentStore.kt`

- [ ] **Step 1: Create PaymentStore**

```kotlin
package com.cigshop.accounting.core.data

import androidx.compose.runtime.mutableStateListOf
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PaymentRecord(
    val id: String,
    val date: String,
    val partyName: String,
    val amount: BigDecimal,
    val method: String,     // "نقدي", "تحويل", "شيك"
    val notes: String,
    val txId: String? = null // optional link to specific transaction
)

object PaymentStore {
    private var nextId = 1

    val methods = listOf("نقدي", "تحويل", "شيك")

    val payments = mutableStateListOf<PaymentRecord>()

    fun todayStr(): String {
        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale("ar"))
        return sdf.format(Date())
    }

    fun add(partyName: String, amount: BigDecimal, method: String, notes: String, txId: String? = null): PaymentRecord {
        val p = PaymentRecord("pay-${nextId++}", todayStr(), partyName, amount, method, notes, txId)
        payments.add(0, p)
        return p
    }

    fun remove(id: String) { payments.removeAll { it.id == id } }

    fun forParty(partyName: String): List<PaymentRecord> =
        payments.filter { it.partyName == partyName }

    fun totalForParty(partyName: String): BigDecimal =
        forParty(partyName).fold(BigDecimal.ZERO) { acc, p -> acc + p.amount }

    fun todayTotal(): BigDecimal {
        val today = todayStr()
        return payments.filter { it.date == today }.fold(BigDecimal.ZERO) { acc, p -> acc + p.amount }
    }
}
```

- [ ] **Step 2: Build to verify**

Run: `cd c:\test2\cig4; $env:GRADLE_USER_HOME = "c:\test2\cig4\gradle-home"; .\gradlew.bat --no-daemon assembleDebug`

- [ ] **Step 3: Commit**

```
git add app/src/main/java/com/cigshop/accounting/core/data/PaymentStore.kt
git commit -m "feat: add PaymentStore for standalone payment records (B5)

Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

## Task 4: Payment Recording in Party Statement (B5 cont.)

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/feature/parties/PartyStatementScreen.kt`

- [ ] **Step 1: Add payment recording with method selection**

In `PartyStatementScreen.kt`, add imports:
```kotlin
import com.cigshop.accounting.core.data.PaymentStore
import com.cigshop.accounting.core.data.PaymentRecord
```

Add a new section after the transactions list showing payment history. In the main `PartyStatementScreen` composable, after the `showPaymentDialog` block, add display of standalone payments.

Enhance the summary card to show total payments from PaymentStore:
```kotlin
val standalonePayments = PaymentStore.forParty(partyName)
val standaloneTotal = PaymentStore.totalForParty(partyName)
```

In the RecordPaymentDialog, add payment method selection. Change it to also record in PaymentStore:

Add a method dropdown (FilterChips for "نقدي", "تحويل", "شيك") and a notes field.

After recording, also call:
```kotlin
PaymentStore.add(partyName, amount, method, notes, txId)
```

After the transaction list LazyColumn, add a section for standalone payment history:
```kotlin
if (standalonePayments.isNotEmpty()) {
    item { SectionHeader("سجل الدفعات") }
    standalonePayments.forEach { payment ->
        item { PaymentRecordRow(payment) }
    }
}
```

Create a `PaymentRecordRow` composable:
```kotlin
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
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(payment.method, style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 6.dp, vertical = 2.dp),
                    color = MaterialTheme.colorScheme.onSecondaryContainer)
                if (payment.notes.isNotBlank()) {
                    Text(payment.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(MoneyFormatter.format(payment.amount), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = androidx.compose.ui.graphics.Color(0xFF2E7D32))
                Text(payment.date, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
            }
        }
    }
}
```

- [ ] **Step 2: Build to verify**

Run: `cd c:\test2\cig4; $env:GRADLE_USER_HOME = "c:\test2\cig4\gradle-home"; .\gradlew.bat --no-daemon assembleDebug`

- [ ] **Step 3: Commit**

```
git add app/src/
git commit -m "feat: add payment method selection and payment history to party statement (B5)

Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

## Task 5: Search Screen (B3)

**Files:**
- Create: `app/src/main/java/com/cigshop/accounting/feature/search/SearchScreen.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/ui/navigation/Screen.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/ui/navigation/AppNavigation.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/feature/dashboard/DashboardScreen.kt`

- [ ] **Step 1: Add Search route to Screen.kt**

Add to the sealed class:
```kotlin
    data object Search : Screen("search", "بحث")
```

- [ ] **Step 2: Create SearchScreen.kt**

```kotlin
package com.cigshop.accounting.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cigshop.accounting.core.data.*
import com.cigshop.accounting.core.i18n.MoneyFormatter
import com.cigshop.accounting.ui.components.EmptyState

sealed class SearchResult(val type: String, val title: String, val subtitle: String) {
    class TransactionResult(val tx: TxItem) : SearchResult("معاملة", "${tx.party} — ${tx.type}", "${MoneyFormatter.format(tx.total)} • ${tx.date}")
    class ExpenseResult(val exp: ExpItem) : SearchResult("مصروف", exp.category, "${exp.notes} • ${MoneyFormatter.format(exp.amount)}")
    class ProductResult(val product: ProductItem) : SearchResult("منتج", product.name, "${product.sku} • ${product.stock} ${product.stockUnit}")
    class PartyResult(val party: Party) : SearchResult(if (party.type == PartyKind.CUSTOMER) "عميل" else "مورد", party.name, "${party.phone} • ${party.address}")
}

@Composable
fun SearchScreen(modifier: Modifier = Modifier) {
    var query by remember { mutableStateOf("") }

    val results = remember(query) {
        if (query.length < 2) emptyList()
        else {
            val q = query.lowercase()
            val txResults = TransactionStore.transactions.filter {
                it.party.lowercase().contains(q) || it.type.contains(q)
            }.map { SearchResult.TransactionResult(it) }

            val expResults = ExpenseStore.expenses.filter {
                it.category.contains(q) || it.notes.lowercase().contains(q)
            }.map { SearchResult.ExpenseResult(it) }

            val productResults = InventoryStore.products.filter {
                it.name.lowercase().contains(q) || it.sku.lowercase().contains(q)
            }.map { SearchResult.ProductResult(it) }

            val partyResults = (PartyStore.customers + PartyStore.suppliers).filter {
                it.name.lowercase().contains(q) || it.phone.contains(q)
            }.map { SearchResult.PartyResult(it) }

            txResults + expResults + productResults + partyResults
        }
    }

    Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Text("بحث", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("ابحث عن عميل، منتج، معاملة...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "بحث") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            if (query.length >= 2) {
                Spacer(modifier = Modifier.height(4.dp))
                Text("${results.size} نتيجة", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        if (query.length < 2) {
            EmptyState(message = "اكتب حرفين على الأقل للبحث")
        } else if (results.isEmpty()) {
            EmptyState(message = "لا توجد نتائج لـ \"$query\"")
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(results) { result ->
                    SearchResultRow(result)
                }
            }
        }
    }
}

@Composable
private fun SearchResultRow(result: SearchResult) {
    val typeColor = when (result) {
        is SearchResult.TransactionResult -> MaterialTheme.colorScheme.secondary
        is SearchResult.ExpenseResult -> MaterialTheme.colorScheme.error
        is SearchResult.ProductResult -> MaterialTheme.colorScheme.primary
        is SearchResult.PartyResult -> MaterialTheme.colorScheme.tertiary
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
            Column(modifier = Modifier.weight(1f)) {
                Text(result.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = MaterialTheme.colorScheme.onSurface)
                Text(result.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(result.type, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = typeColor,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(typeColor.copy(alpha = 0.12f)).padding(horizontal = 8.dp, vertical = 3.dp))
        }
    }
}
```

- [ ] **Step 3: Add Search to AppNavigation**

In `AppNavigation.kt`, add import:
```kotlin
import com.cigshop.accounting.feature.search.SearchScreen
```

In the NavHost, add:
```kotlin
            composable(Screen.Search.route) { SearchScreen() }
```

- [ ] **Step 4: Add search quick action to DashboardScreen**

In `DashboardScreen.kt`, add import:
```kotlin
import com.cigshop.accounting.ui.navigation.Screen
```
(Already imported.)

Add a new quick action row after the existing ones:
```kotlin
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                QuickActionButton("بحث", Modifier.weight(1f)) { onNavigate(Screen.Search.route) }
                QuickActionButton("التقارير", Modifier.weight(1f)) { onNavigate(Screen.Reports.route) }
            }
        }
```

Note: Screen.Reports will be added in Task 6. For now, add Search route only. We'll add both quick actions in Task 6.

- [ ] **Step 5: Build to verify**

Run: `cd c:\test2\cig4; $env:GRADLE_USER_HOME = "c:\test2\cig4\gradle-home"; .\gradlew.bat --no-daemon assembleDebug`

- [ ] **Step 6: Commit**

```
git add app/src/
git commit -m "feat: add unified search screen across all data (B3)

Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

## Task 6: Reports Screen (B2)

**Files:**
- Create: `app/src/main/java/com/cigshop/accounting/feature/reports/ReportsScreen.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/ui/navigation/Screen.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/ui/navigation/AppNavigation.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/feature/dashboard/DashboardScreen.kt`

- [ ] **Step 1: Add Reports route to Screen.kt**

Add to the sealed class:
```kotlin
    data object Reports : Screen("reports", "التقارير")
```

- [ ] **Step 2: Create ReportsScreen.kt**

```kotlin
package com.cigshop.accounting.feature.reports

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cigshop.accounting.core.data.ExpenseStore
import com.cigshop.accounting.core.data.InventoryStore
import com.cigshop.accounting.core.data.TransactionStore
import com.cigshop.accounting.core.i18n.MoneyFormatter
import com.cigshop.accounting.ui.components.DateFilter
import com.cigshop.accounting.ui.components.DateFilterChips
import java.math.BigDecimal

@Composable
fun ReportsScreen(modifier: Modifier = Modifier) {
    var dateFilter by remember { mutableStateOf(DateFilter.ALL) }

    val transactions = TransactionStore.filteredByDate(dateFilter)
    val expenses = ExpenseStore.filteredByDate(dateFilter)

    val totalSales = transactions.filter { it.type == "بيع" }.fold(BigDecimal.ZERO) { acc, t -> acc + t.total }
    val totalPurchases = transactions.filter { it.type == "شراء" }.fold(BigDecimal.ZERO) { acc, t -> acc + t.total }
    val totalExpenses = expenses.fold(BigDecimal.ZERO) { acc, e -> acc + e.amount }
    val grossProfit = totalSales - totalPurchases
    val netProfit = grossProfit - totalExpenses

    val expensesByCategory = expenses.groupBy { it.category }
        .mapValues { (_, v) -> v.fold(BigDecimal.ZERO) { a, e -> a + e.amount } }
        .entries.sortedByDescending { it.value }

    val salesByParty = transactions.filter { it.type == "بيع" }
        .groupBy { it.party }
        .mapValues { (_, v) -> v.fold(BigDecimal.ZERO) { a, t -> a + t.total } }
        .entries.sortedByDescending { it.value }

    val debtAging = run {
        val now = System.currentTimeMillis()
        val oneDay = 24 * 60 * 60 * 1000L
        val sdf = java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale("ar"))
        val debts = TransactionStore.transactions.filter { it.due > BigDecimal.ZERO }
        val week = debts.filter { tx -> try { val d = sdf.parse(tx.date); d != null && (now - d.time) <= 7 * oneDay } catch (_: Exception) { false } }
        val twoWeeks = debts.filter { tx -> try { val d = sdf.parse(tx.date); d != null && (now - d.time) in (7 * oneDay + 1)..(15 * oneDay) } catch (_: Exception) { false } }
        val month = debts.filter { tx -> try { val d = sdf.parse(tx.date); d != null && (now - d.time) in (15 * oneDay + 1)..(30 * oneDay) } catch (_: Exception) { false } }
        val older = debts.filter { tx -> try { val d = sdf.parse(tx.date); d != null && (now - d.time) > 30 * oneDay } catch (_: Exception) { false } }
        listOf(
            "0-7 أيام" to week.fold(BigDecimal.ZERO) { a, t -> a + t.due },
            "8-15 يوم" to twoWeeks.fold(BigDecimal.ZERO) { a, t -> a + t.due },
            "16-30 يوم" to month.fold(BigDecimal.ZERO) { a, t -> a + t.due },
            "+30 يوم" to older.fold(BigDecimal.ZERO) { a, t -> a + t.due }
        )
    }

    val topProducts = InventoryStore.products.sortedByDescending { it.stock }.take(5)

    LazyColumn(
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("التقارير", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
        }
        item { DateFilterChips(selected = dateFilter, onSelect = { dateFilter = it }) }

        // Profit Report
        item { ReportSectionHeader("تقرير الأرباح") }
        item {
            ReportCard {
                ReportRow("إجمالي المبيعات", MoneyFormatter.format(totalSales))
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                ReportRow("إجمالي المشتريات", MoneyFormatter.format(totalPurchases))
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                ReportRow("الربح الإجمالي", MoneyFormatter.format(grossProfit))
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                ReportRow("إجمالي المصروفات", MoneyFormatter.format(totalExpenses))
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                val profitColor = if (netProfit >= BigDecimal.ZERO) androidx.compose.ui.graphics.Color(0xFF2E7D32) else androidx.compose.ui.graphics.Color(0xFFC62828)
                ReportRow("صافي الربح", MoneyFormatter.format(netProfit), valueColor = profitColor, bold = true)
            }
        }

        // Expenses by Category
        item { ReportSectionHeader("المصروفات حسب الفئة") }
        item {
            ReportCard {
                expensesByCategory.forEach { (category, total) ->
                    ReportRow(category, MoneyFormatter.format(total))
                }
                if (expensesByCategory.isEmpty()) {
                    Text("لا توجد مصروفات", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                }
            }
        }

        // Top Customers
        item { ReportSectionHeader("أعلى العملاء مبيعات") }
        item {
            ReportCard {
                salesByParty.take(5).forEach { (party, total) ->
                    ReportRow(party, MoneyFormatter.format(total))
                }
                if (salesByParty.isEmpty()) {
                    Text("لا توجد مبيعات", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                }
            }
        }

        // Debt Aging
        item { ReportSectionHeader("أعمار الديون") }
        item {
            ReportCard {
                debtAging.forEach { (label, amount) ->
                    val color = when (label) {
                        "0-7 أيام" -> androidx.compose.ui.graphics.Color(0xFF2E7D32)
                        "8-15 يوم" -> androidx.compose.ui.graphics.Color(0xFFE65100)
                        else -> androidx.compose.ui.graphics.Color(0xFFC62828)
                    }
                    ReportRow(label, MoneyFormatter.format(amount), valueColor = color)
                }
            }
        }

        // Top Products
        item { ReportSectionHeader("المخزون — أعلى المنتجات") }
        item {
            ReportCard {
                topProducts.forEach { product ->
                    ReportRow(product.name, "${product.stock} ${product.stockUnit}")
                }
            }
        }

        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}

@Composable
private fun ReportSectionHeader(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
}

@Composable
private fun ReportCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), content = content)
    }
}

@Composable
private fun ReportRow(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
    bold: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(value, style = if (bold) MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.bodyMedium, color = valueColor)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
```

- [ ] **Step 3: Wire Reports in AppNavigation**

Add import:
```kotlin
import com.cigshop.accounting.feature.reports.ReportsScreen
```

Add composable:
```kotlin
            composable(Screen.Reports.route) { ReportsScreen() }
```

- [ ] **Step 4: Add quick actions to DashboardScreen**

After the existing quick action rows (the "المخزون" / "تسجيل مصروف" row), add:
```kotlin
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                QuickActionButton("بحث", Modifier.weight(1f)) { onNavigate(Screen.Search.route) }
                QuickActionButton("التقارير", Modifier.weight(1f)) { onNavigate(Screen.Reports.route) }
            }
        }
```

- [ ] **Step 5: Build to verify**

Run: `cd c:\test2\cig4; $env:GRADLE_USER_HOME = "c:\test2\cig4\gradle-home"; .\gradlew.bat --no-daemon assembleDebug`

- [ ] **Step 6: Commit**

```
git add app/src/
git commit -m "feat: add reports screen with profit, expenses, debt aging analytics (B2)

Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

## Task 7: Invoice Screen (B1)

**Files:**
- Create: `app/src/main/java/com/cigshop/accounting/feature/invoice/InvoiceScreen.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/ui/navigation/Screen.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/ui/navigation/AppNavigation.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/feature/transactions/TransactionsScreen.kt`

- [ ] **Step 1: Add Invoice route to Screen.kt**

Add to the sealed class:
```kotlin
    data object Invoice : Screen("invoice", "فاتورة")
```

Add helper:
```kotlin
fun invoiceRoute(txId: String) = "invoice?txId=$txId"
```

- [ ] **Step 2: Create InvoiceScreen.kt**

This screen renders a transaction as an invoice and provides a share button using Android's share intent.

```kotlin
package com.cigshop.accounting.feature.invoice

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.cigshop.accounting.core.data.TransactionStore
import com.cigshop.accounting.core.data.TxItem
import com.cigshop.accounting.core.i18n.MoneyFormatter
import com.cigshop.accounting.feature.settings.SettingsStore
import com.cigshop.accounting.ui.components.EmptyState
import java.io.File
import java.io.FileOutputStream
import java.math.BigDecimal

@Composable
fun InvoiceScreen(
    txId: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tx = TransactionStore.transactions.find { it.id == txId }
    val context = LocalContext.current

    Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "رجوع")
                }
                Text("فاتورة", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
            }
            if (tx != null) {
                IconButton(onClick = { shareInvoiceText(context, tx) }) {
                    Icon(Icons.Default.Share, "مشاركة", tint = MaterialTheme.colorScheme.secondary)
                }
            }
        }

        if (tx == null) {
            EmptyState(message = "لم يتم العثور على المعاملة")
        } else {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Invoice card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                        // Shop info
                        Text(SettingsStore.shopName, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                        Spacer(modifier = Modifier.height(4.dp))
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(12.dp))

                        // Invoice meta
                        InvoiceRow("رقم الفاتورة", "#${tx.id}")
                        InvoiceRow("التاريخ", tx.date)
                        InvoiceRow("النوع", tx.type)
                        InvoiceRow(if (tx.type == "بيع") "العميل" else "المورد", tx.party)

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(12.dp))

                        // Line items
                        if (tx.lineItems.isNotEmpty()) {
                            Text("المنتجات", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(modifier = Modifier.height(8.dp))
                            tx.lineItems.forEach { li ->
                                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(MoneyFormatter.format(li.lineTotal), style = MaterialTheme.typography.bodyMedium)
                                    Text("${li.productName} × ${li.quantity}", style = MaterialTheme.typography.bodyMedium)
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
                                InvoiceRow("الخصم", "- ${MoneyFormatter.format(tx.discount)}")
                            }
                            if (tx.tax > BigDecimal.ZERO) {
                                InvoiceRow("الضريبة", "+ ${MoneyFormatter.format(tx.tax)}")
                            }
                        }
                        InvoiceRow("الإجمالي", MoneyFormatter.format(tx.total), bold = true)
                        InvoiceRow("المدفوع", MoneyFormatter.format(tx.paid))
                        if (tx.due > BigDecimal.ZERO) {
                            InvoiceRow("المتبقي", MoneyFormatter.format(tx.due), valueColor = MaterialTheme.colorScheme.error)
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(tx.statusLabel, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = when (tx.status) { "FULL" -> androidx.compose.ui.graphics.Color(0xFF2E7D32); "PARTIAL" -> androidx.compose.ui.graphics.Color(0xFFE65100); else -> androidx.compose.ui.graphics.Color(0xFFC62828) },
                            modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    }
                }

                // Share button
                Button(
                    onClick = { shareInvoiceText(context, tx) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                ) { Text("مشاركة الفاتورة") }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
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
        Text(value, style = if (bold) MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.bodyMedium, color = valueColor)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun shareInvoiceText(context: Context, tx: TxItem) {
    val lines = buildString {
        appendLine("═══════════════════════")
        appendLine("       ${SettingsStore.shopName}")
        appendLine("═══════════════════════")
        appendLine("فاتورة رقم: #${tx.id}")
        appendLine("التاريخ: ${tx.date}")
        appendLine("النوع: ${tx.type}")
        appendLine(if (tx.type == "بيع") "العميل: ${tx.party}" else "المورد: ${tx.party}")
        appendLine("───────────────────────")
        if (tx.lineItems.isNotEmpty()) {
            tx.lineItems.forEach { li ->
                appendLine("${li.productName} × ${li.quantity} = ${MoneyFormatter.format(li.lineTotal)}")
            }
            appendLine("───────────────────────")
        }
        if (tx.discount > BigDecimal.ZERO) appendLine("خصم: ${MoneyFormatter.format(tx.discount)}")
        if (tx.tax > BigDecimal.ZERO) appendLine("ضريبة: ${MoneyFormatter.format(tx.tax)}")
        appendLine("الإجمالي: ${MoneyFormatter.format(tx.total)}")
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
```

- [ ] **Step 3: Wire Invoice in AppNavigation**

Add imports:
```kotlin
import com.cigshop.accounting.feature.invoice.InvoiceScreen
import com.cigshop.accounting.ui.navigation.invoiceRoute
```

Add composable:
```kotlin
            composable(
                route = "invoice?txId={txId}",
                arguments = listOf(
                    navArgument("txId") { type = NavType.StringType; defaultValue = "" }
                )
            ) { backStackEntry ->
                val txId = backStackEntry.arguments?.getString("txId") ?: ""
                InvoiceScreen(
                    txId = txId,
                    onBack = { navController.popBackStack() }
                )
            }
```

- [ ] **Step 4: Add invoice button to TransactionsScreen**

In `TransactionsScreen.kt`, update the signature to accept navigation:
```kotlin
@Composable
fun TransactionsScreen(
    modifier: Modifier = Modifier,
    autoOpenAdd: Boolean = false,
    defaultType: String = "",
    onNavigateToInvoice: (String) -> Unit = {}
)
```

Update the `TransactionRow` signature to add `onInvoice`:
```kotlin
@Composable
private fun TransactionRow(tx: TxItem, onEdit: () -> Unit, onDelete: () -> Unit, onInvoice: () -> Unit) {
```

In `TransactionRow`, add an invoice icon button next to the delete button:
```kotlin
import androidx.compose.material.icons.filled.Description
```

After the delete IconButton, add:
```kotlin
                    IconButton(onClick = onInvoice, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Description, "فاتورة", tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                    }
```

Update the TransactionRow call:
```kotlin
TransactionRow(tx, onEdit = { editingTx = tx }, onDelete = { deletingTx = tx }, onInvoice = { onNavigateToInvoice(tx.id) })
```

In `AppNavigation.kt`, update the Transactions composable to pass the callback:
```kotlin
TransactionsScreen(autoOpenAdd = autoOpen, defaultType = txType, onNavigateToInvoice = { txId ->
    navController.navigate(invoiceRoute(txId))
})
```

- [ ] **Step 5: Build to verify**

Run: `cd c:\test2\cig4; $env:GRADLE_USER_HOME = "c:\test2\cig4\gradle-home"; .\gradlew.bat --no-daemon assembleDebug`

- [ ] **Step 6: Commit**

```
git add app/src/
git commit -m "feat: add invoice screen with share via text (B1)

Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

## Task 8: Final Build + APK

- [ ] **Step 1: Run unit tests**

Run: `cd c:\test2\cig4; $env:GRADLE_USER_HOME = "c:\test2\cig4\gradle-home"; .\gradlew.bat --no-daemon testDebugUnitTest`

- [ ] **Step 2: Build APK**

Run: `cd c:\test2\cig4; $env:GRADLE_USER_HOME = "c:\test2\cig4\gradle-home"; .\gradlew.bat --no-daemon assembleDebug`

- [ ] **Step 3: Copy APK**

Run: `Copy-Item -Path "app/build/outputs/apk/debug/app-debug.apk" -Destination "CIGShop-debug.apk" -Force`

- [ ] **Step 4: Final commit**

```
git add app/src/ CIGShop-debug.apk
git commit -m "feat: Phase B complete — 6 accounting features

- B1: Invoice generation with share (text format)
- B2: Reports screen (profit, expenses by category, debt aging, top customers)
- B3: Unified search across transactions, expenses, products, parties
- B4: True dark mode (settings connected to actual theme)
- B5: Payment records with method selection (cash/transfer/check)
- B6: Discount and tax support in transactions

Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

## Summary

| Task | Feature | Files | Description |
|------|---------|-------|-------------|
| 1 | B4: Dark Mode | SettingsScreen, AppNavigation | Bridge SettingsStore.theme → UserPreferencesRepository |
| 2 | B6: Discounts/Taxes | TransactionStore, TransactionsScreen | subtotal/discount/tax fields, UI in dialogs |
| 3 | B5: Payment Store | PaymentStore (new) | Standalone payment records with methods |
| 4 | B5: Payment UI | PartyStatementScreen | Method selection, payment history display |
| 5 | B3: Search | SearchScreen (new), Screen, AppNav, Dashboard | Unified search with categorized results |
| 6 | B2: Reports | ReportsScreen (new), Screen, AppNav, Dashboard | Profit, expenses, debt aging, top products |
| 7 | B1: Invoice | InvoiceScreen (new), Screen, AppNav, TransactionsScreen | Invoice rendering + share as text |
| 8 | Final | APK | Tests, build, commit |
