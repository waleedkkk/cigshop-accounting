-- ============================================================
-- CIGShop - Fresh Supabase Schema (Multi-Tenant Auth + RLS)
-- Run this ENTIRE script in Supabase SQL Editor
-- It will DROP all existing tables and recreate them cleanly
-- ============================================================

-- ── Step 1: Drop all existing tables ─────────────────────────
DROP TABLE IF EXISTS public.delivery_line_items CASCADE;
DROP TABLE IF EXISTS public.deliveries CASCADE;
DROP TABLE IF EXISTS public.transaction_line_items CASCADE;
DROP TABLE IF EXISTS public.transactions CASCADE;
DROP TABLE IF EXISTS public.payments CASCADE;
DROP TABLE IF EXISTS public.expenses CASCADE;
DROP TABLE IF EXISTS public.checks CASCADE;
DROP TABLE IF EXISTS public.stock_adjustments CASCADE;
DROP TABLE IF EXISTS public.shifts CASCADE;
DROP TABLE IF EXISTS public.products CASCADE;
DROP TABLE IF EXISTS public.parties CASCADE;
DROP TABLE IF EXISTS public.audit_log CASCADE;
DROP TABLE IF EXISTS public.users CASCADE;
DROP TABLE IF EXISTS public.app_sync CASCADE;
DROP TABLE IF EXISTS public.subscriptions CASCADE;
DROP TABLE IF EXISTS public.notifications CASCADE;
DROP TABLE IF EXISTS public.support_messages CASCADE;
DROP TABLE IF EXISTS public.support_tickets CASCADE;
DROP TABLE IF EXISTS public.platform_settings CASCADE;
DROP TABLE IF EXISTS public.promo_codes CASCADE;
DROP TABLE IF EXISTS public.crash_reports CASCADE;
DROP TABLE IF EXISTS public.admin_users CASCADE;

