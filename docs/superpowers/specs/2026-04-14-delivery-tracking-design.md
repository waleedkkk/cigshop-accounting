# تصميم ميزة تتبع التوصيلات — Delivery Tracking

**التاريخ:** 2026-04-14  
**الحالة:** مُعتمد  
**الفرع:** `codex/p0-arabic-rtl-shekel`

---

## ملخص

إضافة نظام تتبع مواعيد توصيل البضائع للزبائن في تطبيق "متجري". يتيح للمستخدم إنشاء طلبات توصيل مستقلة أو مرتبطة بمعاملات بيع، مع تنبيهات قبل الموعد وعند التأخير.

## النطاق

- تتبع توصيلات المبيعات للزبائن فقط (لا استلام من موردين)
- ربط اختياري بمعاملة بيع موجودة
- عرض كقائمة + تقويم شهري
- تنبيهات قبل الموعد وعند التأخير
- مزامنة كاملة مع Supabase

---

## 1. نموذج البيانات

### DeliveryItem

```kotlin
data class DeliveryItem(
    val id: String,                     // UUID فريد
    val date: String,                   // تاريخ التسليم المطلوب (yyyy-MM-dd)
    val partyId: String,                // معرف الزبون
    val partyName: String,              // اسم الزبون (denormalized)
    val partyPhone: String,             // رقم هاتف الزبون للتواصل السريع
    val address: String,                // عنوان التوصيل
    val driverName: String,             // اسم السائق
    val deliveryCost: BigDecimal,       // تكلفة التوصيل
    val status: String,                 // "معلق" | "تم" | "ملغي"
    val notes: String,                  // ملاحظات
    val transactionId: String?,         // ربط اختياري بمعاملة بيع
    val items: List<DeliveryLineItem>,  // قائمة المنتجات المطلوب توصيلها
    val updatedAt: Long                 // timestamp للمزامنة (LWW)
)
```

### DeliveryLineItem

```kotlin
data class DeliveryLineItem(
    val id: String,             // UUID فريد
    val deliveryId: String,     // معرف التوصيل الأب
    val productId: String,
    val productName: String,
    val quantity: Int,
    val unit: String            // "قطعة" أو "غرام"
)
```

### حالات التسليم

| الحالة | الوصف |
|--------|-------|
| `معلق` | التسليم منتظر ولم يتم بعد (الحالة الافتراضية) |
| `تم` | تم التسليم بنجاح |
| `ملغي` | تم إلغاء التسليم |

---

## 2. التخزين (DeliveryStore)

### المحلي

```kotlin
object DeliveryStore {
    private const val STORE_KEY = "deliveries"
    val deliveries = mutableStateListOf<DeliveryItem>()

    fun persist() { StorePersistence.save(STORE_KEY, deliveries.toList()) }
    fun loadFromDisk() { /* نفس نمط TransactionStore */ }
    fun mergeRemote(remote: List<DeliveryItem>) { /* LWW merge */ }
}
```

- ملف: `deliveries.json`
- يتبع نفس نمط `TransactionStore` و `ExpenseStore`
- دوال: `add()`, `update()`, `remove()`, `findById()`, `findByParty()`, `findByDate()`, `findPending()`, `findOverdue()`

### Supabase Schema

```sql
-- جدول التوصيلات
CREATE TABLE deliveries (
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

-- عناصر التوصيل
CREATE TABLE delivery_items (
    id TEXT PRIMARY KEY,
    delivery_id TEXT NOT NULL DEFAULT '',
    product_id TEXT NOT NULL DEFAULT '',
    product_name TEXT NOT NULL DEFAULT '',
    quantity INT NOT NULL DEFAULT 0,
    unit TEXT NOT NULL DEFAULT 'قطعة'
);
```

### المزامنة

- إضافة `pushAllDeliveries()` و `fetchAllDeliveries()` في `SupabaseSyncService`
- إضافة `deliveryToJson()` و `deliveryLineItemToJson()` للتحويل
- دمج في `CloudSyncManager.push()` و `pullFromTables()`
- Conflict Resolution: Last-Write-Wins (LWW) بناءً على `updatedAt` — نفس المنطق الموجود

---

## 3. واجهة المستخدم

### 3.1 شاشة التوصيلات الرئيسية (DeliveriesScreen)

**الوصول:** زر في Dashboard (ليس تبويب سفلي)

**العناصر:**
- شريط علوي: "التوصيلات 🚚" + أيقونة تبديل (قائمة ↔ تقويم)
- فلتر حالة: `FilterChips` — الكل | معلق | تم | ملغي
- فلتر تاريخ: نفس `DateFilterChips` الموجود (اليوم، الأسبوع، الشهر، مخصص)

**عرض القائمة:**
- بطاقات مرتبة حسب التاريخ (الأقرب أولاً)
- كل بطاقة: اسم الزبون، التاريخ، العنوان (مقتصر)، الحالة (ملونة)
  - معلق = برتقالي
  - تم = أخضر
  - ملغي = رمادي
- بطاقات متأخرة تعرض مؤشر أحمر "متأخر"
- ضغط على البطاقة يفتح التفاصيل

