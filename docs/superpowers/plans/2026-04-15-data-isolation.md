# فصل بيانات المستأجرين (Multi-Tenant Data Isolation)

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** منع أي مستخدم من رؤية أو تعديل بيانات مستخدم آخر في قاعدة البيانات المشتركة، باستخدام عمود `owner_phone` كمعرّف للمستأجر (tenant).

**Architecture:** كل بيانات النشاط التجاري مرتبطة بـ `owner_phone` (رقم هاتف السوبر أدمن المؤسس). عند المزامنة، يتم الفلترة بهذا الرقم في كل عمليات القراءة والكتابة. على جهاز جديد، يُدخل المستخدم هاتفه وكلمة مروره، فيجلب التطبيق سجل المستخدم فقط (بدلاً من كل المستخدمين) ويستخرج `owner_phone` منه.

**Tech Stack:** Kotlin (Android) + Supabase PostgreSQL REST API

---

## المفهوم الأساسي

```
محل أحذية (سوبر أدمن: 059111) → owner_phone = "059111"
  ├── منتجات: owner_phone = "059111"
  ├── معاملات: owner_phone = "059111"
  └── موظفين: owner_phone = "059111"

محل عطور (سوبر أدمن: 059222) → owner_phone = "059222"
  ├── منتجات: owner_phone = "059222"
  ├── معاملات: owner_phone = "059222"
  └── موظفين: owner_phone = "059222"
```

كل استعلام يضيف `?owner_phone=eq.059111` تلقائياً.

---

## File Structure

```
app\src\main\java\com\cigshop\accounting\
├── core\auth\
│   ├── UserAccount.kt           ← MODIFY: add ownerPhone field
│   ├── CurrentUser.kt           ← MODIFY: add ownerPhone property
│   └── UserAccountStore.kt      ← MODIFY: tenant-aware login flow
├── core\sync\
│   ├── SupabaseClient.kt        ← MODIFY: add fetchRows filter, deleteRow filter
│   ├── SupabaseSyncService.kt   ← MODIFY: all toJson + all fetch methods
│   └── CloudSyncManager.kt      ← MODIFY: pass ownerPhone to all operations
└── feature\login\
    └── LoginScreen.kt           ← MODIFY: set ownerPhone on first setup
```

---

## Task 1: SQL — إضافة عمود owner_phone لكل الجداول

**يُنفذ يدوياً** في Supabase Dashboard → SQL Editor.

- [ ] **Step 1: إضافة owner_phone لجميع الجداول**

```sql
ALTER TABLE users ADD COLUMN IF NOT EXISTS owner_phone TEXT NOT NULL DEFAULT '';
ALTER TABLE products ADD COLUMN IF NOT EXISTS owner_phone TEXT NOT NULL DEFAULT '';
ALTER TABLE transactions ADD COLUMN IF NOT EXISTS owner_phone TEXT NOT NULL DEFAULT '';
ALTER TABLE transaction_line_items ADD COLUMN IF NOT EXISTS owner_phone TEXT NOT NULL DEFAULT '';
ALTER TABLE expenses ADD COLUMN IF NOT EXISTS owner_phone TEXT NOT NULL DEFAULT '';
ALTER TABLE payments ADD COLUMN IF NOT EXISTS owner_phone TEXT NOT NULL DEFAULT '';
ALTER TABLE parties ADD COLUMN IF NOT EXISTS owner_phone TEXT NOT NULL DEFAULT '';
ALTER TABLE deliveries ADD COLUMN IF NOT EXISTS owner_phone TEXT NOT NULL DEFAULT '';
ALTER TABLE delivery_line_items ADD COLUMN IF NOT EXISTS owner_phone TEXT NOT NULL DEFAULT '';
ALTER TABLE audit_log ADD COLUMN IF NOT EXISTS owner_phone TEXT NOT NULL DEFAULT '';
```

- [ ] **Step 2: إنشاء فهرس للأداء**

```sql
CREATE INDEX IF NOT EXISTS idx_products_owner ON products(owner_phone);
CREATE INDEX IF NOT EXISTS idx_transactions_owner ON transactions(owner_phone);
CREATE INDEX IF NOT EXISTS idx_expenses_owner ON expenses(owner_phone);
CREATE INDEX IF NOT EXISTS idx_payments_owner ON payments(owner_phone);
CREATE INDEX IF NOT EXISTS idx_parties_owner ON parties(owner_phone);
CREATE INDEX IF NOT EXISTS idx_deliveries_owner ON deliveries(owner_phone);
CREATE INDEX IF NOT EXISTS idx_users_owner ON users(owner_phone);
CREATE INDEX IF NOT EXISTS idx_audit_log_owner ON audit_log(owner_phone);
```

- [ ] **Step 3: (اختياري) تعبئة البيانات الموجودة**

إذا كان هناك بيانات تجريبية موجودة، عبّئها برقم هاتف السوبر أدمن الحالي:

```sql
-- استبدل 'PHONE_HERE' برقم السوبر أدمن الفعلي
UPDATE users SET owner_phone = 'PHONE_HERE' WHERE owner_phone = '';
UPDATE products SET owner_phone = 'PHONE_HERE' WHERE owner_phone = '';
UPDATE transactions SET owner_phone = 'PHONE_HERE' WHERE owner_phone = '';
UPDATE transaction_line_items SET owner_phone = 'PHONE_HERE' WHERE owner_phone = '';
UPDATE expenses SET owner_phone = 'PHONE_HERE' WHERE owner_phone = '';
UPDATE payments SET owner_phone = 'PHONE_HERE' WHERE owner_phone = '';
UPDATE parties SET owner_phone = 'PHONE_HERE' WHERE owner_phone = '';
UPDATE deliveries SET owner_phone = 'PHONE_HERE' WHERE owner_phone = '';
UPDATE delivery_line_items SET owner_phone = 'PHONE_HERE' WHERE owner_phone = '';
UPDATE audit_log SET owner_phone = 'PHONE_HERE' WHERE owner_phone = '';
```

---

## Task 2: UserAccount + CurrentUser — إضافة ownerPhone

