-- تصحيح جدول promo_codes
-- التاريخ: 2026-04-16
-- الغرض: مطابقة schema مع PromoCodesPage.jsx في لوحة الإدارة

-- تغيير اسم العمود من discount_days إلى discount_percent
ALTER TABLE promo_codes
  RENAME COLUMN discount_days TO discount_percent;

-- إضافة أعمدة مفقودة
ALTER TABLE promo_codes
  ADD COLUMN IF NOT EXISTS valid_until DATE,
  ADD COLUMN IF NOT EXISTS applicable_plans TEXT DEFAULT 'all';

-- التأكد من وجود used_count
ALTER TABLE promo_codes
  ADD COLUMN IF NOT EXISTS used_count INTEGER DEFAULT 0;
