# Security, Configuration & Architecture Remediation Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** تأمين تطبيق **متجري** ولوحة تحكم الإدارة وقاعدة بيانات Supabase بالكامل، مع إزالة الأسرار المضمنة في الكود، وتقوية التشفير والتخزين المحلي، وتنظيف المستودع، وتفكيك الملفات المتضخمة تدريجياً دون كسر الوظائف الحالية.

**Architecture:** تنقسم الخطة إلى أربع مراحل مستقلة قابلة للتنفيذ والتحقق بالتسلسل: (1) إزالة الأسرار المضمنة وتنظيف المستودع، (2) تأمين لوحة تحكم الإدارة وقاعدة البيانات عبر Supabase Auth وRow Level Security (RLS)، (3) تقوية الأمان المحلي في تطبيق الأندرويد (تشفير كلمات المرور، التوقيت الثابت، حماية التخزين المحلي، وبناء JSON آمن)، (4) تفكيك الملفات الضخمة وإزالة التبعيات غير المستخدمة وزيادة التغطية الاختبارية.

**Tech Stack:** Kotlin 2.1.20, Jetpack Compose, Gradle KTS, AndroidX Security/Keystore (أو AES-GCM محلي), Gson, JUnit 4, React 18, Vite 5, Supabase (Auth + PostgreSQL RLS).

**Spec:** بناءً على نتائج الفحص الشامل للمستودع بتاريخ 2026-12-31 (`README.md`, `app/build.gradle.kts`, `docs/supabase_fresh_schema.sql`, `admin-dashboard/`, `UserAccountStore.kt`, `StorePersistence.kt`, `SupabaseClient.kt`).

## Global Constraints

- الحفاظ على دعم اللغة العربية (RTL) والعملة الافتراضية (`ILS` / `₪`).
- الحفاظ على نمط **Offline-First**؛ يجب ألا يتوقف التطبيق عند انقطاع الإنترنت.
- عدم كسر الحسابات الحالية عند ترقية خوارزمية التشفير (ترقية تدريجية عند تسجيل الدخول مع إغلاق مسار النص الصريح بعد الترحيل أو تقييده بوضوح).
- عدم رفع أي مفاتيح API حقيقية أو ملفات `.env` أو `local.properties` إلى Git.
- كل مهمة تنتهي باختبار أو أمر تحقق صريح وCommit مستقل.

## Review Focus

- **تطبيقات قديمة بمستخدمين محفوظين بنظام `v2:` أو `sha256:`**: يجب أن تنجح عملية تسجيل الدخول وتتم الترقية تلقائياً إلى `v3:` (PBKDF2) دون فقدان الجلسة.
- **غياب `local.properties` أو متغيرات `.env` عند البناء**: يجب أن يفشل البناء برسالة واضحة (في Vite) أو يعمل بقيمة فارغة آمنة مع إيقاف المزامنة بلطف (في Android) بدلاً من انهيار التطبيق.
- **مستخدم من متجر A يحاول قراءة أو تعديل صفوف متجر B عبر Supabase REST**: يجب أن ترفض سياسات RLS العملية (0 صفوف أو HTTP 401/403).
- **انتهاء جلسة المدير في `admin-dashboard` أو محاولة التلاعب بـ `localStorage`**: يجب أن يُعاد توجيه المستخدم تلقائياً إلى شاشة الدخول وأن تُرفض أي طلبات API.
- **مدخلات JSON خاصة في `upsertSync` (علامات تنصيص أو `\n` أو أحرف عربية)**: يجب أن يتم ترميزها بشكل صحيح عبر Gson بدلاً من الدمج النصي اليدوي.

---

### Task 1: تنظيف المستودع وإخراج مخرجات البناء من Git

**Files:**
- Modify: `.gitignore`
- Delete: `fix_expenses.py`
- Remove from Git tracking: `admin-dashboard/dist/`
- Create: `.github/workflows/` (لا، خارج النطاق حالياً — YAGNI)

**Interfaces:**
- Produces: مستودع نظيف لا يتتبع ملفات البناء أو `.env` أو الملفات الفارغة.

- [ ] **Step 1: التحقق من الملفات المستهدفة بالتنظيف**

Run: `ls -la fix_expenses.py && git ls-files admin-dashboard/dist | head -n 5`
Expected: وجود `fix_expenses.py` بحجم `0` بايت، ووجود ملفات متتبعة داخل `admin-dashboard/dist/`.

