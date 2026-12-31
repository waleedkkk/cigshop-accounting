-- ============================================================
-- CIGShop - Security Migration: Auth + Row Level Security (RLS)
-- Idempotent migration for existing Supabase projects.
-- Run this ENTIRE script in the Supabase SQL Editor.
--
-- After running:
--   Insert your platform admin auth.users UUID into public.admin_users:
--     INSERT INTO public.admin_users (user_id)
--     VALUES ('<ADMIN_AUTH_USER_UUID>')
--     ON CONFLICT (user_id) DO NOTHING;
-- ============================================================

-- ── 1. Platform admin registry & helper function ──────────────
CREATE TABLE IF NOT EXISTS public.admin_users (
    user_id    uuid PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE OR REPLACE FUNCTION public.is_platform_admin()
RETURNS boolean
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT EXISTS (
        SELECT 1
        FROM public.admin_users
        WHERE user_id = (select auth.uid())
    );
$$;

REVOKE ALL ON FUNCTION public.is_platform_admin() FROM PUBLIC;
REVOKE EXECUTE ON FUNCTION public.is_platform_admin() FROM anon;
GRANT EXECUTE ON FUNCTION public.is_platform_admin() TO authenticated;

-- ── 2. Add owner_uid columns for tenant isolation ─────────────
ALTER TABLE public.users                  ADD COLUMN IF NOT EXISTS owner_uid uuid REFERENCES auth.users(id);
ALTER TABLE public.transactions           ADD COLUMN IF NOT EXISTS owner_uid uuid REFERENCES auth.users(id);
ALTER TABLE public.transaction_line_items ADD COLUMN IF NOT EXISTS owner_uid uuid REFERENCES auth.users(id);
ALTER TABLE public.expenses               ADD COLUMN IF NOT EXISTS owner_uid uuid REFERENCES auth.users(id);
ALTER TABLE public.products               ADD COLUMN IF NOT EXISTS owner_uid uuid REFERENCES auth.users(id);
ALTER TABLE public.parties                ADD COLUMN IF NOT EXISTS owner_uid uuid REFERENCES auth.users(id);
ALTER TABLE public.payments               ADD COLUMN IF NOT EXISTS owner_uid uuid REFERENCES auth.users(id);
ALTER TABLE public.deliveries             ADD COLUMN IF NOT EXISTS owner_uid uuid REFERENCES auth.users(id);
ALTER TABLE public.delivery_line_items    ADD COLUMN IF NOT EXISTS owner_uid uuid REFERENCES auth.users(id);
ALTER TABLE public.subscriptions          ADD COLUMN IF NOT EXISTS owner_uid uuid REFERENCES auth.users(id);
ALTER TABLE public.support_tickets        ADD COLUMN IF NOT EXISTS owner_uid uuid REFERENCES auth.users(id);
ALTER TABLE public.support_messages       ADD COLUMN IF NOT EXISTS owner_uid uuid REFERENCES auth.users(id);

-- Indexes for RLS performance on owner_uid lookups
CREATE INDEX IF NOT EXISTS idx_users_owner_uid            ON public.users(owner_uid);
CREATE INDEX IF NOT EXISTS idx_transactions_owner_uid     ON public.transactions(owner_uid);
CREATE INDEX IF NOT EXISTS idx_tx_line_items_owner_uid    ON public.transaction_line_items(owner_uid);
CREATE INDEX IF NOT EXISTS idx_expenses_owner_uid         ON public.expenses(owner_uid);
CREATE INDEX IF NOT EXISTS idx_products_owner_uid         ON public.products(owner_uid);
CREATE INDEX IF NOT EXISTS idx_parties_owner_uid          ON public.parties(owner_uid);
CREATE INDEX IF NOT EXISTS idx_payments_owner_uid         ON public.payments(owner_uid);
CREATE INDEX IF NOT EXISTS idx_deliveries_owner_uid       ON public.deliveries(owner_uid);
CREATE INDEX IF NOT EXISTS idx_delivery_items_owner_uid   ON public.delivery_line_items(owner_uid);
CREATE INDEX IF NOT EXISTS idx_subscriptions_owner_uid    ON public.subscriptions(owner_uid);
CREATE INDEX IF NOT EXISTS idx_support_tickets_owner_uid  ON public.support_tickets(owner_uid);
CREATE INDEX IF NOT EXISTS idx_support_messages_owner_uid ON public.support_messages(owner_uid);

-- ── 3. Enable RLS on all core app tables + admin_users ────────
ALTER TABLE public.admin_users            ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.users                  ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.transactions           ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.transaction_line_items ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.expenses               ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.products               ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.parties                ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.payments               ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.deliveries             ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.delivery_line_items    ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.audit_log              ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.subscriptions          ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.notifications          ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.support_tickets        ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.support_messages       ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.platform_settings      ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.promo_codes            ENABLE ROW LEVEL SECURITY;

-- Optional table: app_sync (absent on some live deployments)
DO $$
BEGIN
    IF to_regclass('public.app_sync') IS NOT NULL THEN
        EXECUTE 'ALTER TABLE public.app_sync ADD COLUMN IF NOT EXISTS owner_uid uuid REFERENCES auth.users(id)';
        EXECUTE 'CREATE INDEX IF NOT EXISTS idx_app_sync_owner_uid ON public.app_sync(owner_uid)';
        EXECUTE 'ALTER TABLE public.app_sync ENABLE ROW LEVEL SECURITY';
        EXECUTE 'REVOKE ALL ON TABLE public.app_sync FROM anon';
    END IF;
END $$;

-- Live table: crash_reports (present in production cig4 project)
DO $$
BEGIN
    IF to_regclass('public.crash_reports') IS NOT NULL THEN
        EXECUTE 'ALTER TABLE public.crash_reports ADD COLUMN IF NOT EXISTS owner_uid uuid REFERENCES auth.users(id)';
        EXECUTE 'CREATE INDEX IF NOT EXISTS idx_crash_reports_owner_uid ON public.crash_reports(owner_uid)';
        EXECUTE 'ALTER TABLE public.crash_reports ENABLE ROW LEVEL SECURITY';
        EXECUTE 'REVOKE ALL ON TABLE public.crash_reports FROM anon';
    END IF;
END $$;

-- ── 4. Defense-in-depth: revoke anonymous access ──────────────
REVOKE ALL ON TABLE public.admin_users            FROM anon;
REVOKE ALL ON TABLE public.users                  FROM anon;
REVOKE ALL ON TABLE public.transactions           FROM anon;
REVOKE ALL ON TABLE public.transaction_line_items FROM anon;
REVOKE ALL ON TABLE public.expenses               FROM anon;
REVOKE ALL ON TABLE public.products               FROM anon;
REVOKE ALL ON TABLE public.parties                FROM anon;
REVOKE ALL ON TABLE public.payments               FROM anon;
REVOKE ALL ON TABLE public.deliveries             FROM anon;
REVOKE ALL ON TABLE public.delivery_line_items    FROM anon;
REVOKE ALL ON TABLE public.audit_log              FROM anon;
REVOKE ALL ON TABLE public.subscriptions          FROM anon;
REVOKE ALL ON TABLE public.notifications          FROM anon;
REVOKE ALL ON TABLE public.support_tickets        FROM anon;
REVOKE ALL ON TABLE public.support_messages       FROM anon;
REVOKE ALL ON TABLE public.platform_settings      FROM anon;
REVOKE ALL ON TABLE public.promo_codes            FROM anon;

-- admin_users is managed solely via service_role / Supabase SQL Editor
REVOKE INSERT, UPDATE, DELETE ON TABLE public.admin_users FROM authenticated;

-- ── 4b. Drop legacy open anon/permissive policies ─────────────
DO $$
DECLARE
    pol record;
BEGIN
    FOR pol IN
        SELECT schemaname, tablename, policyname
        FROM pg_policies
        WHERE schemaname = 'public'
          AND (
              policyname LIKE 'anon_%'
              OR policyname = 'service_all_crash'
          )
    LOOP
        EXECUTE format('DROP POLICY IF EXISTS %I ON %I.%I', pol.policyname, pol.schemaname, pol.tablename);
    END LOOP;
END $$;

-- ── 5. RLS Policies (authenticated role only; anon denied) ────

-- admin_users: authenticated user may only check their own membership
DROP POLICY IF EXISTS admin_users_select_self ON public.admin_users;
CREATE POLICY admin_users_select_self
    ON public.admin_users
    FOR SELECT
    TO authenticated
    USING (user_id = (select auth.uid()));

-- Platform admin-only tables: platform_settings, promo_codes, audit_log
DROP POLICY IF EXISTS platform_settings_admin_all ON public.platform_settings;
CREATE POLICY platform_settings_admin_all
    ON public.platform_settings
    FOR ALL
    TO authenticated
    USING ((select public.is_platform_admin()))
    WITH CHECK ((select public.is_platform_admin()));

DROP POLICY IF EXISTS promo_codes_admin_all ON public.promo_codes;
CREATE POLICY promo_codes_admin_all
    ON public.promo_codes
    FOR ALL
    TO authenticated
    USING ((select public.is_platform_admin()))
    WITH CHECK ((select public.is_platform_admin()));

DROP POLICY IF EXISTS audit_log_admin_all ON public.audit_log;
CREATE POLICY audit_log_admin_all
    ON public.audit_log
    FOR ALL
    TO authenticated
    USING ((select public.is_platform_admin()))
    WITH CHECK ((select public.is_platform_admin()));

-- subscriptions: admin has full access; authenticated owner can read own row
DROP POLICY IF EXISTS subscriptions_select_owner_or_admin ON public.subscriptions;
CREATE POLICY subscriptions_select_owner_or_admin
    ON public.subscriptions
    FOR SELECT
    TO authenticated
    USING (
        owner_uid = (select auth.uid())
        OR (select public.is_platform_admin())
    );

DROP POLICY IF EXISTS subscriptions_admin_insert ON public.subscriptions;
CREATE POLICY subscriptions_admin_insert
    ON public.subscriptions
    FOR INSERT
    TO authenticated
    WITH CHECK ((select public.is_platform_admin()));

DROP POLICY IF EXISTS subscriptions_admin_update ON public.subscriptions;
CREATE POLICY subscriptions_admin_update
    ON public.subscriptions
    FOR UPDATE
    TO authenticated
    USING ((select public.is_platform_admin()))
    WITH CHECK ((select public.is_platform_admin()));

DROP POLICY IF EXISTS subscriptions_admin_delete ON public.subscriptions;
CREATE POLICY subscriptions_admin_delete
    ON public.subscriptions
    FOR DELETE
    TO authenticated
    USING ((select public.is_platform_admin()));

-- notifications: authenticated users read broadcast or phone-targeted rows; admin writes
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
            AND target_phone = COALESCE((select auth.jwt() ->> 'phone'), '')
        )
        OR (select public.is_platform_admin())
    );

