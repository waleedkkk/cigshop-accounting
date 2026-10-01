-- ╔══════════════════════════════════════════════════════════════╗
-- ║  متجري (CIGShop) - إعداد قاعدة البيانات الكامل             ║
-- ║  شغّل هذا الملف في Supabase SQL Editor                      ║
-- ║  تاريخ: 2026-04-15                                          ║
-- ║                                                              ║
-- ║  يشمل: كل الجداول + كل التعديلات + RLS policies             ║
-- ║  ملاحظة: آمن للتشغيل أكثر من مرة (IF NOT EXISTS)            ║
-- ╚══════════════════════════════════════════════════════════════╝

-- ══════════════════════════════════════════════════════════════
-- 1. الجداول الأساسية
-- ══════════════════════════════════════════════════════════════

-- ── app_sync (إعدادات ونسخ احتياطي) ──
CREATE TABLE IF NOT EXISTS app_sync (
    id TEXT PRIMARY KEY,
    data JSONB
);

-- ── users (المستخدمين) ──
CREATE TABLE IF NOT EXISTS users (
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL DEFAULT '',
    phone TEXT NOT NULL DEFAULT '',
    password TEXT NOT NULL DEFAULT '',
    role TEXT NOT NULL DEFAULT ''
);

-- ── products (المنتجات / المخزون) ──
CREATE TABLE IF NOT EXISTS products (
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL DEFAULT '',
    sku TEXT NOT NULL DEFAULT '',
    mode TEXT NOT NULL DEFAULT '',
    stock INTEGER NOT NULL DEFAULT 0,
    stock_unit TEXT NOT NULL DEFAULT '',
    price NUMERIC NOT NULL DEFAULT 0,
    price_unit TEXT NOT NULL DEFAULT '',
    is_low BOOLEAN NOT NULL DEFAULT false,
    cost_price NUMERIC NOT NULL DEFAULT 0,
    category TEXT NOT NULL DEFAULT '',
    updated_at BIGINT NOT NULL DEFAULT 0,
    offer_enabled BOOLEAN NOT NULL DEFAULT false,
    offer_buy_qty INTEGER NOT NULL DEFAULT 0,
    offer_get_qty INTEGER NOT NULL DEFAULT 0,
    image_url TEXT NOT NULL DEFAULT ''
);

-- ── parties (العملاء والموردين) ──
CREATE TABLE IF NOT EXISTS parties (
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL DEFAULT '',
    phone TEXT NOT NULL DEFAULT '',
    address TEXT NOT NULL DEFAULT '',
    type TEXT NOT NULL DEFAULT '',
    credit_limit NUMERIC NOT NULL DEFAULT 0,
    updated_at BIGINT NOT NULL DEFAULT 0
);

-- ── transactions (المعاملات: بيع / شراء / مرتجع) ──
CREATE TABLE IF NOT EXISTS transactions (
    id TEXT PRIMARY KEY,
    date TEXT NOT NULL DEFAULT '',
    party TEXT NOT NULL DEFAULT '',
    type TEXT NOT NULL DEFAULT '',
    subtotal NUMERIC NOT NULL DEFAULT 0,
    discount NUMERIC NOT NULL DEFAULT 0,
    tax NUMERIC NOT NULL DEFAULT 0,
    total NUMERIC NOT NULL DEFAULT 0,
    paid NUMERIC NOT NULL DEFAULT 0,
    due NUMERIC NOT NULL DEFAULT 0,
    status TEXT NOT NULL DEFAULT '',
    status_label TEXT NOT NULL DEFAULT '',
    payment_method TEXT NOT NULL DEFAULT '',
    due_date TEXT NOT NULL DEFAULT '',
    payment_history JSONB DEFAULT '[]',
    updated_at BIGINT NOT NULL DEFAULT 0,
    discount_type TEXT NOT NULL DEFAULT '',
    discount_value NUMERIC NOT NULL DEFAULT 0
);

-- ── transaction_line_items (بنود المعاملات) ──
CREATE TABLE IF NOT EXISTS transaction_line_items (
    id TEXT PRIMARY KEY,
    tx_id TEXT NOT NULL DEFAULT '',
    product_id TEXT NOT NULL DEFAULT '',
    product_name TEXT NOT NULL DEFAULT '',
    quantity INTEGER NOT NULL DEFAULT 0,
    unit_price NUMERIC NOT NULL DEFAULT 0,
    line_total NUMERIC NOT NULL DEFAULT 0,
    updated_at BIGINT NOT NULL DEFAULT 0,
    free_qty INTEGER NOT NULL DEFAULT 0,
    offer_saving NUMERIC NOT NULL DEFAULT 0
);

-- ── expenses (المصروفات) ──
CREATE TABLE IF NOT EXISTS expenses (
    id TEXT PRIMARY KEY,
    date TEXT NOT NULL DEFAULT '',
    category TEXT NOT NULL DEFAULT '',
    notes TEXT NOT NULL DEFAULT '',
    amount NUMERIC NOT NULL DEFAULT 0,
    paid NUMERIC NOT NULL DEFAULT 0,
    due NUMERIC NOT NULL DEFAULT 0,
    status TEXT NOT NULL DEFAULT '',
    status_label TEXT NOT NULL DEFAULT '',
    due_date TEXT NOT NULL DEFAULT '',
    payment_method TEXT NOT NULL DEFAULT '',
    is_recurring BOOLEAN NOT NULL DEFAULT false,
    recurring_frequency TEXT NOT NULL DEFAULT '',
    last_generated TEXT NOT NULL DEFAULT '',
    updated_at BIGINT NOT NULL DEFAULT 0
);

