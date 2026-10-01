import { useState } from 'react'
import { supabase } from '../supabaseClient'

export default function ActivatePage() {
  const [form, setForm] = useState({
    user_phone: '',
    user_name: '',
    plan: 'pro',
    duration: 'month',
    amount_paid: 29,
    currency: 'ILS',
    promo_code: '',
    notes: '',
  })
  const [result, setResult] = useState(null)
  const [error, setError] = useState('')
  const [existingUser, setExistingUser] = useState(null)
  const [existingSub, setExistingSub] = useState(null)
  const [searching, setSearching] = useState(false)

  const prices = {
    pro:      { month: 29, year: 199, lifetime: 499 },
    business: { month: 79, year: 599, lifetime: 1299 },
  }

  const pricesUSD = {
    pro:      { month: 7.99, year: 49.99, lifetime: 129.99 },
    business: { month: 19.99, year: 149.99, lifetime: 349.99 },
  }

  const handlePlanOrDurationChange = (field, value) => {
    const next = { ...form, [field]: value }
    const p = field === 'plan' ? value : form.plan
    const d = field === 'duration' ? value : form.duration
    const c = field === 'currency' ? value : form.currency
    const table = c === 'USD' ? pricesUSD : prices
    if (table[p] && table[p][d] !== undefined) {
      next.amount_paid = table[p][d]
    }
    if (field === 'currency') next.currency = value
    setForm(next)
  }

  // Search for existing user and subscription by phone
  const searchUser = async () => {
    if (!form.user_phone.trim()) return
    setSearching(true)
    setExistingUser(null)
    setExistingSub(null)
    setError('')

    const { data: users } = await supabase
      .from('users')
      .select('*')
      .eq('phone', form.user_phone.trim())

    if (users && users.length > 0) {
      const user = users[0]
      setExistingUser(user)
      if (!form.user_name.trim()) {
        setForm(f => ({ ...f, user_name: user.name || '' }))
      }
    }

    const { data: subs } = await supabase
      .from('subscriptions')
      .select('*')
      .eq('user_phone', form.user_phone.trim())
      .order('created_at', { ascending: false })

    if (subs && subs.length > 0) {
      setExistingSub(subs[0])
    }

    setSearching(false)
  }

  const calcEndDate = (duration) => {
    if (duration === 'lifetime') return null
    const d = new Date()
    if (duration === 'month') d.setMonth(d.getMonth() + 1)
    if (duration === 'year') d.setFullYear(d.getFullYear() + 1)
    return d.toISOString().split('T')[0]
  }

  const handleSubmit = async (e) => {
    e.preventDefault()
    setError('')
    setResult(null)

    if (!form.user_phone.trim()) {
      setError('يرجى إدخال رقم الهاتف')
      return
    }

    const endDate = calcEndDate(form.duration)

    let finalAmount = Number(form.amount_paid)
    if (form.promo_code.trim()) {
      const { data: promo } = await supabase
        .from('promo_codes')
        .select('*')
        .eq('code', form.promo_code.trim())
        .eq('is_active', true)
        .single()

      if (!promo) {
        setError('كود الخصم غير صالح')
        return
      }
      if (promo.valid_until && new Date(promo.valid_until) < new Date()) {
        setError('كود الخصم منتهي الصلاحية')
        return
      }
      if (promo.used_count >= promo.max_uses) {
        setError('كود الخصم استُنفد')
        return
      }
      finalAmount = finalAmount * (1 - promo.discount_percent / 100)
      await supabase.from('promo_codes').update({ used_count: promo.used_count + 1 }).eq('id', promo.id)
    }

    // If existing subscription exists, update it; otherwise insert new
    if (existingSub && existingSub.id) {
      const { error: updateErr } = await supabase.from('subscriptions').update({
        plan: form.plan,
        status: 'active',
        payment_method: 'manual',
        start_date: new Date().toISOString().split('T')[0],
        end_date: endDate,
        amount_paid: finalAmount,
        currency: form.currency,
        promo_code: form.promo_code.trim() || null,
        notes: form.notes.trim(),
        user_name: form.user_name.trim(),
      }).eq('id', existingSub.id)

      if (updateErr) {
        setError('خطأ: ' + updateErr.message)
      } else {
        setResult(`✅ تم ترقية باقة ${form.plan === 'pro' ? 'الاحترافية' : 'الأعمال'} للرقم ${form.user_phone} (ترقية من ${existingSub.plan})`)
        setForm({ ...form, user_phone: '', user_name: '', promo_code: '', notes: '' })
        setExistingUser(null)
        setExistingSub(null)
      }
    } else {
      const { data, error: insertErr } = await supabase.from('subscriptions').insert({
        user_phone: form.user_phone.trim(),
        user_name: form.user_name.trim(),
        plan: form.plan,
        status: 'active',
        payment_method: 'manual',
        start_date: new Date().toISOString().split('T')[0],
        end_date: endDate,
        amount_paid: finalAmount,
        currency: form.currency,
        promo_code: form.promo_code.trim() || null,
        notes: form.notes.trim(),
      }).select()

      if (insertErr) {
        setError('خطأ: ' + insertErr.message)
      } else {
        setResult(`✅ تم تفعيل باقة ${form.plan === 'pro' ? 'الاحترافية' : 'الأعمال'} للرقم ${form.user_phone}`)
        setForm({ ...form, user_phone: '', user_name: '', promo_code: '', notes: '' })
        setExistingUser(null)
        setExistingSub(null)
      }
    }
  }

  const symbol = form.currency === 'USD' ? '$' : '₪'
  const planLabels = { free: '🆓 مجانية', pro: '💎 احترافية', business: '🏢 أعمال' }
  const statusLabels = { active: '✅ نشط', expired: '⏰ منتهي', cancelled: '❌ ملغي' }

  return (
    <div>
      <h1 style={{ fontSize: 24, marginBottom: 24 }}>➕ تفعيل اشتراك يدوي</h1>

      <form onSubmit={handleSubmit} className="card" style={{ maxWidth: 520 }}>
        <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
          <div>
            <label style={{ display: 'block', marginBottom: 6, fontWeight: 500 }}>رقم الهاتف *</label>
            <div style={{ display: 'flex', gap: 8 }}>
              <input
                placeholder="059XXXXXXX"
                value={form.user_phone}
                onChange={e => { setForm({ ...form, user_phone: e.target.value }); setExistingUser(null); setExistingSub(null) }}
                style={{ flex: 1 }}
              />
              <button type="button" className="btn-outline" onClick={searchUser} disabled={searching}>
                {searching ? '...' : '🔍 بحث'}
              </button>
            </div>
          </div>

          {/* Show existing user/subscription info */}
          {existingUser && (
            <div className="card" style={{ background: '#e8f5e9', padding: 12 }}>
              <strong>👤 مستخدم مسجّل</strong>
              <div style={{ fontSize: 14, marginTop: 4 }}>
                الاسم: {existingUser.name} | الدور: {existingUser.role}
              </div>
            </div>
          )}
          {existingSub && (
            <div className="card" style={{ background: existingSub.plan === 'free' ? '#fff3e0' : '#e3f2fd', padding: 12 }}>
              <strong>📋 اشتراك حالي</strong>
              <div style={{ fontSize: 14, marginTop: 4 }}>
                الباقة: {planLabels[existingSub.plan] || existingSub.plan} | الحالة: {statusLabels[existingSub.status] || existingSub.status}
                {existingSub.end_date && ` | ينتهي: ${existingSub.end_date}`}
              </div>
              {existingSub.plan === 'free' && (
                <div style={{ fontSize: 13, color: '#e65100', marginTop: 4 }}>⬆️ سيتم ترقية الاشتراك الحالي</div>
              )}
            </div>
          )}
          {form.user_phone.trim() && !searching && !existingUser && !existingSub && (
            <div className="card" style={{ background: '#fce4ec', padding: 12 }}>
              <strong>⚠️ لم يتم العثور على مستخدم مسجّل بهذا الرقم</strong>
              <div style={{ fontSize: 13, marginTop: 4 }}>سيتم إنشاء اشتراك جديد. تأكد أن المستخدم قام بتسجيل حساب في التطبيق أولاً.</div>
            </div>
          )}

          <div>
            <label style={{ display: 'block', marginBottom: 6, fontWeight: 500 }}>الاسم (اختياري)</label>
            <input
              placeholder="اسم صاحب المحل"
              value={form.user_name}
              onChange={e => setForm({ ...form, user_name: e.target.value })}
            />
          </div>

          <div>
            <label style={{ display: 'block', marginBottom: 6, fontWeight: 500 }}>الباقة</label>
            <select value={form.plan} onChange={e => handlePlanOrDurationChange('plan', e.target.value)}>
              <option value="pro">💎 احترافية</option>
              <option value="business">🏢 أعمال</option>
            </select>
          </div>

          <div>
            <label style={{ display: 'block', marginBottom: 6, fontWeight: 500 }}>المدة</label>
            <div style={{ display: 'flex', gap: 8 }}>
              {['month', 'year', 'lifetime'].map(d => (
                <button
                  key={d}
                  type="button"
                  className={form.duration === d ? 'btn-primary' : 'btn-outline'}
                  style={{ flex: 1 }}
                  onClick={() => handlePlanOrDurationChange('duration', d)}
                >
                  {{ month: 'شهري', year: 'سنوي', lifetime: 'مدى الحياة' }[d]}
                </button>
              ))}
            </div>
          </div>

          <div style={{ display: 'flex', gap: 12 }}>
            <div style={{ flex: 1 }}>
              <label style={{ display: 'block', marginBottom: 6, fontWeight: 500 }}>المبلغ</label>
              <input
                type="number"
                value={form.amount_paid}
                onChange={e => setForm({ ...form, amount_paid: e.target.value })}
              />
            </div>
            <div style={{ flex: 1 }}>
              <label style={{ display: 'block', marginBottom: 6, fontWeight: 500 }}>العملة</label>
              <select value={form.currency} onChange={e => handlePlanOrDurationChange('currency', e.target.value)}>
                <option value="ILS">₪ شيكل</option>
                <option value="USD">$ دولار</option>
              </select>
            </div>
          </div>

          <div>
            <label style={{ display: 'block', marginBottom: 6, fontWeight: 500 }}>كود خصم (اختياري)</label>
            <input
              placeholder="WELCOME50"
              value={form.promo_code}
              onChange={e => setForm({ ...form, promo_code: e.target.value })}
            />
          </div>

          <div>
            <label style={{ display: 'block', marginBottom: 6, fontWeight: 500 }}>ملاحظات</label>
            <textarea
              placeholder="تحويل بنكي رقم #..."
              value={form.notes}
              onChange={e => setForm({ ...form, notes: e.target.value })}
              rows={3}
            />
          </div>

          <div className="card" style={{ background: '#f8f9fa', textAlign: 'center' }}>
            <strong style={{ fontSize: 22 }}>{Number(form.amount_paid).toLocaleString()} {symbol}</strong>
            <div style={{ fontSize: 13, color: 'var(--text-secondary)' }}>
              {{ month: 'شهرياً', year: 'سنوياً', lifetime: 'مدى الحياة' }[form.duration]}
            </div>
          </div>

          {error && <p style={{ color: 'var(--danger)', textAlign: 'center' }}>{error}</p>}
          {result && <p style={{ color: 'var(--success)', textAlign: 'center' }}>{result}</p>}

          <button type="submit" className="btn-accent" style={{ width: '100%', padding: 14, fontSize: 16 }}>
            {existingSub ? '⬆️ ترقية الاشتراك' : '✅ تفعيل الاشتراك'}
          </button>
        </div>
      </form>
    </div>
  )
}
