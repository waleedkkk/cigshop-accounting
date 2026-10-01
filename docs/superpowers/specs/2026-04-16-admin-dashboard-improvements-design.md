# تحسينات لوحة تحكم الإدارة — مواصفات تنفيذية

> المحور 2 من خطة التطوير الشاملة

---

## السياق

لوحة التحكم الحالية (React 18 + Vite + Recharts + Supabase) تغطي: لوحة إحصائيات، إدارة مشتركين، تفعيل يدوي، أكواد خصم، تحليلات، إشعارات، سجل نشاط، دعم فني، إعدادات. تم إعادة تصميم الصفحة الرئيسية والشريط الجانبي بنمط MaterialUIUX مع تجاوب كامل.

**المشاكل المكتشفة:** لا pagination في أي صفحة، لا error handling، لا تأكيد للعمليات الخطرة، لا حالات تحميل أثناء العمليات المجمعة، رسائل النجاح لا تختفي، تصدير CSV محدود.

---

## التحسين 2.1: صفحة إدارة المستخدمين التفصيلية

### ما هو
صفحة جديدة `/users` تعرض بيانات مستخدمي التطبيق (جدول `users`) بشكل منفصل عن المشتركين (جدول `subscriptions`). تُظهر: معلومات الحساب، عدد المعاملات، حجم المبيعات، آخر نشاط، حالة المزامنة.

### لماذا
حالياً `SubscribersPage` تعرض فقط بيانات الاشتراكات. لا توجد طريقة لرؤية المستخدمين الذين سجلوا ولم يشتركوا، أو رؤية بيانات استخدامهم الفعلي للتطبيق.

### المتطلبات
- جدول بكل المستخدمين من `users` مع بحث بالهاتف/الاسم
- لكل مستخدم: الهاتف، الاسم، الدور، تاريخ التسجيل، آخر مزامنة (من `app_sync.updated_at`)
- عمود "الاشتراك" يعرض حالة الاشتراك الحالي (badge) من join مع `subscriptions`
- عمود "إحصائيات" يعرض عدد المنتجات/المعاملات من `app_sync.data` (JSON blob)
- Pagination: 25 مستخدم في الصفحة
- تصدير CSV

### الملفات
- **جديد:** `src/pages/UsersPage.jsx`
- **تعديل:** `src/components/Sidebar.jsx` (إضافة رابط)
- **تعديل:** `src/App.jsx` (إضافة route)
- **تعديل:** `src/hooks/useSubscriptions.js` (إضافة `useUsersDetailed` hook)

### هيكل البيانات
```javascript
// useUsersDetailed hook
const { data } = await supabase
  .from('users')
  .select('*, subscriptions!user_phone(plan, status, end_date)')
  .order('created_at', { ascending: false })
  .range(offset, offset + 24)
```

---

## التحسين 2.2: لوحة مراقبة حية (Realtime)

### ما هو
تفعيل Supabase Realtime على الصفحة الرئيسية والدعم الفني: تحديث تلقائي للإحصائيات والتذاكر بدون refresh.

### لماذا
حالياً يجب إعادة تحميل الصفحة لرؤية البيانات الجديدة. هذا مزعج خصوصاً في صفحة الدعم الفني.

### المتطلبات
- `DashboardPage`: تحديث تلقائي كل 30 ثانية (polling بسيط — أسهل من Realtime channels)
- `SupportPage`: اشتراك Realtime على `support_messages` و `support_tickets` لتحديث فوري عند وصول رسالة
- مؤشر بصري "● متصل" / "○ غير متصل" في الشريط العلوي

### الملفات
- **تعديل:** `src/pages/DashboardPage.jsx` (إضافة auto-refresh interval)
- **تعديل:** `src/pages/SupportPage.jsx` (إضافة Supabase Realtime subscription)
- **تعديل:** `src/components/Layout.jsx` (مؤشر الاتصال)
- **جديد:** `src/hooks/useRealtime.js` (hook عام للـ Realtime)

### التقنية
```javascript
// useRealtime hook
export function useRealtime(table, callback) {
  useEffect(() => {
    const channel = supabase
      .channel(`${table}-changes`)
      .on('postgres_changes', { event: '*', schema: 'public', table }, callback)
      .subscribe()
    return () => supabase.removeChannel(channel)
  }, [table])
}
```