-- ── Step 2: Auth helper functions ─────────────────────────────
CREATE TABLE public.admin_users (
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

-- ── Step 3: Create tables ─────────────────────────────────────

-- users
CREATE TABLE public.users (
    id           text NOT NULL,
    name         text NOT NULL DEFAULT '',
    phone        text NOT NULL DEFAULT '',
    password     text NOT NULL DEFAULT '',
    role         text NOT NULL DEFAULT 'مشاهد',
    owner_phone  text NOT NULL DEFAULT '',
    owner_uid    uuid REFERENCES auth.users(id) DEFAULT public.current_tenant_uid(),
    auth_uid     uuid UNIQUE REFERENCES auth.users(id) ON DELETE SET NULL,
    PRIMARY KEY (owner_phone, id)
);

-- transactions
CREATE TABLE public.transactions (
    id               text NOT NULL,
    date             text NOT NULL DEFAULT '',
    party            text NOT NULL DEFAULT '',
    type             text NOT NULL DEFAULT '',
    subtotal         text NOT NULL DEFAULT '0',
    discount         text NOT NULL DEFAULT '0',
    tax              text NOT NULL DEFAULT '0',
    total            text NOT NULL DEFAULT '0',
    paid             text NOT NULL DEFAULT '0',
    due              text NOT NULL DEFAULT '0',
    status           text NOT NULL DEFAULT '',
    status_label     text NOT NULL DEFAULT '',
    payment_method   text,
    due_date         text,
    payment_history  jsonb,
    discount_type    text,
    discount_value   text NOT NULL DEFAULT '0',
    tax_percent      text NOT NULL DEFAULT '0',
    currency_code    text NOT NULL DEFAULT '',
    exchange_rate    text NOT NULL DEFAULT '1',
    original_total   text DEFAULT NULL,
    created_by_uid   text NOT NULL DEFAULT '',
    created_by_name  text NOT NULL DEFAULT '',
    shift_id         text DEFAULT NULL,
    updated_at       bigint NOT NULL DEFAULT 0,
    deleted_at       bigint DEFAULT NULL,
    owner_phone      text NOT NULL DEFAULT '',
    owner_uid        uuid REFERENCES auth.users(id) DEFAULT public.current_tenant_uid(),
    PRIMARY KEY (owner_phone, id)
);

-- transaction_line_items
CREATE TABLE public.transaction_line_items (
    id              text NOT NULL,
    tx_id           text NOT NULL DEFAULT '',
    product_id      text NOT NULL DEFAULT '',
    product_name    text NOT NULL DEFAULT '',
    quantity        bigint NOT NULL DEFAULT 0,
    unit_price      text NOT NULL DEFAULT '0',
    line_total      text NOT NULL DEFAULT '0',
    free_qty        bigint NOT NULL DEFAULT 0,
    offer_saving    text NOT NULL DEFAULT '0',
    cost_at_sale    text NOT NULL DEFAULT '0',
    sold_unit       text NOT NULL DEFAULT '',
    sold_qty        integer NOT NULL DEFAULT 0,
    unit_multiplier integer NOT NULL DEFAULT 1 CHECK (unit_multiplier >= 1),
    updated_at      bigint NOT NULL DEFAULT 0,
    deleted_at      bigint DEFAULT NULL,
    owner_phone     text NOT NULL DEFAULT '',
    owner_uid       uuid REFERENCES auth.users(id) DEFAULT public.current_tenant_uid(),
    PRIMARY KEY (owner_phone, id)
);

-- expenses
CREATE TABLE public.expenses (
    id                   text NOT NULL,
    date                 text NOT NULL DEFAULT '',
    category             text NOT NULL DEFAULT '',
    notes                text NOT NULL DEFAULT '',
    amount               text NOT NULL DEFAULT '0',
    paid                 text NOT NULL DEFAULT '0',
    due                  text NOT NULL DEFAULT '0',
    status               text NOT NULL DEFAULT '',
    status_label         text NOT NULL DEFAULT '',
    due_date             text,
    payment_method       text,
    is_recurring         boolean NOT NULL DEFAULT false,
    recurring_frequency  text,
    last_generated       text,
    is_variable_amount   boolean NOT NULL DEFAULT false,
    currency_code        text NOT NULL DEFAULT '',
    exchange_rate        text NOT NULL DEFAULT '1',
    original_amount      text DEFAULT NULL,
    created_by_uid       text NOT NULL DEFAULT '',
    created_by_name      text NOT NULL DEFAULT '',
    shift_id             text DEFAULT NULL,
    updated_at           bigint NOT NULL DEFAULT 0,
    deleted_at           bigint DEFAULT NULL,
    owner_phone          text NOT NULL DEFAULT '',
    owner_uid            uuid REFERENCES auth.users(id) DEFAULT public.current_tenant_uid(),
    PRIMARY KEY (owner_phone, id)
);

-- products
CREATE TABLE public.products (
    id             text NOT NULL,
    name           text NOT NULL DEFAULT '',
    sku            text NOT NULL DEFAULT '',
    mode           text NOT NULL DEFAULT '',
    stock          bigint NOT NULL DEFAULT 0,
    stock_unit     text NOT NULL DEFAULT '',
    price          text NOT NULL DEFAULT '0',
    price_unit     text NOT NULL DEFAULT '',
    is_low         boolean NOT NULL DEFAULT false,
    cost_price     text NOT NULL DEFAULT '0',
    category       text,
    offer_enabled  boolean NOT NULL DEFAULT false,
    offer_buy_qty  bigint NOT NULL DEFAULT 0,
    offer_get_qty  bigint NOT NULL DEFAULT 0,
    image_url      text,
    extra_barcodes text,
    pack_unit_name text NOT NULL DEFAULT '',
    pack_size      integer NOT NULL DEFAULT 1 CHECK (pack_size >= 1),
    pack_price     text NOT NULL DEFAULT '0',
    pack_barcode   text NOT NULL DEFAULT '',
    updated_at     bigint NOT NULL DEFAULT 0,
    deleted_at     bigint DEFAULT NULL,
    owner_phone    text NOT NULL DEFAULT '',
    owner_uid      uuid REFERENCES auth.users(id) DEFAULT public.current_tenant_uid(),
    PRIMARY KEY (owner_phone, id)
);

-- parties (customers & suppliers)
CREATE TABLE public.parties (
    id           text NOT NULL,
    name         text NOT NULL DEFAULT '',
    phone        text NOT NULL DEFAULT '',
    address      text NOT NULL DEFAULT '',
    type         text NOT NULL DEFAULT 'CUSTOMER',
    credit_limit text NOT NULL DEFAULT '0',
    updated_at   bigint NOT NULL DEFAULT 0,
    deleted_at   bigint DEFAULT NULL,
    owner_phone  text NOT NULL DEFAULT '',
    owner_uid    uuid REFERENCES auth.users(id) DEFAULT public.current_tenant_uid(),
    PRIMARY KEY (owner_phone, id)
);

-- payments
CREATE TABLE public.payments (
    id              text NOT NULL,
    date            text NOT NULL DEFAULT '',
    party_name      text NOT NULL DEFAULT '',
    amount          text NOT NULL DEFAULT '0',
    method          text NOT NULL DEFAULT '',
    notes           text NOT NULL DEFAULT '',
    tx_id           text,
    currency_code   text NOT NULL DEFAULT '',
    exchange_rate   text NOT NULL DEFAULT '1',
    original_amount text DEFAULT NULL,
    created_by_uid  text NOT NULL DEFAULT '',
    created_by_name text NOT NULL DEFAULT '',
    shift_id        text DEFAULT NULL,
    updated_at      bigint NOT NULL DEFAULT 0,
    deleted_at      bigint DEFAULT NULL,
    owner_phone     text NOT NULL DEFAULT '',
    owner_uid       uuid REFERENCES auth.users(id) DEFAULT public.current_tenant_uid(),
    PRIMARY KEY (owner_phone, id)
);

-- checks (post-dated incoming & outgoing checks)
CREATE TABLE public.checks (
    id              text   NOT NULL,
    direction       text   NOT NULL DEFAULT 'INCOMING' CHECK (direction IN ('INCOMING', 'OUTGOING')),
    check_number    text   NOT NULL DEFAULT '',
    bank_name       text   NOT NULL DEFAULT '',
    party_name      text   NOT NULL DEFAULT '',
    amount          text   NOT NULL DEFAULT '0',
    currency_code   text   NOT NULL DEFAULT '',
    exchange_rate   text   NOT NULL DEFAULT '1',
    original_amount text   DEFAULT NULL,
    issue_date      text   NOT NULL DEFAULT '',
    due_date        text   NOT NULL DEFAULT '',
    status          text   NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'CLEARED', 'BOUNCED', 'CANCELLED')),
    tx_id           text   DEFAULT NULL,
    payment_id      text   DEFAULT NULL,
    notes           text   NOT NULL DEFAULT '',
    created_by_uid  text   NOT NULL DEFAULT '',
    created_by_name text   NOT NULL DEFAULT '',
    shift_id        text   DEFAULT NULL,
    updated_at      bigint NOT NULL DEFAULT 0,
    deleted_at      bigint DEFAULT NULL,
    owner_phone     text   NOT NULL DEFAULT '',
    owner_uid       uuid   REFERENCES auth.users(id) DEFAULT public.current_tenant_uid(),
    PRIMARY KEY (owner_phone, id)
);

