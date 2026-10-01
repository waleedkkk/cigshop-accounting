-- ============================================================
-- CIGShop - Fresh Supabase Schema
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

-- ── Step 2: Create tables ─────────────────────────────────────

-- users
CREATE TABLE public.users (
    id           text PRIMARY KEY,
    name         text NOT NULL DEFAULT '',
    phone        text NOT NULL DEFAULT '',
    password     text NOT NULL DEFAULT '',
    role         text NOT NULL DEFAULT 'مشاهد',
    owner_phone  text NOT NULL DEFAULT ''
);

-- transactions
CREATE TABLE public.transactions (
    id               text PRIMARY KEY,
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
    updated_at       bigint NOT NULL DEFAULT 0,
    owner_phone      text NOT NULL DEFAULT ''
);

-- transaction_line_items
CREATE TABLE public.transaction_line_items (
    id           text PRIMARY KEY,
    tx_id        text NOT NULL DEFAULT '',
    product_id   text NOT NULL DEFAULT '',
    product_name text NOT NULL DEFAULT '',
    quantity     bigint NOT NULL DEFAULT 0,
    unit_price   text NOT NULL DEFAULT '0',
    line_total   text NOT NULL DEFAULT '0',
    free_qty     bigint NOT NULL DEFAULT 0,
    offer_saving text NOT NULL DEFAULT '0',
    updated_at   bigint NOT NULL DEFAULT 0,
    owner_phone  text NOT NULL DEFAULT ''
);

-- expenses
CREATE TABLE public.expenses (
    id                   text PRIMARY KEY,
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
    updated_at           bigint NOT NULL DEFAULT 0,
    owner_phone          text NOT NULL DEFAULT ''
);

-- products
CREATE TABLE public.products (
    id             text PRIMARY KEY,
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
    updated_at     bigint NOT NULL DEFAULT 0,
    owner_phone    text NOT NULL DEFAULT ''
);

-- parties (customers & suppliers)
CREATE TABLE public.parties (
    id           text PRIMARY KEY,
    name         text NOT NULL DEFAULT '',
    phone        text NOT NULL DEFAULT '',
    address      text NOT NULL DEFAULT '',
    type         text NOT NULL DEFAULT 'CUSTOMER',
    credit_limit text NOT NULL DEFAULT '0',
    updated_at   bigint NOT NULL DEFAULT 0,
    owner_phone  text NOT NULL DEFAULT ''
);

-- payments
CREATE TABLE public.payments (
    id          text PRIMARY KEY,
    date        text NOT NULL DEFAULT '',
    party_name  text NOT NULL DEFAULT '',
    amount      text NOT NULL DEFAULT '0',
    method      text NOT NULL DEFAULT '',
    notes       text NOT NULL DEFAULT '',
    tx_id       text,
    updated_at  bigint NOT NULL DEFAULT 0,
    owner_phone text NOT NULL DEFAULT ''
);

-- deliveries
CREATE TABLE public.deliveries (
    id              text PRIMARY KEY,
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
    owner_phone     text NOT NULL DEFAULT ''
);

-- delivery_line_items
CREATE TABLE public.delivery_line_items (
    id           text PRIMARY KEY,
    delivery_id  text NOT NULL DEFAULT '',
    product_id   text NOT NULL DEFAULT '',
    product_name text NOT NULL DEFAULT '',
    quantity     bigint NOT NULL DEFAULT 0,
    unit         text NOT NULL DEFAULT '',
    updated_at   bigint NOT NULL DEFAULT 0,
    owner_phone  text NOT NULL DEFAULT ''
);

-- audit_log
CREATE TABLE public.audit_log (
    id          text PRIMARY KEY,
    timestamp   text NOT NULL DEFAULT '',
    user_name   text NOT NULL DEFAULT '',
    user_role   text NOT NULL DEFAULT '',
    action      text NOT NULL DEFAULT '',
    target      text NOT NULL DEFAULT '',
    details     text NOT NULL DEFAULT '',
    updated_at  bigint NOT NULL DEFAULT 0,
    owner_phone text NOT NULL DEFAULT ''
);

