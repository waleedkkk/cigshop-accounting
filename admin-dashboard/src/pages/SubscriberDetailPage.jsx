import { useState, useEffect } from 'react'
import { useParams, useNavigate } from 'react-router-dom'
import { supabase } from '../supabaseClient'
import { logAction } from '../utils/audit'

export default function SubscriberDetailPage() {
  const { phone } = useParams()
  const navigate = useNavigate()
  const [subscriptions, setSubscriptions] = useState([])
  const [user, setUser] = useState(null)
  const [loading, setLoading] = useState(true)
  const [msg, setMsg] = useState('')

  useEffect(() => {
    (async () => {
      const [{ data: subs }, { data: users }] = await Promise.all([
        supabase.from('subscriptions').select('*').eq('user_phone', phone).order('created_at', { ascending: false }),
        supabase.from('users').select('*').eq('phone', phone).limit(1)
      ])
      setSubscriptions(subs || [])
      setUser(users?.[0] || null)
      setLoading(false)
    })()
  }, [phone])

  const current = subscriptions[0]

  const handleExtend = async (days) => {
    if (!current) return
    const base = current.end_date ? new Date(current.end_date) : new Date()
    base.setDate(base.getDate() + days)
    const newEnd = base.toISOString().split('T')[0]
    await supabase.from('subscriptions').update({ end_date: newEnd, status: 'active', updated_at: new Date().toISOString() }).eq('id', current.id)
    await logAction('تمديد', phone, { days, new_end: newEnd })
    setMsg(`✅ تم تمديد الاشتراك حتى ${newEnd}`)
    setSubscriptions(prev => prev.map((s, i) => i === 0 ? { ...s, end_date: newEnd, status: 'active' } : s))
  }

  const handlePlanChange = async (newPlan) => {
    if (!current || !newPlan) return
    await supabase.from('subscriptions').update({ plan: newPlan, updated_at: new Date().toISOString() }).eq('id', current.id)
    await logAction('تغيير باقة', phone, { old: current.plan, new: newPlan })
    setMsg(`✅ تم تغيير الباقة إلى ${newPlan}`)
    setSubscriptions(prev => prev.map((s, i) => i === 0 ? { ...s, plan: newPlan } : s))
  }

  const handleCancel = async () => {
    if (!current || !confirm('إلغاء الاشتراك؟')) return
    await supabase.from('subscriptions').update({ status: 'cancelled', updated_at: new Date().toISOString() }).eq('id', current.id)
    await logAction('تغيير حالة', phone, { status: 'cancelled' })
    setMsg('✅ تم إلغاء الاشتراك')
    setSubscriptions(prev => prev.map((s, i) => i === 0 ? { ...s, status: 'cancelled' } : s))
  }

  if (loading) return <p>جاري التحميل...</p>

  const planLabels = { free: '🆓 مجانية', pro: '💎 احترافية', business: '🏢 أعمال' }
  const statusColors = { active: '#2e7d32', expired: '#c62828', cancelled: '#f57c00' }

  return (
    <div>
      <button onClick={() => navigate('/subscribers')} style={{ marginBottom: 16, background: 'none', border: 'none', cursor: 'pointer', color: 'var(--primary)', fontSize: 14 }}>
        ← العودة للمشتركين
      </button>
      <h1 style={{ fontSize: 24, marginBottom: 24 }}>👤 تفاصيل المشترك</h1>

      {msg && <div style={{ background: '#e8f5e9', border: '1px solid #2e7d32', borderRadius: 8, padding: '10px 16px', marginBottom: 16, color: '#2e7d32' }}>{msg}</div>}

      <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 16, marginBottom: 24 }}>
        <div className="card">
          <h3 style={{ marginBottom: 12 }}>معلومات الحساب</h3>
          <div style={{ display: 'flex', flexDirection: 'column', gap: 8, fontSize: 14 }}>
            <div><span style={{ color: 'var(--text-secondary)' }}>الهاتف: </span><strong>{phone}</strong></div>
            <div><span style={{ color: 'var(--text-secondary)' }}>الاسم: </span><strong>{user?.name || current?.user_name || '—'}</strong></div>
            <div><span style={{ color: 'var(--text-secondary)' }}>الدور: </span><strong>{user?.role || '—'}</strong></div>
            <div><span style={{ color: 'var(--text-secondary)' }}>تاريخ أول اشتراك: </span><strong>{current ? new Date(subscriptions[subscriptions.length - 1].created_at).toLocaleDateString('ar') : '—'}</strong></div>
          </div>
        </div>

        {current && (
          <div className="card">
            <h3 style={{ marginBottom: 12 }}>الاشتراك الحالي</h3>
            <div style={{ display: 'flex', flexDirection: 'column', gap: 8, fontSize: 14 }}>
              <div><span style={{ color: 'var(--text-secondary)' }}>الباقة: </span><strong>{planLabels[current.plan]}</strong></div>
              <div><span style={{ color: 'var(--text-secondary)' }}>الحالة: </span><strong style={{ color: statusColors[current.status] }}>{current.status}</strong></div>
              <div><span style={{ color: 'var(--text-secondary)' }}>الانتهاء: </span><strong>{current.end_date ? new Date(current.end_date).toLocaleDateString('ar') : 'مدى الحياة'}</strong></div>
              <div><span style={{ color: 'var(--text-secondary)' }}>إجمالي المدفوع: </span><strong>{subscriptions.reduce((s, x) => s + (Number(x.amount_paid) || 0), 0).toLocaleString()} ₪</strong></div>
            </div>
          </div>
        )}
      </div>

      {current && (
        <div className="card" style={{ marginBottom: 24 }}>
          <h3 style={{ marginBottom: 12 }}>إجراءات سريعة</h3>
          <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
            <button className="btn-outline" onClick={() => handleExtend(30)}>+30 يوم</button>
            <button className="btn-outline" onClick={() => handleExtend(365)}>+سنة</button>
            <select onChange={e => handlePlanChange(e.target.value)} defaultValue="" style={{ padding: '8px 12px', borderRadius: 6, border: '1px solid #ddd' }}>
              <option value="" disabled>تغيير الباقة...</option>
              <option value="free">مجانية</option>
              <option value="pro">احترافية</option>
              <option value="business">أعمال</option>
            </select>
            <button className="btn-danger" onClick={handleCancel}>إلغاء الاشتراك</button>
          </div>
        </div>
      )}

      <div className="card">
        <h3 style={{ marginBottom: 12 }}>سجل الاشتراكات ({subscriptions.length})</h3>
        <table>
          <thead>
            <tr><th>الباقة</th><th>الحالة</th><th>البداية</th><th>الانتهاء</th><th>المبلغ</th></tr>
          </thead>
          <tbody>
            {subscriptions.map(s => (
              <tr key={s.id}>
                <td>{planLabels[s.plan] || s.plan}</td>
                <td style={{ color: statusColors[s.status] }}>{s.status}</td>
                <td>{new Date(s.created_at).toLocaleDateString('ar')}</td>
                <td>{s.end_date ? new Date(s.end_date).toLocaleDateString('ar') : 'مدى الحياة'}</td>
                <td>{Number(s.amount_paid || 0).toLocaleString()} {s.currency || '₪'}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  )
}