-- stock_adjustments (barcode stocktaking & damaged/loss)
CREATE TABLE public.stock_adjustments (
    id               text    NOT NULL,
    date             text    NOT NULL DEFAULT '',
    product_id       text    NOT NULL DEFAULT '',
    product_name     text    NOT NULL DEFAULT '',
    reason           text    NOT NULL DEFAULT 'جرد',
    quantity_delta   integer NOT NULL DEFAULT 0,
    unit_cost        text    NOT NULL DEFAULT '0',
    total_loss_value text    NOT NULL DEFAULT '0',
    notes            text    NOT NULL DEFAULT '',
    created_by_uid   text    NOT NULL DEFAULT '',
    created_by_name  text    NOT NULL DEFAULT '',
    shift_id         text    DEFAULT NULL,
    updated_at       bigint  NOT NULL DEFAULT 0,
    deleted_at       bigint  DEFAULT NULL,
    owner_phone      text    NOT NULL DEFAULT '',
    owner_uid        uuid    REFERENCES auth.users(id) DEFAULT public.current_tenant_uid(),
    PRIMARY KEY (owner_phone, id)
);

-- shifts (cash drawer & Z-Report)
CREATE TABLE public.shifts (
    id                text    NOT NULL,
    cashier_uid       text    NOT NULL DEFAULT '',
    cashier_name      text    NOT NULL DEFAULT '',
    opened_at         bigint  NOT NULL DEFAULT 0,
    closed_at         bigint  DEFAULT NULL,
    opening_cash      text    NOT NULL DEFAULT '0',
    expected_cash     text    NOT NULL DEFAULT '0',
    closing_cash      text    DEFAULT NULL,
    cash_difference   text    DEFAULT NULL,
    total_sales       text    NOT NULL DEFAULT '0',
    cash_sales        text    NOT NULL DEFAULT '0',
    non_cash_sales    text    NOT NULL DEFAULT '0',
    credit_sales      text    NOT NULL DEFAULT '0',
    total_returns     text    NOT NULL DEFAULT '0',
    total_expenses    text    NOT NULL DEFAULT '0',
    total_collections text    NOT NULL DEFAULT '0',
    tx_count          integer NOT NULL DEFAULT 0,
    status            text    NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'CLOSED')),
    notes             text    NOT NULL DEFAULT '',
    updated_at        bigint  NOT NULL DEFAULT 0,
    deleted_at        bigint  DEFAULT NULL,
    owner_phone       text    NOT NULL DEFAULT '',
    owner_uid         uuid    REFERENCES auth.users(id) DEFAULT public.current_tenant_uid(),
    PRIMARY KEY (owner_phone, id)
);

-- deliveries
CREATE TABLE public.deliveries (
    id              text NOT NULL,
    date            text NOT NULL DEFAULT '',
    party_id        text NOT NULL DEFAULT '',
    party_name      text NOT NULL DEFAULT '',
    party_phone     text NOT NULL DEFAULT '',
    address         text NOT NULL DEFAULT '',
    driver_name     text NOT NULL DEFAULT '',
    delivery_cost   text NOT NULL DEFAULT '0',
    status          text NOT NULL DEFAULT '',
    notes           text NOT NULL DEFAULT '',
    transaction_id  text,
    updated_at      bigint NOT NULL DEFAULT 0,
    deleted_at      bigint DEFAULT NULL,
    owner_phone     text NOT NULL DEFAULT '',
    owner_uid       uuid REFERENCES auth.users(id) DEFAULT public.current_tenant_uid(),
    PRIMARY KEY (owner_phone, id)
);