DROP POLICY IF EXISTS notifications_admin_insert ON public.notifications;
CREATE POLICY notifications_admin_insert
    ON public.notifications
    FOR INSERT
    TO authenticated
    WITH CHECK ((select public.is_platform_admin()));

DROP POLICY IF EXISTS notifications_admin_update ON public.notifications;
CREATE POLICY notifications_admin_update
    ON public.notifications
    FOR UPDATE
    TO authenticated
    USING ((select public.is_platform_admin()))
    WITH CHECK ((select public.is_platform_admin()));

DROP POLICY IF EXISTS notifications_admin_delete ON public.notifications;
CREATE POLICY notifications_admin_delete
    ON public.notifications
    FOR DELETE
    TO authenticated
    USING ((select public.is_platform_admin()));

-- support_tickets: ticket owner or platform admin
DROP POLICY IF EXISTS support_tickets_owner_or_admin_select ON public.support_tickets;
CREATE POLICY support_tickets_owner_or_admin_select
    ON public.support_tickets
    FOR SELECT
    TO authenticated
    USING (
        owner_uid = (select auth.uid())
        OR (select public.is_platform_admin())
    );

DROP POLICY IF EXISTS support_tickets_owner_or_admin_insert ON public.support_tickets;
CREATE POLICY support_tickets_owner_or_admin_insert
    ON public.support_tickets
    FOR INSERT
    TO authenticated
    WITH CHECK (
        owner_uid = (select auth.uid())
        OR (select public.is_platform_admin())
    );

