# Admin Dashboard ↔ Android App Integration Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** ربط لوحة الإدارة بالتطبيق عبر 4 مراحل: إصلاح الـ schema، أكواد الخصم، الإعدادات الديناميكية، والدعم الفني.

**Architecture:** Supabase هي الحلقة الوسيطة — لوحة الإدارة (React) تكتب في الجداول، والتطبيق (Android/Kotlin+Compose) يقرأ منها عبر REST API باستخدام `SupabaseClient.kt`. كل التعديلات تتبع نفس النمط الموجود.

**Tech Stack:** Kotlin + Jetpack Compose (Android)، React + Vite (Admin Dashboard)، Supabase PostgreSQL (Backend)، `SupabaseClient.kt` للاستعلامات من Android، `supabase-js` من لوحة الإدارة.

---

## المرحلة 1: إصلاحات ضرورية (Schema + Bugs)

### Task 1: تصحيح جدول `promo_codes` في Supabase

**Files:**
- Modify: `docs/supabase_full_setup.sql`
- Create: `docs/supabase_migration_2026_04_16_promo.sql`

- [ ] **Step 1: إنشاء ملف migration لتصحيح جدول promo_codes**

```sql
-- docs/supabase_migration_2026_04_16_promo.sql

-- تصحيح جدول promo_codes
ALTER TABLE promo_codes
  RENAME COLUMN discount_days TO discount_percent;

ALTER TABLE promo_codes
  ADD COLUMN IF NOT EXISTS valid_until DATE,
  ADD COLUMN IF NOT EXISTS applicable_plans TEXT DEFAULT 'all';

-- التأكد من وجود used_count
ALTER TABLE promo_codes
  ADD COLUMN IF NOT EXISTS used_count INTEGER DEFAULT 0;
```

- [ ] **Step 2: تشغيل migration في Supabase SQL Editor**

افتح: `https://supabase.com/dashboard/project/fazkschktvqzvcvgtmrw/sql`
الصق محتوى الملف أعلاه وشغّله.
النتيجة المتوقعة: `ALTER TABLE` ×3 بدون أخطاء.

- [ ] **Step 3: التحقق من بنية الجدول الجديدة**

في SQL Editor شغّل:
```sql
SELECT column_name, data_type, column_default
FROM information_schema.columns
WHERE table_name = 'promo_codes'
ORDER BY ordinal_position;
```
المتوقع: الأعمدة التالية: `id, code, discount_percent, max_uses, used_count, valid_until, applicable_plans, is_active, created_at`

- [ ] **Step 4: Commit**
```bash
git -C c:\test2\cig4 add docs/supabase_migration_2026_04_16_promo.sql
git -C c:\test2\cig4 commit -m "db: fix promo_codes schema - rename discount_days to discount_percent, add valid_until and applicable_plans"
```

---

### Task 2: تصحيح جدول `support_tickets` و `support_messages`

**Files:**
- Create: `docs/supabase_migration_2026_04_16_support.sql`

- [ ] **Step 1: إنشاء ملف migration للدعم الفني**

```sql
-- docs/supabase_migration_2026_04_16_support.sql

-- إضافة category لجدول support_tickets
ALTER TABLE support_tickets
  ADD COLUMN IF NOT EXISTS category TEXT DEFAULT 'عام';

-- تغيير default status إلى عربي
ALTER TABLE support_tickets
  ALTER COLUMN status SET DEFAULT 'مفتوح';

-- إعادة تسمية message إلى body في support_messages (لتطابق كود الداشبورد)
ALTER TABLE support_messages
  RENAME COLUMN message TO body;
```

- [ ] **Step 2: تشغيل migration في Supabase SQL Editor**

افتح نفس الرابط أعلاه، الصق المحتوى وشغّله.
النتيجة المتوقعة: `ALTER TABLE` ×3 بدون أخطاء.

- [ ] **Step 3: Commit**
```bash
git -C c:\test2\cig4 add docs/supabase_migration_2026_04_16_support.sql
git -C c:\test2\cig4 commit -m "db: fix support_tickets (add category, arabic status) and support_messages (rename message to body)"
```

---

### Task 3: تصحيح PromoCodesPage.jsx في لوحة الإدارة

