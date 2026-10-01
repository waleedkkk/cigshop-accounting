-- تصحيح جداول الدعم الفني
-- التاريخ: 2026-04-16
-- الغرض: مطابقة schema مع SupportPage.jsx في لوحة الإدارة

-- إضافة عمود التصنيف لجدول support_tickets
ALTER TABLE support_tickets
  ADD COLUMN IF NOT EXISTS category TEXT DEFAULT 'عام';

-- تغيير القيمة الافتراضية للحالة إلى عربي
ALTER TABLE support_tickets
  ALTER COLUMN status SET DEFAULT 'مفتوح';

-- إعادة تسمية عمود message إلى body في support_messages (لتطابق كود لوحة الإدارة)
ALTER TABLE support_messages
  RENAME COLUMN message TO body;
