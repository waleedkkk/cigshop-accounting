-- إضافة معلومات الجهاز والاشتراك لجدول تذاكر الدعم
-- التاريخ: 2026-04-17

ALTER TABLE support_tickets
  ADD COLUMN IF NOT EXISTS device_model TEXT DEFAULT '',
  ADD COLUMN IF NOT EXISTS os_version TEXT DEFAULT '',
  ADD COLUMN IF NOT EXISTS app_version TEXT DEFAULT '',
  ADD COLUMN IF NOT EXISTS subscription_plan TEXT DEFAULT 'free';
