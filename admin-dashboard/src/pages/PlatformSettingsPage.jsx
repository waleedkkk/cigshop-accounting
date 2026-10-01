import { useState, useEffect } from 'react'
import { usePlatformSettings } from '../hooks/useSubscriptions'

export default function PlatformSettingsPage() {
  const { settings, loading, updateSetting } = usePlatformSettings()
  const [prices, setPrices] = useState(null)
  const [limits, setLimits] = useState(null)
  const [adminContact, setAdminContact] = useState({ phone: '', whatsapp: '' })
  const [newPassword, setNewPassword] = useState('')
  const [msg, setMsg] = useState('')

  const [initialized, setInitialized] = useState(false)

  useEffect(() => {
    if (loading || initialized) return
    if (settings.prices) setPrices(JSON.parse(JSON.stringify(settings.prices)))
    if (settings.limits) setLimits(JSON.parse(JSON.stringify(settings.limits)))
    if (settings.admin_contact) setAdminContact({
      phone: settings.admin_contact.phone || '',
      whatsapp: settings.admin_contact.whatsapp || ''
    })
    if (settings.prices || settings.limits) setInitialized(true)
  }, [settings, loading, initialized])

  const savePrices = async () => {
    await updateSetting('prices', prices)
    setInitialized(false)
    setMsg('✅ تم حفظ الأسعار')
  }

  const saveLimits = async () => {
    await updateSetting('limits', limits)
    setInitialized(false)
    setMsg('✅ تم حفظ الحدود')
  }

  const saveAdminContact = async () => {
    await updateSetting('admin_contact', adminContact)
    setInitialized(false)
    setMsg('✅ تم حفظ بيانات الاتصال')
  }

  const changePassword = async () => {
    if (!newPassword.trim()) { setMsg('⚠️ أدخل كلمة المرور الجديدة'); return }
    await updateSetting('admin_password', newPassword.trim())
    setNewPassword('')
    setMsg('✅ تم تغيير كلمة المرور')
  }

  if (loading || !prices || !limits) return <p>جاري التحميل...</p>

  const SectionTitle = ({ children }) => (
    <h3 style={{ marginBottom: 16, paddingBottom: 8, borderBottom: '2px solid #f0f0f0' }}>{children}</h3>
  )

  const NumInput = ({ value, onChange }) => (
    <input type="number" value={value} onChange={e => onChange(Number(e.target.value))}
      style={{ width: 90, padding: '6px 10px', borderRadius: 6, border: '1px solid #ddd', textAlign: 'center' }} />
  )

  return (
    <div>
      <h1 style={{ fontSize: 24, marginBottom: 24 }}>⚙️ إعدادات المنصة</h1>
      {msg && <div style={{ background: '#e8f5e9', border: '1px solid #2e7d32', borderRadius: 8, padding: '10px 16px', marginBottom: 16, color: '#2e7d32' }}>{msg}</div>}

      <div className="card" style={{ marginBottom: 16 }}>
        <SectionTitle>💰 أسعار الباقات</SectionTitle>
        <table style={{ marginBottom: 16 }}>
          <thead><tr><th>الباقة</th><th>شهري (₪)</th><th>سنوي (₪)</th><th>مدى الحياة (₪)</th></tr></thead>
          <tbody>
            {['pro', 'business'].map(plan => (
              <tr key={plan}>
                <td style={{ fontWeight: 700 }}>{plan === 'pro' ? '💎 احترافية' : '🏢 أعمال'}</td>
                <td><NumInput value={prices[plan]?.month ?? 0} onChange={v => setPrices(p => ({ ...p, [plan]: { ...p[plan], month: v } }))} /></td>
                <td><NumInput value={prices[plan]?.year ?? 0} onChange={v => setPrices(p => ({ ...p, [plan]: { ...p[plan], year: v } }))} /></td>
                <td><NumInput value={prices[plan]?.lifetime ?? 0} onChange={v => setPrices(p => ({ ...p, [plan]: { ...p[plan], lifetime: v } }))} /></td>
              </tr>
            ))}
          </tbody>
        </table>
        <button onClick={savePrices} style={{ background: 'var(--accent)', color: 'white', border: 'none', padding: '8px 24px', borderRadius: 8, cursor: 'pointer', fontFamily: 'Tajawal, sans-serif', fontWeight: 700 }}>حفظ الأسعار</button>
      </div>

      <div className="card" style={{ marginBottom: 16 }}>
        <SectionTitle>📊 حدود الخطط (-1 = غير محدود)</SectionTitle>
        <table style={{ marginBottom: 16 }}>
          <thead><tr><th>الخطة</th><th>المنتجات</th><th>المعاملات/شهر</th><th>المستخدمين</th></tr></thead>
          <tbody>
            {['free', 'pro', 'business'].map(plan => (
              <tr key={plan}>
                <td style={{ fontWeight: 700 }}>{plan === 'free' ? '🆓 مجانية' : plan === 'pro' ? '💎 احترافية' : '🏢 أعمال'}</td>
                <td><NumInput value={limits[plan]?.products ?? 0} onChange={v => setLimits(l => ({ ...l, [plan]: { ...l[plan], products: v } }))} /></td>
                <td><NumInput value={limits[plan]?.transactions ?? 0} onChange={v => setLimits(l => ({ ...l, [plan]: { ...l[plan], transactions: v } }))} /></td>
                <td><NumInput value={limits[plan]?.users ?? 0} onChange={v => setLimits(l => ({ ...l, [plan]: { ...l[plan], users: v } }))} /></td>
              </tr>
            ))}
          </tbody>
        </table>
        <button onClick={saveLimits} style={{ background: 'var(--accent)', color: 'white', border: 'none', padding: '8px 24px', borderRadius: 8, cursor: 'pointer', fontFamily: 'Tajawal, sans-serif', fontWeight: 700 }}>حفظ الحدود</button>
      </div>

      <div className="card">
        <SectionTitle>🔒 كلمة مرور اللوحة</SectionTitle>
        <div style={{ display: 'flex', gap: 8, alignItems: 'center' }}>
          <input type="password" value={newPassword} onChange={e => setNewPassword(e.target.value)}
            placeholder="كلمة المرور الجديدة..." style={{ maxWidth: 280 }} />
          <button onClick={changePassword} style={{ background: 'var(--primary)', color: 'white', border: 'none', padding: '8px 20px', borderRadius: 8, cursor: 'pointer', fontFamily: 'Tajawal, sans-serif', fontWeight: 700 }}>تغيير</button>
        </div>
        <p style={{ fontSize: 12, color: 'var(--text-secondary)', marginTop: 8 }}>🔒 كلمة المرور محفوظة في قاعدة البيانات</p>
      </div>

      {/* Admin Contact */}
      <div className="card" style={{ marginBottom: 16 }}>
        <h3 style={{ marginBottom: 4 }}>📞 بيانات التواصل للترقية</h3>
        <p style={{ fontSize: 13, color: 'var(--text-secondary)', marginBottom: 12 }}>
          رقم الهاتف وواتساب الذي يظهر للمستخدمين عند الترقية من الخطة المجانية
        </p>
        <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
          <label style={{ fontSize: 13 }}>
            📞 رقم الهاتف
            <input
              value={adminContact.phone}
              onChange={e => setAdminContact(c => ({ ...c, phone: e.target.value }))}
              placeholder="مثال: 0501234567"
              style={{ display: 'block', marginTop: 4, width: '100%', maxWidth: 280, padding: '6px 10px', borderRadius: 6, border: '1px solid #ddd', fontFamily: 'Tajawal, sans-serif' }}
            />
          </label>
          <label style={{ fontSize: 13 }}>
            💬 رقم واتساب (مع كود الدولة، بدون +)
            <input
              value={adminContact.whatsapp}
              onChange={e => setAdminContact(c => ({ ...c, whatsapp: e.target.value }))}
              placeholder="مثال: 972501234567"
              style={{ display: 'block', marginTop: 4, width: '100%', maxWidth: 280, padding: '6px 10px', borderRadius: 6, border: '1px solid #ddd', fontFamily: 'Tajawal, sans-serif' }}
            />
          </label>
          <button
            onClick={saveAdminContact}
            style={{ background: 'var(--accent)', color: 'white', border: 'none', padding: '8px 24px', borderRadius: 8, cursor: 'pointer', fontFamily: 'Tajawal, sans-serif', fontWeight: 700, alignSelf: 'flex-start' }}
          >
            حفظ بيانات الاتصال
          </button>
        </div>
      </div>
    </div>
  )
}