DROP POLICY IF EXISTS support_tickets_owner_or_admin_update ON public.support_tickets;
CREATE POLICY support_tickets_owner_or_admin_update
    ON public.support_tickets
    FOR UPDATE
    TO authenticated
    USING (
        owner_uid = (select auth.uid())
        OR (select public.is_platform_admin())
    )
    WITH CHECK (
        owner_uid = (select auth.uid())
        OR (select public.is_platform_admin())
    );

DROP POLICY IF EXISTS support_tickets_admin_delete ON public.support_tickets;
CREATE POLICY support_tickets_admin_delete
    ON public.support_tickets
    FOR DELETE
    TO authenticated
    USING ((select public.is_platform_admin()));

-- support_messages: ticket owner (via parent ticket or owner_uid) or platform admin
DROP POLICY IF EXISTS support_messages_owner_or_admin_select ON public.support_messages;
CREATE POLICY support_messages_owner_or_admin_select
    ON public.support_messages
    FOR SELECT
    TO authenticated
    USING (
        owner_uid = (select auth.uid())
        OR (select public.is_platform_admin())
        OR EXISTS (
            SELECT 1
            FROM public.support_tickets t
            WHERE t.id = support_messages.ticket_id
              AND t.owner_uid = (select auth.uid())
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
            owner_uid = (select auth.uid())
            AND EXISTS (
                SELECT 1
                FROM public.support_tickets t
                WHERE t.id = support_messages.ticket_id
                  AND t.owner_uid = (select auth.uid())
            )
        )
    );

