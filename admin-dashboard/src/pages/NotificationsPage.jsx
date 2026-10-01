import { useState } from 'react'
import { supabase } from '../supabaseClient'
import { useNotifications, useSubscriptions } from '../hooks/useSubscriptions'
import { logAction } from '../utils/audit'

const TEMPLATES = [
  { label: 'تجديد الاشتراك', title: 'اشتراكك على وشك الانتهاء', body: 'عزيزي العميل، اشتراكك سينتهي قريباً. جدد الآن للاستمرار في الاستفادة من جميع المميزات.' },
  { label: 'عرض ترقية', title: 'ترقية خاصة لك 🎉', body: 'استمتع بمميزات أكثر مع باقتنا الاحترافية. احصل على خصم خاص عند الترقية الآن.' },
  { label: 'إشعار عام', title: 'إشعار من متجري', body: '' },
]

export default function NotificationsPage() {
  const { notifications, loading, refetch } = useNotifications()
  const { subscriptions } = useSubscriptions()
  const [audience, setAudience] = useState('all-active')
  const [targetPhone, setTargetPhone] = useState('')
  const [title, setTitle] = useState('')
  const [body, setBody] = useState('')
  const [sending, setSending] = useState(false)
  const [msg, setMsg] = useState('')

  const applyTemplate = (tpl) => { setTitle(tpl.title); setBody(tpl.body) }

  const getTargetPhones = () => {
    if (audience === 'single') return targetPhone ? [targetPhone.trim()] : []
    const filter = {
      'all-active': s => s.status === 'active',
      'all-expired': s => s.status === 'expired',
      'plan-pro': s => s.plan === 'pro' && s.status === 'active',
      'plan-business': s => s.plan === 'business' && s.status === 'active',
      'all': () => true,
    }
    return subscriptions.filter(filter[audience] || (() => false)).map(s => s.user_phone)
  }

  const handleSend = async () => {
    if (!title.trim() || !body.trim()) { setMsg('⚠️ العنوان والرسالة مطلوبان'); return }
    const phones = getTargetPhones()
    if (!phones.length) { setMsg('⚠️ لا يوجد مستلمون'); return }
    setSending(true)
    const rows = phones.map(phone => ({
      target_phone: phone, title: title.trim(), body: body.trim()
    }))
    const { error } = await supabase.from('notifications').insert(rows)
    if (!error) {
      await logAction('إشعار', null, { count: phones.length, audience, title })
      setMsg(`✅ تم الإرسال إلى ${phones.length} مشترك`)
      setTitle(''); setBody('')
      refetch()
    } else {
      setMsg('❌ فشل الإرسال: ' + error.message)
    }
    setSending(false)
  }

  return (
    <div>
      <h1 style={{ fontSize: 24, marginBottom: 24 }}>📢 الإشعارات</h1>

      <div className="card" style={{ marginBottom: 24 }}>
        <h3 style={{ marginBottom: 16 }}>إرسال إشعار جديد</h3>

        {msg && <div style={{ padding: '10px 16px', borderRadius: 8, marginBottom: 16, background: msg.startsWith('✅') ? '#e8f5e9' : '#fff3e0', color: msg.startsWith('✅') ? '#2e7d32' : '#e65100' }}>{msg}</div>}

        <div style={{ display: 'flex', gap: 8, marginBottom: 16, flexWrap: 'wrap' }}>
          <span style={{ fontSize: 13, color: 'var(--text-secondary)', alignSelf: 'center' }}>قوالب جاهزة:</span>
          {TEMPLATES.map(t => (
            <button key={t.label} className="btn-outline" style={{ fontSize: 12 }} onClick={() => applyTemplate(t)}>{t.label}</button>
          ))}
        </div>

        <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 12, marginBottom: 12 }}>
          <div>
            <label style={{ fontSize: 13, color: 'var(--text-secondary)', display: 'block', marginBottom: 4 }}>الجمهور</label>
            <select value={audience} onChange={e => setAudience(e.target.value)} style={{ width: '100%' }}>
              <option value="all-active">كل المشتركين النشطين</option>
              <option value="all-expired">المشتركون المنتهو</option>
              <option value="plan-pro">باقة احترافية فقط</option>
              <option value="plan-business">باقة أعمال فقط</option>
              <option value="all">الجميع</option>
              <option value="single">مشترك واحد</option>
            </select>
            {audience === 'single' && (
              <input placeholder="رقم الهاتف..." value={targetPhone} onChange={e => setTargetPhone(e.target.value)} style={{ width: '100%', marginTop: 8 }} />
            )}
          </div>
          <div>
            <label style={{ fontSize: 13, color: 'var(--text-secondary)', display: 'block', marginBottom: 4 }}>العنوان</label>
            <input value={title} onChange={e => setTitle(e.target.value)} placeholder="عنوان الإشعار..." style={{ width: '100%' }} />
          </div>
        </div>

        <div style={{ marginBottom: 16 }}>
          <label style={{ fontSize: 13, color: 'var(--text-secondary)', display: 'block', marginBottom: 4 }}>نص الرسالة</label>
          <textarea value={body} onChange={e => setBody(e.target.value)} placeholder="نص الإشعار..." rows={3} style={{ width: '100%', padding: 10, borderRadius: 6, border: '1px solid #ddd', fontFamily: 'Tajawal, sans-serif', fontSize: 14, resize: 'vertical' }} />
        </div>

        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
          <span style={{ fontSize: 13, color: 'var(--text-secondary)' }}>
            عدد المستلمين المتوقع: <strong>{getTargetPhones().length}</strong>
          </span>
          <button onClick={handleSend} disabled={sending} style={{ background: 'var(--accent)', color: 'white', border: 'none', padding: '10px 24px', borderRadius: 8, cursor: 'pointer', fontFamily: 'Tajawal, sans-serif', fontSize: 14, fontWeight: 700 }}>
            {sending ? 'جاري الإرسال...' : '📤 إرسال'}
          </button>
        </div>
      </div>

      <div className="card">
        <h3 style={{ marginBottom: 16 }}>سجل الإشعارات المرسلة ({notifications.length})</h3>
        {loading ? <p>جاري التحميل...</p> : (
          <table>
            <thead><tr><th>التاريخ</th><th>العنوان</th><th>الجمهور</th></tr></thead>
            <tbody>
              {notifications.slice(0, 50).map(n => (
                <tr key={n.id}>
                  <td style={{ fontSize: 12 }}>{new Date(n.created_at).toLocaleString('ar')}</td>
                  <td>{n.title}</td>
                  <td style={{ fontSize: 12, color: 'var(--text-secondary)' }}>{n.target_phone || 'broadcast'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>
    </div>
  )
}