-- app_sync (full backup blob)
CREATE TABLE public.app_sync (
    id   text PRIMARY KEY,
    data jsonb NOT NULL DEFAULT '{}'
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
    created_at      timestamptz NOT NULL DEFAULT now()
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
    id           bigserial PRIMARY KEY,
    user_phone   text NOT NULL DEFAULT '',
    user_name    text NOT NULL DEFAULT '',
    subject      text NOT NULL DEFAULT '',
    status       text NOT NULL DEFAULT 'open',
    created_at   timestamptz NOT NULL DEFAULT now(),
    updated_at   timestamptz NOT NULL DEFAULT now()
);

-- support_messages
CREATE TABLE public.support_messages (
    id         bigserial PRIMARY KEY,
    ticket_id  bigint NOT NULL,
    sender     text NOT NULL DEFAULT '',
    message    text NOT NULL DEFAULT '',
    created_at timestamptz NOT NULL DEFAULT now()
);

-- platform_settings
CREATE TABLE public.platform_settings (
    key        text PRIMARY KEY,
    value      text NOT NULL DEFAULT ''
);

-- promo_codes
CREATE TABLE public.promo_codes (
    id              bigserial PRIMARY KEY,
    code            text UNIQUE NOT NULL,
    discount_days   int NOT NULL DEFAULT 0,
    max_uses        int NOT NULL DEFAULT 1,
    used_count      int NOT NULL DEFAULT 0,
    is_active       boolean NOT NULL DEFAULT true,
    created_at      timestamptz NOT NULL DEFAULT now()
);

-- ── Step 3: Disable RLS on all tables (simplest approach) ────
ALTER TABLE public.users               DISABLE ROW LEVEL SECURITY;
ALTER TABLE public.transactions        DISABLE ROW LEVEL SECURITY;
ALTER TABLE public.transaction_line_items DISABLE ROW LEVEL SECURITY;
ALTER TABLE public.expenses            DISABLE ROW LEVEL SECURITY;
ALTER TABLE public.products            DISABLE ROW LEVEL SECURITY;
ALTER TABLE public.parties             DISABLE ROW LEVEL SECURITY;
ALTER TABLE public.payments            DISABLE ROW LEVEL SECURITY;
ALTER TABLE public.deliveries          DISABLE ROW LEVEL SECURITY;
ALTER TABLE public.delivery_line_items DISABLE ROW LEVEL SECURITY;
ALTER TABLE public.audit_log           DISABLE ROW LEVEL SECURITY;
ALTER TABLE public.app_sync            DISABLE ROW LEVEL SECURITY;
ALTER TABLE public.subscriptions       DISABLE ROW LEVEL SECURITY;
ALTER TABLE public.notifications       DISABLE ROW LEVEL SECURITY;
ALTER TABLE public.support_tickets     DISABLE ROW LEVEL SECURITY;
ALTER TABLE public.support_messages    DISABLE ROW LEVEL SECURITY;
ALTER TABLE public.platform_settings   DISABLE ROW LEVEL SECURITY;
ALTER TABLE public.promo_codes         DISABLE ROW LEVEL SECURITY;

-- ── Step 4: Indexes for performance ──────────────────────────
CREATE INDEX idx_transactions_owner       ON public.transactions(owner_phone);
CREATE INDEX idx_tx_line_items_owner      ON public.transaction_line_items(owner_phone);
CREATE INDEX idx_expenses_owner           ON public.expenses(owner_phone);
CREATE INDEX idx_products_owner           ON public.products(owner_phone);
CREATE INDEX idx_parties_owner            ON public.parties(owner_phone);
CREATE INDEX idx_payments_owner           ON public.payments(owner_phone);
CREATE INDEX idx_deliveries_owner         ON public.deliveries(owner_phone);
CREATE INDEX idx_delivery_items_owner     ON public.delivery_line_items(owner_phone);
CREATE INDEX idx_audit_log_owner          ON public.audit_log(owner_phone);
CREATE INDEX idx_subscriptions_phone      ON public.subscriptions(user_phone);
CREATE INDEX idx_notifications_phone      ON public.notifications(target_phone);
CREATE INDEX idx_support_tickets_phone    ON public.support_tickets(user_phone);
CREATE INDEX idx_support_messages_ticket  ON public.support_messages(ticket_id);

-- ── Done ──────────────────────────────────────────────────────
-- All tables created with correct schema matching the Android app.
-- RLS disabled for simplicity (anon key has full access).