DROP POLICY IF EXISTS support_messages_admin_update ON public.support_messages;
CREATE POLICY support_messages_admin_update
    ON public.support_messages
    FOR UPDATE
    TO authenticated
    USING ((select public.is_platform_admin()))
    WITH CHECK ((select public.is_platform_admin()));

DROP POLICY IF EXISTS support_messages_admin_delete ON public.support_messages;
CREATE POLICY support_messages_admin_delete
    ON public.support_messages
    FOR DELETE
    TO authenticated
    USING ((select public.is_platform_admin()));

-- Tenant/store-scoped tables: owner_uid = auth.uid() OR is_platform_admin()
DROP POLICY IF EXISTS users_owner_or_admin_all ON public.users;
CREATE POLICY users_owner_or_admin_all
    ON public.users
    FOR ALL
    TO authenticated
    USING (
        owner_uid = (select auth.uid())
        OR (select public.is_platform_admin())
    )
    WITH CHECK (
        owner_uid = (select auth.uid())
        OR (select public.is_platform_admin())
    );

DROP POLICY IF EXISTS transactions_owner_or_admin_all ON public.transactions;
CREATE POLICY transactions_owner_or_admin_all
    ON public.transactions
    FOR ALL
    TO authenticated
    USING (
        owner_uid = (select auth.uid())
        OR (select public.is_platform_admin())
    )
    WITH CHECK (
        owner_uid = (select auth.uid())
        OR (select public.is_platform_admin())
    );

DROP POLICY IF EXISTS transaction_line_items_owner_or_admin_all ON public.transaction_line_items;
CREATE POLICY transaction_line_items_owner_or_admin_all
    ON public.transaction_line_items
    FOR ALL
    TO authenticated
    USING (
        owner_uid = (select auth.uid())
        OR (select public.is_platform_admin())
    )
    WITH CHECK (
        owner_uid = (select auth.uid())
        OR (select public.is_platform_admin())
    );

DROP POLICY IF EXISTS expenses_owner_or_admin_all ON public.expenses;
CREATE POLICY expenses_owner_or_admin_all
    ON public.expenses
    FOR ALL
    TO authenticated
    USING (
        owner_uid = (select auth.uid())
        OR (select public.is_platform_admin())
    )
    WITH CHECK (
        owner_uid = (select auth.uid())
        OR (select public.is_platform_admin())
    );

