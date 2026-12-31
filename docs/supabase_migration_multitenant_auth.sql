-- ============================================================
-- CIGShop - Multi-Tenant Auth, Staff Isolation & Composite PKs
-- Idempotent migration to run after rls_auth_security_migration.
-- ============================================================

-- ── 1. Remove legacy admin_password from platform_settings ───
DELETE FROM public.platform_settings WHERE key = 'admin_password';

-- ── 2. Tenant helper function from server-controlled app_metadata
CREATE OR REPLACE FUNCTION public.current_tenant_uid()
RETURNS uuid
LANGUAGE sql
STABLE
AS $$
    SELECT COALESCE(
        NULLIF((select auth.jwt() -> 'app_metadata' ->> 'tenant_uid'), '')::uuid,
        (select auth.uid())
    );
$$;

REVOKE ALL ON FUNCTION public.current_tenant_uid() FROM PUBLIC;
REVOKE EXECUTE ON FUNCTION public.current_tenant_uid() FROM anon;
GRANT EXECUTE ON FUNCTION public.current_tenant_uid() TO authenticated;

-- ── 3. Schema adjustments for multi-tenant auth & staff ───────
ALTER TABLE public.audit_log ADD COLUMN IF NOT EXISTS owner_uid uuid REFERENCES auth.users(id);
CREATE INDEX IF NOT EXISTS idx_audit_log_owner_uid ON public.audit_log(owner_uid);

ALTER TABLE public.users ADD COLUMN IF NOT EXISTS auth_uid uuid UNIQUE REFERENCES auth.users(id) ON DELETE SET NULL;
CREATE UNIQUE INDEX IF NOT EXISTS idx_users_phone_unique ON public.users(phone) WHERE phone <> '';

-- Set owner_uid defaults to current_tenant_uid() for authenticated writes
ALTER TABLE public.users                  ALTER COLUMN owner_uid SET DEFAULT public.current_tenant_uid();
ALTER TABLE public.transactions           ALTER COLUMN owner_uid SET DEFAULT public.current_tenant_uid();
ALTER TABLE public.transaction_line_items ALTER COLUMN owner_uid SET DEFAULT public.current_tenant_uid();
ALTER TABLE public.expenses               ALTER COLUMN owner_uid SET DEFAULT public.current_tenant_uid();
ALTER TABLE public.products               ALTER COLUMN owner_uid SET DEFAULT public.current_tenant_uid();
ALTER TABLE public.parties                ALTER COLUMN owner_uid SET DEFAULT public.current_tenant_uid();
ALTER TABLE public.payments               ALTER COLUMN owner_uid SET DEFAULT public.current_tenant_uid();
ALTER TABLE public.deliveries             ALTER COLUMN owner_uid SET DEFAULT public.current_tenant_uid();
ALTER TABLE public.delivery_line_items    ALTER COLUMN owner_uid SET DEFAULT public.current_tenant_uid();
ALTER TABLE public.audit_log              ALTER COLUMN owner_uid SET DEFAULT public.current_tenant_uid();
ALTER TABLE public.support_tickets        ALTER COLUMN owner_uid SET DEFAULT public.current_tenant_uid();
ALTER TABLE public.support_messages       ALTER COLUMN owner_uid SET DEFAULT public.current_tenant_uid();

DO $$
BEGIN
    IF to_regclass('public.crash_reports') IS NOT NULL THEN
        EXECUTE 'ALTER TABLE public.crash_reports ALTER COLUMN owner_uid SET DEFAULT public.current_tenant_uid()';
    END IF;
    IF to_regclass('public.app_sync') IS NOT NULL THEN
        EXECUTE 'ALTER TABLE public.app_sync ALTER COLUMN owner_uid SET DEFAULT public.current_tenant_uid()';
    END IF;
END $$;

