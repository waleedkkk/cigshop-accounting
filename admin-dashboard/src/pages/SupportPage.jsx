import { useState, useCallback } from 'react'
import { supabase } from '../supabaseClient'
import { useSupportTickets } from '../hooks/useSubscriptions'
import { useRealtime } from '../hooks/useRealtime'
import { sendBrowserNotification } from '../utils/browserNotifications'

const statusConfig = {
  'مفتوح': { color: '#2e7d32', bg: '#e8f5e9', icon: '🟢', label: 'مفتوحة' },
  'مغلق':  { color: '#757575', bg: '#f5f5f5', icon: '🔒', label: 'مغلقة' },
}
const categoryColors = { 'فني': '#1565c0', 'مالي': '#2e7d32', 'عام': '#f57c00' }
const planLabels = { 'free': { label: 'مجاني', color: '#757575' }, 'pro': { label: 'احترافي', color: '#6a1b9a' }, 'business': { label: 'أعمال', color: '#1565c0' } }

function isToday(dateStr) {
  const d = new Date(dateStr)
  const now = new Date()
  return d.getFullYear() === now.getFullYear() && d.getMonth() === now.getMonth() && d.getDate() === now.getDate()
}

export default function SupportPage() {
  const { tickets, loading, refetch } = useSupportTickets()
  const [selected, setSelected] = useState(null)
  const [messages, setMessages] = useState([])
  const [reply, setReply] = useState('')
  const [filterStatus, setFilterStatus] = useState('all')
  const [sending, setSending] = useState(false)

  const fetchMessages = useCallback(async (ticketId) => {
    const { data } = await supabase.from('support_messages').select('*').eq('ticket_id', ticketId).order('created_at')
    setMessages(data || [])
  }, [])

  const handleRealtimeTicket = useCallback((payload) => {
    if (payload.eventType === 'INSERT') {
      sendBrowserNotification('تذكرة دعم جديدة', payload.new.subject || 'تذكرة جديدة', '/support')
      refetch()
    }
  }, [refetch])

  const handleRealtimeMessage = useCallback((payload) => {
    if (payload.eventType === 'INSERT' && payload.new.sender !== 'admin') {
      if (selected && String(payload.new.ticket_id) === String(selected.id)) {
        fetchMessages(selected.id)
      }
      refetch()
    }
  }, [refetch, selected, fetchMessages])

  useRealtime('support_tickets', 'INSERT', handleRealtimeTicket)
  useRealtime('support_messages', 'INSERT', handleRealtimeMessage)

  const filtered = tickets.filter(t => filterStatus === 'all' || t.status === filterStatus)

  const openTicket = async (ticket) => {
    setSelected(ticket)
    setReply('')
    await fetchMessages(ticket.id)
  }

  const handleReply = async () => {
    if (!reply.trim() || !selected) return
    setSending(true)
    await supabase.from('support_messages').insert({ ticket_id: selected.id, sender: 'admin', body: reply.trim() })
    await supabase.from('support_tickets').update({ updated_at: new Date().toISOString() }).eq('id', selected.id)
    setMessages(prev => [...prev, { sender: 'admin', body: reply.trim(), created_at: new Date().toISOString() }])
    setReply('')
    setSending(false)
  }

  const toggleStatus = async (ticket) => {
    const newStatus = ticket.status === 'مفتوح' ? 'مغلق' : 'مفتوح'
    await supabase.from('support_tickets').update({ status: newStatus, updated_at: new Date().toISOString() }).eq('id', ticket.id)
    if (selected?.id === ticket.id) setSelected(prev => ({ ...prev, status: newStatus }))
    refetch()
  }

  const deleteTicket = async (ticket) => {
    if (!window.confirm(`هل أنت متأكد من حذف التذكرة "${ticket.subject}"؟ لا يمكن التراجع.`)) return
    await supabase.from('support_messages').delete().eq('ticket_id', ticket.id)
    await supabase.from('support_tickets').delete().eq('id', ticket.id)
    if (selected?.id === ticket.id) setSelected(null)
    refetch()
  }

  // Count badges
  const openCount = tickets.filter(t => t.status === 'مفتوح').length
  const newTodayCount = tickets.filter(t => isToday(t.created_at)).length

  return (
    <div>
      <div style={{ display: 'flex', alignItems: 'center', gap: 16, marginBottom: 24 }}>
        <h1 style={{ fontSize: 24, margin: 0 }}>💬 الدعم الفني</h1>
        {newTodayCount > 0 && <span style={{ background: '#ff5722', color: 'white', borderRadius: 12, padding: '2px 10px', fontSize: 12, fontWeight: 700 }}>🆕 {newTodayCount} جديدة اليوم</span>}
        {openCount > 0 && <span style={{ background: '#2e7d32', color: 'white', borderRadius: 12, padding: '2px 10px', fontSize: 12, fontWeight: 700 }}>🟢 {openCount} مفتوحة</span>}
      </div>

      <div style={{ display: 'grid', gridTemplateColumns: '360px 1fr', gap: 16, height: 'calc(100vh - 160px)' }}>
        {/* ─── قائمة التذاكر ─── */}
        <div className="card" style={{ padding: 0, overflow: 'hidden', display: 'flex', flexDirection: 'column' }}>
          <div style={{ padding: '10px 12px', borderBottom: '1px solid #f0f0f0', display: 'flex', gap: 8 }}>
            <select value={filterStatus} onChange={e => setFilterStatus(e.target.value)} style={{ flex: 1, fontSize: 13 }}>
              <option value="all">كل التذاكر ({tickets.length})</option>
              <option value="مفتوح">🟢 مفتوحة ({openCount})</option>
              <option value="مغلق">🔒 مغلقة ({tickets.length - openCount})</option>
            </select>
          </div>
          <div style={{ overflowY: 'auto', flex: 1 }}>
            {loading ? <p style={{ padding: 16 }}>جاري التحميل...</p> : filtered.length === 0 ? (
              <p style={{ padding: 16, color: 'var(--text-secondary)', textAlign: 'center' }}>لا توجد تذاكر</p>
            ) : filtered.map(t => {
              const st = statusConfig[t.status] || statusConfig['مفتوح']
              const plan = planLabels[t.subscription_plan] || planLabels['free']
              const todayBadge = isToday(t.created_at)
              const isSelected = selected?.id === t.id
              return (
                <div key={t.id} onClick={() => openTicket(t)} style={{
                  padding: '10px 14px',
                  borderBottom: '1px solid #f5f5f5',
                  cursor: 'pointer',
                  background: isSelected ? '#fff8e1' : 'white',
                  borderRight: `4px solid ${st.color}`,
                  transition: 'background 0.15s'
                }}>
                  {/* Row 1: Name + badges */}
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 3 }}>
                    <div style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
                      <span style={{ fontSize: 13, fontWeight: 700 }}>{t.user_name || t.user_phone}</span>
                      {todayBadge && <span style={{ fontSize: 10, background: '#ff5722', color: 'white', borderRadius: 6, padding: '1px 6px' }}>جديدة</span>}
                    </div>
                    <div style={{ display: 'flex', gap: 4 }}>
                      <span style={{ fontSize: 10, color: plan.color, background: plan.color + '18', borderRadius: 6, padding: '1px 6px' }}>{plan.label}</span>
                      <span style={{ fontSize: 10, color: categoryColors[t.category] || '#666', background: (categoryColors[t.category] || '#666') + '18', padding: '1px 6px', borderRadius: 6 }}>{t.category}</span>
                    </div>
                  </div>
                  {/* Row 2: Phone */}
                  <div style={{ fontSize: 11, color: '#888', marginBottom: 3 }}>{t.user_phone}</div>
                  {/* Row 3: Subject */}
                  <div style={{ fontSize: 13, marginBottom: 4, color: '#333' }}>{t.subject}</div>
                  {/* Row 4: Status + date + delete */}
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                    <span style={{ fontSize: 11, color: st.color, fontWeight: 600 }}>{st.icon} {st.label}</span>
                    <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                      <span style={{ fontSize: 11, color: '#999' }}>{new Date(t.created_at).toLocaleDateString('ar')}</span>
                      <button onClick={e => { e.stopPropagation(); deleteTicket(t) }}
                        title="حذف التذكرة"
                        style={{ background: 'none', border: 'none', cursor: 'pointer', color: '#e53935', fontSize: 14, padding: '2px 4px', lineHeight: 1 }}>🗑️</button>
                    </div>
                  </div>
                </div>
              )
            })}
          </div>
        </div>

        {/* ─── تفاصيل التذكرة ─── */}
        {selected ? (
          <div className="card" style={{ padding: 0, display: 'flex', flexDirection: 'column', overflow: 'hidden' }}>
            {/* Header */}
            <div style={{ padding: '12px 16px', borderBottom: '1px solid #f0f0f0' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', marginBottom: 8 }}>
                <div>
                  <div style={{ fontWeight: 700, fontSize: 15 }}>{selected.subject}</div>
                  <div style={{ fontSize: 12, color: 'var(--text-secondary)', marginTop: 2 }}>
                    {selected.user_name && <span style={{ fontWeight: 600 }}>{selected.user_name} · </span>}
                    {selected.user_phone} · {selected.category}
                  </div>
                </div>
                <div style={{ display: 'flex', gap: 8 }}>
                  <button className={selected.status === 'مفتوح' ? 'btn-danger' : 'btn-outline'} style={{ fontSize: 12 }} onClick={() => toggleStatus(selected)}>
                    {selected.status === 'مفتوح' ? '🔒 إغلاق التذكرة' : '🔓 إعادة فتح'}
                  </button>
                  <button onClick={() => deleteTicket(selected)}
                    style={{ background: '#e53935', color: 'white', border: 'none', borderRadius: 6, padding: '4px 10px', fontSize: 12, cursor: 'pointer', fontFamily: 'Tajawal, sans-serif' }}>
                    🗑️ حذف
                  </button>
                </div>
              </div>
              {/* Device & subscription info */}
              <div style={{ display: 'flex', flexWrap: 'wrap', gap: 6 }}>
                {selected.subscription_plan && (
                  <span style={{ fontSize: 11, background: (planLabels[selected.subscription_plan]?.color || '#757575') + '18', color: planLabels[selected.subscription_plan]?.color || '#757575', borderRadius: 6, padding: '2px 8px' }}>
                    📦 {planLabels[selected.subscription_plan]?.label || selected.subscription_plan}
                  </span>
                )}
                {selected.device_model && (
                  <span style={{ fontSize: 11, background: '#e3f2fd', color: '#1565c0', borderRadius: 6, padding: '2px 8px' }}>
                    📱 {selected.device_model}
                  </span>
                )}
                {selected.os_version && (
                  <span style={{ fontSize: 11, background: '#f3e5f5', color: '#6a1b9a', borderRadius: 6, padding: '2px 8px' }}>
                    🤖 {selected.os_version}
                  </span>
                )}
                {selected.app_version && (
                  <span style={{ fontSize: 11, background: '#e8f5e9', color: '#2e7d32', borderRadius: 6, padding: '2px 8px' }}>
                    🔖 v{selected.app_version}
                  </span>
                )}
              </div>
            </div>

            {/* Messages */}
            <div style={{ flex: 1, overflowY: 'auto', padding: 16, display: 'flex', flexDirection: 'column', gap: 12 }}>
              {messages.map((m, i) => (
                <div key={i} style={{ display: 'flex', justifyContent: m.sender === 'admin' ? 'flex-start' : 'flex-end' }}>
                  <div style={{ maxWidth: '70%', background: m.sender === 'admin' ? '#e3f2fd' : '#f3e5f5', padding: '10px 14px', borderRadius: 12, fontSize: 14 }}>
                    <div style={{ fontSize: 11, color: '#888', marginBottom: 4 }}>{m.sender === 'admin' ? '👨‍💼 الإدارة' : '👤 المستخدم'}</div>
                    {m.body}
                    <div style={{ fontSize: 10, color: '#aaa', marginTop: 4 }}>{new Date(m.created_at).toLocaleString('ar')}</div>
                  </div>
                </div>
              ))}
              {messages.length === 0 && <p style={{ color: 'var(--text-secondary)', textAlign: 'center' }}>لا توجد رسائل بعد</p>}
            </div>

            {/* Reply */}
            {selected.status === 'مفتوح' && (
              <div style={{ padding: '12px 16px', borderTop: '1px solid #f0f0f0', display: 'flex', gap: 8 }}>
                <textarea value={reply} onChange={e => setReply(e.target.value)} placeholder="اكتب ردك..." rows={2}
                  style={{ flex: 1, padding: 8, borderRadius: 6, border: '1px solid #ddd', fontFamily: 'Tajawal, sans-serif', fontSize: 14, resize: 'none' }} />
                <button onClick={handleReply} disabled={sending || !reply.trim()}
                  style={{ background: 'var(--accent)', color: 'white', border: 'none', padding: '0 20px', borderRadius: 8, cursor: 'pointer', fontFamily: 'Tajawal, sans-serif', fontWeight: 700 }}>
                  إرسال
                </button>
              </div>
            )}
          </div>
        ) : (
          <div className="card" style={{ display: 'flex', alignItems: 'center', justifyContent: 'center', color: 'var(--text-secondary)' }}>
            اختر تذكرة من القائمة
          </div>
        )}
      </div>
    </div>
  )
}
