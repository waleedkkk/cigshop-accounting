-- ╔══════════════════════════════════════════════════════════════╗
-- ║  متجري - Migration 2026-04-12                               ║
-- ║  Run this if you have an EXISTING database                  ║
-- ║  Adds: updated_at columns, last_generated for expenses      ║
-- ╚══════════════════════════════════════════════════════════════╝

-- ── 1. Add updated_at to all data tables ──
ALTER TABLE products
    ADD COLUMN IF NOT EXISTS updated_at BIGINT NOT NULL DEFAULT 0;

ALTER TABLE parties
    ADD COLUMN IF NOT EXISTS updated_at BIGINT NOT NULL DEFAULT 0;

ALTER TABLE transactions
    ADD COLUMN IF NOT EXISTS updated_at BIGINT NOT NULL DEFAULT 0;

ALTER TABLE transaction_line_items
    ADD COLUMN IF NOT EXISTS updated_at BIGINT NOT NULL DEFAULT 0;

ALTER TABLE expenses
    ADD COLUMN IF NOT EXISTS updated_at BIGINT NOT NULL DEFAULT 0;

ALTER TABLE payments
    ADD COLUMN IF NOT EXISTS updated_at BIGINT NOT NULL DEFAULT 0;

-- ── 2. Add last_generated to expenses (for recurring tracking) ──
ALTER TABLE expenses
    ADD COLUMN IF NOT EXISTS last_generated TEXT NOT NULL DEFAULT '';

-- ── 3. Add barcode/discount/offer columns ──
ALTER TABLE products
    ADD COLUMN IF NOT EXISTS offer_enabled BOOLEAN NOT NULL DEFAULT false;
ALTER TABLE products
    ADD COLUMN IF NOT EXISTS offer_buy_qty INTEGER NOT NULL DEFAULT 0;
ALTER TABLE products
    ADD COLUMN IF NOT EXISTS offer_get_qty INTEGER NOT NULL DEFAULT 0;

ALTER TABLE transactions
    ADD COLUMN IF NOT EXISTS discount_type TEXT NOT NULL DEFAULT '';
ALTER TABLE transactions
    ADD COLUMN IF NOT EXISTS discount_value NUMERIC NOT NULL DEFAULT 0;

ALTER TABLE transaction_line_items
    ADD COLUMN IF NOT EXISTS free_qty INTEGER NOT NULL DEFAULT 0;
ALTER TABLE transaction_line_items
    ADD COLUMN IF NOT EXISTS offer_saving NUMERIC NOT NULL DEFAULT 0;