**Files:**
- Modify: `admin-dashboard/src/pages/PromoCodesPage.jsx`

- [ ] **Step 1: افتح الملف وتحقق من حقل applicable_plans الحالي**

```bash
grep -n "applicable_plans\|discount_percent\|valid_until\|used_count" admin-dashboard/src/pages/PromoCodesPage.jsx
```

- [ ] **Step 2: تأكد أن الحقول تتطابق مع الـ schema الجديدة**

تحقق أن هذه الحقول موجودة في `insert`/`upsert` عند إنشاء كود جديد:
```javascript
const newCode = {
  code: form.code.toUpperCase(),
  discount_percent: parseInt(form.discount_percent),
  max_uses: parseInt(form.max_uses) || null,
  valid_until: form.valid_until || null,
  applicable_plans: form.applicable_plans || 'all',
  is_active: true,
  used_count: 0
}
```
إذا كانت الحقول تختلف عن هذا، عدّلها لتطابقه.

- [ ] **Step 3: اختبار لوحة الإدارة**

```bash
cd c:\test2\cig4\admin-dashboard && npm run dev
```
افتح `http://localhost:3000/promo-codes`، أنشئ كود جديد وتأكد من حفظه في Supabase.

- [ ] **Step 4: Commit**
```bash
git -C c:\test2\cig4 add admin-dashboard/src/pages/PromoCodesPage.jsx
git -C c:\test2\cig4 commit -m "fix: align PromoCodesPage fields with corrected Supabase schema"
```

---

## المرحلة 2: ربط أكواد الخصم بالتطبيق

### Task 4: إضافة دالة التحقق من كود الخصم في SubscriptionManager.kt

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/core/subscription/SubscriptionManager.kt`

- [ ] **Step 1: إضافة data class للكود**

أضف هذه الـ data class فوق `object SubscriptionManager` في الملف:
```kotlin
data class PromoCodeResult(
    val valid: Boolean,
    val discountPercent: Int = 0,
    val errorMessage: String = ""
)
```

- [ ] **Step 2: إضافة دالة `validatePromoCode` في SubscriptionManager**

أضف هذه الدالة داخل `object SubscriptionManager`:
```kotlin
suspend fun validatePromoCode(code: String, plan: String): PromoCodeResult {
    if (code.isBlank()) return PromoCodeResult(false, errorMessage = "الكود فارغ")
    return withContext(Dispatchers.IO) {
        try {
            val rows = SupabaseClient.fetchRows(
                "promo_codes",
                mapOf("code" to "eq.${code.uppercase()}", "is_active" to "eq.true")
            ) ?: return@withContext PromoCodeResult(false, errorMessage = "تعذر الاتصال")

            val list = com.google.gson.Gson().fromJson<List<Map<String, Any>>>(
                rows, object : com.google.gson.reflect.TypeToken<List<Map<String, Any>>>() {}.type
            )
            if (list.isNullOrEmpty()) return@withContext PromoCodeResult(false, errorMessage = "الكود غير صحيح أو غير فعّال")

            val promo = list[0]
            // التحقق من تاريخ الانتهاء
            val validUntil = promo["valid_until"] as? String
            if (!validUntil.isNullOrBlank()) {
                val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
                val expiry = sdf.parse(validUntil)
                if (expiry != null && expiry.before(java.util.Date())) {
                    return@withContext PromoCodeResult(false, errorMessage = "انتهت صلاحية الكود")
                }
            }
            // التحقق من الحد الأقصى للاستخدام
            val maxUses = (promo["max_uses"] as? Double)?.toInt()
            val usedCount = (promo["used_count"] as? Double)?.toInt() ?: 0
            if (maxUses != null && usedCount >= maxUses) {
                return@withContext PromoCodeResult(false, errorMessage = "تم استنفاد هذا الكود")
            }
            // التحقق من الخطة المسموح بها
            val applicablePlans = promo["applicable_plans"] as? String ?: "all"
            if (applicablePlans != "all" && applicablePlans != plan) {
                return@withContext PromoCodeResult(false, errorMessage = "الكود غير صالح لهذه الخطة")
            }

            val discountPercent = (promo["discount_percent"] as? Double)?.toInt() ?: 0
            PromoCodeResult(true, discountPercent)
        } catch (e: Exception) {
            PromoCodeResult(false, errorMessage = "خطأ: ${e.message}")
        }
    }
}
```

- [ ] **Step 3: التأكد من وجود import لـ withContext**

تأكد أن هذه الـ imports موجودة في أعلى SubscriptionManager.kt:
```kotlin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
```

- [ ] **Step 4: Commit**
```bash
git -C c:\test2\cig4 add app/src/main/java/com/cigshop/accounting/core/subscription/SubscriptionManager.kt
git -C c:\test2\cig4 commit -m "feat: add validatePromoCode() in SubscriptionManager with expiry/usage/plan checks"
```

---

### Task 5: إضافة حقل كود الخصم في شاشة الإعدادات (SettingsScreen.kt)

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/feature/settings/SettingsScreen.kt`