-- delivery_line_items
CREATE TABLE public.delivery_line_items (
    id           text NOT NULL,
    delivery_id  text NOT NULL DEFAULT '',
    product_id   text NOT NULL DEFAULT '',
    product_name text NOT NULL DEFAULT '',
    quantity     bigint NOT NULL DEFAULT 0,
    unit         text NOT NULL DEFAULT '',
    updated_at   bigint NOT NULL DEFAULT 0,
    deleted_at   bigint DEFAULT NULL,
    owner_phone  text NOT NULL DEFAULT '',
    owner_uid    uuid REFERENCES auth.users(id) DEFAULT public.current_tenant_uid(),
    PRIMARY KEY (owner_phone, id)
);

-- audit_log
CREATE TABLE public.audit_log (
    id          text NOT NULL,
    timestamp   text NOT NULL DEFAULT '',
    user_name   text NOT NULL DEFAULT '',
    user_role   text NOT NULL DEFAULT '',
    action      text NOT NULL DEFAULT '',
    target      text NOT NULL DEFAULT '',
    details     text NOT NULL DEFAULT '',
    updated_at  bigint NOT NULL DEFAULT 0,
    deleted_at  bigint DEFAULT NULL,
    owner_phone text NOT NULL DEFAULT '',
    owner_uid   uuid REFERENCES auth.users(id) DEFAULT public.current_tenant_uid(),
    PRIMARY KEY (owner_phone, id)
);

-- shop_settings (per-tenant settings sync)
CREATE TABLE public.shop_settings (
    owner_uid   uuid PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE DEFAULT public.current_tenant_uid(),
    owner_phone text NOT NULL DEFAULT '',
    data        jsonb NOT NULL DEFAULT '{}'::jsonb,
    updated_at  bigint NOT NULL DEFAULT 0
);

-- app_sync (optional backup blob)
CREATE TABLE public.app_sync (
    id        text PRIMARY KEY,
    data      jsonb NOT NULL DEFAULT '{}',
    owner_uid uuid REFERENCES auth.users(id) DEFAULT public.current_tenant_uid()
);

-- subscriptions
CREATE TABLE public.subscriptions (
    id              text PRIMARY KEY DEFAULT gen_random_uuid()::text,
    user_phone      text NOT NULL DEFAULT '',
    user_name       text NOT NULL DEFAULT '',
    plan            text NOT NULL DEFAULT 'free',
    status          text NOT NULL DEFAULT 'active',
    payment_method  text NOT NULL DEFAULT '',
    start_date      text NOT NULL DEFAULT '',
    end_date        text NOT NULL DEFAULT '',
    amount_paid     double precision NOT NULL DEFAULT 0,
    currency        text NOT NULL DEFAULT 'ILS',
    promo_code      text,
    notes           text,
    created_at      timestamptz NOT NULL DEFAULT now(),
    owner_uid       uuid REFERENCES auth.users(id)
);

-- notifications (admin → users, read-only for app)
CREATE TABLE public.notifications (
    id           bigserial PRIMARY KEY,
    title        text NOT NULL DEFAULT '',
    body         text NOT NULL DEFAULT '',
    target_phone text,
    target_all   boolean NOT NULL DEFAULT false,
    expires_at   timestamptz,
    created_at   timestamptz NOT NULL DEFAULT now()
);

-- support_tickets
CREATE TABLE public.support_tickets (
    id                bigserial PRIMARY KEY,
    user_phone        text NOT NULL DEFAULT '',
    user_name         text NOT NULL DEFAULT '',
    subject           text NOT NULL DEFAULT '',
    category          text DEFAULT 'عام',
    status            text NOT NULL DEFAULT 'مفتوح',
    device_model      text DEFAULT '',
    os_version        text DEFAULT '',
    app_version       text DEFAULT '',
    subscription_plan text DEFAULT 'free',
    created_at        timestamptz NOT NULL DEFAULT now(),
    updated_at        timestamptz NOT NULL DEFAULT now(),
    owner_uid         uuid REFERENCES auth.users(id) DEFAULT public.current_tenant_uid()
);

-- support_messages
CREATE TABLE public.support_messages (
    id         bigserial PRIMARY KEY,
    ticket_id  bigint NOT NULL,
    sender     text NOT NULL DEFAULT '',
    body       text NOT NULL DEFAULT '',
    created_at timestamptz NOT NULL DEFAULT now(),
    owner_uid  uuid REFERENCES auth.users(id) DEFAULT public.current_tenant_uid()
);

-- platform_settings
CREATE TABLE public.platform_settings (
    key        text PRIMARY KEY,
    value      text NOT NULL DEFAULT ''
);

-- promo_codes
CREATE TABLE public.promo_codes (
    id               bigserial PRIMARY KEY,
    code             text UNIQUE NOT NULL,
    discount_percent int NOT NULL DEFAULT 0,
    max_uses         int NOT NULL DEFAULT 1,
    used_count       int NOT NULL DEFAULT 0,
    is_active        boolean NOT NULL DEFAULT true,
    valid_until      date,
    applicable_plans text DEFAULT 'all',
    created_at       timestamptz NOT NULL DEFAULT now()
);

