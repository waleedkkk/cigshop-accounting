# Delivery Tracking Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add a delivery tracking system to the "متجري" shop app — standalone or linked to sales, with list+calendar views, Supabase sync, and notification alerts.

**Architecture:** New `DeliveryStore` singleton (JSON persistence + Supabase sync) following the exact patterns of `ExpenseStore`. New `DeliveriesScreen` accessed from Dashboard card. `DeliveryAlertWorker` for daily notifications. All existing patterns (LWW merge, fire-and-forget sync, role-based permissions) are replicated — no new architectural concepts.

**Tech Stack:** Kotlin, Jetpack Compose Material 3, Supabase (REST), WorkManager, JSON file persistence.

**Spec:** `docs/superpowers/specs/2026-04-14-delivery-tracking-design.md`

---

## File Structure

### New Files
| File | Responsibility |
|------|----------------|
| `app/src/main/java/com/cigshop/accounting/core/data/DeliveryStore.kt` | Data model (`DeliveryItem`, `DeliveryLineItem`) + singleton store with CRUD, persistence, merge |
| `app/src/main/java/com/cigshop/accounting/feature/deliveries/DeliveriesScreen.kt` | Main screen: list view + calendar view + filters + FAB |
| `app/src/main/java/com/cigshop/accounting/feature/deliveries/DeliveryFormScreen.kt` | Add/edit delivery form (customer picker, product picker, date, driver, cost) |
| `app/src/main/java/com/cigshop/accounting/core/notifications/DeliveryAlertWorker.kt` | Daily WorkManager job for upcoming/overdue delivery alerts |
| `app/src/test/java/com/cigshop/accounting/deliveries/DeliveryPermissionTest.kt` | Unit tests for delivery permissions |
| `docs/supabase_migration_2026_04_14.sql` | Supabase migration SQL for `deliveries` + `delivery_items` tables |

### Modified Files
| File | Changes |
|------|---------|
| `ui/navigation/Screen.kt` | Add `Screen.Deliveries` |
| `ui/navigation/AppNavigation.kt` | Add `composable(Screen.Deliveries.route)` |
| `core/security/PermissionPolicy.kt` | Add delivery permission constants + functions |
| `core/auth/CurrentUser.kt` | Add `canManageDeliveries` convenience property |
| `core/sync/SupabaseSyncService.kt` | Add `deliveryToJson`, `deliveryItemToJson`, `upsertDelivery`, `deleteDelivery`, `pushAllDeliveries`, `fetchAllDeliveries` |
| `core/sync/CloudSyncManager.kt` | Add delivery push/pull in `push()` and `pullFromTables()` |
| `core/notifications/NotificationHelper.kt` | Add delivery notification channel |
| `MainActivity.kt` | Add `DeliveryStore.loadFromDisk()` + schedule `DeliveryAlertWorker` |
| `feature/dashboard/DashboardScreen.kt` | Add "التوصيلات القادمة" card + quick action button |

---

### Task 1: Data Model & Store

**Files:**
- Create: `app/src/main/java/com/cigshop/accounting/core/data/DeliveryStore.kt`

- [ ] **Step 1: Create DeliveryStore.kt with data classes and store skeleton**

Create file `app/src/main/java/com/cigshop/accounting/core/data/DeliveryStore.kt`:

```kotlin
package com.cigshop.accounting.core.data

import androidx.compose.runtime.mutableStateListOf
import com.cigshop.accounting.core.persistence.StorePersistence
import com.cigshop.accounting.core.sync.SupabaseSyncService
import com.cigshop.accounting.core.auth.CurrentUser
import com.cigshop.accounting.core.model.Role
import com.cigshop.accounting.core.security.PermissionPolicy
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

data class DeliveryLineItem(
    val id: String,
    val deliveryId: String,
    val productId: String,
    val productName: String,
    val quantity: Int,
    val unit: String = "قطعة"
)

data class DeliveryItem(
    val id: String,
    val date: String,
    val partyId: String,
    val partyName: String,
    val partyPhone: String,
    val address: String,
    val driverName: String,
    val deliveryCost: BigDecimal,
    val status: String,
    val notes: String,
    val transactionId: String? = null,
    val items: List<DeliveryLineItem> = emptyList(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val safeTransactionId: String get() = transactionId ?: ""
    val safeItems: List<DeliveryLineItem> get() = items
    val isOverdue: Boolean get() {
        if (status != "معلق") return false
        return try {
            val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.US)
            val deliveryDate = sdf.parse(date) ?: return false
            deliveryDate.before(Date())
        } catch (_: Exception) { false }
    }
}

object DeliveryStore {
    private val nextId = AtomicInteger(1)
    private const val STORE_KEY = "deliveries"

    val deliveries = mutableStateListOf<DeliveryItem>()

    fun persist() { StorePersistence.save(STORE_KEY, deliveries.toList()) }

    fun loadFromDisk() {
        val saved = StorePersistence.load<List<DeliveryItem>>(STORE_KEY)
        if (saved != null) {
            deliveries.clear()
            deliveries.addAll(saved)
            nextId.set((deliveries.maxOfOrNull { it.id.toIntOrNull() ?: 0 } ?: 0) + 1)
        }
    }

    fun mergeRemote(remote: List<DeliveryItem>) {
        val localMap = deliveries.associateBy { it.id }.toMutableMap()
        val remoteIds = remote.map { it.id }.toSet()
        for (item in remote) {
            val local = localMap[item.id]
            if (local == null || item.updatedAt >= local.updatedAt) {
                localMap[item.id] = item
            }
        }
        val recentThreshold = System.currentTimeMillis() - 60_000L
        localMap.keys.toList().forEach { id ->
            if (id !in remoteIds) {
                val local = localMap[id]
                if (local != null && local.updatedAt < recentThreshold) {
                    localMap.remove(id)
                }
            }
        }
        deliveries.clear()
        deliveries.addAll(localMap.values.sortedByDescending { it.date })
        nextId.set((deliveries.maxOfOrNull { it.id.toIntOrNull() ?: 0 } ?: 0) + 1)
        persist()
    }

    private fun todayStr(): String {
        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.US)
        return sdf.format(Date())
    }

    fun add(
        date: String,
        partyId: String,
        partyName: String,
        partyPhone: String,
        address: String,
        driverName: String,
        deliveryCost: BigDecimal,
        notes: String,
        transactionId: String? = null,
        items: List<DeliveryLineItem> = emptyList()
    ): DeliveryItem? {
        val role = CurrentUser.user?.role?.let { Role.fromString(it) } ?: return null
        if (!PermissionPolicy.canManageDeliveries(role)) return null
        require(partyName.isNotBlank()) { "اسم الزبون مطلوب" }
        require(date.isNotBlank()) { "تاريخ التسليم مطلوب" }

        val id = nextId.getAndIncrement().toString()
        val delivery = DeliveryItem(
            id = id,
            date = date,
            partyId = partyId,
            partyName = partyName,
            partyPhone = partyPhone,
            address = address,
            driverName = driverName,
            deliveryCost = deliveryCost,
            status = "معلق",
            notes = notes,
            transactionId = transactionId,
            items = items.map { it.copy(deliveryId = id) }
        )
        deliveries.add(0, delivery)
        persist()
        SupabaseSyncService.upsertDelivery(delivery)
        AuditLogStore.log("إنشاء توصيل", delivery.partyName, "توصيل #${delivery.id} لـ${delivery.partyName}")
        return delivery
    }

    fun update(
        id: String,
        date: String,
        partyId: String,
        partyName: String,
        partyPhone: String,
        address: String,
        driverName: String,
        deliveryCost: BigDecimal,
        status: String,
        notes: String,
        transactionId: String? = null,
        items: List<DeliveryLineItem> = emptyList()
    ) {
        val idx = deliveries.indexOfFirst { it.id == id }
        if (idx >= 0) {
            deliveries[idx] = deliveries[idx].copy(
                date = date,
                partyId = partyId,
                partyName = partyName,
                partyPhone = partyPhone,
                address = address,
                driverName = driverName,
                deliveryCost = deliveryCost,
                status = status,
                notes = notes,
                transactionId = transactionId,
                items = items.map { it.copy(deliveryId = id) },
                updatedAt = System.currentTimeMillis()
            )
            persist()
            SupabaseSyncService.upsertDelivery(deliveries[idx])
            AuditLogStore.log("تعديل توصيل", partyName, "توصيل #$id — الحالة: $status")
        }
    }

    fun remove(id: String) {
        val role = CurrentUser.user?.role?.let { Role.fromString(it) } ?: return
        if (!PermissionPolicy.canDeleteDelivery(role)) return
        val delivery = deliveries.find { it.id == id } ?: return
        val removed = deliveries.removeAll { it.id == id }
        if (removed) {
            persist()
            SupabaseSyncService.deleteDelivery(id)
            AuditLogStore.log("حذف توصيل", delivery.partyName, "توصيل #$id")
        }
    }

    fun pendingCount(): Int = deliveries.count { it.status == "معلق" }

    fun overdueCount(): Int = deliveries.count { it.isOverdue }

    fun pendingToday(): List<DeliveryItem> {
        val today = todayStr()
        return deliveries.filter { it.status == "معلق" && it.date == today }
    }

    fun pendingTomorrow(): List<DeliveryItem> {
        val cal = java.util.Calendar.getInstance()
        cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
        val tomorrow = SimpleDateFormat("dd/MM/yyyy", Locale.US).format(cal.time)
        return deliveries.filter { it.status == "معلق" && it.date == tomorrow }
    }

    fun overdueDeliveries(): List<DeliveryItem> = deliveries.filter { it.isOverdue }
}
```

- [ ] **Step 2: Build to verify compilation**

Run: `.\gradlew.bat compileDebugKotlin 2>&1`

Expected: BUILD SUCCESSFUL (will fail because `PermissionPolicy.canManageDeliveries` and `SupabaseSyncService.upsertDelivery` don't exist yet — that's OK, we add them in the next tasks)

- [ ] **Step 3: Commit data model**

```bash
git add app/src/main/java/com/cigshop/accounting/core/data/DeliveryStore.kt
git commit -m "feat(delivery): add DeliveryItem model and DeliveryStore

Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

### Task 2: Permissions

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/core/security/PermissionPolicy.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/core/auth/CurrentUser.kt`
- Create: `app/src/test/java/com/cigshop/accounting/deliveries/DeliveryPermissionTest.kt`

- [ ] **Step 1: Add delivery permissions to PermissionPolicy.kt**

In `PermissionPolicy.kt`, add two new permission constants after `PERM_VIEW_PROFITS`:

```kotlin
    const val PERM_MANAGE_DELIVERIES = "manageDeliveries"
    const val PERM_DELETE_DELIVERY = "deleteDelivery"
```

Add to `allPermissions` list:

```kotlin
        PERM_MANAGE_DELIVERIES to "إدارة التوصيلات",
        PERM_DELETE_DELIVERY to "حذف توصيلات",
```

Add to `defaultFor()` function, before the `else -> false`:

```kotlin
            PERM_MANAGE_DELIVERIES -> role != Role.VIEWER && role != Role.ACCOUNTANT
            PERM_DELETE_DELIVERY -> false
```

Add two new functions at the bottom of the object:

```kotlin
    fun canManageDeliveries(actor: Role): Boolean = check(actor, PERM_MANAGE_DELIVERIES, actor != Role.VIEWER && actor != Role.ACCOUNTANT)
    fun canDeleteDelivery(actor: Role): Boolean = check(actor, PERM_DELETE_DELIVERY, actor == Role.SUPER_ADMIN || actor == Role.MANAGER)
```

- [ ] **Step 2: Add convenience properties to CurrentUser.kt**

Find the existing convenience properties in `CurrentUser.kt` (like `val canAddSale`) and add:

```kotlin
    val canManageDeliveries: Boolean get() = resolvedRole?.let { PermissionPolicy.canManageDeliveries(it) } ?: false
    val canDeleteDelivery: Boolean get() = resolvedRole?.let { PermissionPolicy.canDeleteDelivery(it) } ?: false
```

Note: Check how `resolvedRole` is accessed in the existing properties and match that pattern exactly. If it uses `PermissionPolicy.canAddSale(resolvedRole)` directly, follow that.

- [ ] **Step 3: Write unit tests**

Create `app/src/test/java/com/cigshop/accounting/deliveries/DeliveryPermissionTest.kt`:

```kotlin
package com.cigshop.accounting.deliveries

import com.cigshop.accounting.core.model.Role
import com.cigshop.accounting.core.security.PermissionPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeliveryPermissionTest {
    @Test
    fun `super admin can manage deliveries`() {
        assertTrue(PermissionPolicy.canManageDeliveries(Role.SUPER_ADMIN))
    }

    @Test
    fun `manager can manage deliveries`() {
        assertTrue(PermissionPolicy.canManageDeliveries(Role.MANAGER))
    }

    @Test
    fun `seller can manage deliveries`() {
        assertTrue(PermissionPolicy.canManageDeliveries(Role.SELLER))
    }

    @Test
    fun `accountant cannot manage deliveries`() {
        assertFalse(PermissionPolicy.canManageDeliveries(Role.ACCOUNTANT))
    }

    @Test
    fun `viewer cannot manage deliveries`() {
        assertFalse(PermissionPolicy.canManageDeliveries(Role.VIEWER))
    }

    @Test
    fun `super admin can delete delivery`() {
        assertTrue(PermissionPolicy.canDeleteDelivery(Role.SUPER_ADMIN))
    }

    @Test
    fun `manager can delete delivery`() {
        assertTrue(PermissionPolicy.canDeleteDelivery(Role.MANAGER))
    }

    @Test
    fun `seller cannot delete delivery`() {
        assertFalse(PermissionPolicy.canDeleteDelivery(Role.SELLER))
    }

    @Test
    fun `viewer cannot delete delivery`() {
        assertFalse(PermissionPolicy.canDeleteDelivery(Role.VIEWER))
    }
}
```

- [ ] **Step 4: Run tests**

Run: `.\gradlew.bat testDebugUnitTest --tests "com.cigshop.accounting.deliveries.DeliveryPermissionTest" -q 2>&1`

Expected: All 9 tests PASS

- [ ] **Step 5: Commit permissions**

```bash
git add app/src/main/java/com/cigshop/accounting/core/security/PermissionPolicy.kt \
       app/src/main/java/com/cigshop/accounting/core/auth/CurrentUser.kt \
       app/src/test/java/com/cigshop/accounting/deliveries/DeliveryPermissionTest.kt
git commit -m "feat(delivery): add delivery permissions to PermissionPolicy

Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

### Task 3: Supabase Sync

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/core/sync/SupabaseSyncService.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/core/sync/CloudSyncManager.kt`
- Create: `docs/supabase_migration_2026_04_14.sql`

- [ ] **Step 1: Create Supabase migration file**

Create `docs/supabase_migration_2026_04_14.sql`:

```sql
-- ╔══════════════════════════════════════════════════════════════╗
-- ║  Delivery Tracking Tables                                    ║
-- ║  Run in Supabase SQL Editor                                  ║
-- ║  Date: 2026-04-14                                            ║
-- ╚══════════════════════════════════════════════════════════════╝

CREATE TABLE IF NOT EXISTS deliveries (
    id TEXT PRIMARY KEY,
    date TEXT NOT NULL DEFAULT '',
    party_id TEXT NOT NULL DEFAULT '',
    party_name TEXT NOT NULL DEFAULT '',
    party_phone TEXT NOT NULL DEFAULT '',
    address TEXT NOT NULL DEFAULT '',
    driver_name TEXT NOT NULL DEFAULT '',
    delivery_cost NUMERIC NOT NULL DEFAULT 0,
    status TEXT NOT NULL DEFAULT 'معلق',
    notes TEXT NOT NULL DEFAULT '',
    transaction_id TEXT DEFAULT NULL,
    updated_at BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS delivery_items (
    id TEXT PRIMARY KEY,
    delivery_id TEXT NOT NULL DEFAULT '',
    product_id TEXT NOT NULL DEFAULT '',
    product_name TEXT NOT NULL DEFAULT '',
    quantity INT NOT NULL DEFAULT 0,
    unit TEXT NOT NULL DEFAULT 'قطعة'
);

-- Enable RLS
ALTER TABLE deliveries ENABLE ROW LEVEL SECURITY;
ALTER TABLE delivery_items ENABLE ROW LEVEL SECURITY;

-- Allow all operations for authenticated users (matches existing table policies)
CREATE POLICY "Allow all for authenticated" ON deliveries FOR ALL USING (true) WITH CHECK (true);
CREATE POLICY "Allow all for authenticated" ON delivery_items FOR ALL USING (true) WITH CHECK (true);
```

- [ ] **Step 2: Add sync functions to SupabaseSyncService.kt**

Add after the `// ── Audit Log ──` section (around line 260) in `SupabaseSyncService.kt`:

```kotlin
    // ── Deliveries ───────────────────────────────────────────────
    private fun deliveryToJson(d: DeliveryItem): String {
        val obj = JsonObject()
        obj.addProperty("id", d.id)
        obj.addProperty("date", d.date)
        obj.addProperty("party_id", d.partyId)
        obj.addProperty("party_name", d.partyName)
        obj.addProperty("party_phone", d.partyPhone)
        obj.addProperty("address", d.address)
        obj.addProperty("driver_name", d.driverName)
        obj.addProperty("delivery_cost", d.deliveryCost.toPlainString())
        obj.addProperty("status", d.status)
        obj.addProperty("notes", d.notes)
        if (d.transactionId != null) obj.addProperty("transaction_id", d.transactionId)
        else obj.add("transaction_id", com.google.gson.JsonNull.INSTANCE)
        obj.addProperty("updated_at", d.updatedAt)
        return obj.toString()
    }

    private fun deliveryLineItemToJson(deliveryId: String, item: DeliveryLineItem): String {
        val obj = JsonObject()
        obj.addProperty("id", item.id)
        obj.addProperty("delivery_id", deliveryId)
        obj.addProperty("product_id", item.productId)
        obj.addProperty("product_name", item.productName)
        obj.addProperty("quantity", item.quantity)
        obj.addProperty("unit", item.unit)
        return obj.toString()
    }

    fun upsertDelivery(d: DeliveryItem) = scope.launch {
        val ok = SupabaseClient.upsertRow("deliveries", deliveryToJson(d))
        if (!ok) android.util.Log.e("SyncService", "upsertDelivery FAILED for id=${d.id}")
        d.safeItems.forEach { item ->
            SupabaseClient.upsertRow("delivery_items", deliveryLineItemToJson(d.id, item))
        }
    }

    fun deleteDelivery(id: String) = scope.launch {
        SupabaseClient.deleteByColumn("delivery_items", "delivery_id", id)
        SupabaseClient.deleteRow("deliveries", id)
    }

    suspend fun pushAllDeliveries(deliveries: List<DeliveryItem>) {
        for (d in deliveries) {
            try {
                SupabaseClient.upsertRow("deliveries", deliveryToJson(d))
                d.safeItems.forEach { item ->
                    SupabaseClient.upsertRow("delivery_items", deliveryLineItemToJson(d.id, item))
                }
            } catch (e: Exception) {
                android.util.Log.e("SyncService", "pushAllDeliveries exception for id=${d.id}", e)
            }
        }
    }

    fun fetchAllDeliveries(): List<DeliveryItem>? {
        return try {
            val json = SupabaseClient.fetchRows("deliveries")
            if (json == null) {
                android.util.Log.e("SyncService", "fetchAllDeliveries: fetchRows returned null")
                return null
            }
            if (json.isEmpty()) return emptyList()

            val rawList: List<Map<String, Any?>> = snakeGson.fromJson(
                json, object : com.google.gson.reflect.TypeToken<List<Map<String, Any?>>>() {}.type
            ) ?: emptyList()

            val deliveryList = rawList.mapNotNull { raw ->
                try {
                    DeliveryItem(
                        id = raw["id"]?.toString() ?: return@mapNotNull null,
                        date = raw["date"]?.toString() ?: "",
                        partyId = raw["party_id"]?.toString() ?: "",
                        partyName = raw["party_name"]?.toString() ?: "",
                        partyPhone = raw["party_phone"]?.toString() ?: "",
                        address = raw["address"]?.toString() ?: "",
                        driverName = raw["driver_name"]?.toString() ?: "",
                        deliveryCost = safeBD(raw["delivery_cost"]),
                        status = raw["status"]?.toString() ?: "معلق",
                        notes = raw["notes"]?.toString() ?: "",
                        transactionId = raw["transaction_id"]?.toString(),
                        updatedAt = (raw["updated_at"] as? Number)?.toLong() ?: 0L
                    )
                } catch (e: Exception) {
                    android.util.Log.e("SyncService", "fetchAllDeliveries: skip bad row id=${raw["id"]}", e)
                    null
                }
            }

            // Fetch delivery line items and attach
            val liJson = SupabaseClient.fetchRows("delivery_items")
            if (liJson != null && liJson.isNotEmpty()) {
                val rawLiList: List<Map<String, Any?>> = snakeGson.fromJson(
                    liJson, object : com.google.gson.reflect.TypeToken<List<Map<String, Any?>>>() {}.type
                ) ?: emptyList()
                val itemsByDelivery = mutableMapOf<String, MutableList<DeliveryLineItem>>()
                for (raw in rawLiList) {
                    val deliveryId = raw["delivery_id"]?.toString() ?: continue
                    val item = DeliveryLineItem(
                        id = raw["id"]?.toString() ?: continue,
                        deliveryId = deliveryId,
                        productId = raw["product_id"]?.toString() ?: "",
                        productName = raw["product_name"]?.toString() ?: "",
                        quantity = (raw["quantity"] as? Number)?.toInt() ?: 0,
                        unit = raw["unit"]?.toString() ?: "قطعة"
                    )
                    itemsByDelivery.getOrPut(deliveryId) { mutableListOf() }.add(item)
                }
                return deliveryList.map { d ->
                    val items = itemsByDelivery[d.id]
                    if (items != null) d.copy(items = items) else d
                }
            }
            deliveryList
        } catch (e: Exception) {
            android.util.Log.e("SyncService", "fetchAllDeliveries FAILED", e)
            null
        }
    }
```

- [ ] **Step 3: Add delivery sync to CloudSyncManager.kt**

In `push()` function, add after the audit log push block (after `result` on line ~83):

Find:
```kotlin
        // Also push settings
        com.cigshop.accounting.feature.settings.SettingsStore.syncToCloud()
        result
```

Replace with:
```kotlin
        // Push deliveries
        try {
            retryOperation { SupabaseSyncService.pushAllDeliveries(DeliveryStore.deliveries.toList()) }
            Log.d("CloudSync", "push: pushed ${DeliveryStore.deliveries.size} deliveries individually")
        } catch (e: Exception) { Log.e("CloudSync", "push: pushAllDeliveries failed", e) }

        // Also push settings
        com.cigshop.accounting.feature.settings.SettingsStore.syncToCloud()
        result
```

In `pullFromTables()`, add after the audit log pull block (before the final `anySuccess`):

```kotlin
        // Pull deliveries
        try {
            retryOperation {
                val remoteDeliveries = SupabaseSyncService.fetchAllDeliveries()
                if (remoteDeliveries != null && remoteDeliveries.isNotEmpty()) {
                    withContext(Dispatchers.Main) { DeliveryStore.mergeRemote(remoteDeliveries) }
                    anySuccess = true
                    Log.d("CloudSync", "pullFromTables: merged ${remoteDeliveries.size} deliveries")
                }
            }
        } catch (e: Exception) { Log.e("CloudSync", "pullFromTables: deliveries failed", e) }
```

Note: Make sure the import `import com.cigshop.accounting.core.data.DeliveryStore` is present (the wildcard import `import com.cigshop.accounting.core.data.*` already covers it).

- [ ] **Step 4: Build to verify compilation**

Run: `.\gradlew.bat compileDebugKotlin 2>&1`

Expected: BUILD SUCCESSFUL

- [ ] **Step 5: Commit sync integration**

```bash
git add docs/supabase_migration_2026_04_14.sql \
       app/src/main/java/com/cigshop/accounting/core/sync/SupabaseSyncService.kt \
       app/src/main/java/com/cigshop/accounting/core/sync/CloudSyncManager.kt
git commit -m "feat(delivery): add Supabase sync for deliveries

Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

### Task 4: Navigation & MainActivity Integration

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/ui/navigation/Screen.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/ui/navigation/AppNavigation.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/MainActivity.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/core/notifications/NotificationHelper.kt`

- [ ] **Step 1: Add Screen.Deliveries to Screen.kt**

In `Screen.kt`, add after `data object Login`:

```kotlin
    data object Deliveries : Screen("deliveries", "التوصيلات")
```

- [ ] **Step 2: Add deliveries composable route to AppNavigation.kt**

In `AppNavigation.kt`, add the composable route after `composable(Screen.Reports.route) { ReportsScreen() }` (around line 494):

