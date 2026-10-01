-- ╔══════════════════════════════════════════════════════════════╗
-- ║  CIGShop - Migration: Add updated_at to line item tables     ║
-- ║  Run this in Supabase SQL Editor                              ║
-- ║  Date: 2026-04-15                                             ║
-- ╚══════════════════════════════════════════════════════════════╝

-- Add updated_at to transaction_line_items
ALTER TABLE transaction_line_items
    ADD COLUMN IF NOT EXISTS updated_at BIGINT NOT NULL DEFAULT 0;

-- Add updated_at to delivery_line_items
ALTER TABLE delivery_line_items
    ADD COLUMN IF NOT EXISTS updated_at BIGINT NOT NULL DEFAULT 0;
