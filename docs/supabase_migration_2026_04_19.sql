-- ══════════════════════════════════════════════════════════════
-- ترحيل قاعدة البيانات: أعمدة جديدة + تفعيل أمان RLS
-- التاريخ: 2026-04-19
-- ⚠️ نفّذ هذا الملف في Supabase SQL Editor
-- ⚠️ آمن للتشغيل أكثر من مرة (IF NOT EXISTS / DROP IF EXISTS)
-- ══════════════════════════════════════════════════════════════


-- ┌─────────────────────────────────────────────┐
-- │  الجزء 1: إضافة الأعمدة الجديدة            │
-- └─────────────────────────────────────────────┘

-- expenses — المصروفات المتكررة ومتغيرة القيمة
ALTER TABLE expenses ADD COLUMN IF NOT EXISTS is_recurring BOOLEAN DEFAULT false;
ALTER TABLE expenses ADD COLUMN IF NOT EXISTS recurring_frequency TEXT;
ALTER TABLE expenses ADD COLUMN IF NOT EXISTS last_generated TEXT;
ALTER TABLE expenses ADD COLUMN IF NOT EXISTS is_variable_amount BOOLEAN DEFAULT false;

-- products — باركود متعدد + صورة + سعر التكلفة
ALTER TABLE products ADD COLUMN IF NOT EXISTS extra_barcodes TEXT DEFAULT '';
ALTER TABLE products ADD COLUMN IF NOT EXISTS image_url TEXT;
ALTER TABLE products ADD COLUMN IF NOT EXISTS cost_price TEXT;

-- users — ربط المستخدمين بالمالك
ALTER TABLE users ADD COLUMN IF NOT EXISTS owner_phone TEXT;


-- ┌─────────────────────────────────────────────┐
-- │  الجزء 2: تفعيل RLS على جميع الجداول       │
-- └─────────────────────────────────────────────┘

ALTER TABLE transactions ENABLE ROW LEVEL SECURITY;
ALTER TABLE transaction_line_items ENABLE ROW LEVEL SECURITY;
ALTER TABLE expenses ENABLE ROW LEVEL SECURITY;
ALTER TABLE products ENABLE ROW LEVEL SECURITY;
ALTER TABLE parties ENABLE ROW LEVEL SECURITY;
ALTER TABLE payments ENABLE ROW LEVEL SECURITY;
ALTER TABLE deliveries ENABLE ROW LEVEL SECURITY;
ALTER TABLE delivery_line_items ENABLE ROW LEVEL SECURITY;
ALTER TABLE audit_log ENABLE ROW LEVEL SECURITY;
ALTER TABLE users ENABLE ROW LEVEL SECURITY;
ALTER TABLE app_sync ENABLE ROW LEVEL SECURITY;
ALTER TABLE subscriptions ENABLE ROW LEVEL SECURITY;
ALTER TABLE notifications ENABLE ROW LEVEL SECURITY;
ALTER TABLE support_tickets ENABLE ROW LEVEL SECURITY;
ALTER TABLE support_messages ENABLE ROW LEVEL SECURITY;
ALTER TABLE platform_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE promo_codes ENABLE ROW LEVEL SECURITY;


-- ┌─────────────────────────────────────────────┐
-- │  الجزء 3: سياسات جداول البيانات الرئيسية    │
-- │  (owner_phone مطلوب للكتابة)                │
-- └─────────────────────────────────────────────┘

-- دالة مساعدة: تطبيق سياسات موحدة لجدول بيانات متجر
CREATE OR REPLACE FUNCTION create_tenant_policies(tbl TEXT) RETURNS VOID AS $$
BEGIN
  -- حذف السياسات القديمة إن وُجدت
  EXECUTE format('DROP POLICY IF EXISTS anon_select ON %I', tbl);
  EXECUTE format('DROP POLICY IF EXISTS anon_insert ON %I', tbl);
  EXECUTE format('DROP POLICY IF EXISTS anon_update ON %I', tbl);
  EXECUTE format('DROP POLICY IF EXISTS anon_delete ON %I', tbl);

  -- القراءة: مسموحة (التطبيق يفلتر بـ owner_phone في الطلب)
  EXECUTE format('CREATE POLICY anon_select ON %I FOR SELECT TO anon USING (true)', tbl);

  -- الإدراج: يجب أن يحتوي على owner_phone غير فارغ
  EXECUTE format('CREATE POLICY anon_insert ON %I FOR INSERT TO anon WITH CHECK (owner_phone IS NOT NULL AND owner_phone != '''')', tbl);

  -- التحديث: يجب الحفاظ على owner_phone
  EXECUTE format('CREATE POLICY anon_update ON %I FOR UPDATE TO anon USING (true) WITH CHECK (owner_phone IS NOT NULL AND owner_phone != '''')', tbl);

  -- الحذف: مسموح
  EXECUTE format('CREATE POLICY anon_delete ON %I FOR DELETE TO anon USING (true)', tbl);
END;
$$ LANGUAGE plpgsql;