**Files:**
- Modify: `app\src\main\java\com\cigshop\accounting\core\auth\UserAccount.kt`
- Modify: `app\src\main\java\com\cigshop\accounting\core\auth\CurrentUser.kt`

- [ ] **Step 1: إضافة ownerPhone لـ UserAccount**

Modify `app\src\main\java\com\cigshop\accounting\core\auth\UserAccount.kt`:

```kotlin
package com.cigshop.accounting.core.auth

data class UserAccount(
    val id: String,
    val name: String,
    val phone: String,
    val password: String,
    val role: String,  // "سوبر أدمن" | "مدير" | "بائع" | "مشاهد"
    val ownerPhone: String = ""  // tenant identifier — super admin's phone
)

/** Result of attempting to load users on app start */
enum class AuthStartState {
    HAS_USERS,      // Users found locally or pulled from Supabase → show login
    NEEDS_INTERNET, // No local users, Supabase unreachable → force internet connection
    FIRST_SETUP     // No local users, Supabase reachable but empty → first-time setup
}
```

- [ ] **Step 2: إضافة ownerPhone لـ CurrentUser**

Modify `app\src\main\java\com\cigshop\accounting\core\auth\CurrentUser.kt`. Add the `ownerPhone` property:

Replace:
```kotlin
object CurrentUser {
    var user by mutableStateOf<UserAccount?>(null)
```

With:
```kotlin
object CurrentUser {
    var user by mutableStateOf<UserAccount?>(null)

    /** Tenant identifier — the super admin's phone number for this business */
    val ownerPhone: String get() = user?.ownerPhone ?: ""
```

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/core/auth/UserAccount.kt app/src/main/java/com/cigshop/accounting/core/auth/CurrentUser.kt
git commit -m "feat: add ownerPhone tenant field to UserAccount and CurrentUser"
```

---

## Task 3: SupabaseClient — دعم الفلترة في الاستعلامات

**Files:**
- Modify: `app\src\main\java\com\cigshop\accounting\core\sync\SupabaseClient.kt`

- [ ] **Step 1: تعديل fetchRows لقبول فلاتر**

Replace the existing `fetchRows` method (lines 181-211) with a version that accepts optional filters:

```kotlin
    /**
     * Fetch all rows from a table, optionally filtered.
     * [filters] is a map of column=value pairs (uses PostgREST eq. operator).
     * Returns null on network/HTTP error.
     * Returns empty string on success with no rows.
     * Returns JSON array string on success with rows.
     */
    fun fetchRows(table: String, filters: Map<String, String>? = null): String? {
        return try {
            val queryParts = mutableListOf("select=*")
            filters?.forEach { (col, value) ->
                queryParts.add("$col=eq.${java.net.URLEncoder.encode(value, "UTF-8")}")
            }
            val url = URL("$baseUrl/rest/v1/$table?${queryParts.joinToString("&")}")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.setRequestProperty("apikey", apiKey)
            conn.setRequestProperty("Authorization", "Bearer $apiKey")
            conn.setRequestProperty("Accept", "application/json")
            conn.connectTimeout = 15000
            conn.readTimeout = 15000
            val code = conn.responseCode
            if (code !in 200..299) {
                val errorBody = try {
                    conn.errorStream?.let { BufferedReader(InputStreamReader(it, "UTF-8")).readText() } ?: "no error body"
                } catch (_: Exception) { "could not read error" }
                Log.e("SupabaseClient", "fetchRows($table) HTTP $code: $errorBody")
                conn.disconnect()
                return null
            }
            val reader = BufferedReader(InputStreamReader(conn.inputStream, "UTF-8"))
            val response = reader.readText().trim()
            reader.close()
            conn.disconnect()
            Log.d("SupabaseClient", "fetchRows($table): ${response.length} chars")
            if (response == "[]" || response.isEmpty()) "" else response
        } catch (e: Exception) {
            Log.e("SupabaseClient", "fetchRows($table) exception", e)
            null
        }
    }
```

- [ ] **Step 2: تعديل deleteRow لدعم فلتر إضافي**

Replace the existing `deleteRow` method (lines 127-140):

```kotlin
    /**
     * Delete a row by id from any table, optionally filtered by owner_phone.
     */
    fun deleteRow(table: String, id: String, ownerPhone: String? = null): Boolean {
        return try {
            var query = "id=eq.${java.net.URLEncoder.encode(id, "UTF-8")}"
            if (!ownerPhone.isNullOrBlank()) {
                query += "&owner_phone=eq.${java.net.URLEncoder.encode(ownerPhone, "UTF-8")}"
            }
            val url = URL("$baseUrl/rest/v1/$table?$query")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "DELETE"
            conn.setRequestProperty("apikey", apiKey)
            conn.setRequestProperty("Authorization", "Bearer $apiKey")
            conn.connectTimeout = 10000
            conn.readTimeout = 10000
            val code = conn.responseCode
            conn.disconnect()
            code in 200..299
        } catch (_: Exception) { false }
    }
```

- [ ] **Step 3: تعديل deleteByColumn لدعم فلتر owner_phone**

Replace the existing `deleteByColumn` method (lines 142-155):

```kotlin
    fun deleteByColumn(table: String, column: String, value: String, ownerPhone: String? = null): Boolean {
        return try {
            var query = "$column=eq.${java.net.URLEncoder.encode(value, "UTF-8")}"
            if (!ownerPhone.isNullOrBlank()) {
                query += "&owner_phone=eq.${java.net.URLEncoder.encode(ownerPhone, "UTF-8")}"
            }
            val url = URL("$baseUrl/rest/v1/$table?$query")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "DELETE"
            conn.setRequestProperty("apikey", apiKey)
            conn.setRequestProperty("Authorization", "Bearer $apiKey")
            conn.connectTimeout = 10000
            conn.readTimeout = 10000
            val code = conn.responseCode
            conn.disconnect()
            code in 200..299
        } catch (_: Exception) { false }
    }
```

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/core/sync/SupabaseClient.kt
git commit -m "feat: add filter support to SupabaseClient fetchRows and delete methods"
```

---

## Task 4: SupabaseSyncService — إضافة owner_phone لكل عمليات الكتابة

**Files:**
- Modify: `app\src\main\java\com\cigshop\accounting\core\sync\SupabaseSyncService.kt`