- [ ] **Step 1: إيجاد مكان قسم الاشتراك في SettingsScreen**

```bash
grep -n "الاشتراك\|isFree\|planLabel\|للترقية" app/src/main/java/com/cigshop/accounting/feature/settings/SettingsScreen.kt | head -20
```

- [ ] **Step 2: إضافة state variables قبل الـ Composable**

ابحث عن بداية `SettingsScreen` composable وأضف هذه المتغيرات بعد المتغيرات الموجودة:
```kotlin
var promoCodeInput by remember { mutableStateOf("") }
var promoResult by remember { mutableStateOf<PromoCodeResult?>(null) }
var promoLoading by remember { mutableStateOf(false) }
val coroutineScope = rememberCoroutineScope()
```

- [ ] **Step 3: إضافة UI الكود في قسم الاشتراك**

ابحث عن النص `"⬆️ للترقية تواصل مع المسؤول"` في الشاشة وأضف تحته مباشرة:
```kotlin
Spacer(Modifier.height(12.dp))
Text("🎟️ كود الخصم", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
Spacer(Modifier.height(4.dp))
Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    OutlinedTextField(
        value = promoCodeInput,
        onValueChange = { promoCodeInput = it.uppercase(); promoResult = null },
        placeholder = { Text("أدخل الكود") },
        singleLine = true,
        modifier = Modifier.weight(1f),
        textStyle = MaterialTheme.typography.bodyMedium
    )
    Button(
        onClick = {
            if (promoCodeInput.isNotBlank()) {
                promoLoading = true
                coroutineScope.launch {
                    promoResult = SubscriptionManager.validatePromoCode(promoCodeInput, "free")
                    promoLoading = false
                }
            }
        },
        enabled = !promoLoading
    ) {
        if (promoLoading) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
        else Text("تحقق")
    }
}
promoResult?.let { result ->
    Spacer(Modifier.height(4.dp))
    if (result.valid) {
        Text(
            "✅ كود صالح — خصم ${result.discountPercent}%",
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFF2E7D32)
        )
    } else {
        Text(
            "❌ ${result.errorMessage}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error
        )
    }
}
```

- [ ] **Step 4: إضافة import لـ PromoCodeResult**

تأكد أن هذا الـ import موجود في أعلى SettingsScreen.kt:
```kotlin
import com.cigshop.accounting.core.subscription.PromoCodeResult
```

- [ ] **Step 5: بناء المشروع للتحقق**

```bash
cd c:\test2\cig4 && .\gradlew.bat assembleDebug 2>&1 | Select-String "BUILD|error:"
```
المتوقع: `BUILD SUCCESSFUL`

- [ ] **Step 6: Commit**
```bash
git -C c:\test2\cig4 add app/src/main/java/com/cigshop/accounting/feature/settings/SettingsScreen.kt
git -C c:\test2\cig4 commit -m "feat: add promo code input field in Settings subscription section"
```

---

## المرحلة 3: الإعدادات الديناميكية

### Task 6: جلب حدود الخطط من platform_settings عند بدء التشغيل

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/core/subscription/SubscriptionManager.kt`

- [ ] **Step 1: إضافة دالة `fetchPlatformLimits`**

أضف هذه الدالة داخل `object SubscriptionManager`:
```kotlin
// Dynamic limits fetched from platform_settings
var dynamicFreeLimits: Map<String, Int> = emptyMap()
    private set

