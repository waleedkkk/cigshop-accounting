import { useState, useCallback, useMemo } from 'react'
import { useUsersDetailed } from '../hooks/useSubscriptions'
import { supabase } from '../supabaseClient'
import StatusMessage from '../components/StatusMessage'

const roleIcons = { 'SUPER_ADMIN': '👑', 'سوبر أدمن': '👑', 'مدير': '🔧', 'محاسب': '📊', 'مشاهد': '👁️' }

export default function UsersPage() {
  const { users, loading, total } = useUsersDetailed()
  const [search, setSearch] = useState('')
  const [msg, setMsg] = useState(null)
  const [resetTarget, setResetTarget] = useState(null) // { phone, name }
  const [newPwd, setNewPwd] = useState('')

  const resetPassword = async () => {
    if (!newPwd || newPwd.length < 6) { setMsg({ type: 'error', text: 'كلمة المرور يجب أن تكون 6 أحرف على الأقل' }); return }
    const { data, error } = await supabase.functions.invoke('admin-reset-password', {
      body: { phone: resetTarget.phone, newPassword: newPwd },
    })
    const errMsg = error?.message || data?.error
    if (errMsg) { setMsg({ type: 'error', text: 'فشل التحديث: ' + errMsg }) }
    else { setMsg({ type: 'success', text: `✅ تم تغيير كلمة المرور لـ ${resetTarget.name || resetTarget.phone}` }) }
    setResetTarget(null); setNewPwd('')
  }

  const getPlanLabel = (plan) => ({ free: 'مجانية', pro: 'احترافية', business: 'أعمال' })[plan] || plan || ''
  const getStatusLabel = (status) => ({ active: 'نشط', expired: 'منتهي', cancelled: 'ملغي' })[status] || status || ''
  const getStatusStyle = (status) => ({
    active: { background: '#e8f5e9', color: '#2e7d32' },
    expired: { background: '#fce4ec', color: '#c62828' },
    cancelled: { background: '#f5f5f5', color: '#757575' },
  })[status] || { background: '#f5f5f5', color: '#757575' }

  // تجميع المستخدمين حسب المالك
  const groups = useMemo(() => {
    const filtered = users.filter(u =>
      !search || u.phone?.includes(search) || u.name?.includes(search)
    )

    // المالكين = من ليس لديه owner_phone أو owner_phone = phone
    const owners = filtered.filter(u => !u.owner_phone || u.owner_phone === u.phone)
    const members = filtered.filter(u => u.owner_phone && u.owner_phone !== u.phone)

    const result = owners.map(owner => ({
      owner,
      members: members.filter(m => m.owner_phone === owner.phone),
    }))

    // أعضاء بدون مالك في الصفحة الحالية
    const assignedPhones = new Set(result.flatMap(g => [g.owner.phone, ...g.members.map(m => m.phone)]))
    const orphans = members.filter(m => !assignedPhones.has(m.phone))
    if (orphans.length > 0) {
      orphans.forEach(o => {
        result.push({ owner: null, members: [o], ownerName: o.owner_name || o.owner_phone })
      })
    }

    return result
  }, [users, search])

  return (
    <div>
      <h1 style={{ fontSize: 24, marginBottom: 24 }}>👤 إدارة المستخدمين</h1>

      {msg && <StatusMessage type={msg.type} message={msg.text} onDismiss={() => setMsg(null)} />}

      {/* Reset Password Dialog */}
      {resetTarget && (
        <div style={{ position: 'fixed', inset: 0, background: 'rgba(0,0,0,0.4)', display: 'flex', alignItems: 'center', justifyContent: 'center', zIndex: 1000 }}
          onClick={() => { setResetTarget(null); setNewPwd('') }}>
          <div className="card" style={{ minWidth: 320, maxWidth: 400, padding: 24 }} onClick={e => e.stopPropagation()}>
            <h3 style={{ margin: '0 0 8px', fontSize: 16 }}>🔑 تعيين كلمة مرور جديدة</h3>
            <p style={{ margin: '0 0 16px', fontSize: 13, color: 'var(--text-secondary)' }}>
              {resetTarget.name || 'بدون اسم'} — <span style={{ fontFamily: 'monospace' }}>{resetTarget.phone}</span>
            </p>
            <input type="text" placeholder="كلمة المرور الجديدة (6 أحرف على الأقل)" value={newPwd}
              onChange={e => setNewPwd(e.target.value)} autoFocus
              style={{ width: '100%', marginBottom: 16, boxSizing: 'border-box' }} />
            <div style={{ display: 'flex', gap: 8, justifyContent: 'flex-end' }}>
              <button onClick={() => { setResetTarget(null); setNewPwd('') }}
                style={{ padding: '8px 16px', borderRadius: 8, border: '1px solid var(--border)', background: 'white', cursor: 'pointer', fontFamily: 'Tajawal, sans-serif' }}>إلغاء</button>
              <button onClick={resetPassword}
                style={{ padding: '8px 16px', borderRadius: 8, border: 'none', background: 'var(--primary)', color: 'white', cursor: 'pointer', fontWeight: 700, fontFamily: 'Tajawal, sans-serif' }}>حفظ</button>
            </div>
          </div>
        </div>
      )}

      <div className="card" style={{ marginBottom: 16 }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: 12, flexWrap: 'wrap' }}>
          <input
            type="text"
            placeholder="بحث بالهاتف أو الاسم..."
            value={search}
            onChange={e => setSearch(e.target.value)}
            style={{ maxWidth: 280 }}
          />
          <span style={{ color: 'var(--text-secondary)', fontSize: 13, marginRight: 'auto' }}>
            {total} مستخدم — {groups.length} حساب
          </span>
        </div>
      </div>

      {loading ? (
        <p style={{ textAlign: 'center', padding: 40, color: 'var(--text-secondary)' }}>جاري التحميل...</p>
      ) : groups.length === 0 ? (
        <p style={{ textAlign: 'center', padding: 40, color: 'var(--text-secondary)' }}>لا يوجد مستخدمين</p>
      ) : (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
          {groups.map((group, idx) => {
            const owner = group.owner
            const sub = owner?.subscription

            return (
              <div className="card" key={owner?.phone || idx} style={{ padding: 0, overflow: 'hidden' }}>
                {/* رأس المجموعة — المالك */}
                {owner ? (
                  <div style={{
                    display: 'flex', alignItems: 'center', gap: 14, padding: '16px 20px',
                    background: 'linear-gradient(135deg, #f8f9ff 0%, #f0f4ff 100%)',
                    borderBottom: group.members.length > 0 ? '1px solid var(--border)' : 'none',
                    flexWrap: 'wrap',
                  }}>
                    <div style={{
                      width: 42, height: 42, borderRadius: 12,
                      background: 'linear-gradient(135deg, var(--primary), var(--accent))',
                      display: 'flex', alignItems: 'center', justifyContent: 'center',
                      color: 'white', fontSize: 18, fontWeight: 700, flexShrink: 0,
                    }}>
                      {owner.name?.[0] || '؟'}
                    </div>
                    <div style={{ flex: 1, minWidth: 120 }}>
                      <div style={{ fontWeight: 700, fontSize: 15 }}>
                        🏪 {owner.name || 'بدون اسم'}
                      </div>
                      <div style={{ fontSize: 12, color: 'var(--text-secondary)', fontFamily: 'monospace' }}>
                        {owner.phone}
                      </div>
                    </div>
                    <div style={{ display: 'flex', gap: 8, alignItems: 'center', flexWrap: 'wrap' }}>
                      <span style={{
                        padding: '4px 10px', borderRadius: 6, fontSize: 12, fontWeight: 600,
                        background: '#e3f2fd', color: '#1565c0',
                      }}>
                        {roleIcons[owner.role] || '👤'} {owner.role}
                      </span>
                      {sub ? (
                        <>
                          <span style={{
                            padding: '4px 10px', borderRadius: 6, fontSize: 12, fontWeight: 600,
                            background: '#fff3e0', color: '#e65100',
                          }}>
                            {getPlanLabel(sub.plan)}
                          </span>
                          <span style={{
                            padding: '4px 10px', borderRadius: 6, fontSize: 12, fontWeight: 600,
                            ...getStatusStyle(sub.status),
                          }}>
                            {getStatusLabel(sub.status)}
                          </span>
                        </>
                      ) : (
                        <span style={{ padding: '4px 10px', borderRadius: 6, fontSize: 12, background: '#f5f5f5', color: '#999' }}>
                          بدون اشتراك
                        </span>
                      )}
                      {group.members.length > 0 && (
                        <span style={{
                          padding: '4px 10px', borderRadius: 6, fontSize: 12, fontWeight: 600,
                          background: '#ede7f6', color: '#5e35b1',
                        }}>
                          👥 {group.members.length} عضو
                        </span>
                      )}
                      <button onClick={() => setResetTarget({ phone: owner.phone, name: owner.name })}
                        title="تعيين كلمة مرور جديدة"
                        style={{ padding: '4px 10px', borderRadius: 6, fontSize: 12, fontWeight: 600, border: '1px solid #ef6c00', background: '#fff3e0', color: '#ef6c00', cursor: 'pointer', fontFamily: 'Tajawal, sans-serif' }}>
                        🔑 كلمة المرور
                      </button>
                    </div>
                  </div>
                ) : (
                  <div style={{
                    padding: '12px 20px', background: '#fff8e1',
                    borderBottom: '1px solid var(--border)', fontSize: 13, color: '#f57c00',
                  }}>
                    👤 تابع لـ: <strong>{group.ownerName}</strong> (غير موجود في هذه الصفحة)
                  </div>
                )}

                {/* أعضاء الفريق */}
                {group.members.length > 0 && (
                  <div style={{ padding: '0' }}>
                    {group.members.map((m, mIdx) => (
                      <div key={m.phone} style={{
                        display: 'flex', alignItems: 'center', gap: 12,
                        padding: '12px 20px 12px 20px',
                        borderBottom: mIdx < group.members.length - 1 ? '1px solid var(--border)' : 'none',
                        paddingRight: 56,
                      }}>
                        <span style={{ color: 'var(--text-secondary)', fontSize: 16 }}>└</span>
                        <div style={{
                          width: 32, height: 32, borderRadius: 8,
                          background: '#f0f0f0', display: 'flex', alignItems: 'center', justifyContent: 'center',
                          fontSize: 14, fontWeight: 600, color: 'var(--text-secondary)', flexShrink: 0,
                        }}>
                          {m.name?.[0] || '؟'}
                        </div>
                        <div style={{ flex: 1, minWidth: 100 }}>
                          <div style={{ fontWeight: 600, fontSize: 14 }}>{m.name || 'بدون اسم'}</div>
                          <div style={{ fontSize: 11, color: 'var(--text-secondary)', fontFamily: 'monospace' }}>{m.phone}</div>
                        </div>
                        <span style={{
                          padding: '3px 8px', borderRadius: 6, fontSize: 11, fontWeight: 600,
                          background: '#e3f2fd', color: '#1565c0',
                        }}>
                          {roleIcons[m.role] || '👤'} {m.role}
                        </span>
                        <button onClick={() => setResetTarget({ phone: m.phone, name: m.name })}
                          title="تعيين كلمة مرور جديدة"
                          style={{ padding: '3px 8px', borderRadius: 6, fontSize: 11, fontWeight: 600, border: '1px solid #ef6c00', background: '#fff3e0', color: '#ef6c00', cursor: 'pointer', fontFamily: 'Tajawal, sans-serif' }}>
                          🔑
                        </button>
                      </div>
                    ))}
                  </div>
                )}
              </div>
            )
          })}
        </div>
      )}
    </div>
  )
}