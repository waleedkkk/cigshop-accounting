-- Phase 3 Migration: Promo code direct upgrades & redemption audit log
-- Safe & idempotent on Supabase project cig4 (fazkschktvqzvcvgtmrw)

-- 1. Extend promo_codes for direct plan grant / extension codes
ALTER TABLE public.promo_codes
  ADD COLUMN IF NOT EXISTS grant_plan text,
  ADD COLUMN IF NOT EXISTS duration_days integer NOT NULL DEFAULT 30;

DO $$
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM pg_constraint WHERE conname = 'promo_codes_grant_plan_check'
  ) THEN
    ALTER TABLE public.promo_codes
      ADD CONSTRAINT promo_codes_grant_plan_check
      CHECK (grant_plan IS NULL OR grant_plan IN ('pro', 'business'));
  END IF;
END $$;

-- 2. Track per-shop promo redemptions (prevents duplicate redemption by the same tenant)
CREATE TABLE IF NOT EXISTS public.promo_redemptions (
  id text PRIMARY KEY DEFAULT (gen_random_uuid())::text,
  promo_code_id bigint NOT NULL REFERENCES public.promo_codes(id) ON DELETE CASCADE,
  code text NOT NULL,
  owner_uid uuid NOT NULL,
  owner_phone text NOT NULL,
  granted_plan text,
  duration_days integer NOT NULL DEFAULT 0,
  redeemed_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (promo_code_id, owner_uid)
);

CREATE INDEX IF NOT EXISTS idx_promo_redemptions_owner_uid
  ON public.promo_redemptions(owner_uid);

CREATE INDEX IF NOT EXISTS idx_promo_redemptions_owner_phone
  ON public.promo_redemptions(owner_phone);

ALTER TABLE public.promo_redemptions ENABLE ROW LEVEL SECURITY;

REVOKE ALL ON TABLE public.promo_redemptions FROM anon;
GRANT SELECT ON TABLE public.promo_redemptions TO authenticated;

DROP POLICY IF EXISTS "promo_redemptions_select_tenant_or_admin" ON public.promo_redemptions;
CREATE POLICY "promo_redemptions_select_tenant_or_admin"
  ON public.promo_redemptions
  FOR SELECT
  TO authenticated
  USING (
    owner_uid = (SELECT public.current_tenant_uid())
    OR (SELECT public.is_platform_admin())
  );