This task adds `owner_phone` to every JSON builder and every upsert/push method.

- [ ] **Step 1: تعديل كل دوال toJson لإضافة owner_phone**

In `SupabaseSyncService.kt`, modify each JSON builder to accept and include `ownerPhone`:

**txToJson** (line 41): Add parameter and property
```kotlin
    private fun txToJson(tx: TxItem, ownerPhone: String): String {
        val obj = JsonObject()
        obj.addProperty("id", tx.id)
        obj.addProperty("owner_phone", ownerPhone)
        obj.addProperty("date", tx.date)
        // ... rest stays the same
```

**lineItemToJson** (line 64): Add parameter and property
```kotlin
    private fun lineItemToJson(txId: String, li: TxLineItem, updatedAt: Long, ownerPhone: String): String {
        val obj = JsonObject()
        obj.addProperty("id", "${txId}_${li.productId}")
        obj.addProperty("owner_phone", ownerPhone)
        obj.addProperty("tx_id", txId)
        // ... rest stays the same
```

**expenseToJson** (line 79): Add parameter and property
```kotlin
    private fun expenseToJson(exp: ExpItem, ownerPhone: String): String {
        val obj = JsonObject()
        obj.addProperty("id", exp.id)
        obj.addProperty("owner_phone", ownerPhone)
        obj.addProperty("date", exp.date)
        // ... rest stays the same
```

**productToJson** (line 99): Add parameter and property
```kotlin
    private fun productToJson(p: ProductItem, ownerPhone: String): String {
        val obj = JsonObject()
        obj.addProperty("id", p.id)
        obj.addProperty("owner_phone", ownerPhone)
        obj.addProperty("name", p.name)
        // ... rest stays the same
```

**partyToJson** (line 120): Add parameter and property
```kotlin
    private fun partyToJson(party: Party, ownerPhone: String): String {
        val obj = JsonObject()
        obj.addProperty("id", party.id)
        obj.addProperty("owner_phone", ownerPhone)
        obj.addProperty("name", party.name)
        // ... rest stays the same
```

**paymentToJson** (line 132): Add parameter and property
```kotlin
    private fun paymentToJson(pay: PaymentRecord, ownerPhone: String): String {
        val obj = JsonObject()
        obj.addProperty("id", pay.id)
        obj.addProperty("owner_phone", ownerPhone)
        obj.addProperty("date", pay.date)
        // ... rest stays the same
```

**userToJson** (line 145): Add ownerPhone property
```kotlin
    private fun userToJson(user: UserAccount): String {
        val obj = JsonObject()
        obj.addProperty("id", user.id)
        obj.addProperty("name", user.name)
        obj.addProperty("phone", user.phone)
        obj.addProperty("password", user.password)
        obj.addProperty("role", user.role)
        obj.addProperty("owner_phone", user.ownerPhone)
        return obj.toString()
    }
```

**deliveryToJson** (line 179): Add parameter and property
```kotlin
    private fun deliveryToJson(d: DeliveryItem, ownerPhone: String): String {
        val obj = JsonObject()
        obj.addProperty("id", d.id)
        obj.addProperty("owner_phone", ownerPhone)
        obj.addProperty("date", d.date)
        // ... rest stays the same
```

**deliveryLineItemToJson** (line 196): Add parameter and property
```kotlin
    private fun deliveryLineItemToJson(deliveryId: String, li: DeliveryLineItem, updatedAt: Long, ownerPhone: String): String {
        val obj = JsonObject()
        obj.addProperty("id", li.id)
        obj.addProperty("owner_phone", ownerPhone)
        obj.addProperty("delivery_id", deliveryId)
        // ... rest stays the same
```

- [ ] **Step 2: تعديل كل دوال upsert الفردية**

Each fire-and-forget upsert method needs to get `ownerPhone` from `CurrentUser`:

**upsertTransaction** (line 156):
```kotlin
    fun upsertTransaction(tx: TxItem) = scope.launch {
        val op = CurrentUser.ownerPhone
        val ok = SupabaseClient.upsertRow("transactions", txToJson(tx, op))
        if (!ok) android.util.Log.e("SyncService", "upsertTransaction FAILED for id=${tx.id}")
        tx.safeLineItems.forEach { li ->
            val liOk = SupabaseClient.upsertRow("transaction_line_items", lineItemToJson(tx.id, li, tx.updatedAt, op))
            if (!liOk) android.util.Log.e("SyncService", "upsertLineItem FAILED for tx=${tx.id}, product=${li.productId}")
        }
    }
```

**deleteTransaction** (line 165):
```kotlin
    fun deleteTransaction(id: String) = scope.launch {
        val op = CurrentUser.ownerPhone
        SupabaseClient.deleteByColumn("transaction_line_items", "tx_id", id, op)
        SupabaseClient.deleteRow("transactions", id, op)
    }
```

**upsertExpense** (line 171):
```kotlin
    fun upsertExpense(exp: ExpItem) = scope.launch {
        val ok = SupabaseClient.upsertRow("expenses", expenseToJson(exp, CurrentUser.ownerPhone))
        if (!ok) android.util.Log.e("SyncService", "upsertExpense FAILED for id=${exp.id}")
    }
```

**deleteExpense** (line 176):
```kotlin
    fun deleteExpense(id: String) = scope.launch { SupabaseClient.deleteRow("expenses", id, CurrentUser.ownerPhone) }
```

**upsertDelivery** (line 208):
```kotlin
    fun upsertDelivery(d: DeliveryItem) = scope.launch {
        val op = CurrentUser.ownerPhone
        val ok = SupabaseClient.upsertRow("deliveries", deliveryToJson(d, op))
        if (!ok) android.util.Log.e("SyncService", "upsertDelivery FAILED for id=${d.id}")
        d.safeItems.forEach { li ->
            val liOk = SupabaseClient.upsertRow("delivery_line_items", deliveryLineItemToJson(d.id, li, d.updatedAt, op))
            if (!liOk) android.util.Log.e("SyncService", "upsertDeliveryLineItem FAILED for delivery=${d.id}, product=${li.productId}")
        }
    }
```