-- crash_reports
CREATE TABLE public.crash_reports (
    id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_phone text,
    report      text NOT NULL,
    status      text DEFAULT 'new',
    created_at  timestamptz DEFAULT now(),
    owner_uid   uuid REFERENCES auth.users(id) DEFAULT public.current_tenant_uid()
);

-- ── Step 4: Enable RLS & revoke anon ──────────────────────────
ALTER TABLE public.admin_users            ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.users                  ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.transactions           ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.transaction_line_items ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.expenses               ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.checks                 ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.stock_adjustments      ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.shifts                 ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.products               ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.parties                ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.payments               ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.deliveries             ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.delivery_line_items    ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.audit_log              ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.shop_settings          ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.app_sync               ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.subscriptions          ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.notifications          ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.support_tickets        ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.support_messages       ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.platform_settings      ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.promo_codes            ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.crash_reports          ENABLE ROW LEVEL SECURITY;

REVOKE ALL ON TABLE public.admin_users            FROM anon;
REVOKE ALL ON TABLE public.users                  FROM anon;
REVOKE ALL ON TABLE public.transactions           FROM anon;
REVOKE ALL ON TABLE public.transaction_line_items FROM anon;
REVOKE ALL ON TABLE public.expenses               FROM anon;
REVOKE ALL ON TABLE public.checks                 FROM anon;
REVOKE ALL ON TABLE public.stock_adjustments      FROM anon;
REVOKE ALL ON TABLE public.shifts                 FROM anon;
REVOKE ALL ON TABLE public.products               FROM anon;
REVOKE ALL ON TABLE public.parties                FROM anon;
REVOKE ALL ON TABLE public.payments               FROM anon;
REVOKE ALL ON TABLE public.deliveries             FROM anon;
REVOKE ALL ON TABLE public.delivery_line_items    FROM anon;
REVOKE ALL ON TABLE public.audit_log              FROM anon;
REVOKE ALL ON TABLE public.shop_settings          FROM anon;
REVOKE ALL ON TABLE public.app_sync               FROM anon;
REVOKE ALL ON TABLE public.subscriptions          FROM anon;
REVOKE ALL ON TABLE public.notifications          FROM anon;
REVOKE ALL ON TABLE public.support_tickets        FROM anon;
REVOKE ALL ON TABLE public.support_messages       FROM anon;
REVOKE ALL ON TABLE public.platform_settings      FROM anon;
REVOKE ALL ON TABLE public.promo_codes            FROM anon;
REVOKE ALL ON TABLE public.crash_reports          FROM anon;

REVOKE INSERT, UPDATE, DELETE ON TABLE public.admin_users FROM authenticated;

-- ── Step 5: RLS Policies (authenticated only; anon denied) ────
CREATE POLICY admin_users_select_self
    ON public.admin_users FOR SELECT TO authenticated
    USING (user_id = (select auth.uid()));

CREATE POLICY platform_settings_public_select
    ON public.platform_settings FOR SELECT TO authenticated
    USING (
        key IN ('limits', 'prices', 'admin_contact', 'content', 'feature_flags_plans', 'feature_flags_overrides')
        OR (select public.is_platform_admin())
    );
CREATE POLICY platform_settings_admin_insert
    ON public.platform_settings FOR INSERT TO authenticated
    WITH CHECK ((select public.is_platform_admin()));
CREATE POLICY platform_settings_admin_update
    ON public.platform_settings FOR UPDATE TO authenticated
    USING ((select public.is_platform_admin()))
    WITH CHECK ((select public.is_platform_admin()));
CREATE POLICY platform_settings_admin_delete
    ON public.platform_settings FOR DELETE TO authenticated
    USING ((select public.is_platform_admin()));

CREATE POLICY promo_codes_active_select
    ON public.promo_codes FOR SELECT TO authenticated
    USING (is_active = true OR (select public.is_platform_admin()));
CREATE POLICY promo_codes_admin_insert
    ON public.promo_codes FOR INSERT TO authenticated
    WITH CHECK ((select public.is_platform_admin()));
CREATE POLICY promo_codes_admin_update
    ON public.promo_codes FOR UPDATE TO authenticated
    USING ((select public.is_platform_admin()))
    WITH CHECK ((select public.is_platform_admin()));
CREATE POLICY promo_codes_admin_delete
    ON public.promo_codes FOR DELETE TO authenticated
    USING ((select public.is_platform_admin()));

CREATE POLICY subscriptions_select_owner_or_admin
    ON public.subscriptions FOR SELECT TO authenticated
    USING (owner_uid = (select public.current_tenant_uid()) OR (select public.is_platform_admin()));
CREATE POLICY subscriptions_admin_insert
    ON public.subscriptions FOR INSERT TO authenticated
    WITH CHECK ((select public.is_platform_admin()));
CREATE POLICY subscriptions_admin_update
    ON public.subscriptions FOR UPDATE TO authenticated
    USING ((select public.is_platform_admin()))
    WITH CHECK ((select public.is_platform_admin()));