-- تطبيق على جداول البيانات الرئيسية (9 جداول)
SELECT create_tenant_policies('transactions');
SELECT create_tenant_policies('transaction_line_items');
SELECT create_tenant_policies('expenses');
SELECT create_tenant_policies('products');
SELECT create_tenant_policies('parties');
SELECT create_tenant_policies('payments');
SELECT create_tenant_policies('deliveries');
SELECT create_tenant_policies('delivery_line_items');
SELECT create_tenant_policies('audit_log');

-- تنظيف الدالة المساعدة
DROP FUNCTION create_tenant_policies(TEXT);


-- ┌─────────────────────────────────────────────┐
-- │  الجزء 4: سياسات جدول users                 │
-- └─────────────────────────────────────────────┘
DROP POLICY IF EXISTS anon_select ON users;
DROP POLICY IF EXISTS anon_insert ON users;
DROP POLICY IF EXISTS anon_update ON users;
DROP POLICY IF EXISTS anon_delete ON users;

CREATE POLICY anon_select ON users FOR SELECT TO anon USING (true);
CREATE POLICY anon_insert ON users FOR INSERT TO anon WITH CHECK (true);
CREATE POLICY anon_update ON users FOR UPDATE TO anon USING (true) WITH CHECK (true);
CREATE POLICY anon_delete ON users FOR DELETE TO anon USING (true);


-- ┌─────────────────────────────────────────────┐
-- │  الجزء 5: سياسات جدول app_sync              │
-- └─────────────────────────────────────────────┘
DROP POLICY IF EXISTS anon_select ON app_sync;
DROP POLICY IF EXISTS anon_insert ON app_sync;
DROP POLICY IF EXISTS anon_update ON app_sync;

CREATE POLICY anon_select ON app_sync FOR SELECT TO anon USING (true);
CREATE POLICY anon_insert ON app_sync FOR INSERT TO anon WITH CHECK (true);
CREATE POLICY anon_update ON app_sync FOR UPDATE TO anon USING (true) WITH CHECK (true);


-- ┌─────────────────────────────────────────────┐
-- │  الجزء 6: سياسات الاشتراكات والدعم          │
-- └─────────────────────────────────────────────┘
DROP POLICY IF EXISTS anon_select ON subscriptions;
DROP POLICY IF EXISTS anon_insert ON subscriptions;
DROP POLICY IF EXISTS anon_update ON subscriptions;

CREATE POLICY anon_select ON subscriptions FOR SELECT TO anon USING (true);
CREATE POLICY anon_insert ON subscriptions FOR INSERT TO anon WITH CHECK (true);
CREATE POLICY anon_update ON subscriptions FOR UPDATE TO anon USING (true) WITH CHECK (true);

-- تذاكر الدعم
DROP POLICY IF EXISTS anon_select ON support_tickets;
DROP POLICY IF EXISTS anon_insert ON support_tickets;
DROP POLICY IF EXISTS anon_update ON support_tickets;

CREATE POLICY anon_select ON support_tickets FOR SELECT TO anon USING (true);
CREATE POLICY anon_insert ON support_tickets FOR INSERT TO anon WITH CHECK (true);
CREATE POLICY anon_update ON support_tickets FOR UPDATE TO anon USING (true) WITH CHECK (true);

-- رسائل الدعم
DROP POLICY IF EXISTS anon_select ON support_messages;
DROP POLICY IF EXISTS anon_insert ON support_messages;

CREATE POLICY anon_select ON support_messages FOR SELECT TO anon USING (true);
CREATE POLICY anon_insert ON support_messages FOR INSERT TO anon WITH CHECK (true);

-- الإشعارات (قراءة فقط)
DROP POLICY IF EXISTS anon_select ON notifications;
CREATE POLICY anon_select ON notifications FOR SELECT TO anon USING (true);


-- ┌─────────────────────────────────────────────┐
-- │  الجزء 7: جداول للقراءة فقط (حماية كاملة)  │
-- └─────────────────────────────────────────────┘

-- إعدادات المنصة: القراءة فقط للتطبيق
DROP POLICY IF EXISTS anon_read_only ON platform_settings;
CREATE POLICY anon_read_only ON platform_settings FOR SELECT TO anon USING (true);
-- ⛔ لا توجد سياسة INSERT/UPDATE/DELETE = ممنوع التعديل من التطبيق

-- أكواد الخصم: القراءة فقط للتطبيق
DROP POLICY IF EXISTS anon_read_only ON promo_codes;
CREATE POLICY anon_read_only ON promo_codes FOR SELECT TO anon USING (true);
-- ⛔ لا توجد سياسة INSERT/UPDATE/DELETE = ممنوع التعديل من التطبيق


-- ══════════════════════════════════════════════════════════════
-- ✅ تم! الآن:
-- • جداول البيانات: تتطلب owner_phone للكتابة
-- • platform_settings + promo_codes: قراءة فقط (محمية من التعديل)
-- • جميع الجداول: RLS مُفعّل
-- ══════════════════════════════════════════════════════════════
