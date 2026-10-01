import { useState } from 'react'
import { supabase } from '../supabaseClient'
import { usePromoCodes } from '../hooks/useSubscriptions'
import DataTable from '../components/DataTable'

export default function PromoCodesPage() {
  const { codes, loading, refetch } = usePromoCodes()
  const [showForm, setShowForm] = useState(false)
  const [form, setForm] = useState({
    code: '',
    discount_percent: 20,
    max_uses: 100,
    valid_until: '',
    applicable_plans: 'all',
  })
  const [error, setError] = useState('')

  const handleCreate = async (e) => {
    e.preventDefault()
    setError('')
    if (!form.code.trim()) { setError('يرجى إدخال كود'); return }

    const { error: insertErr } = await supabase.from('promo_codes').insert({
      code: form.code.trim().toUpperCase(),
      discount_percent: Number(form.discount_percent),
      max_uses: Number(form.max_uses),
      valid_until: form.valid_until || null,
      applicable_plans: form.applicable_plans,
      is_active: true,
      used_count: 0,
    })

    if (insertErr) {
      setError(insertErr.message.includes('unique') ? 'هذا الكود موجود مسبقاً' : insertErr.message)
    } else {
      setForm({ code: '', discount_percent: 20, max_uses: 100, valid_until: '', applicable_plans: 'all' })
      setShowForm(false)
      refetch()
    }
  }

  const toggleActive = async (id, current) => {
    await supabase.from('promo_codes').update({ is_active: !current }).eq('id', id)
    refetch()
  }

  const handleDelete = async (id) => {
    if (!confirm('حذف هذا الكود؟')) return
    await supabase.from('promo_codes').delete().eq('id', id)
    refetch()
  }

  const columns = [
    { key: 'code', label: 'الكود', render: (v) => <strong style={{ fontFamily: 'monospace', letterSpacing: 1 }}>{v}</strong> },
    { key: 'discount_percent', label: 'الخصم', render: (v) => `${v}%` },
    { key: 'used_count', label: 'الاستخدام', render: (v, row) => `${v} / ${row.max_uses}` },
    {
      key: 'valid_until', label: 'صالح حتى',
      render: (v) => v ? new Date(v).toLocaleDateString('ar') : 'بلا حد'
    },
    {
      key: 'is_active', label: 'الحالة',
      render: (v) => <span className={`badge ${v ? 'badge-active' : 'badge-expired'}`}>{v ? 'نشط' : 'معطل'}</span>
    },
    { key: 'applicable_plans', label: 'الباقات', render: (v) => v === 'all' ? 'الكل' : v },
  ]

  return (
    <div>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 24 }}>
        <h1 style={{ fontSize: 24 }}>🎫 أكواد الخصم</h1>
        <button className="btn-accent" onClick={() => setShowForm(!showForm)}>
          {showForm ? 'إلغاء' : '➕ كود جديد'}
        </button>
      </div>

      {showForm && (
        <form onSubmit={handleCreate} className="card" style={{ marginBottom: 16 }}>
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(3, 1fr)', gap: 12 }}>
            <div>
              <label style={{ display: 'block', marginBottom: 4, fontSize: 13 }}>الكود</label>
              <input
                placeholder="WELCOME50"
                value={form.code}
                onChange={e => setForm({ ...form, code: e.target.value })}
                style={{ fontFamily: 'monospace', textTransform: 'uppercase' }}
              />
            </div>
            <div>
              <label style={{ display: 'block', marginBottom: 4, fontSize: 13 }}>نسبة الخصم %</label>
              <input type="number" min="1" max="100" value={form.discount_percent} onChange={e => setForm({ ...form, discount_percent: e.target.value })} />
            </div>
            <div>
              <label style={{ display: 'block', marginBottom: 4, fontSize: 13 }}>الحد الأقصى</label>
              <input type="number" min="1" value={form.max_uses} onChange={e => setForm({ ...form, max_uses: e.target.value })} />
            </div>
            <div>
              <label style={{ display: 'block', marginBottom: 4, fontSize: 13 }}>صالح حتى</label>
              <input type="date" value={form.valid_until} onChange={e => setForm({ ...form, valid_until: e.target.value })} />
            </div>
            <div>
              <label style={{ display: 'block', marginBottom: 4, fontSize: 13 }}>الباقات</label>
              <select value={form.applicable_plans} onChange={e => setForm({ ...form, applicable_plans: e.target.value })}>
                <option value="all">الكل</option>
                <option value="pro">احترافية فقط</option>
                <option value="business">أعمال فقط</option>
              </select>
            </div>
            <div style={{ display: 'flex', alignItems: 'flex-end' }}>
              <button type="submit" className="btn-primary" style={{ width: '100%' }}>✅ إنشاء</button>
            </div>
          </div>
          {error && <p style={{ color: 'var(--danger)', marginTop: 8 }}>{error}</p>}
        </form>
      )}

      {loading ? <p>جاري التحميل...</p> : (
        <DataTable
          columns={columns}
          data={codes}
          emptyMessage="لا توجد أكواد خصم"
          actions={(row) => (
            <>
              <button
                className={row.is_active ? 'btn-outline' : 'btn-primary'}
                style={{ padding: '4px 10px', fontSize: 12 }}
                onClick={() => toggleActive(row.id, row.is_active)}
              >
                {row.is_active ? 'تعطيل' : 'تفعيل'}
              </button>
              <button className="btn-danger" style={{ padding: '4px 10px', fontSize: 12 }} onClick={() => handleDelete(row.id)}>
                🗑️
              </button>
            </>
          )}
        />
      )}
    </div>
  )
}