CREATE POLICY subscriptions_admin_delete
    ON public.subscriptions FOR DELETE TO authenticated
    USING ((select public.is_platform_admin()));

CREATE POLICY notifications_select_targeted_or_admin
    ON public.notifications FOR SELECT TO authenticated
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
CREATE POLICY notifications_admin_insert
    ON public.notifications FOR INSERT TO authenticated
    WITH CHECK ((select public.is_platform_admin()));
CREATE POLICY notifications_admin_update
    ON public.notifications FOR UPDATE TO authenticated
    USING ((select public.is_platform_admin()))
    WITH CHECK ((select public.is_platform_admin()));
CREATE POLICY notifications_admin_delete
    ON public.notifications FOR DELETE TO authenticated
    USING ((select public.is_platform_admin()));

CREATE POLICY support_tickets_owner_or_admin_select
    ON public.support_tickets FOR SELECT TO authenticated
    USING (owner_uid = (select public.current_tenant_uid()) OR (select public.is_platform_admin()));
CREATE POLICY support_tickets_owner_or_admin_insert
    ON public.support_tickets FOR INSERT TO authenticated
    WITH CHECK (owner_uid = (select public.current_tenant_uid()) OR (select public.is_platform_admin()));
CREATE POLICY support_tickets_owner_or_admin_update
    ON public.support_tickets FOR UPDATE TO authenticated
    USING (owner_uid = (select public.current_tenant_uid()) OR (select public.is_platform_admin()))
    WITH CHECK (owner_uid = (select public.current_tenant_uid()) OR (select public.is_platform_admin()));
CREATE POLICY support_tickets_admin_delete
    ON public.support_tickets FOR DELETE TO authenticated
    USING ((select public.is_platform_admin()));

CREATE POLICY support_messages_owner_or_admin_select
    ON public.support_messages FOR SELECT TO authenticated
    USING (
        owner_uid = (select public.current_tenant_uid())
        OR (select public.is_platform_admin())
        OR EXISTS (
            SELECT 1 FROM public.support_tickets t
            WHERE t.id = support_messages.ticket_id
              AND t.owner_uid = (select public.current_tenant_uid())
        )
    );
CREATE POLICY support_messages_owner_or_admin_insert
    ON public.support_messages FOR INSERT TO authenticated
    WITH CHECK (
        (select public.is_platform_admin())
        OR (
            owner_uid = (select public.current_tenant_uid())
            AND EXISTS (
                SELECT 1 FROM public.support_tickets t
                WHERE t.id = support_messages.ticket_id
                  AND t.owner_uid = (select public.current_tenant_uid())
            )
        )
    );
CREATE POLICY support_messages_admin_update
    ON public.support_messages FOR UPDATE TO authenticated
    USING ((select public.is_platform_admin()))
    WITH CHECK ((select public.is_platform_admin()));
CREATE POLICY support_messages_admin_delete
    ON public.support_messages FOR DELETE TO authenticated
    USING ((select public.is_platform_admin()));

CREATE POLICY crash_reports_owner_or_admin_insert
    ON public.crash_reports FOR INSERT TO authenticated
    WITH CHECK (owner_uid = (select public.current_tenant_uid()) OR (select public.is_platform_admin()));
CREATE POLICY crash_reports_admin_select
    ON public.crash_reports FOR SELECT TO authenticated
    USING ((select public.is_platform_admin()));
CREATE POLICY crash_reports_admin_update
    ON public.crash_reports FOR UPDATE TO authenticated
    USING ((select public.is_platform_admin()))
    WITH CHECK ((select public.is_platform_admin()));
CREATE POLICY crash_reports_admin_delete
    ON public.crash_reports FOR DELETE TO authenticated
    USING ((select public.is_platform_admin()));

CREATE POLICY users_tenant_select
    ON public.users FOR SELECT TO authenticated
    USING (owner_uid = (select public.current_tenant_uid()) OR (select public.is_platform_admin()));
CREATE POLICY users_manager_insert
    ON public.users FOR INSERT TO authenticated
    WITH CHECK (
        (owner_uid = (select public.current_tenant_uid()) AND COALESCE((select auth.jwt() -> 'app_metadata' ->> 'role'), '') IN ('سوبر أدمن', 'مدير'))
        OR (select public.is_platform_admin())
    );
CREATE POLICY users_manager_or_self_update
    ON public.users FOR UPDATE TO authenticated
    USING (
        (owner_uid = (select public.current_tenant_uid()) AND (auth_uid = (select auth.uid()) OR COALESCE((select auth.jwt() -> 'app_metadata' ->> 'role'), '') IN ('سوبر أدمن', 'مدير')))
        OR (select public.is_platform_admin())
    )
    WITH CHECK (
        (owner_uid = (select public.current_tenant_uid()) AND (auth_uid = (select auth.uid()) OR COALESCE((select auth.jwt() -> 'app_metadata' ->> 'role'), '') IN ('سوبر أدمن', 'مدير')))
        OR (select public.is_platform_admin())
    );
