-- ╔══════════════════════════════════════════════════════════════╗
-- ║  CIGShop - Migration 2026-04-10                             ║
-- ║  Run this if you have an EXISTING database                  ║
-- ║  Adds: payment_history, expense payment method, recurring   ║
-- ╚══════════════════════════════════════════════════════════════╝

-- ── 1. transactions: add payment_history (JSONB) ──
ALTER TABLE transactions
    ADD COLUMN IF NOT EXISTS payment_history JSONB DEFAULT '[]';

-- ── 2. expenses: add payment_method ──
ALTER TABLE expenses
    ADD COLUMN IF NOT EXISTS payment_method TEXT NOT NULL DEFAULT '';

-- ── 3. expenses: add recurring fields ──
ALTER TABLE expenses
    ADD COLUMN IF NOT EXISTS is_recurring BOOLEAN NOT NULL DEFAULT false;

ALTER TABLE expenses
    ADD COLUMN IF NOT EXISTS recurring_frequency TEXT NOT NULL DEFAULT '';