- [ ] **Step 2: حذف `fix_expenses.py` وتحديث `.gitignore`**

أضف إلى `.gitignore`:
```gitignore
# Environment files
.env
.env.*
!.env.example

# Admin Dashboard build output & deps
admin-dashboard/node_modules/
admin-dashboard/dist/
```
واحذف `fix_expenses.py` وأزل تتبع `admin-dashboard/dist` من Git دون حذف الملفات المحلية:
```bash
git rm fix_expenses.py
git rm -r --cached admin-dashboard/dist
```

- [ ] **Step 3: التحقق من نظافة `git status`**

Run: `git status -s`
Expected: حذف `fix_expenses.py` و`admin-dashboard/dist/*` وتعديل `.gitignore` فقط.

- [ ] **Step 4: Commit**

```bash
git add .gitignore
git commit -m "chore: remove empty script and untrack admin-dashboard dist and env files"
```

---

### Task 2: إزالة مفاتيح Supabase المضمنة من تطبيق Android ولوحة الإدارة

**Files:**
- Modify: `app/build.gradle.kts:11-25`
- Modify: `admin-dashboard/src/supabaseClient.js`
- Create: `admin-dashboard/.env.example`
- Create: `local.properties.example`

**Interfaces:**
- Produces:
  - `BuildConfig.SUPABASE_URL` و`BuildConfig.SUPABASE_KEY` تُقرأ من `local.properties` أو متغيرات البيئة `SUPABASE_URL` / `SUPABASE_KEY` في `app/build.gradle.kts`.
  - `supabase` في `admin-dashboard/src/supabaseClient.js` يعتمد على `import.meta.env.VITE_SUPABASE_URL` و`import.meta.env.VITE_SUPABASE_ANON_KEY`.

- [ ] **Step 1: تحديث `app/build.gradle.kts` لقراءة القيم من `local.properties` أو البيئة**

في أعلى `app/build.gradle.kts` أضف تحميل `java.util.Properties` من `rootProject.file("local.properties")` مع fallback إلى `System.getenv(...)` ثم سلسلة فارغة `""` (مع طباعة تحذير Gradle عند الغياب).

- [ ] **Step 2: إنشاء `local.properties.example` و`admin-dashboard/.env.example`**

```properties
# local.properties.example
SUPABASE_URL=https://YOUR_PROJECT.supabase.co
SUPABASE_KEY=YOUR_SUPABASE_ANON_OR_PUBLISHABLE_KEY
```

```env
# admin-dashboard/.env.example
VITE_SUPABASE_URL=https://YOUR_PROJECT.supabase.co
VITE_SUPABASE_ANON_KEY=YOUR_SUPABASE_ANON_OR_PUBLISHABLE_KEY
```

- [ ] **Step 3: تحديث `admin-dashboard/src/supabaseClient.js`**

استبدل القيم الثابتة بـ `import.meta.env.VITE_SUPABASE_URL` و`import.meta.env.VITE_SUPABASE_ANON_KEY` مع رمي خطأ واضح إذا كان أي منهما مفقوداً:
```js
import { createClient } from '@supabase/supabase-js'

const supabaseUrl = import.meta.env.VITE_SUPABASE_URL
const supabaseKey = import.meta.env.VITE_SUPABASE_ANON_KEY

if (!supabaseUrl || !supabaseKey) {
  throw new Error('Missing VITE_SUPABASE_URL or VITE_SUPABASE_ANON_KEY environment variables')
}

export const supabase = createClient(supabaseUrl, supabaseKey)
```

- [ ] **Step 4: التحقق من عدم بقاء أي مفتاح حقيقي داخل ملفات الكود**

Run: `rg -n "sb_publishable_|fazkschktvqzvcvgtmrw" app/ admin-dashboard/src/`
Expected: لا توجد أي نتائج.

- [ ] **Step 5: Commit**

```bash
git add app/build.gradle.kts admin-dashboard/src/supabaseClient.js admin-dashboard/.env.example local.properties.example
git commit -m "security: externalize Supabase URL and keys to env and local.properties"
```

> **ملاحظة تشغيلية:** بعد إزالة المفاتيح من الكود، يُنصح بتدوير (Rotate) مفتاح Supabase القديم من لوحة Supabase إن كان المستودع عاماً.

---

