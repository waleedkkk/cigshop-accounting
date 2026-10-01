-- ╔══════════════════════════════════════════════════════════════╗
-- ║  CIGShop - Migration: Add image_url to products              ║
-- ║  Run this in Supabase SQL Editor                              ║
-- ║  Date: 2026-04-16                                             ║
-- ╚══════════════════════════════════════════════════════════════╝

ALTER TABLE products
    ADD COLUMN IF NOT EXISTS image_url TEXT NOT NULL DEFAULT '';

-- IMPORTANT: Also create a Storage bucket called "product-images"
-- in Supabase Dashboard → Storage → New Bucket:
--   Name: product-images
--   Public: Yes (for direct URL access via Coil)
--   File size limit: 100KB
--   Allowed MIME types: image/jpeg
