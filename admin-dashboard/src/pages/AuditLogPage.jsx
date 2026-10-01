import { useState } from 'react'
import { useAuditLog } from '../hooks/useSubscriptions'

const ACTION_COLORS = {
  'تفعيل': '#2e7d32', 'تمديد': '#1565c0', 'حذف': '#c62828',
  'تغيير باقة': '#7b1fa2', 'تغيير حالة': '#f57c00', 'إشعار': '#00838f'
}

export default function AuditLogPage() {
  const { logs, loading } = useAuditLog()
  const [filterAction, setFilterAction] = useState('all')
  const [filterDate, setFilterDate] = useState('')

  const filtered = logs.filter(l => {
    const matchAction = filterAction === 'all' || l.action === filterAction
    const matchDate = !filterDate || l.created_at.startsWith(filterDate)
    return matchAction && matchDate
  })

  const actions = ['all', ...new Set(logs.map(l => l.action))]

  return (
    <div>
      <h1 style={{ fontSize: 24, marginBottom: 24 }}>📋 سجل النشاط</h1>

      <div className="card" style={{ marginBottom: 16, display: 'flex', gap: 12, flexWrap: 'wrap', alignItems: 'center' }}>
        <select value={filterAction} onChange={e => setFilterAction(e.target.value)} style={{ maxWidth: 180 }}>
          {actions.map(a => <option key={a} value={a}>{a === 'all' ? 'كل العمليات' : a}</option>)}
        </select>
        <input type="date" value={filterDate} onChange={e => setFilterDate(e.target.value)} style={{ maxWidth: 160 }} />
        {filterDate && <button className="btn-outline" style={{ fontSize: 12 }} onClick={() => setFilterDate('')}>✕ مسح التاريخ</button>}
        <span style={{ color: 'var(--text-secondary)', marginRight: 'auto', fontSize: 13 }}>{filtered.length} سجل</span>
      </div>

      {loading ? <p>جاري التحميل...</p> : (
        <div className="card">
          <table>
            <thead>
              <tr><th>التاريخ والوقت</th><th>المسؤول</th><th>العملية</th><th>الهاتف</th><th>التفاصيل</th></tr>
            </thead>
            <tbody>
              {filtered.map(l => (
                <tr key={l.id}>
                  <td style={{ fontSize: 12, color: 'var(--text-secondary)' }}>{new Date(l.created_at).toLocaleString('ar')}</td>
                  <td style={{ fontSize: 13 }}>{l.admin}</td>
                  <td>
                    <span style={{ background: (ACTION_COLORS[l.action] || '#333') + '20', color: ACTION_COLORS[l.action] || '#333', padding: '2px 10px', borderRadius: 12, fontSize: 12, fontWeight: 600 }}>
                      {l.action}
                    </span>
                  </td>
                  <td style={{ fontSize: 13 }}>{l.target_phone || '—'}</td>
                  <td style={{ fontSize: 12, color: 'var(--text-secondary)', maxWidth: 200 }}>
                    {l.details ? Object.entries(l.details).map(([k, v]) => `${k}: ${v}`).join(' · ') : '—'}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
          {!filtered.length && <p style={{ textAlign: 'center', color: 'var(--text-secondary)', padding: 24 }}>لا توجد سجلات</p>}
        </div>
      )}
    </div>
  )
}
