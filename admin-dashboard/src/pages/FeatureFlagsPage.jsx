import { useState, useMemo } from 'react'
import { useFeatureFlags, FEATURE_LIST, STATES, PLANS, PLAN_LABELS } from '../hooks/useFeatureFlags'
import { useSubscriptions } from '../hooks/useSubscriptions'
import StatusMessage from '../components/StatusMessage'

const stateColors = { enabled: '#e8f5e9', disabled: '#fff3e0', hidden: '#fce4ec' }
const stateTextColors = { enabled: '#2e7d32', disabled: '#e65100', hidden: '#c62828' }
const stateLabels = { enabled: 'مفعّل', disabled: 'معطّل', hidden: 'مخفي' }
const stateIcons = { enabled: '✅', disabled: '⚠️', hidden: '🚫' }

export default function FeatureFlagsPage() {
  const { planFlags, overrides, loading, updatePlanFlags, updateOverrides, getResolvedState } = useFeatureFlags()
  const { subscriptions } = useSubscriptions()
  const [msg, setMsg] = useState(null)
  const [saving, setSaving] = useState(false)
  const [selectedPhone, setSelectedPhone] = useState('')
  const [searchSub, setSearchSub] = useState('')

  const handlePlanChange = async (plan, featureKey, newState) => {
    setSaving(true)
    const updated = { ...planFlags }
    if (!updated[plan]) updated[plan] = {}
    if (newState === 'enabled') {
      delete updated[plan][featureKey]
      if (Object.keys(updated[plan]).length === 0) delete updated[plan]
    } else {
      updated[plan][featureKey] = newState
    }
    await updatePlanFlags(updated)
    setMsg({ type: 'success', text: 'تم حفظ إعدادات الخطة' })
    setSaving(false)
  }

  const selectedSub = useMemo(() => {
    if (!selectedPhone) return null
    return subscriptions.find(s => s.user_phone === selectedPhone)
  }, [selectedPhone, subscriptions])

  const filteredSubs = useMemo(() => {
    if (!searchSub) return subscriptions.slice(0, 10)
    return subscriptions.filter(s =>
      s.user_phone?.includes(searchSub) || s.user_name?.includes(searchSub)
    ).slice(0, 10)
  }, [searchSub, subscriptions])

  const handleOverrideChange = async (phone, featureKey, newState) => {
    setSaving(true)
    const updated = { ...overrides }
    if (!updated[phone]) updated[phone] = {}
    if (newState === null) {
      delete updated[phone][featureKey]
      if (Object.keys(updated[phone]).length === 0) delete updated[phone]
    } else {
      updated[phone][featureKey] = newState
    }
    await updateOverrides(updated)
    setMsg({ type: 'success', text: `تم حفظ تخصيص ${phone}` })
    setSaving(false)
  }

  if (loading) return <p style={{ textAlign: 'center', padding: 60 }}>جاري التحميل...</p>

  return (
    <div>
      <h1 style={{ fontSize: 24, marginBottom: 24 }}>🎛️ التحكم بالميزات</h1>
      {msg && <StatusMessage type={msg.type} message={msg.text} onDismiss={() => setMsg(null)} />}

      {/* === القسم 1: إعدادات الخطط === */}
      <div className="card" style={{ marginBottom: 24 }}>
        <h2 style={{ fontSize: 18, marginBottom: 16 }}>📋 إعدادات حسب الخطة</h2>
        <p style={{ fontSize: 13, color: 'var(--text-secondary)', marginBottom: 16 }}>
          حدد حالة كل ميزة لكل خطة. الميزات المفعّلة تعمل بشكل طبيعي، المعطّلة تظهر مع رسالة، والمخفية تختفي تماماً.
        </p>
        <div style={{ overflowX: 'auto' }}>
          <table>
            <thead>
              <tr>
                <th style={{ minWidth: 180 }}>الميزة</th>
                {PLANS.map(p => <th key={p} style={{ textAlign: 'center', minWidth: 130 }}>{PLAN_LABELS[p]}</th>)}
              </tr>
            </thead>
            <tbody>
              {FEATURE_LIST.map(f => (
                <tr key={f.key}>
                  <td>
                    <span style={{ marginLeft: 6 }}>{f.icon}</span>
                    {f.label}
                  </td>
                  {PLANS.map(plan => {
                    const current = planFlags[plan]?.[f.key] || 'enabled'
                    return (
                      <td key={plan} style={{ textAlign: 'center' }}>
                        <select
                          value={current}
                          onChange={e => handlePlanChange(plan, f.key, e.target.value)}
                          disabled={saving}
                          style={{
                            padding: '4px 8px', borderRadius: 6, fontSize: 12, fontWeight: 600,
                            background: stateColors[current], color: stateTextColors[current],
                            border: '1px solid ' + stateTextColors[current] + '40',
                            cursor: 'pointer',
                          }}
                        >
                          {STATES.map(s => <option key={s.value} value={s.value}>{s.label}</option>)}
                        </select>
                      </td>
                    )
                  })}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>

      {/* === القسم 2: تخصيص مشترك === */}
      <div className="card">
        <h2 style={{ fontSize: 18, marginBottom: 16 }}>👤 تخصيص مشترك معيّن</h2>
        <p style={{ fontSize: 13, color: 'var(--text-secondary)', marginBottom: 16 }}>
          اختر مشترك لتخصيص ميزاته بشكل فردي. التخصيص يتغلب على إعداد الخطة.
        </p>

        <div style={{ display: 'flex', gap: 12, marginBottom: 16, flexWrap: 'wrap' }}>
          <input
            type="text"
            placeholder="بحث بالهاتف أو الاسم..."
            value={searchSub}
            onChange={e => setSearchSub(e.target.value)}
            style={{ maxWidth: 280 }}
          />
        </div>

        {!selectedPhone && (
          <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8, marginBottom: 16 }}>
            {filteredSubs.map(s => (
              <button
                key={s.user_phone}
                className="btn-outline"
                style={{ fontSize: 12, padding: '6px 12px' }}
                onClick={() => { setSelectedPhone(s.user_phone); setSearchSub('') }}
              >
                {s.user_name || s.user_phone} — {PLAN_LABELS[s.plan] || s.plan}
              </button>
            ))}
          </div>
        )}

        {selectedPhone && selectedSub && (
          <div>
            <div style={{
              display: 'flex', alignItems: 'center', gap: 12, marginBottom: 16,
              padding: '12px 16px', background: '#f0f4ff', borderRadius: 10,
            }}>
              <div style={{ flex: 1 }}>
                <strong>{selectedSub.user_name || 'بدون اسم'}</strong>
                <span style={{ marginRight: 8, fontSize: 12, color: 'var(--text-secondary)', fontFamily: 'monospace' }}>
                  {selectedSub.user_phone}
                </span>
                <span style={{
                  padding: '2px 8px', borderRadius: 4, fontSize: 11, fontWeight: 600,
                  background: '#fff3e0', color: '#e65100', marginRight: 8,
                }}>
                  {PLAN_LABELS[selectedSub.plan] || selectedSub.plan}
                </span>
              </div>
              <button className="btn-outline" style={{ fontSize: 12 }} onClick={() => setSelectedPhone('')}>
                ✕ إلغاء
              </button>
            </div>

            <table>
              <thead>
                <tr>
                  <th style={{ minWidth: 180 }}>الميزة</th>
                  <th style={{ textAlign: 'center' }}>إعداد الخطة</th>
                  <th style={{ textAlign: 'center' }}>تخصيص</th>
                  <th style={{ textAlign: 'center' }}>النتيجة</th>
                </tr>
              </thead>
              <tbody>
                {FEATURE_LIST.map(f => {
                  const resolved = getResolvedState(selectedPhone, selectedSub.plan, f.key)
                  const override = overrides[selectedPhone]?.[f.key] || null
                  const planState = planFlags[selectedSub.plan]?.[f.key] || 'enabled'

                  return (
                    <tr key={f.key}>
                      <td><span style={{ marginLeft: 6 }}>{f.icon}</span> {f.label}</td>
                      <td style={{ textAlign: 'center' }}>
                        <span style={{
                          padding: '3px 8px', borderRadius: 4, fontSize: 11,
                          background: stateColors[planState], color: stateTextColors[planState],
                        }}>
                          {stateLabels[planState]}
                        </span>
                      </td>
                      <td style={{ textAlign: 'center' }}>
                        <select
                          value={override || ''}
                          onChange={e => handleOverrideChange(
                            selectedPhone, f.key,
                            e.target.value === '' ? null : e.target.value
                          )}
                          disabled={saving}
                          style={{
                            padding: '4px 8px', borderRadius: 6, fontSize: 12,
                            border: '1px solid var(--border)', cursor: 'pointer',
                            background: override ? stateColors[override] : 'white',
                            color: override ? stateTextColors[override] : 'var(--text-secondary)',
                            fontWeight: override ? 600 : 400,
                          }}
                        >
                          <option value="">إعداد الخطة</option>
                          {STATES.map(s => <option key={s.value} value={s.value}>{s.label}</option>)}
                        </select>
                      </td>
                      <td style={{ textAlign: 'center' }}>
                        <span style={{
                          padding: '3px 10px', borderRadius: 4, fontSize: 12, fontWeight: 600,
                          background: stateColors[resolved.state], color: stateTextColors[resolved.state],
                        }}>
                          {stateIcons[resolved.state]} {stateLabels[resolved.state]}
                        </span>
                        <span style={{ fontSize: 10, color: 'var(--text-secondary)', marginRight: 4 }}>
                          ({resolved.source})
                        </span>
                      </td>
                    </tr>
                  )
                })}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  )
}