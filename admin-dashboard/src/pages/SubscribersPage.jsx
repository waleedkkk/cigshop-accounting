import { useState } from 'react'
import { supabase } from '../supabaseClient'
import { useSubscriptions } from '../hooks/useSubscriptions'
import { logAction } from '../utils/audit'
import DataTable from '../components/DataTable'
import Pagination from '../components/Pagination'
import ConfirmDialog from '../components/ConfirmDialog'
import StatusMessage from '../components/StatusMessage'

const planLabels = { free: '🆓 مجانية', pro: '💎 احترافية', business: '🏢 أعمال' }
const statusLabels = { active: 'نشط', expired: 'منتهي', cancelled: 'ملغي' }
const statusBadge = { active: 'badge-active', expired: 'badge-expired', cancelled: 'badge-cancelled' }
const PAGE_SIZE = 25

export default function SubscribersPage() {
  const { subscriptions, loading, refetch } = useSubscriptions()
  const [search, setSearch] = useState('')
  const [filterStatus, setFilterStatus] = useState('all')
  const [filterPlan, setFilterPlan] = useState('all')
  const [selected, setSelected] = useState(new Set())
  const [page, setPage] = useState(1)
  const [sortCol, setSortCol] = useState('created_at')
  const [sortDir, setSortDir] = useState('desc')
  const [dateFrom, setDateFrom] = useState('')
  const [dateTo, setDateTo] = useState('')
  const [confirmAction, setConfirmAction] = useState(null)
  const [msg, setMsg] = useState(null)

  const toggleSort = (col) => {
    if (sortCol === col) setSortDir(d => d === 'asc' ? 'desc' : 'asc')
    else { setSortCol(col); setSortDir('asc') }
    setPage(1)
  }

  const filtered = subscriptions.filter(s => {
    const matchSearch = search === '' ||
      s.user_phone?.includes(search) ||
      s.user_name?.includes(search)
    const matchStatus = filterStatus === 'all' || s.status === filterStatus
    const matchPlan = filterPlan === 'all' || s.plan === filterPlan
    const matchDate = (!dateFrom || new Date(s.created_at) >= new Date(dateFrom)) &&
                      (!dateTo || new Date(s.created_at) <= new Date(dateTo + 'T23:59:59'))
    return matchSearch && matchStatus && matchPlan && matchDate
  })

  const sorted = [...filtered].sort((a, b) => {
    const aVal = a[sortCol] || ''
    const bVal = b[sortCol] || ''
    const cmp = String(aVal).localeCompare(String(bVal), 'ar')
    return sortDir === 'asc' ? cmp : -cmp
  })

  const paginatedData = sorted.slice((page - 1) * PAGE_SIZE, page * PAGE_SIZE)
  const totalPages = Math.ceil(sorted.length / PAGE_SIZE)

  const toggleSelect = (id) => setSelected(prev => {
    const next = new Set(prev)
    next.has(id) ? next.delete(id) : next.add(id)
    return next
  })

  const toggleAll = () => {
    if (selected.size === paginatedData.length) setSelected(new Set())
    else setSelected(new Set(paginatedData.map(s => s.id)))
  }

  const handleStatusChange = async (id, newStatus) => {
    const sub = subscriptions.find(s => s.id === id)
    await supabase.from('subscriptions').update({ status: newStatus, updated_at: new Date().toISOString() }).eq('id', id)
    await logAction('تغيير حالة', sub?.user_phone, { old: sub?.status, new: newStatus })
    setMsg({ type: 'success', text: 'تم تغيير الحالة بنجاح' })
    refetch()
  }

  const handlePlanChange = async (id, newPlan) => {
    const sub = subscriptions.find(s => s.id === id)
    await supabase.from('subscriptions').update({ plan: newPlan, updated_at: new Date().toISOString() }).eq('id', id)
    await logAction('تغيير باقة', sub?.user_phone, { old: sub?.plan, new: newPlan })
    setMsg({ type: 'success', text: 'تم تغيير الباقة بنجاح' })
    refetch()
  }

  const handleExtend = async (id, days) => {
    const sub = subscriptions.find(s => s.id === id)
    if (!sub) return
    const base = sub.end_date ? new Date(sub.end_date) : new Date()
    base.setDate(base.getDate() + days)
    await supabase.from('subscriptions').update({
      end_date: base.toISOString().split('T')[0],
      status: 'active',
      updated_at: new Date().toISOString()
    }).eq('id', id)
    await logAction('تمديد', sub.user_phone, { days, new_end: base.toISOString().split('T')[0] })
    setMsg({ type: 'success', text: 'تم التمديد بنجاح' })
    refetch()
  }

  // حذف جميع بيانات المشترك من كل الجداول
  const deleteAllUserData = async (phone) => {
    if (!phone) return
    const tables = [
      'transaction_line_items', 'transactions', 'delivery_line_items',
      'deliveries', 'payments', 'expenses', 'products', 'parties',
      'audit_log', 'users'
    ]
    for (const table of tables) {
      await supabase.from(table).delete().eq('owner_phone', phone)
    }
    // حذف النسخة الاحتياطية
    await supabase.from('app_sync').delete().eq('id', `cigshop_backup_${phone}`)
  }

  const handleDelete = (id) => {
    const sub = subscriptions.find(s => s.id === id)
    setConfirmAction({
      type: 'delete',
      data: { id, phone: sub?.user_phone },
      message: `هل أنت متأكد من حذف ${sub?.user_phone} وجميع بياناته؟`
    })
  }

  const handleBulkExtend = async (days) => {
    for (const id of selected) {
      const sub = subscriptions.find(s => s.id === id)
      if (!sub) continue
      const base = sub.end_date ? new Date(sub.end_date) : new Date()
      base.setDate(base.getDate() + days)
      await supabase.from('subscriptions').update({
        end_date: base.toISOString().split('T')[0],
        status: 'active',
        updated_at: new Date().toISOString()
      }).eq('id', id)
      await logAction('تمديد', sub.user_phone, { days, new_end: base.toISOString().split('T')[0] })
    }
    setSelected(new Set())
    setMsg({ type: 'success', text: `تم تمديد ${selected.size} مشترك بنجاح` })
    refetch()
  }

  const handleBulkStatus = async (newStatus) => {
    for (const id of selected) {
      const sub = subscriptions.find(s => s.id === id)
      await supabase.from('subscriptions').update({ status: newStatus, updated_at: new Date().toISOString() }).eq('id', id)
      await logAction('تغيير حالة', sub?.user_phone, { status: newStatus })
    }
    setSelected(new Set())
    setMsg({ type: 'success', text: `تم تغيير حالة ${selected.size} مشترك بنجاح` })
    refetch()
  }

  const handleBulkDelete = () => {
    setConfirmAction({
      type: 'bulkDelete',
      data: { count: selected.size },
      message: `هل أنت متأكد من حذف ${selected.size} مشترك وجميع بياناتهم؟`
    })
  }

  const executeConfirm = async () => {
    const action = confirmAction
    setConfirmAction(null)
    if (action.type === 'delete') {
      await deleteAllUserData(action.data.phone)
      await supabase.from('subscriptions').delete().eq('id', action.data.id)
      await logAction('حذف شامل', action.data.phone, {})
      setMsg({ type: 'success', text: 'تم الحذف بنجاح' })
      refetch()
    } else if (action.type === 'bulkDelete') {
      for (const id of selected) {
        const sub = subscriptions.find(s => s.id === id)
        await deleteAllUserData(sub?.user_phone)
        await supabase.from('subscriptions').delete().eq('id', id)
        await logAction('حذف شامل', sub?.user_phone, {})
      }
      setSelected(new Set())
      setMsg({ type: 'success', text: `تم حذف ${action.data.count} مشترك` })
      refetch()
    }
  }

  const exportCSV = () => {
    const headers = ['الهاتف', 'الاسم', 'الباقة', 'الحالة', 'تاريخ الانتهاء', 'المبلغ', 'العملة']
    const rows = filtered.map(s => [
      s.user_phone, s.user_name, s.plan, s.status,
      s.end_date || 'مدى الحياة', s.amount_paid || 0, s.currency || 'ILS'
    ])
    const csv = [headers, ...rows].map(r => r.join(',')).join('\n')
    const blob = new Blob(['\uFEFF' + csv], { type: 'text/csv;charset=utf-8;' })
    const url = URL.createObjectURL(blob)
    const a = document.createElement('a'); a.href = url
    a.download = `subscribers-${new Date().toISOString().split('T')[0]}.csv`
    a.click(); URL.revokeObjectURL(url)
  }

  const columns = [
    {
      key: '_check', label: (
        <input type="checkbox"
          checked={selected.size === paginatedData.length && paginatedData.length > 0}
          onChange={toggleAll} />
      ),
      render: (v, row) => <input type="checkbox" checked={selected.has(row.id)} onChange={() => toggleSelect(row.id)} />
    },
    { key: 'user_phone', label: <span style={{ cursor: 'pointer' }} onClick={() => toggleSort('user_phone')}>الهاتف {sortCol === 'user_phone' ? (sortDir === 'asc' ? '↑' : '↓') : ''}</span> },
    { key: 'user_name', label: <span style={{ cursor: 'pointer' }} onClick={() => toggleSort('user_name')}>الاسم {sortCol === 'user_name' ? (sortDir === 'asc' ? '↑' : '↓') : ''}</span> },
    {
      key: 'plan', label: <span style={{ cursor: 'pointer' }} onClick={() => toggleSort('plan')}>الباقة {sortCol === 'plan' ? (sortDir === 'asc' ? '↑' : '↓') : ''}</span>,
      render: (v) => <span className={`badge badge-${v}`}>{planLabels[v] || v}</span>
    },
    {
      key: 'status', label: <span style={{ cursor: 'pointer' }} onClick={() => toggleSort('status')}>الحالة {sortCol === 'status' ? (sortDir === 'asc' ? '↑' : '↓') : ''}</span>,
      render: (v) => <span className={`badge ${statusBadge[v]}`}>{statusLabels[v] || v}</span>
    },
    {
      key: 'end_date', label: <span style={{ cursor: 'pointer' }} onClick={() => toggleSort('end_date')}>الانتهاء {sortCol === 'end_date' ? (sortDir === 'asc' ? '↑' : '↓') : ''}</span>,
      render: (v) => v ? new Date(v).toLocaleDateString('ar') : 'مدى الحياة'
    },
    {
      key: 'payment_method', label: <span style={{ cursor: 'pointer' }} onClick={() => toggleSort('payment_method')}>الدفع {sortCol === 'payment_method' ? (sortDir === 'asc' ? '↑' : '↓') : ''}</span>,
      render: (v) => v === 'google_play' ? '🟢 Google' : '🔵 يدوي'
    },
    {
      key: 'amount_paid', label: <span style={{ cursor: 'pointer' }} onClick={() => toggleSort('amount_paid')}>المبلغ {sortCol === 'amount_paid' ? (sortDir === 'asc' ? '↑' : '↓') : ''}</span>,
      render: (v, row) => `${Number(v || 0).toLocaleString()} ${row.currency || '₪'}`
    },
    {
      key: 'created_at', label: <span style={{ cursor: 'pointer' }} onClick={() => toggleSort('created_at')}>تاريخ التسجيل {sortCol === 'created_at' ? (sortDir === 'asc' ? '↑' : '↓') : ''}</span>,
      render: (v) => v ? new Date(v).toLocaleDateString('ar') : ''
    },
  ]

  return (
    <div>
      <h1 style={{ fontSize: 24, marginBottom: 24 }}>👥 إدارة المشتركين</h1>

      <div className="card" style={{ marginBottom: 16, display: 'flex', gap: 12, alignItems: 'center', flexWrap: 'wrap' }}>
        <input
          placeholder="🔍 بحث بالهاتف أو الاسم..."
          value={search}
          onChange={e => { setSearch(e.target.value); setPage(1) }}
          style={{ maxWidth: 280 }}
        />
        <select value={filterStatus} onChange={e => { setFilterStatus(e.target.value); setPage(1) }} style={{ maxWidth: 160 }}>
          <option value="all">كل الحالات</option>
          <option value="active">نشط</option>
          <option value="expired">منتهي</option>
          <option value="cancelled">ملغي</option>
        </select>
        <select value={filterPlan} onChange={e => { setFilterPlan(e.target.value); setPage(1) }} style={{ maxWidth: 160 }}>
          <option value="all">كل الباقات</option>
          <option value="free">مجانية</option>
          <option value="pro">احترافية</option>
          <option value="business">أعمال</option>
        </select>
        <input
          type="date"
          value={dateFrom}
          onChange={e => { setDateFrom(e.target.value); setPage(1) }}
          placeholder="من تاريخ"
          style={{ maxWidth: 140 }}
        />
        <input
          type="date"
          value={dateTo}
          onChange={e => { setDateTo(e.target.value); setPage(1) }}
          placeholder="إلى تاريخ"
          style={{ maxWidth: 140 }}
        />
        <button className="btn-outline" onClick={exportCSV} style={{ marginRight: 'auto' }}>📥 تصدير CSV</button>
        <span style={{ color: 'var(--text-secondary)' }}>
          {sorted.length} نتيجة
        </span>
      </div>

      {selected.size > 0 && (
        <div className="card" style={{ marginBottom: 8, display: 'flex', gap: 8, alignItems: 'center', background: '#fff3e0', border: '1px solid #f57c00' }}>
          <span style={{ fontWeight: 700, color: '#f57c00' }}>{selected.size} محدد</span>
          <button className="btn-outline" style={{ fontSize: 12 }} onClick={() => handleBulkExtend(30)}>+30 يوم للكل</button>
          <button className="btn-outline" style={{ fontSize: 12 }} onClick={() => handleBulkStatus('active')}>تفعيل الكل</button>
          <button className="btn-outline" style={{ fontSize: 12 }} onClick={() => handleBulkStatus('cancelled')}>إلغاء الكل</button>
          <button className="btn-danger" style={{ fontSize: 12 }} onClick={handleBulkDelete}>🗑️ حذف الكل</button>
          <button style={{ marginRight: 'auto', fontSize: 12, background: 'none', border: 'none', cursor: 'pointer' }} onClick={() => setSelected(new Set())}>✕ إلغاء</button>
        </div>
      )}

      {msg && (
        <StatusMessage
          type={msg.type}
          message={msg.text}
          onDismiss={() => setMsg(null)}
        />
      )}

      {loading ? <p>جاري التحميل...</p> : (
        <>
          <DataTable
            columns={columns}
            data={paginatedData}
            emptyMessage="لا يوجد مشتركين"
            actions={(row) => (
            <>
              <a href={`/subscribers/${row.user_phone}`} className="btn-outline" style={{ padding: '4px 10px', fontSize: 12, textDecoration: 'none' }}>👁️</a>
              <select
                value={row.plan}
                onChange={e => handlePlanChange(row.id, e.target.value)}
                style={{ width: 100, padding: '4px 8px', fontSize: 12 }}
              >
                <option value="free">مجانية</option>
                <option value="pro">احترافية</option>
                <option value="business">أعمال</option>
              </select>
              <select
                value={row.status}
                onChange={e => handleStatusChange(row.id, e.target.value)}
                style={{ width: 90, padding: '4px 8px', fontSize: 12 }}
              >
                <option value="active">نشط</option>
                <option value="expired">منتهي</option>
                <option value="cancelled">ملغي</option>
              </select>
              <button className="btn-outline" style={{ padding: '4px 10px', fontSize: 12 }} onClick={() => handleExtend(row.id, 30)}>
                +30 يوم
              </button>
              <button className="btn-danger" style={{ padding: '4px 10px', fontSize: 12 }} onClick={() => handleDelete(row.id)}>
                🗑️
              </button>
            </>
          )}
          />
          
          {totalPages > 1 && (
            <Pagination
              page={page}
              totalPages={totalPages}
              total={sorted.length}
              pageSize={PAGE_SIZE}
              onPageChange={setPage}
            />
          )}
        </>
      )}

      <ConfirmDialog
        open={!!confirmAction}
        title="تأكيد العملية"
        message={confirmAction?.message || ''}
        confirmLabel="تأكيد"
        cancelLabel="إلغاء"
        danger={true}
        onConfirm={executeConfirm}
        onCancel={() => setConfirmAction(null)}
      />
    </div>
  )
}
