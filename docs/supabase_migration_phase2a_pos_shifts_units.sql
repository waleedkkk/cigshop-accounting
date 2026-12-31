-- ============================================================
-- CIGShop - Phase 2A: Employee Attribution, Shifts (Z-Report),
-- Quick POS & Multi-Unit (Carton <-> Pack) Support
-- Idempotent migration to run after phase1_soft_delete_and_shop_settings.
-- ============================================================

-- ── 1. Employee attribution & shift_id on transactions, expenses, payments ──
ALTER TABLE public.transactions
    ADD COLUMN IF NOT EXISTS created_by_uid  text NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS created_by_name text NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS shift_id        text DEFAULT NULL;

ALTER TABLE public.expenses
    ADD COLUMN IF NOT EXISTS created_by_uid  text NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS created_by_name text NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS shift_id        text DEFAULT NULL;

ALTER TABLE public.payments
    ADD COLUMN IF NOT EXISTS created_by_uid  text NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS created_by_name text NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS shift_id        text DEFAULT NULL;

-- ── 2. Multi-unit bulk/pack fields on products ──
ALTER TABLE public.products
    ADD COLUMN IF NOT EXISTS pack_unit_name text    NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS pack_size      integer NOT NULL DEFAULT 1,
    ADD COLUMN IF NOT EXISTS pack_price     text    NOT NULL DEFAULT '0',
    ADD COLUMN IF NOT EXISTS pack_barcode   text    NOT NULL DEFAULT '';

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'chk_products_pack_size'
          AND conrelid = 'public.products'::regclass
    ) THEN
        ALTER TABLE public.products
            ADD CONSTRAINT chk_products_pack_size CHECK (pack_size >= 1);
    END IF;
END $$;

-- ── 3. Sold unit metadata on transaction_line_items ──
ALTER TABLE public.transaction_line_items
    ADD COLUMN IF NOT EXISTS sold_unit       text    NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS sold_qty        integer NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS unit_multiplier integer NOT NULL DEFAULT 1;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'chk_tx_li_unit_multiplier'
          AND conrelid = 'public.transaction_line_items'::regclass
    ) THEN
        ALTER TABLE public.transaction_line_items
            ADD CONSTRAINT chk_tx_li_unit_multiplier CHECK (unit_multiplier >= 1);
    END IF;
END $$;

-- ── 4. Shifts & Cash Drawer (Z-Report) table ──
CREATE TABLE IF NOT EXISTS public.shifts (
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

-- ── 5. RLS on public.shifts (authenticated tenant/admin only; anon denied) ──
ALTER TABLE public.shifts ENABLE ROW LEVEL SECURITY;

REVOKE ALL ON TABLE public.shifts FROM PUBLIC;
REVOKE ALL ON TABLE public.shifts FROM anon;
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.shifts TO authenticated;

DROP POLICY IF EXISTS shifts_owner_or_admin_all ON public.shifts;
CREATE POLICY shifts_owner_or_admin_all
    ON public.shifts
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

-- ── 6. Performance & partial indexes ──
CREATE INDEX IF NOT EXISTS idx_shifts_owner_uid
    ON public.shifts (owner_uid);
CREATE INDEX IF NOT EXISTS idx_shifts_owner_updated
    ON public.shifts (owner_uid, updated_at);
CREATE INDEX IF NOT EXISTS idx_shifts_open_partial
    ON public.shifts (owner_uid)
    WHERE status = 'OPEN' AND deleted_at IS NULL;

CREATE INDEX IF NOT EXISTS idx_transactions_owner_shift
    ON public.transactions (owner_uid, shift_id)
    WHERE shift_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_expenses_owner_shift
    ON public.expenses (owner_uid, shift_id)
    WHERE shift_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_payments_owner_shift
    ON public.payments (owner_uid, shift_id)
    WHERE shift_id IS NOT NULL;