### Task 3: تفعيل Row Level Security (RLS) وسياسات العزل في Supabase

**Files:**
- Create: `docs/supabase_migration_rls_auth.sql`
- Modify: `docs/supabase_fresh_schema.sql:255-292`

**Interfaces:**
- Produces:
  - جدول/عمود ربط `owner_uid uuid` أو جدول `admin_users(user_id uuid primary key)` لتحديد مدراء المنصة عبر `auth.uid()`.
  - دالة مساعدة `public.is_platform_admin() returns boolean`.
  - سياسات RLS مفعّلة على جميع الجداول السبعة عشر بدلاً من `DISABLE ROW LEVEL SECURITY`.

- [ ] **Step 1: تصميم ملف الترحيل `docs/supabase_migration_rls_auth.sql`**

تضمين ما يلي:
1. إنشاء جدول `public.admin_users (user_id uuid PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE, created_at timestamptz NOT NULL DEFAULT now())`.
2. إنشاء دالة `public.is_platform_admin()` (`SECURITY DEFINER`, `SET search_path = public`) تتحقق من وجود `auth.uid()` في `public.admin_users`.
3. تفعيل RLS (`ALTER TABLE ... ENABLE ROW LEVEL SECURITY;`) على جميع الجداول الـ 17.
4. سياسات الوصول:
   - `platform_settings`, `promo_codes`, `subscriptions`, `audit_log`: قراءة/كتابة كاملة لـ `public.is_platform_admin()` فقط (مع قراءة محدودية لـ `subscriptions` لصاحب الاشتراك عند توثيقه).
   - `notifications`: قراءة للمستخدم الموثق إذا كانت عامة (`target_all = true`) أو موجهة لرقمه؛ والكتابة للـ admin فقط.
   - `support_tickets` / `support_messages`: للمستخدم صاحب التذكرة أو `public.is_platform_admin()`.
   - جداول المتاجر (`transactions`, `transaction_line_items`, `expenses`, `products`, `parties`, `payments`, `deliveries`, `delivery_line_items`): إضافة `owner_uid uuid REFERENCES auth.users(id)` وسياسة `USING (owner_uid = auth.uid() OR public.is_platform_admin())` مع `WITH CHECK`.
   - منع القراءة والكتابة تماماً عن المستخدم غير الموثق (`anon`).

- [ ] **Step 2: تحديث `docs/supabase_fresh_schema.sql`**

استبدل قسم `Step 3: Disable RLS on all tables` باستدعاء/تضمين نفس سياسات `ENABLE ROW LEVEL SECURITY` حتى يطابق الملف ما هو موثق في `README.md`.

- [ ] **Step 3: التحقق يدوياً من SQL**

- مراجعة عدم وجود أي `DISABLE ROW LEVEL SECURITY` متبقٍ:
  Run: `rg -n "DISABLE ROW LEVEL SECURITY" docs/supabase_fresh_schema.sql docs/supabase_migration_rls_auth.sql`
  Expected: لا توجد نتائج.
- تطبيق الترحيل على مشروع Supabase اختباري والتحقق من رفض استعلامات `anon` غير الموثقة (HTTP 401 أو مصفوفة فارغة).

- [ ] **Step 4: Commit**

```bash
git add docs/supabase_migration_rls_auth.sql docs/supabase_fresh_schema.sql
git commit -m "security: enable RLS and define tenant/admin policies for all Supabase tables"
```

---

### Task 4: استبدال مصادقة لوحة تحكم الإدارة بـ Supabase Auth الحقيقية

**Files:**
- Modify: `admin-dashboard/src/pages/LoginPage.jsx`
- Modify: `admin-dashboard/src/App.jsx`
- Modify: `admin-dashboard/src/components/Layout.jsx` (أو `Sidebar.jsx` لإضافة زر تسجيل الخروج الصحيح)

**Interfaces:**
- Consumes: `supabase` من `admin-dashboard/src/supabaseClient.js`، وجدول `public.admin_users` ودالة `public.is_platform_admin()` من Task 3.
- Produces: جلسة مصادقة حقيقية (`session`) عبر `supabase.auth.signInWithPassword({ email, password })` و`supabase.auth.onAuthStateChange(...)`.

- [ ] **Step 1: إعادة كتابة `LoginPage.jsx`**