suspend fun fetchPlatformLimits() {
    withContext(Dispatchers.IO) {
        try {
            val rows = SupabaseClient.fetchRows(
                "platform_settings",
                mapOf("key" to "eq.limits")
            ) ?: return@withContext

            val list = com.google.gson.Gson().fromJson<List<Map<String, Any>>>(
                rows, object : com.google.gson.reflect.TypeToken<List<Map<String, Any>>>() {}.type
            )
            if (list.isNullOrEmpty()) return@withContext

            val value = list[0]["value"] as? String ?: return@withContext
            val limitsMap = com.google.gson.Gson().fromJson<Map<String, Map<String, Any>>>(
                value, object : com.google.gson.reflect.TypeToken<Map<String, Map<String, Any>>>() {}.type
            )
            val free = limitsMap["free"] ?: return@withContext
            dynamicFreeLimits = mapOf(
                "products" to ((free["products"] as? Double)?.toInt() ?: FREE_MAX_PRODUCTS),
                "transactions" to ((free["transactions"] as? Double)?.toInt() ?: FREE_MAX_TX_PER_MONTH),
                "users" to ((free["users"] as? Double)?.toInt() ?: FREE_MAX_USERS)
            )
        } catch (e: Exception) {
            android.util.Log.w("SubscriptionManager", "fetchPlatformLimits failed: ${e.message}")
        }
    }
}

// Helper getters that use dynamic limits when available
val effectiveMaxProducts: Int get() = dynamicFreeLimits["products"] ?: FREE_MAX_PRODUCTS
val effectiveMaxTx: Int get() = dynamicFreeLimits["transactions"] ?: FREE_MAX_TX_PER_MONTH
val effectiveMaxUsers: Int get() = dynamicFreeLimits["users"] ?: FREE_MAX_USERS
```

- [ ] **Step 2: استبدال الثوابت الصلبة في دوال الفحص**

ابحث عن `canAddProduct`, `canAddTransaction`, `canAddUser` وعدّلها:
```kotlin
fun canAddProduct(): Boolean {
    if (!isFree) return true
    return InventoryStore.products.size < effectiveMaxProducts
}

fun canAddTransaction(): Boolean {
    if (!isFree) return true
    val thisMonth = TransactionStore.transactions.count { tx ->
        val cal = java.util.Calendar.getInstance()
        val txCal = java.util.Calendar.getInstance()
        try {
            val sdf = java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.US)
            txCal.time = sdf.parse(tx.date) ?: return@count false
            txCal.get(java.util.Calendar.MONTH) == cal.get(java.util.Calendar.MONTH) &&
            txCal.get(java.util.Calendar.YEAR) == cal.get(java.util.Calendar.YEAR)
        } catch (_: Exception) { false }
    }
    return thisMonth < effectiveMaxTx
}
```

- [ ] **Step 3: استدعاء `fetchPlatformLimits` في MainActivity**

في `MainActivity.kt` ابحث عن `onCreate` أو مكان استدعاء `fetchFromCloud` وأضف:
```kotlin
lifecycleScope.launch {
    SubscriptionManager.fetchPlatformLimits()
}
```

- [ ] **Step 4: بناء المشروع**
```bash
cd c:\test2\cig4 && .\gradlew.bat assembleDebug 2>&1 | Select-String "BUILD|error:"
```

- [ ] **Step 5: Commit**
```bash
git -C c:\test2\cig4 add app/src/main/java/com/cigshop/accounting/core/subscription/SubscriptionManager.kt
git -C c:\test2\cig4 commit -m "feat: fetch plan limits dynamically from platform_settings with static fallback"
```

---

## المرحلة 4: الدعم الفني

### Task 7: إضافة شاشة الدعم الفني في التطبيق

**Files:**
- Create: `app/src/main/java/com/cigshop/accounting/feature/support/SupportScreen.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/ui/navigation/AppNavigation.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/feature/settings/SettingsScreen.kt`

- [ ] **Step 1: إنشاء SupportScreen.kt**

```kotlin
// app/src/main/java/com/cigshop/accounting/feature/support/SupportScreen.kt
package com.cigshop.accounting.feature.support

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.cigshop.accounting.core.auth.CurrentUser
import com.cigshop.accounting.core.sync.SupabaseClient
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

