-- ╔══════════════════════════════════════════════════════════════╗
-- ║  CIGShop - Migration: Add delivery tracking tables           ║
-- ║  Run this in Supabase SQL Editor                              ║
-- ║  Date: 2026-04-14                                             ║
-- ╚══════════════════════════════════════════════════════════════╝

-- ─────────────────────────────────────────────────────────────
-- Table: deliveries
-- ─────────────────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS deliveries (
    id               TEXT    PRIMARY KEY,
    date             TEXT    NOT NULL DEFAULT '',
    party_id         TEXT    NOT NULL DEFAULT '',
    party_name       TEXT    NOT NULL DEFAULT '',
    party_phone      TEXT    NOT NULL DEFAULT '',
    address          TEXT    NOT NULL DEFAULT '',
    driver_name      TEXT    NOT NULL DEFAULT '',
    delivery_cost    NUMERIC NOT NULL DEFAULT 0,
    status           TEXT    NOT NULL DEFAULT 'معلق',   -- 'معلق' | 'تم' | 'ملغي'
    notes            TEXT    NOT NULL DEFAULT '',
    transaction_id   TEXT    DEFAULT NULL,
    updated_at       BIGINT  NOT NULL DEFAULT 0         -- Last-Write-Wins conflict resolution
);

-- Enable RLS
ALTER TABLE deliveries ENABLE ROW LEVEL SECURITY;

-- Allow all operations with API key
CREATE POLICY "Allow all for deliveries" ON deliveries
    FOR ALL USING (true) WITH CHECK (true);

-- ─────────────────────────────────────────────────────────────
-- Table: delivery_line_items
-- ─────────────────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS delivery_line_items (
    id           TEXT    PRIMARY KEY,
    delivery_id  TEXT    NOT NULL DEFAULT '',     -- references deliveries(id)
    product_id   TEXT    NOT NULL DEFAULT '',
    product_name TEXT    NOT NULL DEFAULT '',
    quantity     INT     NOT NULL DEFAULT 0,
    unit         TEXT    NOT NULL DEFAULT ''      -- 'قطعة' | 'غرام'
);

-- Enable RLS
ALTER TABLE delivery_line_items ENABLE ROW LEVEL SECURITY;

-- Allow all operations with API key
CREATE POLICY "Allow all for delivery_line_items" ON delivery_line_items
    FOR ALL USING (true) WITH CHECK (true);