- إزالة `ADMIN_PASSWORD_DEFAULT` تماماً.
- إزالة أي استعلام إلى `platform_settings` من أجل `admin_password`.
- إضافة حقلي `email` و`password` واستدعاء `supabase.auth.signInWithPassword({ email, password })`.
- التحقق بعد الدخول عبر `supabase.rpc('is_platform_admin')`؛ إذا لم يكن المستخدم مديراً، يتم استدعاء `supabase.auth.signOut()` وعرض رسالة `"هذا الحساب لا يملك صلاحية مدير المنصة"`.

- [ ] **Step 2: تحديث `App.jsx` لإدارة الجلسة عبر Supabase Auth**

- إزالة `localStorage.getItem('admin_auth') === 'true'`.
- استخدام `useEffect` مع `supabase.auth.getSession()` و`supabase.auth.onAuthStateChange(...)` للتحقق من وجود جلسة صالحة والتحقق من `is_platform_admin`.
- عرض حالة تحميل بسيطة أثناء فحص الجلسة لمنع الوميض.

- [ ] **Step 3: تحديث زر تسجيل الخروج**

استدعاء `await supabase.auth.signOut()` بدلاً من `localStorage.removeItem('admin_auth')`.

- [ ] **Step 4: التحقق من البناء وعدم وجود بقايا `admin_auth` أو كلمة المرور الافتراضية**

Run: `rg -n "cigshop2026|admin_auth|ADMIN_PASSWORD_DEFAULT" admin-dashboard/src/`
Expected: لا توجد نتائج.

Run (بعد إعداد `.env` محلياً): `npm --prefix admin-dashboard run build`
Expected: نجاح البناء دون أخطاء.

- [ ] **Step 5: Commit**

```bash
git add admin-dashboard/src/pages/LoginPage.jsx admin-dashboard/src/App.jsx admin-dashboard/src/components/
git commit -m "security: replace hardcoded admin login with Supabase Auth session"
```

---

### Task 5: تقوية تجزئة كلمات المرور (PBKDF2) والمقارنة ثابتة الزمن في Android

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/core/auth/UserAccountStore.kt:12-58,163-181`
- Modify: `app/src/test/java/com/cigshop/accounting/security/PasswordSecurityTest.kt`

**Interfaces:**
- Produces:
  - `UserAccountStore.hashPassword(plain: String): String` بصيغة `v3:<iterations>:<saltHex>:<hashHex>` باستخدام `PBKDF2WithHmacSHA256` (مثلاً `120_000` دورة، `256` بت).
  - `UserAccountStore.verifyPassword(plain: String, stored: String): Boolean` تستخدم `MessageDigest.isEqual(...)` لمقارنة البايتات بزمن ثابت، مع دعم التحقق والترقية التلقائية من `v2:` و`sha256:`.

- [ ] **Step 1: كتابة اختبارات الفشل الجديدة في `PasswordSecurityTest.kt`**

أضف اختبارات لـ:
- `hashPassword produces v3 PBKDF2 format` (يبدأ بـ `v3:120000:` ويتكون من 4 أجزاء).
- `verifyPassword validates v3 PBKDF2 hash correctly`.
- `verifyPassword rejects malformed v3 hash safely`.
- `verifyPassword still validates legacy v2 salted sha256 hash`.

- [ ] **Step 2: تشغيل الاختبار للتأكد من فشله**

Run: `./gradlew testDebugUnitTest --tests "com.cigshop.accounting.security.PasswordSecurityTest"`
Expected: FAIL لأن الصيغة الحالية `v2:`.

- [ ] **Step 3: تنفيذ `PBKDF2WithHmacSHA256` و`MessageDigest.isEqual` في `UserAccountStore.kt`**

- استخدم `javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")` و`javax.crypto.spec.PBEKeySpec`.
- استبدل `==` بـ `MessageDigest.isEqual(computedBytes, expectedBytes)` في مسارات `v3:` و`v2:` و`sha256:`.
- في `findByCredentials`: ترقية أي حساب لا يبدأ بـ `v3:` تلقائياً إلى `v3:`.
- إزالة دعم النص الصريح (`return stored == plain`) أو حصره في flag ترحيل مؤقت غير مفعل في الإنتاج.

- [ ] **Step 4: تشغيل الاختبارات للتأكد من نجاحها**