**عرض التقويم:**
- شبكة شهرية بسيطة
- نقاط ملونة على الأيام التي فيها توصيلات (لون حسب الحالة)
- ضغط على يوم يعرض قائمة التوصيلات لذلك اليوم

**زر FAB:** إضافة توصيل جديد

### 3.2 شاشة إضافة/تعديل التسليم

**الحقول:**
1. **اختيار زبون** — Dropdown من `PartyStore.customers`
   - يملأ `partyPhone` و `address` تلقائياً من بيانات الزبون
2. **ربط بمعاملة** (اختياري) — Dropdown يعرض معاملات الزبون المحدد
   - عند الربط: يسحب `lineItems` من المعاملة كمنتجات التسليم
3. **إضافة منتجات يدوياً** — اختيار من `InventoryStore.products` + كمية
4. **تاريخ التسليم** — Date picker
5. **اسم السائق** — حقل نص حر
6. **تكلفة التوصيل** — حقل رقمي (بالعملة المحددة)
7. **ملاحظات** — حقل نص متعدد الأسطر

**أزرار:**
- حفظ / إلغاء
- في وضع التعديل: تغيير الحالة (تم / ملغي)

### 3.3 تكامل مع Dashboard

- إضافة بطاقة "التوصيلات القادمة" في الـ Dashboard
  - عدد التوصيلات المعلقة لليوم والأسبوع
  - ضغط يفتح `DeliveriesScreen`
- زر في قائمة الأزرار السريعة (FAB actions) إن وجدت

---

## 4. الإشعارات

### DeliveryAlertWorker

- `WorkManager` PeriodicWorkRequest يومي (كل 24 ساعة)
- يفحص التسليمات المعلقة:
  - **تنبيه مبكر:** التسليمات المقررة غداً — إشعار "لديك X توصيلات غداً"
  - **تنبيه تأخير:** التسليمات المتأخرة (تاريخ < اليوم وحالة = معلق) — إشعار "لديك X توصيلات متأخرة!"

### قناة الإشعار

- قناة جديدة: `delivery_alerts` — "تنبيهات التوصيل"
- تُسجل في `NotificationHelper.createChannels()`

---

## 5. التنقل والصلاحيات

### التنقل

- إضافة `Screen.Deliveries` في `Screen.kt`
  - `route = "deliveries"`, `label = "التوصيلات"`
- دخول من Dashboard (زر/بطاقة)
- لا يُضاف في bottom navigation

### الصلاحيات

| الدور | إنشاء | تعديل | حذف | عرض |
|-------|-------|-------|-----|-----|
| SUPER_ADMIN | ✅ | ✅ | ✅ | ✅ |
| MANAGER | ✅ | ✅ | ✅ | ✅ |
| ACCOUNTANT | ❌ | ❌ | ❌ | ✅ |
| SELLER | ✅ | ✅ | ❌ | ✅ |
| VIEWER | ❌ | ❌ | ❌ | ✅ |

- إضافة `canManageDeliveries` و `canViewDeliveries` في `PermissionPolicy`

---

## 6. الملفات المطلوب إنشاؤها/تعديلها

### ملفات جديدة:
1. `model/DeliveryItem.kt` — نموذج البيانات
2. `core/data/DeliveryStore.kt` — التخزين والعمليات
3. `feature/deliveries/DeliveriesScreen.kt` — الشاشة الرئيسية (قائمة + تقويم)
4. `feature/deliveries/DeliveryFormScreen.kt` — إضافة/تعديل
5. `core/notifications/DeliveryAlertWorker.kt` — الإشعارات
6. `docs/supabase_migration_2026_04_14.sql` — Supabase migration

### ملفات تحتاج تعديل:
1. `ui/navigation/Screen.kt` — إضافة Screen.Deliveries
2. `MainActivity.kt` — تسجيل الشاشة الجديدة + navigation + worker
3. `feature/dashboard/DashboardScreen.kt` — إضافة بطاقة التوصيلات + زر دخول
4. `core/sync/SupabaseSyncService.kt` — دوال push/fetch للتوصيلات
5. `core/sync/CloudSyncManager.kt` — دمج التوصيلات في sync
6. `core/notifications/NotificationHelper.kt` — قناة إشعار جديدة
7. `core/auth/PermissionPolicy.kt` — صلاحيات التوصيل
8. `model/DomainEnums.kt` — إضافة DeliveryStatus enum (اختياري)

---

## 7. ملاحظات تقنية

- **YAGNI:** لا نضيف multi-branch، لا GPS tracking، لا real-time driver tracking — هذه ميزات مستقبلية
- **الأنماط:** نتبع نفس أنماط الكود الموجودة (singleton stores, JSON persistence, LWW sync, Compose M3)
- **RTL:** كل الشاشات تدعم RTL تلقائياً (Compose M3 + CompositionLocalLayoutDirection)
- **العملة:** تكلفة التوصيل تستخدم نفس إعدادات العملة من UserPreferencesRepository
- **Audit:** تسجيل عمليات الإنشاء/التعديل/الحذف في AuditLogStore