-- ── 4. Convert shop table PKs from (id) to (owner_phone, id) ──
-- Prevents ID collisions across independent shops using sequential IDs ("1", "2", "c-1", "pay-1").
DO $$
DECLARE
    tbl text;
    pk_name text;
    pk_cols text[];
    shop_tables text[] := ARRAY[
        'users',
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
    FOREACH tbl IN ARRAY shop_tables LOOP
        SELECT con.conname,
               array_agg(att.attname ORDER BY ord.n)
        INTO pk_name, pk_cols
        FROM pg_constraint con
        JOIN pg_class cls ON cls.oid = con.conrelid
        JOIN pg_namespace nsp ON nsp.oid = cls.relnamespace
        CROSS JOIN LATERAL unnest(con.conkey) WITH ORDINALITY AS ord(attnum, n)
        JOIN pg_attribute att ON att.attrelid = cls.oid AND att.attnum = ord.attnum
        WHERE nsp.nspname = 'public'
          AND cls.relname = tbl
          AND con.contype = 'p'
        GROUP BY con.conname;

        IF pk_cols IS DISTINCT FROM ARRAY['owner_phone', 'id'] THEN
            IF pk_name IS NOT NULL THEN
                EXECUTE format('ALTER TABLE public.%I DROP CONSTRAINT %I', tbl, pk_name);
            END IF;
            EXECUTE format('ALTER TABLE public.%I ADD CONSTRAINT %I PRIMARY KEY (owner_phone, id)', tbl, tbl || '_pkey');
        END IF;
    END LOOP;
END $$;

-- ── 5. Update RLS policies to use current_tenant_uid() ────────

-- 9 operational shop tables + optional app_sync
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
        EXECUTE format('DROP POLICY IF EXISTS %I ON public.%I', tbl || '_owner_or_admin_all', tbl);
        EXECUTE format('DROP POLICY IF EXISTS %I ON public.%I', tbl || '_admin_all', tbl);
        EXECUTE format(
            $pol$
            CREATE POLICY %I
                ON public.%I
                FOR ALL
                TO authenticated
                USING (
                    owner_uid = (select public.current_tenant_uid())
                    OR (select public.is_platform_admin())
                )
                WITH CHECK (
                    owner_uid = (select public.current_tenant_uid())
                    OR (select public.is_platform_admin())
                )
            $pol$,
            tbl || '_owner_or_admin_all',
            tbl
        );
    END LOOP;

    IF to_regclass('public.app_sync') IS NOT NULL THEN
        EXECUTE 'DROP POLICY IF EXISTS app_sync_owner_or_admin_all ON public.app_sync';
        EXECUTE $pol$
            CREATE POLICY app_sync_owner_or_admin_all
                ON public.app_sync
                FOR ALL
                TO authenticated
                USING (
                    owner_uid = (select public.current_tenant_uid())
                    OR (select public.is_platform_admin())
                )
                WITH CHECK (
                    owner_uid = (select public.current_tenant_uid())
                    OR (select public.is_platform_admin())
                )
        $pol$;
    END IF;
END $$;

-- public.users: tenant members read shop staff; super admin/manager or platform admin manage
DROP POLICY IF EXISTS users_owner_or_admin_all ON public.users;
DROP POLICY IF EXISTS users_tenant_select ON public.users;
DROP POLICY IF EXISTS users_manager_insert ON public.users;
DROP POLICY IF EXISTS users_manager_or_self_update ON public.users;
DROP POLICY IF EXISTS users_manager_delete ON public.users;

CREATE POLICY users_tenant_select
    ON public.users
    FOR SELECT
    TO authenticated
    USING (
        owner_uid = (select public.current_tenant_uid())
        OR (select public.is_platform_admin())
    );

CREATE POLICY users_manager_insert
    ON public.users
    FOR INSERT
    TO authenticated
    WITH CHECK (
        (
            owner_uid = (select public.current_tenant_uid())
            AND COALESCE((select auth.jwt() -> 'app_metadata' ->> 'role'), '') IN ('سوبر أدمن', 'مدير')
        )
        OR (select public.is_platform_admin())
    );

CREATE POLICY users_manager_or_self_update
    ON public.users
    FOR UPDATE
    TO authenticated
    USING (
        (
            owner_uid = (select public.current_tenant_uid())
            AND (
                auth_uid = (select auth.uid())
                OR COALESCE((select auth.jwt() -> 'app_metadata' ->> 'role'), '') IN ('سوبر أدمن', 'مدير')
            )
        )
        OR (select public.is_platform_admin())
    )
    WITH CHECK (
        (
            owner_uid = (select public.current_tenant_uid())
            AND (
                auth_uid = (select auth.uid())
                OR COALESCE((select auth.jwt() -> 'app_metadata' ->> 'role'), '') IN ('سوبر أدمن', 'مدير')
            )
        )
        OR (select public.is_platform_admin())
    );

CREATE POLICY users_manager_delete
    ON public.users
    FOR DELETE
    TO authenticated
    USING (
        (
            owner_uid = (select public.current_tenant_uid())
            AND COALESCE((select auth.jwt() -> 'app_metadata' ->> 'role'), '') IN ('سوبر أدمن', 'مدير')
        )
        OR (select public.is_platform_admin())
    );

-- public.subscriptions: tenant members read own shop subscription; platform admin writes
DROP POLICY IF EXISTS subscriptions_select_owner_or_admin ON public.subscriptions;
CREATE POLICY subscriptions_select_owner_or_admin
    ON public.subscriptions
    FOR SELECT
    TO authenticated
    USING (
        owner_uid = (select public.current_tenant_uid())
        OR (select public.is_platform_admin())
    );

-- public.platform_settings: authenticated reads non-secret public config keys; platform admin writes
DROP POLICY IF EXISTS platform_settings_admin_all ON public.platform_settings;
DROP POLICY IF EXISTS platform_settings_public_select ON public.platform_settings;
DROP POLICY IF EXISTS platform_settings_admin_insert ON public.platform_settings;
DROP POLICY IF EXISTS platform_settings_admin_update ON public.platform_settings;
DROP POLICY IF EXISTS platform_settings_admin_delete ON public.platform_settings;

CREATE POLICY platform_settings_public_select
    ON public.platform_settings
    FOR SELECT
    TO authenticated
    USING (
        key IN ('limits', 'prices', 'admin_contact', 'content', 'feature_flags_plans', 'feature_flags_overrides')
        OR (select public.is_platform_admin())
    );

CREATE POLICY platform_settings_admin_insert
    ON public.platform_settings
    FOR INSERT
    TO authenticated
    WITH CHECK ((select public.is_platform_admin()));

CREATE POLICY platform_settings_admin_update
    ON public.platform_settings
    FOR UPDATE
    TO authenticated
    USING ((select public.is_platform_admin()))
    WITH CHECK ((select public.is_platform_admin()));

CREATE POLICY platform_settings_admin_delete
    ON public.platform_settings
    FOR DELETE
    TO authenticated
    USING ((select public.is_platform_admin()));

-- public.promo_codes: authenticated reads active codes; platform admin writes
DROP POLICY IF EXISTS promo_codes_admin_all ON public.promo_codes;
DROP POLICY IF EXISTS promo_codes_active_select ON public.promo_codes;
DROP POLICY IF EXISTS promo_codes_admin_insert ON public.promo_codes;
DROP POLICY IF EXISTS promo_codes_admin_update ON public.promo_codes;
DROP POLICY IF EXISTS promo_codes_admin_delete ON public.promo_codes;

CREATE POLICY promo_codes_active_select
    ON public.promo_codes
    FOR SELECT
    TO authenticated
    USING (
        is_active = true
        OR (select public.is_platform_admin())
    );

CREATE POLICY promo_codes_admin_insert
    ON public.promo_codes
    FOR INSERT
    TO authenticated
    WITH CHECK ((select public.is_platform_admin()));

CREATE POLICY promo_codes_admin_update
    ON public.promo_codes
    FOR UPDATE
    TO authenticated
    USING ((select public.is_platform_admin()))
    WITH CHECK ((select public.is_platform_admin()));

CREATE POLICY promo_codes_admin_delete
    ON public.promo_codes
    FOR DELETE
    TO authenticated
    USING ((select public.is_platform_admin()));

-- public.notifications: check phone claim, app_metadata.owner_phone, app_metadata.phone
DROP POLICY IF EXISTS notifications_select_targeted_or_admin ON public.notifications;
CREATE POLICY notifications_select_targeted_or_admin
    ON public.notifications
    FOR SELECT
    TO authenticated
    USING (
        target_all = true
        OR (
            target_phone IS NOT NULL
            AND target_phone <> ''
            AND target_phone IN (
                COALESCE((select auth.jwt() ->> 'phone'), ''),
                COALESCE((select auth.jwt() -> 'app_metadata' ->> 'owner_phone'), ''),
                COALESCE((select auth.jwt() -> 'app_metadata' ->> 'phone'), '')
            )
        )
        OR (select public.is_platform_admin())
    );

-- public.support_tickets: scoped to current_tenant_uid()
DROP POLICY IF EXISTS support_tickets_owner_or_admin_select ON public.support_tickets;
CREATE POLICY support_tickets_owner_or_admin_select
    ON public.support_tickets
    FOR SELECT
    TO authenticated
    USING (
        owner_uid = (select public.current_tenant_uid())
        OR (select public.is_platform_admin())
    );

DROP POLICY IF EXISTS support_tickets_owner_or_admin_insert ON public.support_tickets;
CREATE POLICY support_tickets_owner_or_admin_insert
    ON public.support_tickets
    FOR INSERT
    TO authenticated
    WITH CHECK (
        owner_uid = (select public.current_tenant_uid())
        OR (select public.is_platform_admin())
    );

DROP POLICY IF EXISTS support_tickets_owner_or_admin_update ON public.support_tickets;
CREATE POLICY support_tickets_owner_or_admin_update
    ON public.support_tickets
    FOR UPDATE
    TO authenticated
    USING (
        owner_uid = (select public.current_tenant_uid())
        OR (select public.is_platform_admin())
    )
    WITH CHECK (
        owner_uid = (select public.current_tenant_uid())
        OR (select public.is_platform_admin())
    );

-- public.support_messages: scoped to current_tenant_uid()
DROP POLICY IF EXISTS support_messages_owner_or_admin_select ON public.support_messages;
CREATE POLICY support_messages_owner_or_admin_select
    ON public.support_messages
    FOR SELECT
    TO authenticated
    USING (
        owner_uid = (select public.current_tenant_uid())
        OR (select public.is_platform_admin())
        OR EXISTS (
            SELECT 1
            FROM public.support_tickets t
            WHERE t.id = support_messages.ticket_id
              AND t.owner_uid = (select public.current_tenant_uid())
        )
    );

DROP POLICY IF EXISTS support_messages_owner_or_admin_insert ON public.support_messages;
CREATE POLICY support_messages_owner_or_admin_insert
    ON public.support_messages
    FOR INSERT
    TO authenticated
    WITH CHECK (
        (select public.is_platform_admin())
        OR (
            owner_uid = (select public.current_tenant_uid())
            AND EXISTS (
                SELECT 1
                FROM public.support_tickets t
                WHERE t.id = support_messages.ticket_id
                  AND t.owner_uid = (select public.current_tenant_uid())
            )
        )
    );

-- public.crash_reports: authenticated inserts own tenant report; admin manages all
DO $$
BEGIN
    IF to_regclass('public.crash_reports') IS NOT NULL THEN
        EXECUTE 'DROP POLICY IF EXISTS crash_reports_owner_or_admin_insert ON public.crash_reports';
        EXECUTE $pol$
            CREATE POLICY crash_reports_owner_or_admin_insert
                ON public.crash_reports
                FOR INSERT
                TO authenticated
                WITH CHECK (
                    owner_uid = (select public.current_tenant_uid())
                    OR (select public.is_platform_admin())
                )
        $pol$;
    END IF;
END $$;

-- ── 6. Storage RLS for product-images bucket ──────────────────
DROP POLICY IF EXISTS "images 16wiy3a_1" ON storage.objects;
DROP POLICY IF EXISTS "images 16wiy3a_2" ON storage.objects;
DROP POLICY IF EXISTS "images 16wiy3a_3" ON storage.objects;
DROP POLICY IF EXISTS product_images_tenant_insert ON storage.objects;
DROP POLICY IF EXISTS product_images_tenant_update ON storage.objects;
DROP POLICY IF EXISTS product_images_tenant_delete ON storage.objects;

CREATE POLICY product_images_tenant_insert
    ON storage.objects
    FOR INSERT
    TO authenticated
    WITH CHECK (
        bucket_id = 'product-images'
        AND (
            (storage.foldername(name))[1] = (select public.current_tenant_uid())::text
            OR (select public.is_platform_admin())
        )
    );

CREATE POLICY product_images_tenant_update
    ON storage.objects
    FOR UPDATE
    TO authenticated
    USING (
        bucket_id = 'product-images'
        AND (
            (storage.foldername(name))[1] = (select public.current_tenant_uid())::text
            OR (select public.is_platform_admin())
        )
    )
    WITH CHECK (
        bucket_id = 'product-images'
        AND (
            (storage.foldername(name))[1] = (select public.current_tenant_uid())::text
            OR (select public.is_platform_admin())
        )
    );

CREATE POLICY product_images_tenant_delete
    ON storage.objects
    FOR DELETE
    TO authenticated
    USING (
        bucket_id = 'product-images'
        AND (
            (storage.foldername(name))[1] = (select public.current_tenant_uid())::text
            OR (select public.is_platform_admin())
        )
    );