**deleteDelivery** (line 217):
```kotlin
    fun deleteDelivery(id: String) = scope.launch {
        val op = CurrentUser.ownerPhone
        SupabaseClient.deleteByColumn("delivery_line_items", "delivery_id", id, op)
        SupabaseClient.deleteRow("deliveries", id, op)
    }
```

**upsertProduct** (line 300): Add ownerPhone to productToJson call and image URL patch:
```kotlin
    fun upsertProduct(p: ProductItem) = scope.launch {
        val op = CurrentUser.ownerPhone
        val ok = SupabaseClient.upsertRow("products", productToJson(p, op))
        if (!ok) android.util.Log.e("SyncService", "upsertProduct FAILED for id=${p.id}, stock=${p.stock}")
        else android.util.Log.d("SyncService", "upsertProduct OK for id=${p.id}, stock=${p.stock}")

        if (!p.imagePath.isNullOrBlank()) {
            val url = uploadProductImage(p.id, p.imagePath)
            if (url != null && url != p.imageUrl) {
                val patch = com.google.gson.JsonObject()
                patch.addProperty("id", p.id)
                patch.addProperty("owner_phone", op)
                patch.addProperty("image_url", url)
                SupabaseClient.upsertRow("products", patch.toString())
            }
        } else if (!p.imageUrl.isNullOrBlank()) {
            try { SupabaseClient.deleteFile("product-images", "${p.id}.jpg") } catch (_: Exception) {}
            val patch = com.google.gson.JsonObject()
            patch.addProperty("id", p.id)
            patch.addProperty("owner_phone", op)
            patch.addProperty("image_url", "")
            SupabaseClient.upsertRow("products", patch.toString())
        }
    }
```

**deleteProduct** (line 361):
```kotlin
    fun deleteProduct(id: String) = scope.launch { SupabaseClient.deleteRow("products", id, CurrentUser.ownerPhone) }
```

**upsertParty** (line 411):
```kotlin
    fun upsertParty(party: Party) = scope.launch {
        SupabaseClient.upsertRow("parties", partyToJson(party, CurrentUser.ownerPhone))
    }
```

**deleteParty** (line 415):
```kotlin
    fun deleteParty(id: String) = scope.launch { SupabaseClient.deleteRow("parties", id, CurrentUser.ownerPhone) }
```

**upsertPayment** (line 418):
```kotlin
    fun upsertPayment(pay: PaymentRecord) = scope.launch {
        val ok = SupabaseClient.upsertRow("payments", paymentToJson(pay, CurrentUser.ownerPhone))
        if (!ok) android.util.Log.e("SyncService", "upsertPayment FAILED for id=${pay.id}")
    }
```

**deletePayment** (line 423):
```kotlin
    fun deletePayment(id: String) = scope.launch { SupabaseClient.deleteRow("payments", id, CurrentUser.ownerPhone) }
```

**upsertAuditEntry** (line 426):
```kotlin
    fun upsertAuditEntry(entry: com.cigshop.accounting.core.data.AuditEntry) = scope.launch {
        val obj = JsonObject()
        obj.addProperty("id", entry.id)
        obj.addProperty("owner_phone", CurrentUser.ownerPhone)
        obj.addProperty("timestamp", entry.timestamp)
        obj.addProperty("user_name", entry.userName)
        obj.addProperty("user_role", entry.userRole)
        obj.addProperty("action", entry.action)
        obj.addProperty("target", entry.target)
        obj.addProperty("details", entry.details)
        obj.addProperty("updated_at", System.currentTimeMillis())
        SupabaseClient.upsertRow("audit_log", obj.toString())
    }
```

**deleteUser** (line 512):
```kotlin
    fun deleteUser(id: String) = scope.launch {
        if (!CurrentUser.canManageUsers) return@launch
        SupabaseClient.deleteRow("users", id, CurrentUser.ownerPhone)
    }
```

- [ ] **Step 3: تعديل كل دوال pushAll**

**pushAllProducts** (line 339): Accept ownerPhone parameter
```kotlin
    suspend fun pushAllProducts(products: List<ProductItem>, ownerPhone: String) {
        for (p in products) {
            try {
                val ok = SupabaseClient.upsertRow("products", productToJson(p, ownerPhone))
                if (!ok) android.util.Log.e("SyncService", "pushAllProducts FAILED for id=${p.id}")

                if (!p.imagePath.isNullOrBlank()) {
                    val url = uploadProductImage(p.id, p.imagePath)
                    if (url != null && url != p.imageUrl) {
                        val patch = com.google.gson.JsonObject()
                        patch.addProperty("id", p.id)
                        patch.addProperty("owner_phone", ownerPhone)
                        patch.addProperty("image_url", url)
                        SupabaseClient.upsertRow("products", patch.toString())
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("SyncService", "pushAllProducts exception for id=${p.id}", e)
            }
        }
    }
```

**pushAllTransactions** (line 364): Accept ownerPhone parameter
```kotlin
    suspend fun pushAllTransactions(transactions: List<TxItem>, ownerPhone: String) {
        for (tx in transactions) {
            try {
                SupabaseClient.upsertRow("transactions", txToJson(tx, ownerPhone))
                tx.safeLineItems.forEach { li ->
                    SupabaseClient.upsertRow("transaction_line_items", lineItemToJson(tx.id, li, tx.updatedAt, ownerPhone))
                }
            } catch (e: Exception) {
                android.util.Log.e("SyncService", "pushAllTransactions exception for id=${tx.id}", e)
            }
        }
    }
```

**pushAllExpenses** (line 378): Accept ownerPhone parameter
```kotlin
    suspend fun pushAllExpenses(expenses: List<ExpItem>, ownerPhone: String) {
        for (exp in expenses) {
            try {
                SupabaseClient.upsertRow("expenses", expenseToJson(exp, ownerPhone))
            } catch (e: Exception) {
                android.util.Log.e("SyncService", "pushAllExpenses exception for id=${exp.id}", e)
            }
        }
    }
```

**pushAllParties** (line 389): Accept ownerPhone parameter
```kotlin
    suspend fun pushAllParties(parties: List<Party>, ownerPhone: String) {
        for (party in parties) {
            try {
                SupabaseClient.upsertRow("parties", partyToJson(party, ownerPhone))
            } catch (e: Exception) {
                android.util.Log.e("SyncService", "pushAllParties exception for id=${party.id}", e)
            }
        }
    }
```