CREATE POLICY users_manager_delete
    ON public.users FOR DELETE TO authenticated
    USING (
        (owner_uid = (select public.current_tenant_uid()) AND COALESCE((select auth.jwt() -> 'app_metadata' ->> 'role'), '') IN ('سوبر أدمن', 'مدير'))
        OR (select public.is_platform_admin())
    );

CREATE POLICY transactions_owner_or_admin_all
    ON public.transactions FOR ALL TO authenticated
    USING (owner_uid = (select public.current_tenant_uid()) OR (select public.is_platform_admin()))
    WITH CHECK (owner_uid = (select public.current_tenant_uid()) OR (select public.is_platform_admin()));

CREATE POLICY transaction_line_items_owner_or_admin_all
    ON public.transaction_line_items FOR ALL TO authenticated
    USING (owner_uid = (select public.current_tenant_uid()) OR (select public.is_platform_admin()))
    WITH CHECK (owner_uid = (select public.current_tenant_uid()) OR (select public.is_platform_admin()));

CREATE POLICY expenses_owner_or_admin_all
    ON public.expenses FOR ALL TO authenticated
    USING (owner_uid = (select public.current_tenant_uid()) OR (select public.is_platform_admin()))
    WITH CHECK (owner_uid = (select public.current_tenant_uid()) OR (select public.is_platform_admin()));

CREATE POLICY checks_owner_or_admin_all
    ON public.checks FOR ALL TO authenticated
    USING (owner_uid = (select public.current_tenant_uid()) OR (select public.is_platform_admin()))
    WITH CHECK (owner_uid = (select public.current_tenant_uid()) OR (select public.is_platform_admin()));

CREATE POLICY stock_adjustments_owner_or_admin_all
    ON public.stock_adjustments FOR ALL TO authenticated
    USING (owner_uid = (select public.current_tenant_uid()) OR (select public.is_platform_admin()))
    WITH CHECK (owner_uid = (select public.current_tenant_uid()) OR (select public.is_platform_admin()));

CREATE POLICY shifts_owner_or_admin_all
    ON public.shifts FOR ALL TO authenticated
    USING (owner_uid = (select public.current_tenant_uid()) OR (select public.is_platform_admin()))
    WITH CHECK (owner_uid = (select public.current_tenant_uid()) OR (select public.is_platform_admin()));

CREATE POLICY products_owner_or_admin_all
    ON public.products FOR ALL TO authenticated
    USING (owner_uid = (select public.current_tenant_uid()) OR (select public.is_platform_admin()))
    WITH CHECK (owner_uid = (select public.current_tenant_uid()) OR (select public.is_platform_admin()));

CREATE POLICY parties_owner_or_admin_all
    ON public.parties FOR ALL TO authenticated
    USING (owner_uid = (select public.current_tenant_uid()) OR (select public.is_platform_admin()))
    WITH CHECK (owner_uid = (select public.current_tenant_uid()) OR (select public.is_platform_admin()));

CREATE POLICY payments_owner_or_admin_all
    ON public.payments FOR ALL TO authenticated
    USING (owner_uid = (select public.current_tenant_uid()) OR (select public.is_platform_admin()))
    WITH CHECK (owner_uid = (select public.current_tenant_uid()) OR (select public.is_platform_admin()));

CREATE POLICY deliveries_owner_or_admin_all
    ON public.deliveries FOR ALL TO authenticated
    USING (owner_uid = (select public.current_tenant_uid()) OR (select public.is_platform_admin()))
    WITH CHECK (owner_uid = (select public.current_tenant_uid()) OR (select public.is_platform_admin()));

CREATE POLICY delivery_line_items_owner_or_admin_all
    ON public.delivery_line_items FOR ALL TO authenticated
    USING (owner_uid = (select public.current_tenant_uid()) OR (select public.is_platform_admin()))
    WITH CHECK (owner_uid = (select public.current_tenant_uid()) OR (select public.is_platform_admin()));

CREATE POLICY audit_log_owner_or_admin_all
    ON public.audit_log FOR ALL TO authenticated
    USING (owner_uid = (select public.current_tenant_uid()) OR (select public.is_platform_admin()))
    WITH CHECK (owner_uid = (select public.current_tenant_uid()) OR (select public.is_platform_admin()));

CREATE POLICY shop_settings_owner_or_admin_all
    ON public.shop_settings FOR ALL TO authenticated
    USING (owner_uid = (select public.current_tenant_uid()) OR (select public.is_platform_admin()))
    WITH CHECK (owner_uid = (select public.current_tenant_uid()) OR (select public.is_platform_admin()));

CREATE POLICY app_sync_owner_or_admin_all
    ON public.app_sync FOR ALL TO authenticated
    USING (owner_uid = (select public.current_tenant_uid()) OR (select public.is_platform_admin()))
    WITH CHECK (owner_uid = (select public.current_tenant_uid()) OR (select public.is_platform_admin()));