Run: `./gradlew testDebugUnitTest --tests "com.cigshop.accounting.security.PasswordSecurityTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/core/auth/UserAccountStore.kt app/src/test/java/com/cigshop/accounting/security/PasswordSecurityTest.kt
git commit -m "security: upgrade password hashing to PBKDF2 with constant-time comparison"
```

---

### Task 6: تأمين `SupabaseClient.kt` وإلغاء الدمج النصي اليدوي لـ JSON

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/core/sync/SupabaseClient.kt:24-49,311-343`
- Create: `app/src/test/java/com/cigshop/accounting/sync/SupabasePayloadBuilderTest.kt`

**Interfaces:**
- Produces:
  - دالة `SupabaseClient.buildSyncPayload(id: String, dataJson: String): String` (internal/public) تستخدم `com.google.gson.JsonObject` و`JsonParser.parseString(dataJson)`.
  - دالة `SupabaseClient.encodeFilterValue(value: String): String` لإزالة أخطاء الترميز في `fetchSync` و`fetchRows` و`deleteRow`.
  - دعم تمرير `Authorization: Bearer <accessToken>` ديناميكياً من جلسة المستخدم عند تفعيل Supabase Auth (مع fallback إلى `apiKey` فقط للعمليات العامة مثل تسجيل الدخول).

- [ ] **Step 1: كتابة اختبار الوحدة `SupabasePayloadBuilderTest.kt`**

```kotlin
@Test
fun `buildSyncPayload escapes special characters in id and embeds valid json`() {
    val payload = SupabaseClient.buildSyncPayload("""store"1\test""", """{"name":"متجر الأمل"}""")
    val obj = JsonParser.parseString(payload).asJsonObject
    assertEquals("""store"1\test""", obj.get("id").asString)
    assertEquals("متجر الأمل", obj.getAsJsonObject("data").get("name").asString)
}
```

- [ ] **Step 2: تشغيل الاختبار للتأكد من فشله**

Run: `./gradlew testDebugUnitTest --tests "com.cigshop.accounting.sync.SupabasePayloadBuilderTest"`
Expected: FAIL (`buildSyncPayload` غير معرّفة).

- [ ] **Step 3: تنفيذ `buildSyncPayload` وتحديث `upsertSync` و`fetchSync`**

- استبدل بناء JSON اليدوي في `upsertSync` بـ `buildSyncPayload(id, dataJson)`.
- مرّر `id` في `fetchSync` عبر `URLEncoder.encode(id, "UTF-8")`.
- أضف مساعد `applyAuthHeaders(conn: HttpURLConnection)` لتوحيد ترويسات `apikey` و`Authorization` بدلاً من تكرارها في 10 دوال.

- [ ] **Step 4: تشغيل الاختبار للتأكد من نجاحه**

Run: `./gradlew testDebugUnitTest --tests "com.cigshop.accounting.sync.SupabasePayloadBuilderTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/core/sync/SupabaseClient.kt app/src/test/java/com/cigshop/accounting/sync/SupabasePayloadBuilderTest.kt
git commit -m "refactor(sync): build sync JSON safely with Gson and unify request headers"
```

---

### Task 7: تشفير التخزين المحلي في `StorePersistence.kt`

**Files:**
- Create: `app/src/main/java/com/cigshop/accounting/core/persistence/LocalCrypto.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/core/persistence/StorePersistence.kt:66-99`
- Test: `app/src/test/java/com/cigshop/accounting/persistence/StorePersistenceTest.kt` (اختبار طبقة التشفير/فك التشفير)

**Interfaces:**
- Produces:
  - `LocalCrypto.encrypt(plainText: String, keyBytes: ByteArray): ByteArray` و`LocalCrypto.decrypt(cipherBytes: ByteArray, keyBytes: ByteArray): String` باستخدام `AES/GCM/NoPadding` مع IV عشوائي (12 بايت).
  - مفتاح التشفير يُولَّد ويُحفظ داخل `AndroidKeyStore` على الجهاز.
  - توافق رجعي: إذا كان الملف المحفوظ يبدأ بـ `{` أو `[` (JSON قديم غير مشفر)، يُقرأ تلقائياً ويُعاد حفظه مشفراً عند أول عملية حفظ.

- [ ] **Step 1: كتابة اختبار الوحدة لدالة التشفير**

التحقق من:
- تشفير نص عربي يعطي مخرجات لا تحتوي على النص الأصلي.
- فك التشفير يعيد النص الأصلي مطابقاً تماماً.
- فك التشفير بمفتاح خاطئ يرمي استثناءً بدلاً من إرجاع نص مشوّه.

- [ ] **Step 2: تنفيذ `LocalCrypto.kt`**

استخدام `javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")` مع tag length = 128 bit، وتخزين `[12-byte IV][ciphertext+tag]`.

- [ ] **Step 3: دمج التشفير في `StorePersistence.save` و`StorePersistence.load`**

- إضافة بادئة ثنائية/نصية واضحة مثل `ENCv1:` للتمييز بين الملفات المشفرة والملفات القديمة.
- الحفاظ على الكتابة الذرية عبر ملف `.tmp` ثم `renameTo`.

- [ ] **Step 4: تشغيل اختبارات الوحدة**

Run: `./gradlew testDebugUnitTest --tests "com.cigshop.accounting.persistence.StorePersistenceTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/core/persistence/ app/src/test/java/com/cigshop/accounting/persistence/
git commit -m "security: encrypt local store_data JSON files with AES-GCM"
```

---

### Task 8: تفكيك الملفات الضخمة وتنظيف التبعيات غير المستخدمة

**Files:**
- Modify: `gradle/libs.versions.toml` (إزالة تعريفات `room` غير المستخدمة إذا لم يُعتمد الانتقال إليها حالياً)
- Refactor (على مراحل صغيرة):
  - `app/src/main/java/com/cigshop/accounting/feature/settings/SettingsScreen.kt` (**2,632** سطراً) → تقسيم إلى:
    - `SettingsScreen.kt` (الهيكل والتنقل بين الأقسام)
    - `SettingsStore.kt` (الحالة والتخزين)
    - `UserManagementSection.kt`
    - `PermissionsSection.kt`
    - `BackupSyncSection.kt`
    - `AppearanceSection.kt`
  - `app/src/main/java/com/cigshop/accounting/feature/transactions/TransactionsScreen.kt` (**1,754** سطراً) → تقسيم إلى:
    - `TransactionsScreen.kt`
    - `TransactionWizardDialog.kt`
    - `TransactionListItem.kt`
    - `TransactionFilters.kt`

**Interfaces:**
- Produces: نفس الواجهات العامة `SettingsScreen(...)` و`TransactionsScreen(...)` و`SettingsStore` دون أي تغيير في السلوك.

- [ ] **Step 1: التحقق من عدم استخدام `room` في المشروع**

Run: `rg -n "room-|libs\.room|androidx\.room" app/`
Expected: لا توجد نتائج.

- [ ] **Step 2: إزالة إدخالات `room` و`ksp` غير المستخدمة من `gradle/libs.versions.toml`**

- [ ] **Step 3: تقسيم `SettingsScreen.kt` ثم `TransactionsScreen.kt` إلى ملفات مركزة**

يُنقل كل قسم إلى ملف مستقل داخل نفس الحزمة لتقليل التغييرات على الـ imports، مع إبقاء كل ملف أقل من 400-500 سطر.

- [ ] **Step 4: تشغيل البناء والاختبارات بعد كل تقسيم**

Run: `./gradlew testDebugUnitTest && ./gradlew assembleDebug`
Expected: نجاح التجميع ونجاح جميع اختبارات الوحدة.

- [ ] **Step 5: Commit**

```bash
git add gradle/libs.versions.toml app/src/main/java/com/cigshop/accounting/feature/settings/ app/src/main/java/com/cigshop/accounting/feature/transactions/
git commit -m "refactor: remove unused Room entries and split monolithic screens"
```

---

## ملخص ترتيب التنفيذ

| المرحلة | المهام | الأولوية | الهدف |
|---|---|---|---|
| **المرحلة 1** | Task 1, Task 2 | عاجلة جداً | تنظيف المستودع وإزالة الأسرار المضمنة |
| **المرحلة 2** | Task 3, Task 4 | حرجة (أمان السحابة) | تفعيل RLS واستبدال مصادقة لوحة الإدارة بـ Supabase Auth |
| **المرحلة 3** | Task 5, Task 6, Task 7 | عالية (أمان التطبيق) | PBKDF2 + تشفير محلي AES-GCM + بناء JSON آمن |
| **المرحلة 4** | Task 8 | متوسطة (صيانة) | تفكيك الشاشات الضخمة وإزالة التبعيات غير المستخدمة |
