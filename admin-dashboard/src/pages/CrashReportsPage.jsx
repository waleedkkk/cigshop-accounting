import { useState, useEffect, useCallback } from 'react'
import { supabase } from '../supabaseClient'
import { useRealtime } from '../hooks/useRealtime'
import { sendBrowserNotification } from '../utils/browserNotifications'

export default function CrashReportsPage() {
  const [reports, setReports] = useState([])
  const [loading, setLoading] = useState(true)
  const [selected, setSelected] = useState(null)
  const [filterStatus, setFilterStatus] = useState('all')

  const fetchReports = useCallback(async () => {
    setLoading(true)
    const { data, error } = await supabase
      .from('crash_reports')
      .select('*')
      .order('created_at', { ascending: false })
    if (!error) setReports(data || [])
    setLoading(false)
  }, [])

  useEffect(() => { fetchReports() }, [fetchReports])

  const handleRealtime = useCallback((payload) => {
    if (payload.eventType === 'INSERT') {
      sendBrowserNotification('🐛 تقرير خطأ جديد', `من: ${payload.new.owner_phone || 'غير معروف'}`, '/crash-reports')
      fetchReports()
    }
  }, [fetchReports])

  useRealtime('crash_reports', 'INSERT', handleRealtime)

  const markResolved = async (id) => {
    await supabase.from('crash_reports').update({ status: 'resolved' }).eq('id', id)
    fetchReports()
    if (selected?.id === id) setSelected({ ...selected, status: 'resolved' })
  }

  const deleteReport = async (id) => {
    await supabase.from('crash_reports').delete().eq('id', id)
    fetchReports()
    if (selected?.id === id) setSelected(null)
  }

  const filtered = reports.filter(r => filterStatus === 'all' || r.status === filterStatus)
  const newCount = reports.filter(r => r.status === 'new').length

  if (loading) return <div style={{ padding: 40, textAlign: 'center' }}>جاري التحميل...</div>

  return (
    <div>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 20 }}>
        <h1 style={{ margin: 0 }}>🐛 تقارير الأخطاء {newCount > 0 && <span style={{
          background: '#ef4444', color: '#fff', borderRadius: 12, padding: '2px 10px',
          fontSize: 14, marginRight: 8
        }}>{newCount} جديد</span>}</h1>
      </div>

      <div style={{ display: 'flex', gap: 8, marginBottom: 16 }}>
        {['all', 'new', 'resolved'].map(s => (
          <button
            key={s}
            onClick={() => setFilterStatus(s)}
            style={{
              padding: '6px 16px', borderRadius: 8, border: 'none', cursor: 'pointer',
              background: filterStatus === s ? 'var(--accent)' : 'var(--card-bg)',
              color: filterStatus === s ? '#fff' : 'var(--text)',
            }}
          >
            {s === 'all' ? 'الكل' : s === 'new' ? '🔴 جديد' : '✅ تم الحل'}
            {s !== 'all' && ` (${reports.filter(r => r.status === s).length})`}
          </button>
        ))}
      </div>

      <div style={{ display: 'flex', gap: 16 }}>
        {/* Reports list */}
        <div style={{ flex: selected ? '0 0 340px' : 1, display: 'flex', flexDirection: 'column', gap: 8 }}>
          {filtered.length === 0 ? (
            <div style={{ padding: 40, textAlign: 'center', color: 'var(--text-secondary)' }}>
              {filterStatus === 'all' ? '🎉 لا توجد تقارير أخطاء' : 'لا توجد تقارير بهذه الحالة'}
            </div>
          ) : filtered.map(r => (
            <div
              key={r.id}
              onClick={() => setSelected(r)}
              style={{
                padding: 14, borderRadius: 10, cursor: 'pointer',
                background: selected?.id === r.id ? 'var(--accent-light, rgba(59,130,246,0.1))' : 'var(--card-bg)',
                border: selected?.id === r.id ? '2px solid var(--accent)' : '1px solid var(--border)',
              }}
            >
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <span style={{ fontWeight: 600 }}>
                  {r.status === 'new' ? '🔴' : '✅'} {r.owner_phone || 'غير معروف'}
                </span>
                <small style={{ color: 'var(--text-secondary)' }}>
                  {new Date(r.created_at).toLocaleDateString('ar-SA')}
                </small>
              </div>
              <div style={{ fontSize: 13, color: 'var(--text-secondary)', marginTop: 4, whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' }}>
                {(r.report || '').split('\n').find(l => l.startsWith('❌')) || 'تقرير خطأ'}
              </div>
            </div>
          ))}
        </div>

        {/* Detail panel */}
        {selected && (
          <div style={{
            flex: 1, background: 'var(--card-bg)', borderRadius: 12, padding: 20,
            border: '1px solid var(--border)', maxHeight: '75vh', overflowY: 'auto',
          }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 16 }}>
              <h3 style={{ margin: 0 }}>تفاصيل التقرير</h3>
              <div style={{ display: 'flex', gap: 8 }}>
                {selected.status === 'new' && (
                  <button
                    onClick={() => markResolved(selected.id)}
                    style={{ padding: '6px 14px', borderRadius: 8, border: 'none', background: '#22c55e', color: '#fff', cursor: 'pointer' }}
                  >✅ تم الحل</button>
                )}
                <button
                  onClick={() => deleteReport(selected.id)}
                  style={{ padding: '6px 14px', borderRadius: 8, border: 'none', background: '#ef4444', color: '#fff', cursor: 'pointer' }}
                >🗑️ حذف</button>
                <button
                  onClick={() => setSelected(null)}
                  style={{ padding: '6px 14px', borderRadius: 8, border: 'none', background: 'var(--border)', cursor: 'pointer' }}
                >✖</button>
              </div>
            </div>
            <pre style={{
              whiteSpace: 'pre-wrap', wordBreak: 'break-all', fontFamily: 'monospace',
              fontSize: 13, lineHeight: 1.6, background: 'var(--bg)', padding: 16, borderRadius: 8,
              direction: 'ltr', textAlign: 'left',
            }}>
              {selected.report}
            </pre>
          </div>
        )}
      </div>
    </div>
  )
}
