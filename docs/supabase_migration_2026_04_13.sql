-- ╔══════════════════════════════════════════════════════════════╗
-- ║  CIGShop - Migration: Add audit_log table                    ║
-- ║  Run this in Supabase SQL Editor                              ║
-- ║  Date: 2026-04-13                                             ║
-- ╚══════════════════════════════════════════════════════════════╝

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

-- Enable RLS
ALTER TABLE audit_log ENABLE ROW LEVEL SECURITY;

-- Allow all operations with API key (same as other tables)
CREATE POLICY "Allow all for audit_log" ON audit_log
    FOR ALL USING (true) WITH CHECK (true);
