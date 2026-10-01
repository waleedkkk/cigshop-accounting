import { useState, useEffect, useCallback } from 'react'
import { supabase } from '../supabaseClient'

const FEATURE_LIST = [
  { key: 'barcode_scanner', label: 'ماسح الباركود', icon: '📷' },
  { key: 'barcode_generator', label: 'مولّد الباركود', icon: '🏷️' },
  { key: 'support', label: 'الدعم الفني', icon: '💬' },
  { key: 'deliveries', label: 'التوصيل', icon: '🚚' },
  { key: 'reports', label: 'التقارير', icon: '📊' },
  { key: 'invoices', label: 'الفواتير', icon: '📄' },
  { key: 'expenses', label: 'المصروفات', icon: '💰' },
  { key: 'recurring_expenses', label: 'المصروفات المتكررة', icon: '🔁' },
  { key: 'cloud_sync', label: 'المزامنة السحابية', icon: '☁️' },
  { key: 'multi_user', label: 'تعدد المستخدمين', icon: '👥' },
  { key: 'notifications', label: 'الإشعارات', icon: '🔔' },
  { key: 'tax_system', label: 'نظام الضرائب', icon: '🧾' },
  { key: 'pin_lock', label: 'القفل بالرقم السري', icon: '🔐' },
  { key: 'biometric_lock', label: 'القفل البيومتري', icon: '👆' },
  { key: 'product_images', label: 'صور المنتجات', icon: '📸' },
  { key: 'search', label: 'البحث', icon: '🔍' },
  { key: 'fab_actions', label: 'الأزرار السريعة', icon: '➕' },
  { key: 'themes', label: 'تخصيص المظهر', icon: '🎨' },
  { key: 'whatsapp_reminders', label: 'تذكيرات واتساب', icon: '💬' },
  { key: 'sms_reminders', label: 'رسائل SMS', icon: '📱' },
  { key: 'data_export', label: 'تصدير البيانات', icon: '📤' },
  { key: 'data_backup', label: 'النسخ الاحتياطي والاستعادة', icon: '💾' },
  { key: 'audit_log', label: 'سجل المراجعة', icon: '📋' },
  { key: 'party_statements', label: 'كشوف حسابات العملاء', icon: '📃' },
  { key: 'debt_management', label: 'إدارة وتتبع الديون', icon: '💳' },
]

const STATES = [
  { value: 'enabled', label: 'مفعّل', color: '#4caf50' },
  { value: 'disabled', label: 'معطّل', color: '#ff9800' },
  { value: 'hidden', label: 'مخفي', color: '#f44336' },
]

const PLANS = ['free', 'pro', 'business']
const PLAN_LABELS = { free: 'مجانية', pro: 'احترافية', business: 'أعمال' }

export { FEATURE_LIST, STATES, PLANS, PLAN_LABELS }

export function useFeatureFlags() {
  const [planFlags, setPlanFlags] = useState({})
  const [overrides, setOverrides] = useState({})
  const [loading, setLoading] = useState(true)

  const fetchAll = useCallback(async () => {
    setLoading(true)
    const { data, error } = await supabase
      .from('platform_settings')
      .select('*')
      .in('key', ['feature_flags_plans', 'feature_flags_overrides'])

    if (!error && data) {
      data.forEach(row => {
        const val = typeof row.value === 'string' ? JSON.parse(row.value) : row.value
        if (row.key === 'feature_flags_plans') setPlanFlags(val || {})
        if (row.key === 'feature_flags_overrides') setOverrides(val || {})
      })
    }
    setLoading(false)
  }, [])

  useEffect(() => { fetchAll() }, [fetchAll])

  const updatePlanFlags = async (newFlags) => {
    setPlanFlags(newFlags)
    await supabase.from('platform_settings').upsert({
      key: 'feature_flags_plans',
      value: newFlags,
    })
  }

  const updateOverrides = async (newOverrides) => {
    setOverrides(newOverrides)
    await supabase.from('platform_settings').upsert({
      key: 'feature_flags_overrides',
      value: newOverrides,
    })
  }

  const getPlanState = (plan, featureKey) => {
    return planFlags[plan]?.[featureKey] || 'enabled'
  }

  const getOverrideState = (phone, featureKey) => {
    return overrides[phone]?.[featureKey] || null
  }

  const getResolvedState = (phone, plan, featureKey) => {
    const override = getOverrideState(phone, featureKey)
    if (override) return { state: override, source: 'تخصيص' }
    const planState = getPlanState(plan, featureKey)
    return { state: planState, source: planState === 'enabled' ? 'افتراضي' : 'الخطة' }
  }

  return {
    planFlags, overrides, loading,
    updatePlanFlags, updateOverrides,
    getPlanState, getOverrideState, getResolvedState,
    refetch: fetchAll,
  }
}