---

## التحسين 2.3: تصدير التقارير PDF

### ما هو
زر تصدير PDF في صفحات التحليلات والمشتركين والإحصائيات.

### لماذا
التصدير الحالي CSV فقط في صفحة المشتركين. التقارير PDF مطلوبة للطباعة والأرشفة.

### المتطلبات
- إضافة مكتبة `jspdf` + `jspdf-autotable` (خفيفة، تدعم العربية)
- زر "تصدير PDF" في: DashboardPage, AnalyticsPage, SubscribersPage
- التقرير يحتوي: عنوان + تاريخ + جدول البيانات + ملخص
- دعم الخط العربي (Tajawal يحتاج تضمين كـ base64 font)

### الملفات
- **جديد:** `src/utils/pdfExport.js` (helper لإنشاء PDF)
- **تعديل:** `src/pages/AnalyticsPage.jsx`, `DashboardPage.jsx`, `SubscribersPage.jsx` (زر تصدير)
- **تبعية:** `npm install jspdf jspdf-autotable`

### ملاحظة مهمة
دعم العربية في jspdf يتطلب تحميل خط مخصص. البديل: استخدام `html2canvas` + `jspdf` لتصوير الصفحة كصورة وتحويلها لـ PDF (أبسط ويدعم RTL تلقائياً).

**القرار:** استخدام `html2canvas` + `jspdf` لأنه أبسط ويدعم RTL بدون تعقيدات.

---

## التحسين 2.4: إشعارات المتصفح (Web Push)

### ما هو
إشعارات في المتصفح عند وصول تذكرة دعم جديدة أو اشتراك جديد.

### لماذا
المدير لا يعرف بوصول تذكرة أو اشتراك إلا عند فتح اللوحة. الإشعارات تحل هذه المشكلة.

### المتطلبات
- طلب إذن الإشعارات عند أول دخول
- إشعار عند: تذكرة دعم جديدة، اشتراك جديد، رسالة دعم جديدة
- الإشعار يعرض: العنوان + نص مختصر
- الضغط على الإشعار يفتح الصفحة المعنية
- تعمل فقط عندما تكون اللوحة مفتوحة في المتصفح (لا حاجة لـ Service Worker)

### الملفات
- **جديد:** `src/utils/browserNotifications.js` (طلب إذن + إرسال إشعار)
- **تعديل:** `src/hooks/useRealtime.js` (ربط الإشعارات بأحداث Realtime)
- **تعديل:** `src/components/Layout.jsx` (طلب الإذن عند التحميل)

### التقنية
```javascript
// Browser Notification API (بسيط، بدون Service Worker)
export function sendBrowserNotification(title, body, onClick) {
  if (Notification.permission === 'granted') {
    const n = new Notification(title, { body, icon: '/favicon.ico' })
    if (onClick) n.onclick = onClick
  }
}
```

---

## التحسين 2.5: صفحة إدارة المحتوى

### ما هو
صفحة `/content` لإدارة النصوص الديناميكية: رسالة الترحيب، شروط الاستخدام، سياسة الخصوصية، رسائل الإشعارات الافتراضية.

### لماذا
حالياً النصوص مكتوبة في كود التطبيق. أي تغيير يتطلب تحديث التطبيق.

### المتطلبات
- تخزين في `platform_settings` بمفتاح `content`
- محرر نصوص بسيط (textarea) لكل قسم:
  - رسالة الترحيب (يظهرها التطبيق للمستخدم الجديد)
  - شروط الاستخدام
  - سياسة الخصوصية
  - قالب إشعار التجديد
  - قالب إشعار العروض
- حفظ إلى Supabase
- التطبيق يقرأها من `platform_settings` عند التحميل

### الملفات
- **جديد:** `src/pages/ContentPage.jsx`
- **تعديل:** `src/components/Sidebar.jsx`, `src/App.jsx` (إضافة route)

### هيكل البيانات
```json
{
  "key": "content",
  "value": {
    "welcome_message": "مرحباً بك في متجري...",
    "terms_of_service": "...",
    "privacy_policy": "...",
    "renewal_template": "مرحباً {name}، اشتراكك ينتهي في {date}...",
    "offer_template": "عرض خاص! احصل على خصم {discount}%..."
  }
}
```

