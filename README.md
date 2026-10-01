# متجري (CigShop Accounting) 🏪📊
### نظام المحاسبة ونقاط البيع الذكي لإدارة المتاجر الصغيرة والمتوسطة
**Modern Android POS & Accounting System built with Jetpack Compose & Supabase**

---

[![Kotlin](https://img.shields.io/badge/Kotlin-2.1.20-7F52FF.svg?style=flat&logo=kotlin)](https://kotlinlang.org)
[![Android Gradle Plugin](https://img.shields.io/badge/AGP-8.11.0-3DDC84.svg?style=flat&logo=android)](https://developer.android.com)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-1.6.8-4285F4.svg?style=flat&logo=jetpackcompose)](https://developer.android.com/jetpack/compose)
[![Material 3](https://img.shields.io/badge/Material%203-1.2.1-795548.svg?style=flat)](https://m3.material.io)
[![Supabase](https://img.shields.io/badge/Backend-Supabase-3ECF8E.svg?style=flat&logo=supabase)](https://supabase.com)
[![License](https://img.shields.io/badge/License-Proprietary-red.svg?style=flat)]()

---

## 📖 نظرة عامة (Overview)

**متجري** هو تطبيق أندرويد متكامل ومصمم خصيصاً لتلبية احتياجات أصحاب المتاجر والمشاريع التجارية (نقاط البيع، المحاسبة، تتبع الديون، إدارة المخزون، وإصدار الفواتير). يتميز التطبيق بالعمل في وضع عدم الاتصال أولاً (**Offline-First**) مع مزامنة سحابية مرنة وفورية عبر منصة **Supabase**، وواجهة عصرية تفاعلية بالكامل مبنية بأحدث معايير **Jetpack Compose** وموجهة بالكامل للغة العربية (RTL First).

---

## ✨ المميزات الرئيسية (Key Features)

### 1. 📊 لوحة التحكم والإحصائيات الفورية (Dashboard)
- إحصائيات يومية وشهرية مباشرة للمبيعات، المشتريات، المصروفات، وصافي الأرباح.
- تنبيهات الديون المستحقة والمتأخرة.
- رصد المنتجات ذات المخزون المنخفض مع مؤشرات مرئية.

### 2. 🧾 نقاط البيع وإدارة الفواتير (POS & Invoicing)
- تسجيل عمليات البيع والشراء والمرتجعات بسلاسة فائقة.
- دعم الدفع الفوري (نقدي/بطاقة)، الدفع الآجل (ذمم)، والدفعات الجزئية مع جدول زمني للسداد.
- توليد فواتير احترافية بصيغة **PDF** متوافقة مع متطلبات الطباعة الحرارية والمشاركة المباشرة.
- دعم الخصومات (نسبة مئوية أو مبلغ ثابت) وحساب الضرائب.

### 3. 📦 إدارة المخزون والمستودعات (Inventory Management)
- دعم مرن لطرق البيع: بالقطعة، بالعلبة/الكرتون، أو بالوزن (كيلو / جرام).
- دعم ماسح الباركود باستخدام كاميرا الهاتف عبر **Google ML Kit Barcode Scanning**.
- حساب تلقائي لمتوسط تكلفة البضاعة المباعة (COGS) وهوامش الربح لكل منتج.

### 4. 👥 إدارة العملاء والموردين والديون (CRM & Ledgers)
- كشوف حسابات مالية تفصيلية لكل عميل ومورد توضح رصيد الحساب وسجل السداد.
- تحديد سقوف الائتمان (Credit Limit).
- إرسال تذكيرات بالديون المستحقة بضغطة زر واحدة عبر **WhatsApp** أو **SMS**.

### 5. 💸 إدارة المصروفات والمصروفات الدورية (Expenses Automation)
- تصنيف المصروفات (إيجار، رواتب، كهرباء، صيانة... إلخ) مع إمكانية إضافة تصنيفات مخصصة.
- جدولة وتوليد تلقائي للمصروفات المتكررة (Recurring Expenses) دورياً في بداية كل فترة.

### 6. 🔐 الأمان وإدارة الصلاحيات المتقدمة (Security & RBAC)
- نظام أدوار دقيق متعدد المستويات:
  - 👑 **سوبر أدمن (Super Admin)**: صلاحيات كاملة وإدارة مستخدمي النظام.
  - 👔 **مدير (Manager)**: إدارة العمليات والمخزون والتعديل.
  - 🧮 **محاسب (Accountant)**: المعاملات، التقارير المالية، والمزامنة.
  - 🏷️ **بائع / كاشير (Seller)**: إصدار الفواتير وتسجيل الدفعات.
  - 👁️ **مشاهد (Viewer)**: عرض البيانات فقط دون إمكانية التعديل.
- قفل التطبيق عبر **رمز PIN** أو **البصمة الحيوية (Biometric Authentication)**.
- تشفير قوي لكلمات المرور باستخدام **SHA-256 مع Salt عشوائي 16-byte** مع ترقية تلقائية آمنة.

### 7. ☁️ العمل بدون اتصال والمزامنة السحابية (Offline-First Sync)
- التطبيق يعمل بنسبة 100% بدون إنترنت ويخزن البيانات محلياً.
- مزامنة خلفية مجدولة وفورية مع قواعد بيانات **Supabase (PostgreSQL)** عند توفر الاتصال.
- رصد تلقائي لحالة الشبكة مع شريط تنبيه ذكي.

---

## 🏗️ البنية البرمجية والتقنيات (Architecture & Tech Stack)

| المجال | التقنية المستخدمة |
|---|---|
| **اللغة (Language)** | [Kotlin](https://kotlinlang.org/) (JVM 17 Target) |
| **واجهة المستخدم (UI)** | [Jetpack Compose](https://developer.android.com/jetpack/compose) + [Material Design 3](https://m3.material.io/) |
| **التنقل (Navigation)** | Navigation Compose |
| **البرمجة غير المتزامنة** | Coroutines & Flows & StateFlow |
| **التخزين المحلي (Local Storage)** | Jetpack DataStore Preferences + Optimized Reactive Memory Stores |
| **السحابة وقواعد البيانات (Backend)** | [Supabase](https://supabase.com/) (PostgreSQL REST API + Realtime) |
| **معالجة الباركود** | Google ML Kit Barcode Scanning + CameraX |
| **المصادقة الحيوية** | AndroidX Biometric API |
| **المهام المجدولة** | AndroidX WorkManager |
| **التقارير والمستندات** | Android Native PdfDocument Generator |
| **الاختبارات (Testing)** | JUnit 4 + Kotlinx Coroutines Test |

---

## 📁 هيكلية المشروع (Project Structure)

```text
cigshop-accounting/
├── app/
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/com/cigshop/accounting/
│   │   │   │   ├── core/
│   │   │   │   │   ├── auth/          # إدارة المستخدمين، الجلسات، والتشفير (Salted Hashing)
│   │   │   │   │   ├── config/        # إعدادات النظام وقيم البناء الافتراضية
│   │   │   │   │   ├── crash/         # معالجة وتقارير الأعطال (CrashHandler)
│   │   │   │   │   ├── data/          # مخازن البيانات التفاعلية (Stores: Transactions, Inventory, etc.)
│   │   │   │   │   ├── expenses/      # منطق المصروفات الدورية
│   │   │   │   │   ├── i18n/          # تنسيق العملات والأرقام والنصوص العربية
│   │   │   │   │   ├── model/         # نماذج البيانات والـ Enums الأساسية
│   │   │   │   │   ├── notifications/ # إشعارات النظام وجدولة المهام (WorkScheduler)
│   │   │   │   │   ├── persistence/   # آلية حفظ البيانات المحلية المؤمّنة
│   │   │   │   │   ├── preferences/   # مستودع تفضيلات المستخدم (DataStore)
│   │   │   │   │   ├── security/      # سياسات الأذونات والصلاحيات (PermissionPolicy)
│   │   │   │   │   ├── subscription/  # إدارة خطط الاشتراك والميزات
│   │   │   │   │   └── sync/          # المزامنة السحابية مع Supabase والاتصال
│   │   │   │   ├── feature/           # شاشات الميزات (Dashboard, POS, Inventory, Reports, Settings...)
│   │   │   │   ├── ui/                # المكونات، الثيمات، الألوان، والملاحة
│   │   │   │   ├── CigShopApp.kt      # كلاس التطبيق الرئيسي (Application Initializer)
│   │   │   │   └── MainActivity.kt    # نقطة الدخول وتهيئة واجهات Compose
│   │   └── test/                      # اختبارات الوحدة (Unit Tests)
│   └── build.gradle.kts               # إعدادات موديول التطبيق والتبعيات
├── docs/                              # توثيق قواعد البيانات ومخططات SQL
├── gradle/                            # ملفات Gradle ومخطط الإصدارات (libs.versions.toml)
└── README.md                          # دليل المشروع التوثيقي
```

---

## 🚀 البدء والتشغيل (Getting Started)

### المتطلبات المسبقة:
- **Android Studio** (نسخة Ladybug 2024.2.1 أو أحدث موصى بها).
- **JDK 17** مثبت ومحدد كـ Gradle JDK.
- جهاز بنظام **Android 8.0 (API 26)** أو أحدث.

### خطوات التثبيت:

1. **استنساخ المستودع (Clone repository):**
   ```bash
   git clone https://github.com/waleedkkk/cigshop-accounting.git
   cd cigshop-accounting
   ```

2. **إعداد الاتصال بـ Supabase (اختياري للمزامنة):**
   - قم بإنشاء مشروع جديد على [Supabase](https://supabase.com).
   - نفذ ملفات الترحيل الموجودة في مجلد `docs/` (`supabase_fresh_schema.sql`).
   - قم بتحديث مفاتيح الاتصال في `app/build.gradle.kts`:
     ```kotlin
     buildConfigField("String", "SUPABASE_URL", "\"YOUR_SUPABASE_URL\"")
     buildConfigField("String", "SUPABASE_KEY", "\"YOUR_SUPABASE_ANON_KEY\"")
     ```

3. **تشغيل الاختبارات والتأكد من الصحة:**
   ```bash
   ./gradlew testDebugUnitTest
   ```

4. **بناء وتثبيت التطبيق على الجهاز/المحاكي:**
   ```bash
   ./gradlew assembleDebug
   ```

---

## 🧪 الاختبارات والجودة (Testing & Quality)

المشروع مزود بحزمة اختبارات وحدوية تغطي العمليات الحيوية:
- **أمان كلمات المرور (`PasswordSecurityTest`)**: التحقق من عشوائية الـ Salt، وصحة التشفير، والترقية التلقائية.
- **سياسة الصلاحيات (`PermissionPolicyTest`)**: التحقق من دقة وصول كل دور وظيفي للمهام المسموحة فقط.
- **تنسيق العملات (`MoneyFormatterTest`)**: اختبار عرض العملة (شيكل ILS) وفصل الأرقام وإخفاء الأصفار العشرية.
- **إعدادات ومفردات النظام (`BuildDefaultsTest` & `DomainEnumsTest`)**.

لتشغيل الاختبارات:
```bash
./gradlew testDebugUnitTest --info
```

---

## 🔒 الأمان وحماية البيانات (Security & Privacy)

- **حماية التخزين المحلي**: لا يتم حفظ كلمات المرور بنص صريح إطلاقاً.
- **تشفير كلمات المرور**: تشفير أحادي الاتجاه يعتمد على خوارزمية SHA-256 مع **Salt ديناميكي عشوائي لكل مستخدم** لمنع هجمات Rainbow Table.
- **تأمين الوصول الفيزيائي**: دعم القفل التلقائي للشاشة عبر الـ PIN والبصمة الحيوية عند مغادرة التطبيق.
- **صلاحيات الوصول لقاعدة البيانات**: تطبيق سياسات حماية الصفوف (**Row Level Security - RLS**) في Supabase لضمان عزل بيانات كل مستخدم ومتجر تماماً عن الآخرين.

---

## 📄 الترخيص (License)

جميع الحقوق محفوظة للمطور © 2026.
All rights reserved.
