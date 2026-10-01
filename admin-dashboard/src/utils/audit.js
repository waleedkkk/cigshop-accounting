import { supabase } from '../supabaseClient'

/**
 * تسجيل عملية في audit_log
 * @param {string} action - نوع العملية: 'تفعيل'|'تمديد'|'حذف'|'تغيير باقة'|'تغيير حالة'|'إشعار'
 * @param {string|null} targetPhone - هاتف المشترك المتأثر
 * @param {object} details - تفاصيل إضافية
 */
export async function logAction(action, targetPhone = null, details = {}) {
  await supabase.from('audit_log').insert({
    admin: 'admin',
    action,
    target_phone: targetPhone,
    details,
    created_at: new Date().toISOString()
  })
}