---

## التحسين 2.6: تحسين صفحة المشتركين

### ما هو
إضافة pagination، فلاتر تاريخ، ترتيب بالأعمدة، تأكيد للعمليات الخطرة، رسائل خطأ واضحة.

### لماذا
الصفحة الحالية تحمل كل المشتركين دفعة واحدة (بطيء مع بيانات كثيرة)، لا فلاتر تاريخ، لا تأكيد عند الحذف، رسائل الخطأ غير واضحة.

### المتطلبات
- **Pagination:** 25 صف في الصفحة مع أزرار السابق/التالي
- **فلاتر تاريخ:** من-إلى لتاريخ الاشتراك
- **ترتيب:** الضغط على عنوان العمود يرتب تصاعدي/تنازلي
- **تأكيد:** dialog تأكيد قبل الحذف وتغيير الحالة
- **حالات التحميل:** spinner أثناء العمليات
- **رسائل خطأ:** عرض رسائل Supabase الفعلية (عربي)
- **رسائل تختفي:** رسائل النجاح تختفي بعد 3 ثوانٍ

### الملفات
- **تعديل:** `src/pages/SubscribersPage.jsx`
- **تعديل:** `src/hooks/useSubscriptions.js` (إضافة pagination params)
- **جديد:** `src/components/ConfirmDialog.jsx` (مكون تأكيد قابل للاستخدام)
- **جديد:** `src/components/Pagination.jsx` (مكون pagination)

---

## التحسين 2.7: الوضع الليلي (Dark Mode)

### ما هو
زر تبديل Light/Dark في الشريط الجانبي أو العلوي.

### لماذا
تحسين تجربة الاستخدام الليلي وتقليل إجهاد العين.

### المتطلبات
- CSS variables مزدوجة: `:root` (light) و `[data-theme="dark"]` (dark)
- زر تبديل في Sidebar (أسفل القائمة)
- حفظ التفضيل في localStorage
- تطبيق على كل المكونات (بطاقات، جداول، خلفيات، نصوص)

### المتغيرات الجديدة (Dark)
```css
[data-theme="dark"] {
  --primary: #e3f2fd;
  --primary-light: #90caf9;
  --bg: #121212;
  --card: #1e1e1e;
  --text: #e0e0e0;
  --text-secondary: #999;
  --border: #333;
}
```

### الملفات
- **تعديل:** `src/styles/global.css` (متغيرات dark)
- **تعديل:** `src/components/Sidebar.jsx` (زر تبديل)
- **جديد:** `src/hooks/useTheme.js` (hook لإدارة الثيم)

---

## مكونات مشتركة جديدة

### ConfirmDialog
```
مكون modal بسيط: عنوان + رسالة + زر تأكيد + زر إلغاء
يُستخدم في: حذف مشترك، تغيير حالة، عمليات مجمعة
```

### Pagination
```
أزرار: الأول | السابق | [أرقام الصفحات] | التالي | الأخير
يعرض: "عرض 1-25 من 150"
```

### StatusMessage
```
مكون رسالة نجاح/خطأ يختفي تلقائياً بعد 3 ثوانٍ
ألوان: أخضر (نجاح)، أحمر (خطأ)، برتقالي (تحذير)
```

---

## ترتيب التنفيذ المقترح

```
1. global.css + dark mode متغيرات  ← أساس لكل شيء
2. المكونات المشتركة (ConfirmDialog, Pagination, StatusMessage)
3. useRealtime + browserNotifications hooks
4. تحسين SubscribersPage (2.6) ← أكبر تأثير
5. صفحة المستخدمين (2.1)
6. صفحة المحتوى (2.5)
7. Realtime في Dashboard + Support (2.2)
8. تصدير PDF (2.3)
9. إشعارات المتصفح (2.4)
10. Dark Mode toggle (2.7)
```

---

## التبعيات الجديدة

```bash
npm install jspdf html2canvas
```

لا حاجة لمكتبات إضافية — Supabase Realtime مدمج في `@supabase/supabase-js`.

---

> **الخطوة التالية:** بعد موافقة المستخدم، يتم إنشاء خطة تنفيذ تفصيلية لكل تحسين عبر مهارة writing-plans.
