-- ╔══════════════════════════════════════════════════════════════╗
-- ║  CIGShop - Supabase Schema (Full Rebuild)                   ║
-- ║  Run this in Supabase SQL Editor                            ║
-- ║  Updated: 2026-04-10                                        ║
-- ╚══════════════════════════════════════════════════════════════╝

-- ══ Step 1: Drop existing tables (order matters for FK) ══
DROP TABLE IF EXISTS transaction_line_items CASCADE;
DROP TABLE IF EXISTS payments CASCADE;
DROP TABLE IF EXISTS transactions CASCADE;
DROP TABLE IF EXISTS expenses CASCADE;
DROP TABLE IF EXISTS products CASCADE;
DROP TABLE IF EXISTS parties CASCADE;
DROP TABLE IF EXISTS users CASCADE;
DROP TABLE IF EXISTS app_sync CASCADE;

-- ══ Step 2: Create tables ══

-- ── app_sync (settings & backup blob) ──
CREATE TABLE app_sync (
    id TEXT PRIMARY KEY,
    data JSONB
);

-- ── users ──
CREATE TABLE users (
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL DEFAULT '',
    phone TEXT NOT NULL DEFAULT '',
    password TEXT NOT NULL DEFAULT '',
    role TEXT NOT NULL DEFAULT ''
);

-- ── products (inventory) ──
CREATE TABLE products (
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
    offer_get_qty INTEGER NOT NULL DEFAULT 0
);

-- ── parties (customers & suppliers) ──
CREATE TABLE parties (
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL DEFAULT '',
    phone TEXT NOT NULL DEFAULT '',
    address TEXT NOT NULL DEFAULT '',
    type TEXT NOT NULL DEFAULT '',
    credit_limit NUMERIC NOT NULL DEFAULT 0,
    updated_at BIGINT NOT NULL DEFAULT 0
);

-- ── transactions (بيع / شراء / مرتجع) ──
CREATE TABLE transactions (
    id TEXT PRIMARY KEY,
    date TEXT NOT NULL DEFAULT '',
    party TEXT NOT NULL DEFAULT '',
    type TEXT NOT NULL DEFAULT '',          -- "بيع", "شراء", "مرتجع"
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
    payment_history JSONB DEFAULT '[]',      -- سجل الدفعات [{date, amount}]
    updated_at BIGINT NOT NULL DEFAULT 0,
    discount_type TEXT NOT NULL DEFAULT '',
    discount_value NUMERIC NOT NULL DEFAULT 0
);

-- ── transaction_line_items ──
CREATE TABLE transaction_line_items (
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

-- ── expenses ──
CREATE TABLE expenses (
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
    payment_method TEXT NOT NULL DEFAULT '',       -- طريقة الدفع (نقدي/تحويل/شيك)
    is_recurring BOOLEAN NOT NULL DEFAULT false,   -- مصروف متكرر
    recurring_frequency TEXT NOT NULL DEFAULT '',   -- أسبوعي/شهري/سنوي
    last_generated TEXT NOT NULL DEFAULT '',        -- آخر تاريخ توليد مصروف متكرر
    updated_at BIGINT NOT NULL DEFAULT 0
);

-- ── payments ──
CREATE TABLE payments (
    id TEXT PRIMARY KEY,
    date TEXT NOT NULL DEFAULT '',
    party_name TEXT NOT NULL DEFAULT '',
    amount NUMERIC NOT NULL DEFAULT 0,
    method TEXT NOT NULL DEFAULT '',
    notes TEXT NOT NULL DEFAULT '',
    tx_id TEXT,
    updated_at BIGINT NOT NULL DEFAULT 0
);

-- ══ Step 3: Enable RLS (allow all via API key) ══
ALTER TABLE app_sync ENABLE ROW LEVEL SECURITY;
ALTER TABLE users ENABLE ROW LEVEL SECURITY;
ALTER TABLE products ENABLE ROW LEVEL SECURITY;
ALTER TABLE parties ENABLE ROW LEVEL SECURITY;
ALTER TABLE transactions ENABLE ROW LEVEL SECURITY;
ALTER TABLE transaction_line_items ENABLE ROW LEVEL SECURITY;
ALTER TABLE expenses ENABLE ROW LEVEL SECURITY;
ALTER TABLE payments ENABLE ROW LEVEL SECURITY;

-- Allow full access via service/anon key
CREATE POLICY "Allow all" ON app_sync FOR ALL USING (true) WITH CHECK (true);
CREATE POLICY "Allow all" ON users FOR ALL USING (true) WITH CHECK (true);
CREATE POLICY "Allow all" ON products FOR ALL USING (true) WITH CHECK (true);
CREATE POLICY "Allow all" ON parties FOR ALL USING (true) WITH CHECK (true);
CREATE POLICY "Allow all" ON transactions FOR ALL USING (true) WITH CHECK (true);
CREATE POLICY "Allow all" ON transaction_line_items FOR ALL USING (true) WITH CHECK (true);
CREATE POLICY "Allow all" ON expenses FOR ALL USING (true) WITH CHECK (true);
CREATE POLICY "Allow all" ON payments FOR ALL USING (true) WITH CHECK (true);