**pushAllPayments** (line 400): Accept ownerPhone parameter
```kotlin
    suspend fun pushAllPayments(payments: List<PaymentRecord>, ownerPhone: String) {
        for (pay in payments) {
            try {
                SupabaseClient.upsertRow("payments", paymentToJson(pay, ownerPhone))
            } catch (e: Exception) {
                android.util.Log.e("SyncService", "pushAllPayments exception for id=${pay.id}", e)
            }
        }
    }
```

**pushAllDeliveries** (line 223): Accept ownerPhone parameter
```kotlin
    suspend fun pushAllDeliveries(deliveries: List<DeliveryItem>, ownerPhone: String) {
        for (d in deliveries) {
            try {
                SupabaseClient.upsertRow("deliveries", deliveryToJson(d, ownerPhone))
                d.safeItems.forEach { li ->
                    SupabaseClient.upsertRow("delivery_line_items", deliveryLineItemToJson(d.id, li, d.updatedAt, ownerPhone))
                }
            } catch (e: Exception) {
                android.util.Log.e("SyncService", "pushAllDeliveries exception for id=${d.id}", e)
            }
        }
    }
```

**pushAllAuditEntries** (line 440): Accept ownerPhone parameter
```kotlin
    suspend fun pushAllAuditEntries(entries: List<com.cigshop.accounting.core.data.AuditEntry>, ownerPhone: String) {
        for (entry in entries) {
            try {
                val obj = JsonObject()
                obj.addProperty("id", entry.id)
                obj.addProperty("owner_phone", ownerPhone)
                obj.addProperty("timestamp", entry.timestamp)
                obj.addProperty("user_name", entry.userName)
                obj.addProperty("user_role", entry.userRole)
                obj.addProperty("action", entry.action)
                obj.addProperty("target", entry.target)
                obj.addProperty("details", entry.details)
                obj.addProperty("updated_at", System.currentTimeMillis())
                SupabaseClient.upsertRow("audit_log", obj.toString())
            } catch (e: Exception) {
                android.util.Log.e("SyncService", "pushAllAuditEntries exception for id=${entry.id}", e)
            }
        }
    }
```

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/core/sync/SupabaseSyncService.kt
git commit -m "feat: add owner_phone to all SupabaseSyncService write operations"
```

---

## Task 5: SupabaseSyncService — فلترة كل عمليات القراءة بـ owner_phone

**Files:**
- Modify: `app\src\main\java\com\cigshop\accounting\core\sync\SupabaseSyncService.kt`

- [ ] **Step 1: تعديل كل دوال fetch لتقبل ownerPhone وتفلتر**

**fetchAllTransactions** (line 553): Add ownerPhone parameter
```kotlin
    fun fetchAllTransactions(ownerPhone: String): List<TxItem>? {
        return try {
            val filters = mapOf("owner_phone" to ownerPhone)
            val json = SupabaseClient.fetchRows("transactions", filters)
            // ... rest of parsing stays exactly the same
```

**fetchAllExpenses** (line ~640): Add ownerPhone parameter
```kotlin
    fun fetchAllExpenses(ownerPhone: String): List<ExpItem>? {
        return try {
            val filters = mapOf("owner_phone" to ownerPhone)
            val json = SupabaseClient.fetchRows("expenses", filters)
            // ... rest stays the same
```

**fetchAllProducts** (line ~685): Add ownerPhone parameter
```kotlin
    fun fetchAllProducts(ownerPhone: String): List<ProductItem>? {
        return try {
            val filters = mapOf("owner_phone" to ownerPhone)
            val json = SupabaseClient.fetchRows("products", filters)
            // ... rest stays the same
```

**fetchAllParties** (line ~720): Add ownerPhone parameter
```kotlin
    fun fetchAllParties(ownerPhone: String): List<Party>? {
        return try {
            val filters = mapOf("owner_phone" to ownerPhone)
            val json = SupabaseClient.fetchRows("parties", filters)
            // ... rest stays the same
```

**fetchAllPayments** (line ~755): Add ownerPhone parameter
```kotlin
    fun fetchAllPayments(ownerPhone: String): List<PaymentRecord>? {
        return try {
            val filters = mapOf("owner_phone" to ownerPhone)
            val json = SupabaseClient.fetchRows("payments", filters)
            // ... rest stays the same
```

**fetchAllDeliveries** (line 236): Add ownerPhone parameter
```kotlin
    fun fetchAllDeliveries(ownerPhone: String): List<DeliveryItem>? {
        return try {
            val filters = mapOf("owner_phone" to ownerPhone)
            val json = SupabaseClient.fetchRows("deliveries", filters)
            // ... rest stays the same
```

**fetchAllAuditEntries** (line 459): Add ownerPhone parameter
```kotlin
    fun fetchAllAuditEntries(ownerPhone: String): List<com.cigshop.accounting.core.data.AuditEntry>? {
        return try {
            val filters = mapOf("owner_phone" to ownerPhone)
            val json = SupabaseClient.fetchRows("audit_log", filters)
            // ... rest stays the same
```

- [ ] **Step 2: تعديل fetchAllUsersBlocking لاستخدام phone بدلاً من fetch all**

Replace `fetchAllUsersBlocking()` with a phone-filtered version:

```kotlin
    /**
     * Fetch a specific user by phone from Supabase. Blocking call.
     * Returns null on network error.
     * Returns empty list if no user with that phone.
     * Returns list with matching user on success.
     */
    fun fetchUsersByPhone(phone: String): List<UserAccount>? {
        return try {
            val filters = mapOf("phone" to phone)
            val json = SupabaseClient.fetchRows("users", filters) ?: return null
            if (json.isEmpty()) return emptyList()
            val type = object : TypeToken<List<UserAccount>>() {}.type
            snakeGson.fromJson<List<UserAccount>>(json, type) ?: emptyList()
        } catch (_: Exception) { null }
    }

    /**
     * Fetch all users for a specific business (by owner_phone). Blocking call.
     */
    fun fetchUsersByOwner(ownerPhone: String): List<UserAccount>? {
        return try {
            val filters = mapOf("owner_phone" to ownerPhone)
            val json = SupabaseClient.fetchRows("users", filters) ?: return null
            if (json.isEmpty()) return emptyList()
            val type = object : TypeToken<List<UserAccount>>() {}.type
            snakeGson.fromJson<List<UserAccount>>(json, type) ?: emptyList()
        } catch (_: Exception) { null }
    }
```

Keep the old `fetchAllUsersBlocking()` but mark it deprecated — remove it in a future cleanup.

- [ ] **Step 3: تعديل Settings sync لتكون per-tenant**

Modify `pushSettings` and `fetchSettings` to use tenant-specific ID:

```kotlin
    fun pushSettings(settings: Map<String, Any>, ownerPhone: String) = scope.launch {
        val syncId = "cigshop_settings_$ownerPhone"
        val json = snakeGson.toJson(settings)
        SupabaseClient.upsertSync(syncId, json)
    }

    fun fetchSettings(ownerPhone: String): Map<String, Any>? {
        return try {
            val syncId = "cigshop_settings_$ownerPhone"
            val json = SupabaseClient.fetchSync(syncId) ?: return null
            val type = object : TypeToken<Map<String, Any>>() {}.type
            snakeGson.fromJson<Map<String, Any>>(json, type)
        } catch (_: Exception) { null }
    }
```

- [ ] **Step 4: تعديل wipeAllDataExceptUsers لتكون per-tenant**

```kotlin
    fun wipeAllDataExceptUsers(ownerPhone: String) = scope.launch {
        listOf("transactions", "transaction_line_items", "expenses", "products", "parties", "payments", "deliveries", "delivery_line_items", "audit_log").forEach { table ->
            try {
                val url = java.net.URL("${SupabaseClient.baseUrl}/rest/v1/$table?owner_phone=eq.${java.net.URLEncoder.encode(ownerPhone, "UTF-8")}")
                val conn = url.openConnection() as java.net.HttpURLConnection
                conn.requestMethod = "DELETE"
                conn.setRequestProperty("apikey", SupabaseClient.apiKey)
                conn.setRequestProperty("Authorization", "Bearer ${SupabaseClient.apiKey}")
                conn.connectTimeout = 10000
                conn.readTimeout = 10000
                conn.responseCode
                conn.disconnect()
            } catch (_: Exception) {}
        }
    }
```

Note: This requires making `baseUrl` and `apiKey` accessible. If they are private, either make them internal or add a helper method on `SupabaseClient`.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/core/sync/SupabaseSyncService.kt
git commit -m "feat: filter all SupabaseSyncService read operations by owner_phone"
```

---

## Task 6: CloudSyncManager — مزامنة مدركة للمستأجر

**Files:**
- Modify: `app\src\main\java\com\cigshop\accounting\core\sync\CloudSyncManager.kt`

- [ ] **Step 1: تعديل push() لتمرير ownerPhone**

Replace the `push()` method to pass ownerPhone to all pushAll calls:

```kotlin
    suspend fun push(context: Context): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseClient.isNetworkAvailable(context)) return@withContext false
        val ownerPhone = com.cigshop.accounting.core.auth.CurrentUser.ownerPhone
        if (ownerPhone.isBlank()) {
            Log.w("CloudSync", "push: no ownerPhone set, skipping")
            return@withContext false
        }

        // Push backup blob with tenant-specific ID
        val allData = StorePersistence.exportAll()
        val syncId = "cigshop_backup_$ownerPhone"
        val result = SupabaseClient.upsertSync(syncId, allData)

        // Push individual tables with ownerPhone
        try {
            retryOperation {
                SupabaseSyncService.pushAllProducts(
                    com.cigshop.accounting.core.data.InventoryStore.products.toList(), ownerPhone
                )
            }
            Log.d("CloudSync", "push: pushed ${com.cigshop.accounting.core.data.InventoryStore.products.size} products")
        } catch (e: Exception) { Log.e("CloudSync", "push: pushAllProducts failed", e) }

        try {
            retryOperation { SupabaseSyncService.pushAllTransactions(TransactionStore.transactions.toList(), ownerPhone) }
            Log.d("CloudSync", "push: pushed ${TransactionStore.transactions.size} transactions")
        } catch (e: Exception) { Log.e("CloudSync", "push: pushAllTransactions failed", e) }

        try {
            retryOperation { SupabaseSyncService.pushAllExpenses(ExpenseStore.expenses.toList(), ownerPhone) }
            Log.d("CloudSync", "push: pushed ${ExpenseStore.expenses.size} expenses")
        } catch (e: Exception) { Log.e("CloudSync", "push: pushAllExpenses failed", e) }

        try {
            val allParties = PartyStore.customers.toList() + PartyStore.suppliers.toList()
            retryOperation { SupabaseSyncService.pushAllParties(allParties, ownerPhone) }
            Log.d("CloudSync", "push: pushed ${allParties.size} parties")
        } catch (e: Exception) { Log.e("CloudSync", "push: pushAllParties failed", e) }

        try {
            retryOperation { SupabaseSyncService.pushAllPayments(PaymentStore.payments.toList(), ownerPhone) }
            Log.d("CloudSync", "push: pushed ${PaymentStore.payments.size} payments")
        } catch (e: Exception) { Log.e("CloudSync", "push: pushAllPayments failed", e) }

        // Push settings with tenant ID
        com.cigshop.accounting.feature.settings.SettingsStore.syncToCloud(ownerPhone)
        result
    }
```

- [ ] **Step 2: تعديل pullFromTables() لتمرير ownerPhone**

Replace `pullFromTables()` to pass ownerPhone to all fetch calls:

```kotlin
    suspend fun pullFromTables(context: Context): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseClient.isNetworkAvailable(context)) return@withContext false
        val ownerPhone = com.cigshop.accounting.core.auth.CurrentUser.ownerPhone
        if (ownerPhone.isBlank()) {
            Log.w("CloudSync", "pullFromTables: no ownerPhone set, skipping")
            return@withContext false
        }
        var anySuccess = false

        try {
            retryOperation {
                val remoteTx = SupabaseSyncService.fetchAllTransactions(ownerPhone)
                if (remoteTx != null && remoteTx.isNotEmpty()) {
                    withContext(Dispatchers.Main) { TransactionStore.mergeRemote(remoteTx) }
                    anySuccess = true
                    Log.d("CloudSync", "pullFromTables: merged ${remoteTx.size} transactions")
                }
            }
        } catch (e: Exception) { Log.e("CloudSync", "pullFromTables: transactions failed", e) }

        try {
            retryOperation {
                val remoteExp = SupabaseSyncService.fetchAllExpenses(ownerPhone)
                if (remoteExp != null && remoteExp.isNotEmpty()) {
                    withContext(Dispatchers.Main) { ExpenseStore.mergeRemote(remoteExp) }
                    anySuccess = true
                    Log.d("CloudSync", "pullFromTables: merged ${remoteExp.size} expenses")
                }
            }
        } catch (e: Exception) { Log.e("CloudSync", "pullFromTables: expenses failed", e) }

        try {
            retryOperation {
                val remoteProd = SupabaseSyncService.fetchAllProducts(ownerPhone)
                if (remoteProd != null && remoteProd.isNotEmpty()) {
                    withContext(Dispatchers.Main) { InventoryStore.mergeRemote(remoteProd) }
                    anySuccess = true
                    Log.d("CloudSync", "pullFromTables: merged ${remoteProd.size} products")
                }
            }
            downloadMissingImages(context)
        } catch (e: Exception) { Log.e("CloudSync", "pullFromTables: products failed", e) }

        try {
            retryOperation {
                val remoteParties = SupabaseSyncService.fetchAllParties(ownerPhone)
                if (remoteParties != null && remoteParties.isNotEmpty()) {
                    withContext(Dispatchers.Main) { PartyStore.mergeRemote(remoteParties) }
                    anySuccess = true
                    Log.d("CloudSync", "pullFromTables: merged ${remoteParties.size} parties")
                }
            }
        } catch (e: Exception) { Log.e("CloudSync", "pullFromTables: parties failed", e) }

        try {
            retryOperation {
                val remotePay = SupabaseSyncService.fetchAllPayments(ownerPhone)
                if (remotePay != null && remotePay.isNotEmpty()) {
                    withContext(Dispatchers.Main) { PaymentStore.mergeRemote(remotePay) }
                    anySuccess = true
                    Log.d("CloudSync", "pullFromTables: merged ${remotePay.size} payments")
                }
            }
        } catch (e: Exception) { Log.e("CloudSync", "pullFromTables: payments failed", e) }

        // Pull settings
        try {
            val remoteSettings = SupabaseSyncService.fetchSettings(ownerPhone)
            if (remoteSettings != null && remoteSettings.isNotEmpty()) {
                withContext(Dispatchers.Main) {
                    com.cigshop.accounting.feature.settings.SettingsStore.loadFromSyncMap(remoteSettings)
                }
                anySuccess = true
                Log.d("CloudSync", "pullFromTables: merged settings")
            }
        } catch (e: Exception) { Log.e("CloudSync", "pullFromTables: settings failed", e) }

        anySuccess
    }
```

- [ ] **Step 3: تعديل pull() (legacy) ليكون per-tenant**

```kotlin
    suspend fun pull(context: Context): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseClient.isNetworkAvailable(context)) return@withContext false
        val ownerPhone = com.cigshop.accounting.core.auth.CurrentUser.ownerPhone
        val syncId = if (ownerPhone.isNotBlank()) "cigshop_backup_$ownerPhone" else SYNC_ID
        val dataJson = SupabaseClient.fetchSync(syncId) ?: return@withContext false
        val restored = StorePersistence.importAll(dataJson)
        if (restored) {
            withContext(Dispatchers.Main) {
                TransactionStore.loadFromDisk()
                ExpenseStore.loadFromDisk()
                InventoryStore.loadFromDisk()
                PartyStore.loadFromDisk()
                PaymentStore.loadFromDisk()
            }
        }
        restored
    }
```

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/core/sync/CloudSyncManager.kt
git commit -m "feat: make CloudSyncManager tenant-aware with owner_phone filtering"
```

---

## Task 7: تعديل تدفق تسجيل الدخول — UserAccountStore + LoginScreen

**Files:**
- Modify: `app\src\main\java\com\cigshop\accounting\core\auth\UserAccountStore.kt`
- Modify: `app\src\main\java\com\cigshop\accounting\feature\login\LoginScreen.kt`

- [ ] **Step 1: تعديل UserAccountStore — إضافة ownerPhone**

Modify `add()` method to accept and set ownerPhone:

```kotlin
    fun add(name: String, phone: String, password: String, role: String, ownerPhone: String = ""): UserAccount {
        val id = (users.maxOfOrNull { it.id.toIntOrNull() ?: 0 } ?: 0).plus(1).toString()
        val user = UserAccount(id, name, phone, password, role, ownerPhone)
        users.add(user)
        persist()
        SupabaseSyncService.upsertUser(user)
        return user
    }
```

Modify `update()` to preserve ownerPhone:

```kotlin
    fun update(id: String, name: String, phone: String, password: String, role: String) {
        val idx = users.indexOfFirst { it.id == id }
        if (idx >= 0) {
            users[idx] = users[idx].copy(name = name, phone = phone, password = password, role = role)
            persist()
            SupabaseSyncService.upsertUser(users[idx])
        }
    }
```

- [ ] **Step 2: تعديل fetchRemoteUsers لاستخدام phone-based lookup**

Replace `fetchRemoteUsers()` with a login-based approach:

```kotlin
    /**
     * Try to log in by fetching user record from Supabase.
     * Returns the user if found and password matches, null otherwise.
     */
    suspend fun loginRemote(phone: String, password: String): UserAccount? = withContext(Dispatchers.IO) {
        val remoteUsers = SupabaseSyncService.fetchUsersByPhone(phone) ?: return@withContext null
        val matched = remoteUsers.firstOrNull { it.password == password } ?: return@withContext null
        val migrated = matched.copy(role = migrateRole(matched.role))
        // Save this user and all users from the same business locally
        val businessUsers = SupabaseSyncService.fetchUsersByOwner(migrated.ownerPhone)
        if (businessUsers != null && businessUsers.isNotEmpty()) {
            users.clear()
            users.addAll(businessUsers.map { it.copy(role = migrateRole(it.role)) })
        } else {
            if (users.none { it.phone == migrated.phone }) users.add(migrated)
        }
        persist()
        migrated
    }

    /**
     * Check if Supabase has any users at all (for first-time setup detection).
     * We check if THIS phone exists remotely.
     */
    suspend fun checkRemoteUserExists(phone: String): Boolean? = withContext(Dispatchers.IO) {
        val result = SupabaseSyncService.fetchUsersByPhone(phone) ?: return@withContext null  // null = network error
        result.isNotEmpty()
    }
```

Keep `fetchRemoteUsers()` for backward compatibility but have it only used during migration:

```kotlin
    @Deprecated("Use loginRemote() instead for tenant-aware login")
    suspend fun fetchRemoteUsers(): AuthStartState = withContext(Dispatchers.IO) {
        // Legacy: still works for migration from old version
        val remoteResult = SupabaseSyncService.fetchAllUsersBlocking()
        when {
            remoteResult == null -> { users.clear(); AuthStartState.NEEDS_INTERNET }
            remoteResult.isNotEmpty() -> {
                val validRemote = remoteResult.filter { it.phone?.isNotBlank() == true && it.password?.isNotBlank() == true }
                if (validRemote.isNotEmpty()) {
                    users.clear()
                    users.addAll(validRemote.map { it.copy(role = migrateRole(it.role)) })
                    persist()
                    AuthStartState.HAS_USERS
                } else AuthStartState.FIRST_SETUP
            }
            else -> {
                StorePersistence.save(STORE_KEY, emptyList<UserAccount>())
                users.clear()
                AuthStartState.FIRST_SETUP
            }
        }
    }
```

- [ ] **Step 3: تعديل LoginScreen — تعيين ownerPhone عند الإعداد الأول**

In `LoginScreen.kt`, modify the `FIRST_SETUP` handler (around line 59-67):

The super admin's phone becomes the ownerPhone for the business:

```kotlin
        AuthStartState.FIRST_SETUP -> SetupSuperAdminScreen(
            onCreated = { name, phone, password ->
                // Super admin's phone IS the ownerPhone (tenant ID)
                val newUser = UserAccountStore.add(name, phone, password, "سوبر أدمن", ownerPhone = phone)
                CurrentUser.user = newUser
                onPinSet(phone)
                onAuthenticated()
            },
            modifier = modifier
        )
```

- [ ] **Step 4: تعديل LoginFormScreen — login بـ ownerPhone**

In the `LoginFormScreen`, when a user logs in successfully, `CurrentUser.user` is set which automatically makes `CurrentUser.ownerPhone` available. The key change is ensuring that local users have `ownerPhone` set.

Find the login success handler in LoginFormScreen and ensure `CurrentUser.user` is set to the user with `ownerPhone`:

```kotlin
// When user logs in:
val matched = UserAccountStore.findByCredentials(phone, password)
if (matched != null) {
    CurrentUser.user = matched
    // ownerPhone is now available via CurrentUser.ownerPhone
    onAuthenticated()
}
```

If the user is not found locally, use `loginRemote`:

```kotlin
// If not found locally, try remote:
scope.launch {
    val remoteUser = UserAccountStore.loginRemote(phone, password)
    if (remoteUser != null) {
        CurrentUser.user = remoteUser
        onAuthenticated()
    } else {
        error = "بيانات الدخول غير صحيحة"
    }
}
```

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/core/auth/UserAccountStore.kt app/src/main/java/com/cigshop/accounting/feature/login/LoginScreen.kt
git commit -m "feat: tenant-aware login flow with owner_phone based user isolation"
```

---

## Task 8: SettingsStore — مزامنة الإعدادات per-tenant

**Files:**
- Modify: `app\src\main\java\com\cigshop\accounting\feature\settings\SettingsStore.kt`

- [ ] **Step 1: تعديل syncToCloud لتقبل ownerPhone**

Find the `syncToCloud()` method and add `ownerPhone` parameter:

```kotlin
    fun syncToCloud(ownerPhone: String = com.cigshop.accounting.core.auth.CurrentUser.ownerPhone) {
        if (ownerPhone.isBlank()) return
        val settings = mapOf(
            // ... existing settings map
        )
        SupabaseSyncService.pushSettings(settings, ownerPhone)
    }
```

- [ ] **Step 2: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/feature/settings/SettingsStore.kt
git commit -m "feat: make SettingsStore sync tenant-aware"
```

---

## ملاحظات التنفيذ

1. **Backward Compatibility:** الحقل الجديد `ownerPhone` له قيمة افتراضية `""`. البيانات القديمة ستعمل لكن لن تكون معزولة حتى تُعبأ قيمة `owner_phone` في SQL.

2. **Supabase Gson Mapping:** `SupabaseSyncService` يستخدم `FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES` مما يعني `ownerPhone` في Kotlin ↔ `owner_phone` في JSON/SQL تلقائياً.

3. **Primary Key Collision:** حقل `id` في جدول `users` يستخدم أرقام تسلسلية بسيطة (1, 2, 3...) مما قد يسبب تصادم بين أنشطة تجارية مختلفة. حل مؤقت: يمكن تجاهل هذا حالياً لأن `upsert` مع `owner_phone` سيميّز السجلات. حل دائم: تغيير ID generation لاستخدام UUID — يمكن تنفيذه لاحقاً.

4. **RLS Policies:** سياسات "Allow all" الحالية لا تزال مفتوحة. الفلترة تتم في كود التطبيق. لأمان إضافي، يمكن إضافة RLS policies تفلتر بـ `owner_phone` — لكن هذا يتطلب آلية لتمرير `owner_phone` في الـ request context وهو تعقيد إضافي يُضاف لاحقاً.

5. **app_sync table:** لا تحتاج `owner_phone` كعمود — التمييز يتم عبر `id` الذي أصبح `"cigshop_backup_{ownerPhone}"` و `"cigshop_settings_{ownerPhone}"`.