-- ── Step 6: Indexes for performance ──────────────────────────
CREATE UNIQUE INDEX idx_users_phone_unique        ON public.users(phone) WHERE phone <> '';
CREATE INDEX idx_users_owner_uid                  ON public.users(owner_uid);
CREATE INDEX idx_transactions_owner               ON public.transactions(owner_phone);
CREATE INDEX idx_transactions_owner_uid           ON public.transactions(owner_uid);
CREATE INDEX idx_transactions_owner_updated       ON public.transactions(owner_uid, updated_at);
CREATE INDEX idx_tx_line_items_owner              ON public.transaction_line_items(owner_phone);
CREATE INDEX idx_tx_line_items_owner_uid          ON public.transaction_line_items(owner_uid);
CREATE INDEX idx_transaction_line_items_owner_updated ON public.transaction_line_items(owner_uid, updated_at);
CREATE INDEX idx_expenses_owner                   ON public.expenses(owner_phone);
CREATE INDEX idx_expenses_owner_uid               ON public.expenses(owner_uid);
CREATE INDEX idx_expenses_owner_updated           ON public.expenses(owner_uid, updated_at);
CREATE INDEX idx_expenses_owner_shift             ON public.expenses(owner_uid, shift_id) WHERE shift_id IS NOT NULL;
CREATE INDEX idx_checks_owner_uid                 ON public.checks(owner_uid);
CREATE INDEX idx_checks_owner_updated             ON public.checks(owner_uid, updated_at);
CREATE INDEX idx_checks_owner_status              ON public.checks(owner_uid, status) WHERE deleted_at IS NULL;
CREATE INDEX idx_stock_adjustments_owner_uid      ON public.stock_adjustments(owner_uid);
CREATE INDEX idx_stock_adjustments_owner_updated  ON public.stock_adjustments(owner_uid, updated_at);
CREATE INDEX idx_stock_adjustments_owner_product  ON public.stock_adjustments(owner_uid, product_id) WHERE deleted_at IS NULL;
CREATE INDEX idx_shifts_owner_uid                 ON public.shifts(owner_uid);
CREATE INDEX idx_shifts_owner_updated             ON public.shifts(owner_uid, updated_at);
CREATE INDEX idx_shifts_open_partial              ON public.shifts(owner_uid) WHERE status = 'OPEN' AND deleted_at IS NULL;
CREATE INDEX idx_transactions_owner_shift         ON public.transactions(owner_uid, shift_id) WHERE shift_id IS NOT NULL;
CREATE INDEX idx_payments_owner_shift             ON public.payments(owner_uid, shift_id) WHERE shift_id IS NOT NULL;
CREATE INDEX idx_products_owner                   ON public.products(owner_phone);
CREATE INDEX idx_products_owner_uid               ON public.products(owner_uid);
CREATE INDEX idx_products_owner_updated           ON public.products(owner_uid, updated_at);
CREATE INDEX idx_parties_owner                    ON public.parties(owner_phone);
CREATE INDEX idx_parties_owner_uid                ON public.parties(owner_uid);
CREATE INDEX idx_parties_owner_updated            ON public.parties(owner_uid, updated_at);
CREATE INDEX idx_payments_owner                   ON public.payments(owner_phone);
CREATE INDEX idx_payments_owner_uid               ON public.payments(owner_uid);
CREATE INDEX idx_payments_owner_updated           ON public.payments(owner_uid, updated_at);
CREATE INDEX idx_deliveries_owner                 ON public.deliveries(owner_phone);
CREATE INDEX idx_deliveries_owner_uid             ON public.deliveries(owner_uid);
CREATE INDEX idx_deliveries_owner_updated         ON public.deliveries(owner_uid, updated_at);
CREATE INDEX idx_delivery_items_owner             ON public.delivery_line_items(owner_phone);
CREATE INDEX idx_delivery_items_owner_uid         ON public.delivery_line_items(owner_uid);
CREATE INDEX idx_delivery_line_items_owner_updated ON public.delivery_line_items(owner_uid, updated_at);
CREATE INDEX idx_audit_log_owner                  ON public.audit_log(owner_phone);
CREATE INDEX idx_audit_log_owner_uid              ON public.audit_log(owner_uid);
CREATE INDEX idx_audit_log_owner_updated          ON public.audit_log(owner_uid, updated_at);
CREATE INDEX idx_subscriptions_phone              ON public.subscriptions(user_phone);
CREATE INDEX idx_subscriptions_owner_uid          ON public.subscriptions(owner_uid);
CREATE INDEX idx_notifications_phone              ON public.notifications(target_phone);
CREATE INDEX idx_support_tickets_phone            ON public.support_tickets(user_phone);
CREATE INDEX idx_support_tickets_owner_uid        ON public.support_tickets(owner_uid);
CREATE INDEX idx_support_messages_ticket          ON public.support_messages(ticket_id);
CREATE INDEX idx_support_messages_owner_uid       ON public.support_messages(owner_uid);
CREATE INDEX idx_crash_reports_owner_uid          ON public.crash_reports(owner_uid);