```kotlin
            composable(Screen.Deliveries.route) {
                com.cigshop.accounting.feature.deliveries.DeliveriesScreen(
                    onNavigate = { route ->
                        navController.navigate(route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = false
                        }
                    },
                    onBack = { navController.popBackStack() }
                )
            }
```

- [ ] **Step 3: Add DeliveryStore.loadFromDisk() and DeliveryAlertWorker to MainActivity.kt**

In `MainActivity.kt`, add after `AuditLogStore.loadFromDisk()` (line 78):

```kotlin
        DeliveryStore.loadFromDisk()
```

Add the import at the top:
```kotlin
import com.cigshop.accounting.core.data.DeliveryStore
```

After the existing `WorkManager` blocks (after the periodic_sync enqueue around line 121), add:

```kotlin
        // Schedule daily delivery alert checks
        val deliveryAlertWork = PeriodicWorkRequestBuilder<com.cigshop.accounting.core.notifications.DeliveryAlertWorker>(
            1, TimeUnit.DAYS
        ).build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "delivery_alerts",
            ExistingPeriodicWorkPolicy.KEEP,
            deliveryAlertWork
        )
```

- [ ] **Step 4: Add delivery notification channel to NotificationHelper.kt**

In `NotificationHelper.kt`, add a second channel constant after `CHANNEL_ID`:

```kotlin
    const val DELIVERY_CHANNEL_ID = "delivery_alerts"
    private const val DELIVERY_CHANNEL_NAME = "تنبيهات التوصيل"
```

In the `createChannel()` function, add after the existing channel creation:

```kotlin
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val deliveryChannel = NotificationChannel(
                DELIVERY_CHANNEL_ID, DELIVERY_CHANNEL_NAME, NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "تنبيهات مواعيد التوصيل القادمة والمتأخرة" }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(deliveryChannel)
        }
```

Also add an overload for showing delivery notifications on the delivery channel:

```kotlin
    fun showDeliveryNotification(context: Context, id: Int, title: String, body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return
        }
        createChannel(context)
        val notification = NotificationCompat.Builder(context, DELIVERY_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(launchAppIntent(context))
            .setAutoCancel(true)
            .build()
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(id, notification)
    }
```

- [ ] **Step 5: Build to verify**

Run: `.\gradlew.bat compileDebugKotlin 2>&1`

Expected: May fail because `DeliveriesScreen` doesn't exist yet. That's OK — we create it next.

- [ ] **Step 6: Commit navigation and bootstrap**

```bash
git add app/src/main/java/com/cigshop/accounting/ui/navigation/Screen.kt \
       app/src/main/java/com/cigshop/accounting/ui/navigation/AppNavigation.kt \
       app/src/main/java/com/cigshop/accounting/MainActivity.kt \
       app/src/main/java/com/cigshop/accounting/core/notifications/NotificationHelper.kt
git commit -m "feat(delivery): add navigation, bootstrap, and notification channel

Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

### Task 5: Delivery Alert Worker

**Files:**
- Create: `app/src/main/java/com/cigshop/accounting/core/notifications/DeliveryAlertWorker.kt`

- [ ] **Step 1: Create DeliveryAlertWorker.kt**

Create `app/src/main/java/com/cigshop/accounting/core/notifications/DeliveryAlertWorker.kt`:

```kotlin
package com.cigshop.accounting.core.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.cigshop.accounting.core.data.DeliveryStore

class DeliveryAlertWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        ensureStoresLoaded()

        var notifId = 2000

        // Upcoming: deliveries scheduled for tomorrow
        val tomorrow = DeliveryStore.pendingTomorrow()
        if (tomorrow.isNotEmpty()) {
            NotificationHelper.showDeliveryNotification(
                applicationContext, notifId++,
                "🚚 توصيلات غداً",
                "لديك ${tomorrow.size} توصيل(ات) مقررة غداً"
            )
        }

        // Overdue: pending deliveries past their date
        val overdue = DeliveryStore.overdueDeliveries()
        if (overdue.isNotEmpty()) {
            NotificationHelper.showDeliveryNotification(
                applicationContext, notifId++,
                "⚠️ توصيلات متأخرة!",
                "لديك ${overdue.size} توصيل(ات) متأخرة — يرجى المتابعة"
            )
        }

        return Result.success()
    }

    private fun ensureStoresLoaded() {
        if (DeliveryStore.deliveries.isEmpty()) {
            DeliveryStore.loadFromDisk()
        }
    }
}
```

- [ ] **Step 2: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/core/notifications/DeliveryAlertWorker.kt
git commit -m "feat(delivery): add DeliveryAlertWorker for daily notifications

Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

### Task 6: Deliveries Screen (List + Calendar)

**Files:**
- Create: `app/src/main/java/com/cigshop/accounting/feature/deliveries/DeliveriesScreen.kt`

- [ ] **Step 1: Create DeliveriesScreen.kt**

Create `app/src/main/java/com/cigshop/accounting/feature/deliveries/DeliveriesScreen.kt`:

```kotlin
package com.cigshop.accounting.feature.deliveries

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cigshop.accounting.core.auth.CurrentUser
import com.cigshop.accounting.core.data.DeliveryItem
import com.cigshop.accounting.core.data.DeliveryStore
import com.cigshop.accounting.ui.components.GradientHeader
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeliveriesScreen(
    onNavigate: (String) -> Unit = {},
    onBack: () -> Unit = {}
) {
    var showForm by remember { mutableStateOf(false) }
    var editingId by remember { mutableStateOf<String?>(null) }
    var statusFilter by remember { mutableStateOf("الكل") }
    var showCalendar by remember { mutableStateOf(false) }
    var selectedCalendarDate by remember { mutableStateOf<String?>(null) }

    val allDeliveries = DeliveryStore.deliveries
    val filtered = remember(allDeliveries.size, statusFilter, allDeliveries.toList()) {
        allDeliveries.filter { d ->
            when (statusFilter) {
                "معلق" -> d.status == "معلق"
                "تم" -> d.status == "تم"
                "ملغي" -> d.status == "ملغي"
                else -> true
            }
        }.sortedBy { it.date }
    }

    if (showForm) {
        DeliveryFormScreen(
            editingId = editingId,
            onDismiss = { showForm = false; editingId = null },
            onSaved = { showForm = false; editingId = null }
        )
        return
    }

    Scaffold(
        floatingActionButton = {
            if (CurrentUser.canManageDeliveries) {
                FloatingActionButton(
                    onClick = { editingId = null; showForm = true },
                    containerColor = MaterialTheme.colorScheme.primary
                ) {
                    Icon(Icons.Default.Add, contentDescription = "إضافة توصيل")
                }
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            // Header
            GradientHeader(title = "🚚  التوصيلات")

            // Top bar with back + toggle
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                }
                Row {
                    IconButton(onClick = { showCalendar = false }) {
                        Icon(
                            Icons.Default.FormatListBulleted,
                            contentDescription = "عرض القائمة",
                            tint = if (!showCalendar) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { showCalendar = true }) {
                        Icon(
                            Icons.Default.CalendarMonth,
                            contentDescription = "عرض التقويم",
                            tint = if (showCalendar) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Status filter chips
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("الكل", "معلق", "تم", "ملغي").forEach { label ->
                    FilterChip(
                        selected = statusFilter == label,
                        onClick = { statusFilter = label },
                        label = {
                            val count = when (label) {
                                "معلق" -> allDeliveries.count { it.status == "معلق" }
                                "تم" -> allDeliveries.count { it.status == "تم" }
                                "ملغي" -> allDeliveries.count { it.status == "ملغي" }
                                else -> allDeliveries.size
                            }
                            Text("$label ($count)")
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (showCalendar) {
                CalendarView(
                    deliveries = filtered,
                    selectedDate = selectedCalendarDate,
                    onDateSelected = { selectedCalendarDate = it },
                    onDeliveryClick = { editingId = it.id; showForm = true }
                )
            } else {
                // List view
                if (filtered.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("لا توجد توصيلات", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filtered, key = { it.id }) { delivery ->
                            DeliveryCard(
                                delivery = delivery,
                                onClick = { editingId = delivery.id; showForm = true }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeliveryCard(delivery: DeliveryItem, onClick: () -> Unit) {
    val statusColor = when (delivery.status) {
        "تم" -> Color(0xFF2E7D32)
        "ملغي" -> Color.Gray
        else -> if (delivery.isOverdue) Color(0xFFC62828) else Color(0xFFE65100)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(2.dp, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Status indicator
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(statusColor)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        delivery.partyName,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        delivery.date,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (delivery.address.isNotBlank()) {
                    Text(
                        delivery.address,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        delivery.status + if (delivery.isOverdue) " — متأخر" else "",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = statusColor
                    )
                    if (delivery.driverName.isNotBlank()) {
                        Text(
                            "🚗 ${delivery.driverName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarView(
    deliveries: List<DeliveryItem>,
    selectedDate: String?,
    onDateSelected: (String) -> Unit,
    onDeliveryClick: (DeliveryItem) -> Unit
) {
    val sdf = remember { SimpleDateFormat("dd/MM/yyyy", Locale.US) }
    var displayMonth by remember { mutableIntStateOf(Calendar.getInstance().get(Calendar.MONTH)) }
    var displayYear by remember { mutableIntStateOf(Calendar.getInstance().get(Calendar.YEAR)) }

    val cal = remember(displayMonth, displayYear) {
        Calendar.getInstance().apply {
            set(Calendar.YEAR, displayYear)
            set(Calendar.MONTH, displayMonth)
            set(Calendar.DAY_OF_MONTH, 1)
        }
    }
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val firstDayOfWeek = (cal.get(Calendar.DAY_OF_WEEK) - Calendar.SATURDAY + 7) % 7

    val deliveryDates = remember(deliveries.size, displayMonth, displayYear) {
        deliveries.groupBy { it.date }
    }

    val monthNames = listOf("يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر")

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        // Month navigation
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                if (displayMonth == 0) { displayMonth = 11; displayYear-- } else displayMonth--
            }) { Text("◀", fontSize = 18.sp) }
            Text(
                "${monthNames[displayMonth]} $displayYear",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
            IconButton(onClick = {
                if (displayMonth == 11) { displayMonth = 0; displayYear++ } else displayMonth++
            }) { Text("▶", fontSize = 18.sp) }
        }

        // Day-of-week header
        Row(modifier = Modifier.fillMaxWidth()) {
            listOf("سبت", "أحد", "اثن", "ثلا", "أرب", "خمي", "جمع").forEach { day ->
                Text(
                    day,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }

        // Calendar grid
        var dayCounter = 1
        for (week in 0..5) {
            if (dayCounter > daysInMonth) break
            Row(modifier = Modifier.fillMaxWidth()) {
                for (dow in 0..6) {
                    if (week == 0 && dow < firstDayOfWeek || dayCounter > daysInMonth) {
                        Spacer(modifier = Modifier.weight(1f).aspectRatio(1f))
                    } else {
                        val day = dayCounter
                        val dateStr = sdf.format(Calendar.getInstance().apply {
                            set(displayYear, displayMonth, day)
                        }.time)
                        val dayDeliveries = deliveryDates[dateStr]
                        val isSelected = selectedDate == dateStr
                        val hasDeliveries = dayDeliveries != null && dayDeliveries.isNotEmpty()
                        val hasOverdue = dayDeliveries?.any { it.isOverdue } == true
                        val hasPending = dayDeliveries?.any { it.status == "معلق" && !it.isOverdue } == true
                        val hasDone = dayDeliveries?.any { it.status == "تم" } == true

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .padding(2.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .then(if (isSelected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp)) else Modifier)
                                .clickable { onDateSelected(dateStr) },
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("$day", style = MaterialTheme.typography.bodySmall)
                                if (hasDeliveries) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        if (hasOverdue) Box(Modifier.size(6.dp).clip(CircleShape).background(Color(0xFFC62828)))
                                        if (hasPending) Box(Modifier.size(6.dp).clip(CircleShape).background(Color(0xFFE65100)))
                                        if (hasDone) Box(Modifier.size(6.dp).clip(CircleShape).background(Color(0xFF2E7D32)))
                                    }
                                }
                            }
                        }
                        dayCounter++
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Show deliveries for selected date
        if (selectedDate != null) {
            val dayDeliveries = deliveryDates[selectedDate] ?: emptyList()
            if (dayDeliveries.isEmpty()) {
                Text("لا توصيلات في هذا اليوم", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(dayDeliveries, key = { it.id }) { delivery ->
                        DeliveryCard(delivery = delivery, onClick = { onDeliveryClick(delivery) })
                    }
                }
            }
        }
    }
}
```

- [ ] **Step 2: Build to verify**

Run: `.\gradlew.bat compileDebugKotlin 2>&1`

Expected: May fail because `DeliveryFormScreen` doesn't exist yet. We create it next.

- [ ] **Step 3: Commit list screen**

```bash
git add app/src/main/java/com/cigshop/accounting/feature/deliveries/DeliveriesScreen.kt
git commit -m "feat(delivery): add DeliveriesScreen with list and calendar views

Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

### Task 7: Delivery Form Screen

**Files:**
- Create: `app/src/main/java/com/cigshop/accounting/feature/deliveries/DeliveryFormScreen.kt`

- [ ] **Step 1: Create DeliveryFormScreen.kt**

Create `app/src/main/java/com/cigshop/accounting/feature/deliveries/DeliveryFormScreen.kt`:

```kotlin
package com.cigshop.accounting.feature.deliveries

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.cigshop.accounting.core.auth.CurrentUser
import com.cigshop.accounting.core.data.*
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeliveryFormScreen(
    editingId: String? = null,
    onDismiss: () -> Unit = {},
    onSaved: () -> Unit = {}
) {
    val isEditing = editingId != null
    val existing = if (isEditing) DeliveryStore.deliveries.find { it.id == editingId } else null

    var date by remember { mutableStateOf(existing?.date ?: SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date())) }
    var selectedPartyName by remember { mutableStateOf(existing?.partyName ?: "") }
    var selectedPartyId by remember { mutableStateOf(existing?.partyId ?: "") }
    var partyPhone by remember { mutableStateOf(existing?.partyPhone ?: "") }
    var address by remember { mutableStateOf(existing?.address ?: "") }
    var driverName by remember { mutableStateOf(existing?.driverName ?: "") }
    var deliveryCost by remember { mutableStateOf(existing?.deliveryCost?.toPlainString() ?: "0") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var status by remember { mutableStateOf(existing?.status ?: "معلق") }
    var selectedTxId by remember { mutableStateOf(existing?.transactionId) }

    // Product items management
    var itemLines by remember { mutableStateOf(existing?.safeItems ?: emptyList()) }
    var showProductPicker by remember { mutableStateOf(false) }
    var showPartyPicker by remember { mutableStateOf(false) }
    var showTxPicker by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val customers = PartyStore.customers

    // Date picker
    if (showDatePicker) {
        val datePickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let {
                        date = SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date(it))
                    }
                    showDatePicker = false
                }) { Text("تأكيد") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("إلغاء") } }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isEditing) "تعديل التوصيل" else "توصيل جديد") },
                navigationIcon = {
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "إغلاق") }
                },
                actions = {
                    if (isEditing && CurrentUser.canDeleteDelivery) {
                        IconButton(onClick = {
                            DeliveryStore.remove(editingId!!)
                            onSaved()
                        }) { Icon(Icons.Default.Delete, "حذف", tint = Color(0xFFC62828)) }
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Customer selection
            item {
                Text("الزبون", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                OutlinedCard(
                    modifier = Modifier.fillMaxWidth().clickable { showPartyPicker = true },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        if (selectedPartyName.isNotBlank()) selectedPartyName else "اختر زبون...",
                        modifier = Modifier.padding(16.dp),
                        color = if (selectedPartyName.isNotBlank()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Party picker dialog
            if (showPartyPicker) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Text("اختر زبون:", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(8.dp))
                            customers.forEach { party ->
                                TextButton(
                                    onClick = {
                                        selectedPartyId = party.id
                                        selectedPartyName = party.name
                                        partyPhone = party.phone
                                        address = party.address
                                        showPartyPicker = false
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text(party.name, modifier = Modifier.fillMaxWidth()) }
                            }
                        }
                    }
                }
            }

            // Phone & Address
            item {
                OutlinedTextField(
                    value = partyPhone, onValueChange = { partyPhone = it },
                    label = { Text("رقم الهاتف") },
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    shape = RoundedCornerShape(12.dp)
                )
            }
            item {
                OutlinedTextField(
                    value = address, onValueChange = { address = it },
                    label = { Text("عنوان التوصيل") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
            }

            // Date
            item {
                OutlinedCard(
                    modifier = Modifier.fillMaxWidth().clickable { showDatePicker = true },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("📅 تاريخ التسليم: $date", modifier = Modifier.padding(16.dp))
                }
            }

            // Link to transaction (optional)
            item {
                Text("ربط بمعاملة (اختياري)", style = MaterialTheme.typography.labelLarge)
                OutlinedCard(
                    modifier = Modifier.fillMaxWidth().clickable { showTxPicker = !showTxPicker },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        if (selectedTxId != null) "معاملة #$selectedTxId" else "اختر معاملة...",
                        modifier = Modifier.padding(16.dp),
                        color = if (selectedTxId != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (showTxPicker) {
                val partyTxs = TransactionStore.transactions.filter { it.party == selectedPartyName && it.type == "بيع" }
                items(partyTxs.take(10)) { tx ->
                    TextButton(
                        onClick = {
                            selectedTxId = tx.id
                            itemLines = tx.safeLineItems.mapIndexed { i, li ->
                                DeliveryLineItem(
                                    id = "${editingId ?: "new"}_li_$i",
                                    deliveryId = editingId ?: "",
                                    productId = li.productId,
                                    productName = li.productName,
                                    quantity = li.quantity,
                                    unit = "قطعة"
                                )
                            }
                            showTxPicker = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("#${tx.id} — ${tx.date} — ${tx.total}", modifier = Modifier.fillMaxWidth())
                    }
                }
            }

            // Products
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("المنتجات (${itemLines.size})", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                    TextButton(onClick = { showProductPicker = !showProductPicker }) {
                        Text("+ إضافة منتج")
                    }
                }
            }

            if (showProductPicker) {
                items(InventoryStore.products.take(20)) { product ->
                    TextButton(
                        onClick = {
                            val newItem = DeliveryLineItem(
                                id = UUID.randomUUID().toString(),
                                deliveryId = editingId ?: "",
                                productId = product.id,
                                productName = product.name,
                                quantity = 1,
                                unit = product.stockUnit
                            )
                            itemLines = itemLines + newItem
                            showProductPicker = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("${product.name} (${product.stock} ${product.stockUnit})", modifier = Modifier.fillMaxWidth()) }
                }
            }

            items(itemLines) { item ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${item.productName} × ${item.quantity} ${item.unit}", modifier = Modifier.weight(1f))
                        IconButton(onClick = {
                            itemLines = itemLines.filter { it.id != item.id }
                        }) { Text("✕", color = Color(0xFFC62828)) }
                    }
                }
            }

            // Driver & Cost
            item {
                OutlinedTextField(
                    value = driverName, onValueChange = { driverName = it },
                    label = { Text("اسم السائق") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
            }
            item {
                OutlinedTextField(
                    value = deliveryCost, onValueChange = { deliveryCost = it },
                    label = { Text("تكلفة التوصيل") },
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp)
                )
            }

            // Notes
            item {
                OutlinedTextField(
                    value = notes, onValueChange = { notes = it },
                    label = { Text("ملاحظات") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    shape = RoundedCornerShape(12.dp)
                )
            }

            // Status (edit mode only)
            if (isEditing) {
                item {
                    Text("الحالة", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("معلق", "تم", "ملغي").forEach { s ->
                            FilterChip(
                                selected = status == s,
                                onClick = { status = s },
                                label = { Text(s) }
                            )
                        }
                    }
                }
            }

            // Error message
            if (errorMsg != null) {
                item {
                    Text(errorMsg!!, color = Color(0xFFC62828), style = MaterialTheme.typography.bodySmall)
                }
            }

            // Save button
            item {
                Button(
                    onClick = {
                        errorMsg = null
                        val cost = try { BigDecimal(deliveryCost) } catch (_: Exception) { BigDecimal.ZERO }
                        if (selectedPartyName.isBlank()) { errorMsg = "يرجى اختيار زبون"; return@Button }
                        if (date.isBlank()) { errorMsg = "يرجى تحديد تاريخ التسليم"; return@Button }

                        if (isEditing) {
                            DeliveryStore.update(
                                id = editingId!!,
                                date = date,
                                partyId = selectedPartyId,
                                partyName = selectedPartyName,
                                partyPhone = partyPhone,
                                address = address,
                                driverName = driverName,
                                deliveryCost = cost,
                                status = status,
                                notes = notes,
                                transactionId = selectedTxId,
                                items = itemLines
                            )
                        } else {
                            DeliveryStore.add(
                                date = date,
                                partyId = selectedPartyId,
                                partyName = selectedPartyName,
                                partyPhone = partyPhone,
                                address = address,
                                driverName = driverName,
                                deliveryCost = cost,
                                notes = notes,
                                transactionId = selectedTxId,
                                items = itemLines
                            )
                        }
                        onSaved()
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(if (isEditing) "تحديث" else "حفظ التوصيل", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                }
            }

            item { Spacer(modifier = Modifier.height(80.dp)) }
        }
    }
}
```

- [ ] **Step 2: Build to verify full compilation**

Run: `.\gradlew.bat compileDebugKotlin 2>&1`

Expected: BUILD SUCCESSFUL

- [ ] **Step 3: Commit form screen**

```bash
git add app/src/main/java/com/cigshop/accounting/feature/deliveries/DeliveryFormScreen.kt
git commit -m "feat(delivery): add DeliveryFormScreen with customer/product/transaction pickers

Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

### Task 8: Dashboard Integration

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/feature/dashboard/DashboardScreen.kt`

- [ ] **Step 1: Add delivery card and quick action to DashboardScreen.kt**

Add import at top of `DashboardScreen.kt`:
```kotlin
import com.cigshop.accounting.core.data.DeliveryStore
```

Inside the `DashboardScreen` composable, after the computed values (around line 75), add:
```kotlin
    val pendingDeliveries = remember(DeliveryStore.deliveries.size) { DeliveryStore.pendingCount() }
    val overdueDeliveries = remember(DeliveryStore.deliveries.size) { DeliveryStore.overdueCount() }
```

In the LazyColumn, add a delivery section after the "Urgent Alerts" section and before the "Weekly Sales Chart" section. Find `// Weekly Sales Chart` (around line 352) and add before it:

```kotlin
            // Delivery Summary Card
            if (pendingDeliveries > 0 || overdueDeliveries > 0) {
                item { SectionHeader("🚚  التوصيلات") }
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .shadow(2.dp, RoundedCornerShape(14.dp))
                            .clickable { onNavigate(Screen.Deliveries.route) },
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("توصيلات معلقة: $pendingDeliveries", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
                                if (overdueDeliveries > 0) {
                                    Text(
                                        "⚠️ متأخرة: $overdueDeliveries",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFFC62828)
                                    )
                                }
                            }
                            Text("عرض الكل ←", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
```

In the "Quick Actions" section (around line 405), add a new row for deliveries. After the existing quick action rows and before `item { Spacer(modifier = Modifier.height(8.dp)) }`:

```kotlin
            if (CurrentUser.canManageDeliveries) {
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        QuickActionButton("🚚 التوصيلات", Color(0xFF00695C), Modifier.weight(1f)) { onNavigate(Screen.Deliveries.route) }
                    }
                }
            }
```

- [ ] **Step 2: Build and run tests**

Run: `.\gradlew.bat assembleDebug 2>&1`

Expected: BUILD SUCCESSFUL

Run: `.\gradlew.bat testDebugUnitTest 2>&1`

Expected: All tests PASS (including new DeliveryPermissionTest)

- [ ] **Step 3: Commit dashboard integration**

```bash
git add app/src/main/java/com/cigshop/accounting/feature/dashboard/DashboardScreen.kt
git commit -m "feat(delivery): add delivery card and quick action to Dashboard

Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

### Task 9: Final Build & Verification

- [ ] **Step 1: Run full build**

Run: `.\gradlew.bat assembleDebug 2>&1`

Expected: BUILD SUCCESSFUL

- [ ] **Step 2: Run all tests**

Run: `.\gradlew.bat testDebugUnitTest 2>&1`

Expected: All tests PASS (54 existing + 9 new = ~63 tests)

- [ ] **Step 3: Verify the APK exists**

Run: `Get-ChildItem app/build/outputs/apk/debug/*.apk | Select-Object Name, Length, LastWriteTime`

Expected: `app-debug.apk` with recent timestamp

- [ ] **Step 4: Review all changes**

Run: `git --no-pager log --oneline -10`

Expected: See all delivery-related commits in order.

- [ ] **Step 5: Final commit if any uncommitted changes remain**

Run: `git --no-pager status --short -- app/src/` to check for any remaining changes.