-- ── payments (المدفوعات) ──
CREATE TABLE IF NOT EXISTS payments (
    id TEXT PRIMARY KEY,
    date TEXT NOT NULL DEFAULT '',
    party_name TEXT NOT NULL DEFAULT '',
    amount NUMERIC NOT NULL DEFAULT 0,
    method TEXT NOT NULL DEFAULT '',
    notes TEXT NOT NULL DEFAULT '',
    tx_id TEXT,
    updated_at BIGINT NOT NULL DEFAULT 0
);

-- ── audit_log (سجل المراجعة) ──
CREATE TABLE IF NOT EXISTS audit_log (
    id TEXT PRIMARY KEY,
    timestamp TEXT NOT NULL DEFAULT '',
    user_name TEXT NOT NULL DEFAULT '',
    user_role TEXT NOT NULL DEFAULT '',
    action TEXT NOT NULL DEFAULT '',
    target TEXT NOT NULL DEFAULT '',
    details TEXT NOT NULL DEFAULT '',
    updated_at BIGINT NOT NULL DEFAULT 0
);

-- ── deliveries (التوصيلات) ──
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

-- ── delivery_line_items (بنود التوصيلات) ──
CREATE TABLE IF NOT EXISTS delivery_line_items (
    id TEXT PRIMARY KEY,
    delivery_id TEXT NOT NULL DEFAULT '',
    product_id TEXT NOT NULL DEFAULT '',
    product_name TEXT NOT NULL DEFAULT '',
    quantity INT NOT NULL DEFAULT 0,
    unit TEXT NOT NULL DEFAULT '',
    updated_at BIGINT NOT NULL DEFAULT 0
);

-- ══════════════════════════════════════════════════════════════
-- 2. تفعيل Row Level Security
-- ══════════════════════════════════════════════════════════════

ALTER TABLE app_sync ENABLE ROW LEVEL SECURITY;
ALTER TABLE users ENABLE ROW LEVEL SECURITY;
ALTER TABLE products ENABLE ROW LEVEL SECURITY;
ALTER TABLE parties ENABLE ROW LEVEL SECURITY;
ALTER TABLE transactions ENABLE ROW LEVEL SECURITY;
ALTER TABLE transaction_line_items ENABLE ROW LEVEL SECURITY;
ALTER TABLE expenses ENABLE ROW LEVEL SECURITY;
ALTER TABLE payments ENABLE ROW LEVEL SECURITY;
ALTER TABLE audit_log ENABLE ROW LEVEL SECURITY;
ALTER TABLE deliveries ENABLE ROW LEVEL SECURITY;
ALTER TABLE delivery_line_items ENABLE ROW LEVEL SECURITY;

-- ══════════════════════════════════════════════════════════════
-- 3. سياسات الوصول (السماح بكل العمليات عبر API Key)
-- ══════════════════════════════════════════════════════════════

DO $$ BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE tablename='app_sync' AND policyname='Allow all') THEN
        CREATE POLICY "Allow all" ON app_sync FOR ALL USING (true) WITH CHECK (true);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE tablename='users' AND policyname='Allow all') THEN
        CREATE POLICY "Allow all" ON users FOR ALL USING (true) WITH CHECK (true);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE tablename='products' AND policyname='Allow all') THEN
        CREATE POLICY "Allow all" ON products FOR ALL USING (true) WITH CHECK (true);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE tablename='parties' AND policyname='Allow all') THEN
        CREATE POLICY "Allow all" ON parties FOR ALL USING (true) WITH CHECK (true);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE tablename='transactions' AND policyname='Allow all') THEN
        CREATE POLICY "Allow all" ON transactions FOR ALL USING (true) WITH CHECK (true);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE tablename='transaction_line_items' AND policyname='Allow all') THEN
        CREATE POLICY "Allow all" ON transaction_line_items FOR ALL USING (true) WITH CHECK (true);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE tablename='expenses' AND policyname='Allow all') THEN
        CREATE POLICY "Allow all" ON expenses FOR ALL USING (true) WITH CHECK (true);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE tablename='payments' AND policyname='Allow all') THEN
        CREATE POLICY "Allow all" ON payments FOR ALL USING (true) WITH CHECK (true);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE tablename='audit_log' AND policyname='Allow all for audit_log') THEN
        CREATE POLICY "Allow all for audit_log" ON audit_log FOR ALL USING (true) WITH CHECK (true);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE tablename='deliveries' AND policyname='Allow all for deliveries') THEN
        CREATE POLICY "Allow all for deliveries" ON deliveries FOR ALL USING (true) WITH CHECK (true);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE tablename='delivery_line_items' AND policyname='Allow all for delivery_line_items') THEN
        CREATE POLICY "Allow all for delivery_line_items" ON delivery_line_items FOR ALL USING (true) WITH CHECK (true);
    END IF;
END $$;

-- ══════════════════════════════════════════════════════════════
-- ✅ تم! كل الجداول جاهزة
-- ══════════════════════════════════════════════════════════════