data class SupportMessage(
    val id: String,
    val ticketId: String,
    val sender: String,   // "user" | "admin"
    val body: String,
    val createdAt: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SupportScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var subject by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("عام") }
    var messageInput by remember { mutableStateOf("") }
    var ticketId by remember { mutableStateOf<String?>(null) }
    var messages by remember { mutableStateOf<List<SupportMessage>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()

    // جلب تذكرة المستخدم الحالية عند فتح الشاشة
    LaunchedEffect(Unit) {
        loading = true
        withContext(Dispatchers.IO) {
            val phone = CurrentUser.ownerPhone
            val rows = SupabaseClient.fetchRows(
                "support_tickets",
                mapOf("user_phone" to "eq.$phone", "order" to "created_at.desc", "limit" to "1")
            )
            if (!rows.isNullOrBlank()) {
                val list = Gson().fromJson<List<Map<String, Any>>>(
                    rows, object : TypeToken<List<Map<String, Any>>>() {}.type
                )
                list?.firstOrNull()?.let { ticket ->
                    ticketId = ticket["id"] as? String
                }
            }
        }
        ticketId?.let { id -> loadMessages(id) { messages = it } }
        loading = false
    }

    // تحديث الرسائل تلقائياً كل 30 ثانية
    LaunchedEffect(ticketId) {
        while (true) {
            kotlinx.coroutines.delay(30_000)
            ticketId?.let { id -> loadMessages(id) { messages = it } }
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size - 1)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("الدعم الفني") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "رجوع")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (ticketId == null) {
                // نموذج إنشاء تذكرة جديدة
                Text("إنشاء تذكرة دعم جديدة", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = { Text("الموضوع") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                // اختيار الفئة
                val categories = listOf("عام", "فني", "مالي")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat) }
                        )
                    }
                }
                OutlinedTextField(
                    value = messageInput,
                    onValueChange = { messageInput = it },
                    label = { Text("رسالتك") },
                    modifier = Modifier.fillMaxWidth().height(120.dp),
                    maxLines = 5
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                Button(
                    onClick = {
                        if (subject.isBlank() || messageInput.isBlank()) {
                            error = "يرجى تعبئة الموضوع والرسالة"
                            return@Button
                        }
                        scope.launch {
                            loading = true
                            error = null
                            withContext(Dispatchers.IO) {
                                val phone = CurrentUser.ownerPhone
                                val name = CurrentUser.name
                                val newId = UUID.randomUUID().toString()
                                val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
                                val now = sdf.format(Date())
                                val ticketJson = """{"id":"$newId","user_phone":"$phone","user_name":"$name","subject":"$subject","category":"$category","status":"مفتوح","created_at":"$now","updated_at":"$now"}"""
                                val ticketOk = SupabaseClient.insertRow("support_tickets", ticketJson)
                                if (ticketOk) {
                                    val msgId = UUID.randomUUID().toString()
                                    val msgJson = """{"id":"$msgId","ticket_id":"$newId","sender":"user","body":"${messageInput.replace("\"", "'")}","created_at":"$now"}"""
                                    SupabaseClient.insertRow("support_messages", msgJson)
                                    ticketId = newId
                                    messages = listOf(SupportMessage(msgId, newId, "user", messageInput, now))
                                    messageInput = ""
                                } else {
                                    error = "فشل إرسال التذكرة، تحقق من الاتصال"
                                }
                            }
                            loading = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !loading
                ) {
                    if (loading) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                    else Text("إرسال التذكرة")
                }
            } else {
                // عرض المحادثة
                Text("التذكرة #${ticketId!!.take(8)}...", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(messages) { msg ->
                        val isUser = msg.sender == "user"
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
                        ) {
                            Card(
                                shape = RoundedCornerShape(
                                    topStart = 12.dp, topEnd = 12.dp,
                                    bottomStart = if (isUser) 12.dp else 2.dp,
                                    bottomEnd = if (isUser) 2.dp else 12.dp
                                ),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                                ),
                                modifier = Modifier.fillMaxWidth(0.75f)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        if (isUser) "أنت" else "👨‍💼 الدعم",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isUser) Color.White.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        msg.body,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (isUser) Color.White else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
                // حقل إرسال رسالة جديدة
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = messageInput,
                        onValueChange = { messageInput = it },
                        placeholder = { Text("اكتب ردك...") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    IconButton(
                        onClick = {
                            if (messageInput.isNotBlank()) {
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
                                        val now = sdf.format(Date())
                                        val msgId = UUID.randomUUID().toString()
                                        val msgJson = """{"id":"$msgId","ticket_id":"${ticketId}","sender":"user","body":"${messageInput.replace("\"", "'")}","created_at":"$now"}"""
                                        if (SupabaseClient.insertRow("support_messages", msgJson)) {
                                            val newMsg = SupportMessage(msgId, ticketId!!, "user", messageInput, now)
                                            messages = messages + newMsg
                                            messageInput = ""
                                        }
                                    }
                                }
                            }
                        }
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, "إرسال", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

private suspend fun loadMessages(ticketId: String, onResult: (List<SupportMessage>) -> Unit) {
    withContext(Dispatchers.IO) {
        val rows = SupabaseClient.fetchRows(
            "support_messages",
            mapOf("ticket_id" to "eq.$ticketId", "order" to "created_at.asc")
        )
        if (!rows.isNullOrBlank()) {
            val list = Gson().fromJson<List<Map<String, Any>>>(
                rows, object : TypeToken<List<Map<String, Any>>>() {}.type
            )
            val result = list?.map { m ->
                SupportMessage(
                    id = m["id"] as? String ?: "",
                    ticketId = m["ticket_id"] as? String ?: "",
                    sender = m["sender"] as? String ?: "user",
                    body = m["body"] as? String ?: "",
                    createdAt = m["created_at"] as? String ?: ""
                )
            } ?: emptyList()
            withContext(Dispatchers.Main) { onResult(result) }
        }
    }
}
```

- [ ] **Step 2: إضافة Route في AppNavigation.kt**

ابحث عن الـ sealed class أو object يعرّف الشاشات:
```kotlin
// في Screen.kt أو AppNavigation.kt
object Support : Screen("support")
```

ثم في NavHost أضف:
```kotlin
composable(Screen.Support.route) {
    SupportScreen(onBack = { navController.popBackStack() })
}
```

- [ ] **Step 3: إضافة زر الدعم في SettingsScreen**

ابحث عن نهاية الأقسام في الإعدادات وأضف:
```kotlin
// في SettingsScreen - قسم الدعم الفني
SettingsSection(title = "الدعم") {
    SettingsItem(
        icon = "💬",
        title = "الدعم الفني",
        subtitle = "تواصل مع فريق الدعم",
        onClick = { onNavigate(Screen.Support.route) }
    )
}
```

- [ ] **Step 4: بناء المشروع**
```bash
cd c:\test2\cig4 && .\gradlew.bat assembleDebug 2>&1 | Select-String "BUILD|error:"
```
المتوقع: `BUILD SUCCESSFUL`

- [ ] **Step 5: Commit**
```bash
git -C c:\test2\cig4 add app/src/main/java/com/cigshop/accounting/feature/support/SupportScreen.kt
git -C c:\test2\cig4 add app/src/main/java/com/cigshop/accounting/ui/navigation/AppNavigation.kt
git -C c:\test2\cig4 add app/src/main/java/com/cigshop/accounting/feature/settings/SettingsScreen.kt
git -C c:\test2\cig4 commit -m "feat: add support ticket screen with ticket creation and message thread"
```

---

### Task 8: إشعار المستخدم عند رد الإدارة

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/core/notifications/AdminNotifWorker.kt`

- [ ] **Step 1: إضافة فحص الردود الجديدة في AdminNotifWorker**

ابحث عن `doWork()` في AdminNotifWorker.kt وأضف هذا الفحص بعد جلب الإشعارات العادية:
```kotlin
// فحص ردود الدعم الفني الجديدة
val phone = prefsRepo.loadAll().shopPhone
if (phone.isNotBlank()) {
    checkSupportReplies(applicationContext, phone)
}
```

ثم أضف هذه الدالة في نفس الكلاس:
```kotlin
private suspend fun checkSupportReplies(context: Context, phone: String) {
    withContext(Dispatchers.IO) {
        try {
            // جلب آخر تذكرة للمستخدم
            val tickets = SupabaseClient.fetchRows(
                "support_tickets",
                mapOf("user_phone" to "eq.$phone", "order" to "updated_at.desc", "limit" to "1")
            ) ?: return@withContext
            val ticketList = com.google.gson.Gson().fromJson<List<Map<String, Any>>>(
                tickets, object : com.google.gson.reflect.TypeToken<List<Map<String, Any>>>() {}.type
            ) ?: return@withContext
            val ticketId = ticketList.firstOrNull()?.get("id") as? String ?: return@withContext

            // جلب آخر رسالة من الإدارة
            val msgs = SupabaseClient.fetchRows(
                "support_messages",
                mapOf("ticket_id" to "eq.$ticketId", "sender" to "eq.admin", "order" to "created_at.desc", "limit" to "1")
            ) ?: return@withContext
            val msgList = com.google.gson.Gson().fromJson<List<Map<String, Any>>>(
                msgs, object : com.google.gson.reflect.TypeToken<List<Map<String, Any>>>() {}.type
            ) ?: return@withContext
            val lastAdminMsg = msgList.firstOrNull() ?: return@withContext

            val lastMsgId = lastAdminMsg["id"] as? String ?: return@withContext
            val lastSeenSupportMsgId = prefsRepo.getLastSeenSupportMessageId()

            if (lastMsgId != lastSeenSupportMsgId) {
                val body = lastAdminMsg["body"] as? String ?: "رد جديد من الدعم الفني"
                NotificationHelper.showNotification(context, 9999, "💬 رد من الدعم الفني", body)
                prefsRepo.setLastSeenSupportMessageId(lastMsgId)
            }
        } catch (e: Exception) {
            android.util.Log.w("AdminNotifWorker", "checkSupportReplies: ${e.message}")
        }
    }
}
```

- [ ] **Step 2: إضافة `getLastSeenSupportMessageId` و `setLastSeenSupportMessageId` في UserPreferencesRepository**

أضف هذا في `UserPreferencesRepository.kt`:
```kotlin
// في companion object
val LAST_SUPPORT_MSG_ID_KEY = stringPreferencesKey("last_support_msg_id")

// دوال القراءة والكتابة
suspend fun getLastSeenSupportMessageId(): String =
    context.dataStore.data.first()[LAST_SUPPORT_MSG_ID_KEY] ?: ""

suspend fun setLastSeenSupportMessageId(id: String) {
    context.dataStore.edit { it[LAST_SUPPORT_MSG_ID_KEY] = id }
}
```

- [ ] **Step 3: بناء المشروع**
```bash
cd c:\test2\cig4 && .\gradlew.bat assembleDebug 2>&1 | Select-String "BUILD|error:"
```

- [ ] **Step 4: بناء APK نهائي**
```bash
cd c:\test2\cig4 && .\gradlew.bat clean assembleDebug 2>&1 | Select-String "BUILD|error:"
Copy-Item "app\build\outputs\apk\debug\app-debug.apk" "CIGShop-debug.apk" -Force
```

- [ ] **Step 5: Commit نهائي**
```bash
git -C c:\test2\cig4 add -A
git -C c:\test2\cig4 commit -m "feat: notify user on admin support reply via AdminNotifWorker

Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

## ملخص الملفات المُعدَّلة

| الملف | التعديل |
|-------|---------|
| `docs/supabase_migration_2026_04_16_promo.sql` | جديد — إصلاح promo_codes schema |
| `docs/supabase_migration_2026_04_16_support.sql` | جديد — إصلاح support schema |
| `admin-dashboard/src/pages/PromoCodesPage.jsx` | مزامنة الحقول مع الـ schema الجديدة |
| `core/subscription/SubscriptionManager.kt` | دالة validatePromoCode + fetchPlatformLimits |
| `feature/settings/SettingsScreen.kt` | حقل كود الخصم + زر الدعم الفني |
| `feature/support/SupportScreen.kt` | جديد — شاشة الدعم الفني كاملة |
| `ui/navigation/AppNavigation.kt` | إضافة route للدعم الفني |
| `core/notifications/AdminNotifWorker.kt` | إشعار عند رد الإدارة |
| `core/preferences/UserPreferencesRepository.kt` | مفتاح last_support_msg_id |
