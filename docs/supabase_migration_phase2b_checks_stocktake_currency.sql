-- ============================================================
-- CIGShop - Phase 2B: Post-Dated Checks, Stock Adjustments
-- (Barcode Stocktaking & Damaged/Loss), and Multi-Currency
-- Idempotent migration to run after phase2a_pos_shifts_units.
-- ============================================================

-- ── 1. Multi-currency columns on transactions, expenses, payments ──
ALTER TABLE public.transactions
    ADD COLUMN IF NOT EXISTS currency_code  text NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS exchange_rate  text NOT NULL DEFAULT '1',
    ADD COLUMN IF NOT EXISTS original_total text DEFAULT NULL;

ALTER TABLE public.expenses
    ADD COLUMN IF NOT EXISTS currency_code   text NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS exchange_rate   text NOT NULL DEFAULT '1',
    ADD COLUMN IF NOT EXISTS original_amount text DEFAULT NULL;

ALTER TABLE public.payments
    ADD COLUMN IF NOT EXISTS currency_code   text NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS exchange_rate   text NOT NULL DEFAULT '1',
    ADD COLUMN IF NOT EXISTS original_amount text DEFAULT NULL;

-- ── 2. Post-dated checks table ──
CREATE TABLE IF NOT EXISTS public.checks (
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

-- ── 3. Stock adjustments (stocktaking & damaged/loss) table ──
CREATE TABLE IF NOT EXISTS public.stock_adjustments (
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

-- ── 4. RLS on checks & stock_adjustments (authenticated tenant/admin only; anon denied) ──
ALTER TABLE public.checks            ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.stock_adjustments ENABLE ROW LEVEL SECURITY;

REVOKE ALL ON TABLE public.checks            FROM PUBLIC;
REVOKE ALL ON TABLE public.checks            FROM anon;
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.checks TO authenticated;

REVOKE ALL ON TABLE public.stock_adjustments FROM PUBLIC;
REVOKE ALL ON TABLE public.stock_adjustments FROM anon;
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.stock_adjustments TO authenticated;

DROP POLICY IF EXISTS checks_owner_or_admin_all ON public.checks;
CREATE POLICY checks_owner_or_admin_all
    ON public.checks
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

DROP POLICY IF EXISTS stock_adjustments_owner_or_admin_all ON public.stock_adjustments;
CREATE POLICY stock_adjustments_owner_or_admin_all
    ON public.stock_adjustments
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

-- ── 5. Performance & partial indexes ──
CREATE INDEX IF NOT EXISTS idx_checks_owner_uid
    ON public.checks (owner_uid);
CREATE INDEX IF NOT EXISTS idx_checks_owner_updated
    ON public.checks (owner_uid, updated_at);
CREATE INDEX IF NOT EXISTS idx_checks_owner_status
    ON public.checks (owner_uid, status)
    WHERE deleted_at IS NULL;

CREATE INDEX IF NOT EXISTS idx_stock_adjustments_owner_uid
    ON public.stock_adjustments (owner_uid);
CREATE INDEX IF NOT EXISTS idx_stock_adjustments_owner_updated
    ON public.stock_adjustments (owner_uid, updated_at);
CREATE INDEX IF NOT EXISTS idx_stock_adjustments_owner_product
    ON public.stock_adjustments (owner_uid, product_id)
    WHERE deleted_at IS NULL;
