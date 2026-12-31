-- ============================================================
-- CIGShop - Phase 1: Soft Delete, Delta Sync Indexes & shop_settings
-- Idempotent migration to run after multitenant_auth_and_rls.
-- ============================================================

-- ── 1. Add deleted_at tombstone & delta sync index on 9 operational tables ──
DO $$
DECLARE
    tbl text;
    op_tables text[] := ARRAY[
        'transactions',
        'transaction_line_items',
        'expenses',
        'products',
        'parties',
        'payments',
        'deliveries',
        'delivery_line_items',
        'audit_log'
    ];
BEGIN
    FOREACH tbl IN ARRAY op_tables LOOP
        EXECUTE format('ALTER TABLE public.%I ADD COLUMN IF NOT EXISTS deleted_at bigint DEFAULT NULL', tbl);
        EXECUTE format(
            'CREATE INDEX IF NOT EXISTS %I ON public.%I (owner_uid, updated_at)',
            'idx_' || tbl || '_owner_updated',
            tbl
        );
    END LOOP;
END $$;

-- ── 2. Create shop_settings table (replaces missing app_sync) ──
CREATE TABLE IF NOT EXISTS public.shop_settings (
    owner_uid   uuid PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE DEFAULT public.current_tenant_uid(),
    owner_phone text NOT NULL DEFAULT '',
    data        jsonb NOT NULL DEFAULT '{}'::jsonb,
    updated_at  bigint NOT NULL DEFAULT 0
);

ALTER TABLE public.shop_settings ENABLE ROW LEVEL SECURITY;

REVOKE ALL ON TABLE public.shop_settings FROM PUBLIC;
REVOKE ALL ON TABLE public.shop_settings FROM anon;
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.shop_settings TO authenticated;

DROP POLICY IF EXISTS shop_settings_owner_or_admin_all ON public.shop_settings;
CREATE POLICY shop_settings_owner_or_admin_all
    ON public.shop_settings
    FOR ALL
    TO authenticated
    USING (
        owner_uid = (select public.current_tenant_uid())
        OR (select public.is_platform_admin())
    )
    WITH CHECK (
        owner_uid = (select public.current_tenant_uid())
        OR (select public.is_platform_admin())
    );