DROP POLICY IF EXISTS products_owner_or_admin_all ON public.products;
CREATE POLICY products_owner_or_admin_all
    ON public.products
    FOR ALL
    TO authenticated
    USING (
        owner_uid = (select auth.uid())
        OR (select public.is_platform_admin())
    )
    WITH CHECK (
        owner_uid = (select auth.uid())
        OR (select public.is_platform_admin())
    );

DROP POLICY IF EXISTS parties_owner_or_admin_all ON public.parties;
CREATE POLICY parties_owner_or_admin_all
    ON public.parties
    FOR ALL
    TO authenticated
    USING (
        owner_uid = (select auth.uid())
        OR (select public.is_platform_admin())
    )
    WITH CHECK (
        owner_uid = (select auth.uid())
        OR (select public.is_platform_admin())
    );

DROP POLICY IF EXISTS payments_owner_or_admin_all ON public.payments;
CREATE POLICY payments_owner_or_admin_all
    ON public.payments
    FOR ALL
    TO authenticated
    USING (
        owner_uid = (select auth.uid())
        OR (select public.is_platform_admin())
    )
    WITH CHECK (
        owner_uid = (select auth.uid())
        OR (select public.is_platform_admin())
    );

DROP POLICY IF EXISTS deliveries_owner_or_admin_all ON public.deliveries;
CREATE POLICY deliveries_owner_or_admin_all
    ON public.deliveries
    FOR ALL
    TO authenticated
    USING (
        owner_uid = (select auth.uid())
        OR (select public.is_platform_admin())
    )
    WITH CHECK (
        owner_uid = (select auth.uid())
        OR (select public.is_platform_admin())
    );

DROP POLICY IF EXISTS delivery_line_items_owner_or_admin_all ON public.delivery_line_items;
CREATE POLICY delivery_line_items_owner_or_admin_all
    ON public.delivery_line_items
    FOR ALL
    TO authenticated
    USING (
        owner_uid = (select auth.uid())
        OR (select public.is_platform_admin())
    )
    WITH CHECK (
        owner_uid = (select auth.uid())
        OR (select public.is_platform_admin())
    );

-- Optional table: app_sync (absent on some live deployments)
DO $$
BEGIN
    IF to_regclass('public.app_sync') IS NOT NULL THEN
        EXECUTE 'DROP POLICY IF EXISTS app_sync_owner_or_admin_all ON public.app_sync';
        EXECUTE $pol$
            CREATE POLICY app_sync_owner_or_admin_all
                ON public.app_sync
                FOR ALL
                TO authenticated
                USING (
                    owner_uid = (select auth.uid())
                    OR (select public.is_platform_admin())
                )
                WITH CHECK (
                    owner_uid = (select auth.uid())
                    OR (select public.is_platform_admin())
                )
        $pol$;
    END IF;
END $$;

-- Live table: crash_reports (authenticated can submit own report; admin manages all)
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
                    owner_uid = (select auth.uid())
                    OR (select public.is_platform_admin())
                )
        $pol$;

        EXECUTE 'DROP POLICY IF EXISTS crash_reports_admin_select ON public.crash_reports';
        EXECUTE $pol$
            CREATE POLICY crash_reports_admin_select
                ON public.crash_reports
                FOR SELECT
                TO authenticated
                USING ((select public.is_platform_admin()))
        $pol$;

        EXECUTE 'DROP POLICY IF EXISTS crash_reports_admin_update ON public.crash_reports';
        EXECUTE $pol$
            CREATE POLICY crash_reports_admin_update
                ON public.crash_reports
                FOR UPDATE
                TO authenticated
                USING ((select public.is_platform_admin()))
                WITH CHECK ((select public.is_platform_admin()))
        $pol$;

        EXECUTE 'DROP POLICY IF EXISTS crash_reports_admin_delete ON public.crash_reports';
        EXECUTE $pol$
            CREATE POLICY crash_reports_admin_delete
                ON public.crash_reports
                FOR DELETE
                TO authenticated
                USING ((select public.is_platform_admin()))
        $pol$;
    END IF;
END $$;
