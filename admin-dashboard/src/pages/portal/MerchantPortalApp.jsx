import { useEffect, useState, useCallback, useMemo } from 'react'
import { supabase } from '../../supabaseClient'

const toNum = (v) => {
  const n = Number(v)
  return Number.isFinite(n) ? n : 0
}

const fmtMoney = (v) => `₪ ${toNum(v).toLocaleString('en-US', { minimumFractionDigits: 0, maximumFractionDigits: 2 })}`

const parseFlexibleDate = (value) => {
  if (!value || !String(value).trim()) return null
  const s = String(value).trim()
  const iso = /^(\d{4})-(\d{2})-(\d{2})$/.exec(s)
  if (iso) return new Date(Date.UTC(Number(iso[1]), Number(iso[2]) - 1, Number(iso[3])))
  const dmy = /^(\d{2})\/(\d{2})\/(\d{4})$/.exec(s)
  if (dmy) return new Date(Date.UTC(Number(dmy[3]), Number(dmy[2]) - 1, Number(dmy[1])))
  return null
}

const daysUntil = (dateStr) => {
  const d = parseFlexibleDate(dateStr)
  if (!d) return null
  const now = new Date()
  const todayUtc = new Date(Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), now.getUTCDate()))
  return Math.round((d.getTime() - todayUtc.getTime()) / 86_400_000)
}

const TABS = [
  { id: 'overview', label: 'نظرة عامة', icon: '📊' },
  { id: 'transactions', label: 'المعاملات والفواتير', icon: '🧾' },
  { id: 'inventory', label: 'المخزون والتوالف', icon: '📦' },
  { id: 'parties', label: 'الزبائن والموردين', icon: '👥' },
  { id: 'checks', label: 'الشيكات المؤجلة', icon: '🏦' },
  { id: 'shifts', label: 'الورديات (Z-Reports)', icon: '⏱️' },
  { id: 'subscription', label: 'الاشتراك والأكواد', icon: '💎' },
]

function MerchantLogin({ onSuccess }) {
  const [phone, setPhone] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)

  const handleSubmit = async (e) => {
    e.preventDefault()
    setError('')
    setLoading(true)
    try {
      const { data, error: fnErr } = await supabase.functions.invoke('auth-login', {
        body: { phone: phone.trim(), password },
      })
      if (fnErr || !data?.access_token) {
        setError(data?.error || 'رقم الهاتف أو كلمة المرور غير صحيحة')
        return
      }
      const { data: sessionData, error: setErr } = await supabase.auth.setSession({
        access_token: data.access_token,
        refresh_token: data.refresh_token,
      })
      if (setErr || !sessionData?.session) {
        setError('تعذر بدء الجلسة، يرجى المحاولة مجدداً')
        return
      }
      onSuccess(sessionData.session)
    } catch {
      setError('حدث خطأ أثناء الاتصال بالخادم')
    } finally {
      setLoading(false)
    }
  }

  return (
    <div style={{
      minHeight: '100vh',
      display: 'flex',
      alignItems: 'center',
      justifyContent: 'center',
      background: 'linear-gradient(135deg, var(--primary) 0%, var(--primary-light) 100%)',
      padding: 16,
    }}>
      <form onSubmit={handleSubmit} className="card" style={{ width: '100%', maxWidth: 400, textAlign: 'center' }}>
        <div style={{ fontSize: 48, marginBottom: 12 }}>🏪</div>
        <h1 style={{ fontSize: 24, marginBottom: 6 }}>بوابة التاجر — متجري</h1>
        <p style={{ color: 'var(--text-secondary)', marginBottom: 22, fontSize: 14 }}>
          تابع مبيعات متجرك والمخزون والشيكات من المتصفح
        </p>

        <input
          type="tel"
          placeholder="رقم الهاتف (مثال: 0591234567)"
          value={phone}
          onChange={e => { setPhone(e.target.value); setError('') }}
          required
          style={{ marginBottom: 12, textAlign: 'center', fontSize: 16 }}
          autoFocus
        />
        <input
          type="password"
          placeholder="كلمة المرور"
          value={password}
          onChange={e => { setPassword(e.target.value); setError('') }}
          required
          style={{ marginBottom: 16, textAlign: 'center', fontSize: 16 }}
        />

        {error && (
          <p style={{ color: 'var(--danger)', fontSize: 13, marginBottom: 12 }}>{error}</p>
        )}

        <button type="submit" className="btn-accent" style={{ width: '100%', padding: 12, fontSize: 16 }} disabled={loading}>
          {loading ? 'جاري الدخول...' : 'تسجيل الدخول'}
        </button>

        <div style={{ marginTop: 18, paddingTop: 14, borderTop: '1px solid var(--border)' }}>
          <a href="/" style={{ color: 'var(--text-secondary)', fontSize: 13 }}>
            لوحة تحكم مدير المنصة ←
          </a>
        </div>
      </form>
    </div>
  )
}

export default function MerchantPortalApp() {
  const [session, setSession] = useState(null)
  const [checking, setChecking] = useState(true)
  const [activeTab, setActiveTab] = useState('overview')
  const [loading, setLoading] = useState(false)
  const [selectedTx, setSelectedTx] = useState(null)
  const [txSearch, setTxSearch] = useState('')
  const [txTypeFilter, setTxTypeFilter] = useState('all')
  const [promoCode, setPromoCode] = useState('')
  const [promoMsg, setPromoMsg] = useState(null)
  const [promoLoading, setPromoLoading] = useState(false)

  const [data, setData] = useState({
    transactions: [],
    products: [],
    parties: [],
    expenses: [],
    checks: [],
    adjustments: [],
    shifts: [],
    subscription: null,
    limits: null,
  })

  useEffect(() => {
    supabase.auth.getSession().then(({ data: { session: s } }) => {
      const ownerPhone = s?.user?.app_metadata?.owner_phone
      setSession(ownerPhone ? s : null)
      setChecking(false)
    })
  }, [])

  const ownerPhone = session?.user?.app_metadata?.owner_phone || ''
  const userName = session?.user?.user_metadata?.name || ownerPhone

  const fetchAll = useCallback(async () => {
    if (!session) return
    setLoading(true)
    try {
      const [txRes, prodRes, partyRes, expRes, chkRes, adjRes, shiftRes, subRes, limitRes] = await Promise.all([
        supabase.from('transactions').select('*').is('deleted_at', null).order('updated_at', { ascending: false }).limit(500),
        supabase.from('products').select('*').is('deleted_at', null).order('name'),
        supabase.from('parties').select('*').is('deleted_at', null).order('name'),
        supabase.from('expenses').select('*').is('deleted_at', null).order('updated_at', { ascending: false }).limit(200),
        supabase.from('checks').select('*').is('deleted_at', null).order('due_date'),
        supabase.from('stock_adjustments').select('*').is('deleted_at', null).order('updated_at', { ascending: false }).limit(200),
        supabase.from('shifts').select('*').is('deleted_at', null).order('opened_at', { ascending: false }).limit(50),
        supabase.from('subscriptions').select('*').eq('user_phone', ownerPhone).order('created_at', { ascending: false }).limit(1),
        supabase.from('platform_settings').select('value').eq('key', 'limits').limit(1),
      ])

      let parsedLimits = null
      try {
        if (limitRes.data?.[0]?.value) parsedLimits = JSON.parse(limitRes.data[0].value)
      } catch { /* ignore */ }

      setData({
        transactions: txRes.data || [],
        products: prodRes.data || [],
        parties: partyRes.data || [],
        expenses: expRes.data || [],
        checks: chkRes.data || [],
        adjustments: adjRes.data || [],
        shifts: shiftRes.data || [],
        subscription: subRes.data?.[0] || null,
        limits: parsedLimits,
      })
    } finally {
      setLoading(false)
    }
  }, [session, ownerPhone])

  useEffect(() => {
    if (session) fetchAll()
  }, [session, fetchAll])

  const handleLogout = async () => {
    await supabase.auth.signOut()
    setSession(null)
  }

  const handleRedeem = async (e) => {
    e.preventDefault()
    if (!promoCode.trim()) return
    setPromoLoading(true)
    setPromoMsg(null)
    try {
      const { data: res, error } = await supabase.functions.invoke('redeem-promo-code', {
        body: { code: promoCode.trim().toUpperCase() },
      })
      if (error || !res?.valid) {
        setPromoMsg({ ok: false, text: res?.error || 'تعذر تفعيل الكود، تحقق من صلاحيته' })
      } else {
        setPromoMsg({ ok: true, text: res.message || 'تم التحقق من الكود بنجاح' })
        if (res.mode === 'upgrade') {
          setPromoCode('')
          fetchAll()
        }
      }
    } catch {
      setPromoMsg({ ok: false, text: 'حدث خطأ أثناء الاتصال بالخادم' })
    } finally {
      setPromoLoading(false)
    }
  }

  const summary = useMemo(() => {
    const sales = data.transactions.filter(t => t.type === 'بيع').reduce((s, t) => s + toNum(t.total), 0)
    const purchases = data.transactions.filter(t => t.type === 'شراء').reduce((s, t) => s + toNum(t.total), 0)
    const expensesTotal = data.expenses.reduce((s, e) => s + toNum(e.amount), 0)
    const damagedLoss = data.adjustments
      .filter(a => toNum(a.quantity_delta) < 0)
      .reduce((s, a) => s + toNum(a.total_loss_value), 0)
    const customerDebt = data.transactions.filter(t => t.type === 'بيع').reduce((s, t) => s + toNum(t.due), 0)
    const supplierDebt = data.transactions.filter(t => t.type === 'شراء').reduce((s, t) => s + toNum(t.due), 0)
    const lowStockCount = data.products.filter(p => p.is_low || toNum(p.stock) <= 0).length
    const pendingChecks = data.checks.filter(c => c.status === 'PENDING')
    const dueSoonChecks = pendingChecks.filter(c => {
      const d = daysUntil(c.due_date)
      return d !== null && d <= 7
    }).length
    return {
      sales,
      purchases,
      expensesTotal,
      damagedLoss,
      customerDebt,
      supplierDebt,
      lowStockCount,
      pendingChecksCount: pendingChecks.length,
      dueSoonChecks,
    }
  }, [data])

  const filteredTx = useMemo(() => {
    const q = txSearch.trim().toLowerCase()
    return data.transactions.filter(t => {
      if (txTypeFilter !== 'all' && t.type !== txTypeFilter) return false
      if (!q) return true
      return String(t.party || '').toLowerCase().includes(q) || String(t.id || '').toLowerCase().includes(q)
    })
  }, [data.transactions, txSearch, txTypeFilter])

  if (checking) {
    return (
      <div style={{ minHeight: '100vh', display: 'flex', alignItems: 'center', justifyContent: 'center', color: 'var(--text-secondary)' }}>
        جاري التحقق من الجلسة...
      </div>
    )
  }

  if (!session) {
    return <MerchantLogin onSuccess={setSession} />
  }

  const sub = data.subscription
  const subDaysLeft = sub?.end_date ? daysUntil(sub.end_date) : null
  const isTrial = sub?.plan !== 'free' && sub?.payment_method === 'trial'
  const effectivePlan = !sub || sub.plan === 'free' || sub.status !== 'active' || (subDaysLeft !== null && subDaysLeft < 0)
    ? 'free'
    : sub.plan
  const planLimits = data.limits?.[effectivePlan] || (effectivePlan === 'free' ? { products: 50, transactions: 60, users: 1 } : { products: -1, transactions: -1, users: -1 })

  return (
    <div style={{ minHeight: '100vh', background: 'var(--bg)', display: 'flex', flexDirection: 'column' }}>
      {/* Top Bar */}
      <header style={{
        background: 'linear-gradient(to left, var(--primary), var(--primary-light))',
        color: 'white',
        padding: '14px 24px',
        display: 'flex',
        alignItems: 'center',
        justifyContent: 'space-between',
        flexWrap: 'wrap',
        gap: 12,
      }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: 12 }}>
          <div style={{
            width: 38, height: 38, borderRadius: 10,
            background: 'linear-gradient(45deg, var(--accent), var(--accent-light))',
            display: 'flex', alignItems: 'center', justifyContent: 'center', fontSize: 20,
          }}>🏪</div>
          <div>
            <div style={{ fontWeight: 700, fontSize: 18 }}>بوابة التاجر — متجري</div>
            <div style={{ fontSize: 12, opacity: 0.85 }}>{userName} ({ownerPhone})</div>
          </div>
        </div>
        <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
          <span className={`badge badge-${effectivePlan}`}>
            {isTrial && effectivePlan !== 'free' ? '🎁 تجريبية احترافية' : effectivePlan === 'business' ? '🏢 أعمال' : effectivePlan === 'pro' ? '💎 احترافية' : '🆓 مجانية'}
            {subDaysLeft !== null && subDaysLeft >= 0 ? ` · ${subDaysLeft} يوم` : ''}
          </span>
          <button className="btn-outline" style={{ color: 'white', borderColor: 'rgba(255,255,255,0.4)', padding: '6px 12px' }} onClick={fetchAll}>
            🔄 تحديث
          </button>
          <button className="btn-danger" style={{ padding: '6px 14px' }} onClick={handleLogout}>
            خروج
          </button>
        </div>
      </header>

      {/* Navigation Tabs */}
      <nav style={{
        background: 'white',
        borderBottom: '1px solid var(--border)',
        padding: '0 16px',
        display: 'flex',
        gap: 6,
        overflowX: 'auto',
      }}>
        {TABS.map(tab => (
          <button
            key={tab.id}
            onClick={() => setActiveTab(tab.id)}
            style={{
              background: 'transparent',
              borderRadius: 0,
              padding: '14px 16px',
              whiteSpace: 'nowrap',
              color: activeTab === tab.id ? 'var(--primary)' : 'var(--text-secondary)',
              fontWeight: activeTab === tab.id ? 700 : 500,
              borderBottom: activeTab === tab.id ? '3px solid var(--accent)' : '3px solid transparent',
            }}
          >
            {tab.icon} {tab.label}
          </button>
        ))}
      </nav>

      {/* Main Content */}
      <main style={{ flex: 1, maxWidth: 1200, width: '100%', margin: '0 auto', padding: 20 }}>
        {loading && (
          <div style={{ textAlign: 'center', padding: 12, color: 'var(--text-secondary)' }}>جاري تحميل بيانات المتجر...</div>
        )}

        {activeTab === 'overview' && (
          <div>
            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(210px, 1fr))', gap: 14, marginBottom: 20 }}>
              <KpiCard label="إجمالي المبيعات" value={fmtMoney(summary.sales)} icon="💰" color="var(--success)" />
              <KpiCard label="إجمالي المشتريات" value={fmtMoney(summary.purchases)} icon="🛒" color="var(--primary)" />
              <KpiCard label="المصروفات" value={fmtMoney(summary.expensesTotal)} icon="💸" color="var(--accent)" />
              <KpiCard label="التوالف وفروقات الجرد" value={fmtMoney(summary.damagedLoss)} icon="📉" color="var(--danger)" />
              <KpiCard label="ديون الزبائن" value={fmtMoney(summary.customerDebt)} icon="📥" color="#c62828" />
              <KpiCard label="مستحقات الموردين" value={fmtMoney(summary.supplierDebt)} icon="📤" color="#e65100" />
              <KpiCard label="أصناف منخفضة/منتهية" value={String(summary.lowStockCount)} icon="⚠️" color="#f57c00" />
              <KpiCard label="شيكات معلّقة (قريبة)" value={`${summary.pendingChecksCount} (${summary.dueSoonChecks})`} icon="🏦" color="#1565c0" />
            </div>

            <div className="card">
              <h2 style={{ fontSize: 18, marginBottom: 14 }}>آخر المعاملات</h2>
              <div style={{ overflowX: 'auto' }}>
                <table>
                  <thead>
                    <tr>
                      <th>التاريخ</th>
                      <th>النوع</th>
                      <th>الطرف</th>
                      <th>الإجمالي</th>
                      <th>المدفوع</th>
                      <th>المتبقي</th>
                      <th>الحالة</th>
                    </tr>
                  </thead>
                  <tbody>
                    {data.transactions.slice(0, 10).map(tx => (
                      <tr key={tx.id} style={{ cursor: 'pointer' }} onClick={() => setSelectedTx(tx)}>
                        <td>{tx.date}</td>
                        <td>{tx.type}</td>
                        <td>{tx.party}</td>
                        <td>
                          {fmtMoney(tx.total)}
                          {tx.currency_code && tx.original_total ? (
                            <div style={{ fontSize: 11, color: 'var(--primary)' }}>{tx.original_total} {tx.currency_code}</div>
                          ) : null}
                        </td>
                        <td>{fmtMoney(tx.paid)}</td>
                        <td style={{ color: toNum(tx.due) > 0 ? 'var(--danger)' : 'inherit' }}>{fmtMoney(tx.due)}</td>
                        <td><span className={`badge ${tx.status === 'FULL' ? 'badge-active' : 'badge-cancelled'}`}>{tx.status_label || tx.status}</span></td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          </div>
        )}

        {activeTab === 'transactions' && (
          <div className="card">
            <div style={{ display: 'flex', gap: 10, marginBottom: 16, flexWrap: 'wrap' }}>
              <input
                placeholder="بحث باسم الزبون أو المورد أو رقم الفاتورة..."
                value={txSearch}
                onChange={e => setTxSearch(e.target.value)}
                style={{ flex: 1, minWidth: 220 }}
              />
              <select value={txTypeFilter} onChange={e => setTxTypeFilter(e.target.value)} style={{ width: 160 }}>
                <option value="all">الكل</option>
                <option value="بيع">بيع</option>
                <option value="شراء">شراء</option>
                <option value="مرتجع">مرتجع</option>
              </select>
            </div>
            <div style={{ overflowX: 'auto' }}>
              <table>
                <thead>
                  <tr>
                    <th>رقم</th>
                    <th>التاريخ</th>
                    <th>النوع</th>
                    <th>الطرف</th>
                    <th>الموظف</th>
                    <th>الإجمالي</th>
                    <th>المتبقي</th>
                    <th>الدفع</th>
                    <th>عرض</th>
                  </tr>
                </thead>
                <tbody>
                  {filteredTx.map(tx => (
                    <tr key={tx.id}>
                      <td>#{String(tx.id).slice(-6)}</td>
                      <td>{tx.date}</td>
                      <td>{tx.type}</td>
                      <td>{tx.party}</td>
                      <td>{tx.created_by_name || '—'}</td>
                      <td>
                        <strong>{fmtMoney(tx.total)}</strong>
                        {tx.currency_code && tx.original_total ? (
                          <div style={{ fontSize: 11, color: 'var(--primary)' }}>{tx.original_total} {tx.currency_code}</div>
                        ) : null}
                      </td>
                      <td style={{ color: toNum(tx.due) > 0 ? 'var(--danger)' : 'inherit' }}>{fmtMoney(tx.due)}</td>
                      <td>{tx.payment_method || 'آجل'}</td>
                      <td>
                        <button className="btn-outline" style={{ padding: '4px 10px', fontSize: 12 }} onClick={() => setSelectedTx(tx)}>
                          فاتورة
                        </button>
                      </td>
                    </tr>
                  ))}
                  {filteredTx.length === 0 && (
                    <tr><td colSpan={9} style={{ textAlign: 'center', color: 'var(--text-secondary)' }}>لا توجد معاملات مطابقة</td></tr>
                  )}
                </tbody>
              </table>
            </div>
          </div>
        )}

        {activeTab === 'inventory' && (
          <div style={{ display: 'grid', gap: 16 }}>
            <div className="card">
              <h2 style={{ fontSize: 18, marginBottom: 14 }}>المنتجات والمخزون ({data.products.length})</h2>
              <div style={{ overflowX: 'auto' }}>
                <table>
                  <thead>
                    <tr>
                      <th>المنتج</th>
                      <th>الباركود</th>
                      <th>التصنيف</th>
                      <th>المخزون</th>
                      <th>التكلفة</th>
                      <th>البيع</th>
                      <th>الحالة</th>
                    </tr>
                  </thead>
                  <tbody>
                    {data.products.map(p => (
                      <tr key={p.id}>
                        <td><strong>{p.name}</strong></td>
                        <td style={{ fontFamily: 'monospace' }}>{p.sku || '—'}</td>
                        <td>{p.category || '—'}</td>
                        <td>{p.stock} {p.stock_unit || ''}</td>
                        <td>{fmtMoney(p.cost_price)}</td>
                        <td>{fmtMoney(p.price)}</td>
                        <td>
                          {toNum(p.stock) <= 0
                            ? <span className="badge badge-expired">منتهي</span>
                            : p.is_low
                              ? <span className="badge badge-cancelled">منخفض</span>
                              : <span className="badge badge-active">متوفر</span>}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>

            <div className="card">
              <h2 style={{ fontSize: 18, marginBottom: 14 }}>سجل الجرد والتوالف ({data.adjustments.length})</h2>
              <div style={{ overflowX: 'auto' }}>
                <table>
                  <thead>
                    <tr>
                      <th>التاريخ</th>
                      <th>المنتج</th>
                      <th>السبب</th>
                      <th>التغير</th>
                      <th>قيمة الخسارة</th>
                      <th>الموظف</th>
                    </tr>
                  </thead>
                  <tbody>
                    {data.adjustments.map(a => (
                      <tr key={a.id}>
                        <td>{a.date}</td>
                        <td>{a.product_name}</td>
                        <td>{a.reason}</td>
                        <td style={{ color: toNum(a.quantity_delta) < 0 ? 'var(--danger)' : 'var(--success)', fontWeight: 600 }}>
                          {toNum(a.quantity_delta) > 0 ? `+${a.quantity_delta}` : a.quantity_delta}
                        </td>
                        <td>{toNum(a.quantity_delta) < 0 ? fmtMoney(a.total_loss_value) : '—'}</td>
                        <td>{a.created_by_name || '—'}</td>
                      </tr>
                    ))}
                    {data.adjustments.length === 0 && (
                      <tr><td colSpan={6} style={{ textAlign: 'center', color: 'var(--text-secondary)' }}>لا توجد تسويات مخزون مسجلة</td></tr>
                    )}
                  </tbody>
                </table>
              </div>
            </div>
          </div>
        )}

        {activeTab === 'parties' && (
          <div className="card">
            <h2 style={{ fontSize: 18, marginBottom: 14 }}>الزبائن والموردين ({data.parties.length})</h2>
            <div style={{ overflowX: 'auto' }}>
              <table>
                <thead>
                  <tr>
                    <th>الاسم</th>
                    <th>النوع</th>
                    <th>الهاتف</th>
                    <th>العنوان</th>
                    <th>الرصيد المستحق</th>
                  </tr>
                </thead>
                <tbody>
                  {data.parties.map(p => {
                    const isCust = p.type === 'CUSTOMER'
                    const bal = data.transactions
                      .filter(t => t.party === p.name)
                      .reduce((s, t) => {
                        if (t.type === 'مرتجع') return s - toNum(t.due)
                        if (isCust && t.type === 'بيع') return s + toNum(t.due)
                        if (!isCust && t.type === 'شراء') return s + toNum(t.due)
                        return s
                      }, 0)
                    return (
                      <tr key={p.id}>
                        <td><strong>{p.name}</strong></td>
                        <td>{isCust ? 'زبون' : 'مورد'}</td>
                        <td>{p.phone || '—'}</td>
                        <td>{p.address || '—'}</td>
                        <td style={{ color: bal > 0 ? 'var(--danger)' : 'inherit', fontWeight: bal > 0 ? 700 : 400 }}>{fmtMoney(bal)}</td>
                      </tr>
                    )
                  })}
                </tbody>
              </table>
            </div>
          </div>
        )}

        {activeTab === 'checks' && (
          <div className="card">
            <h2 style={{ fontSize: 18, marginBottom: 14 }}>محفظة الشيكات المؤجلة ({data.checks.length})</h2>
            <div style={{ overflowX: 'auto' }}>
              <table>
                <thead>
                  <tr>
                    <th>الاتجاه</th>
                    <th>الرقم</th>
                    <th>البنك</th>
                    <th>الطرف</th>
                    <th>المبلغ</th>
                    <th>الاستحقاق</th>
                    <th>الحالة</th>
                  </tr>
                </thead>
                <tbody>
                  {data.checks.map(c => (
                    <tr key={c.id}>
                      <td>{c.direction === 'OUTGOING' ? 'صادر 📤' : 'وارد 📥'}</td>
                      <td style={{ fontFamily: 'monospace' }}>{c.check_number || '—'}</td>
                      <td>{c.bank_name || '—'}</td>
                      <td>{c.party_name}</td>
                      <td><strong>{fmtMoney(c.amount)}</strong></td>
                      <td>{c.due_date}</td>
                      <td>
                        <span className={`badge ${c.status === 'CLEARED' ? 'badge-active' : c.status === 'BOUNCED' ? 'badge-expired' : 'badge-cancelled'}`}>
                          {c.status === 'CLEARED' ? 'محصّل' : c.status === 'BOUNCED' ? 'مرتجع' : c.status === 'CANCELLED' ? 'ملغي' : 'معلّق'}
                        </span>
                      </td>
                    </tr>
                  ))}
                  {data.checks.length === 0 && (
                    <tr><td colSpan={7} style={{ textAlign: 'center', color: 'var(--text-secondary)' }}>لا توجد شيكات مسجلة</td></tr>
                  )}
                </tbody>
              </table>
            </div>
          </div>
        )}

        {activeTab === 'shifts' && (
          <div className="card">
            <h2 style={{ fontSize: 18, marginBottom: 14 }}>الورديات وتقارير Z-Report ({data.shifts.length})</h2>
            <div style={{ overflowX: 'auto' }}>
              <table>
                <thead>
                  <tr>
                    <th>الكاشير</th>
                    <th>الحالة</th>
                    <th>الافتتاحي</th>
                    <th>المبيعات</th>
                    <th>المتوقع</th>
                    <th>الفعلي</th>
                    <th>الفرق</th>
                  </tr>
                </thead>
                <tbody>
                  {data.shifts.map(s => (
                    <tr key={s.id}>
                      <td><strong>{s.cashier_name}</strong></td>
                      <td><span className={`badge ${s.status === 'OPEN' ? 'badge-active' : 'badge-free'}`}>{s.status === 'OPEN' ? 'مفتوحة' : 'مغلقة'}</span></td>
                      <td>{fmtMoney(s.opening_cash)}</td>
                      <td>{fmtMoney(s.total_sales)}</td>
                      <td>{fmtMoney(s.expected_cash)}</td>
                      <td>{s.closing_cash != null ? fmtMoney(s.closing_cash) : '—'}</td>
                      <td style={{ color: toNum(s.cash_difference) < 0 ? 'var(--danger)' : 'var(--success)' }}>
                        {s.cash_difference != null ? fmtMoney(s.cash_difference) : '—'}
                      </td>
                    </tr>
                  ))}
                  {data.shifts.length === 0 && (
                    <tr><td colSpan={7} style={{ textAlign: 'center', color: 'var(--text-secondary)' }}>لا توجد ورديات مسجلة</td></tr>
                  )}
                </tbody>
              </table>
            </div>
          </div>
        )}

        {activeTab === 'subscription' && (
          <div style={{ display: 'grid', gap: 16 }}>
            <div className="card">
              <h2 style={{ fontSize: 18, marginBottom: 12 }}>💎 حالة الاشتراك</h2>
              <p style={{ marginBottom: 8 }}>
                الباقة الحالية:{' '}
                <strong>
                  {isTrial && effectivePlan !== 'free' ? '🎁 تجريبية احترافية (Pro Trial)' : effectivePlan === 'business' ? '🏢 أعمال (Business)' : effectivePlan === 'pro' ? '💎 احترافية (Pro)' : '🆓 مجانية (Free)'}
                </strong>
              </p>
              {sub?.end_date && (
                <p style={{ color: subDaysLeft !== null && subDaysLeft <= 3 ? 'var(--danger)' : 'var(--text-secondary)', marginBottom: 12 }}>
                  تاريخ الانتهاء: <strong>{sub.end_date}</strong>
                  {subDaysLeft !== null ? (subDaysLeft < 0 ? ' (منتهي)' : ` (متبقي ${subDaysLeft} يوم)`) : ''}
                </p>
              )}
              <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(180px, 1fr))', gap: 12, marginTop: 12 }}>
                <UsageBox label="المنتجات" used={data.products.length} limit={planLimits.products} />
                <UsageBox label="المعاملات (الإجمالي)" used={data.transactions.length} limit={planLimits.transactions} />
                <UsageBox label="حد الموظفين" used={1} limit={planLimits.users} hideUsed />
              </div>
            </div>

            <div className="card">
              <h2 style={{ fontSize: 18, marginBottom: 10 }}>🎟️ تفعيل كود ترقية أو خصم</h2>
              <form onSubmit={handleRedeem} style={{ display: 'flex', gap: 10, maxWidth: 460 }}>
                <input
                  placeholder="أدخل الكود (مثال: PRO30)"
                  value={promoCode}
                  onChange={e => { setPromoCode(e.target.value.toUpperCase()); setPromoMsg(null) }}
                  style={{ fontFamily: 'monospace', textTransform: 'uppercase' }}
                />
                <button type="submit" className="btn-accent" disabled={promoLoading || !promoCode.trim()} style={{ whiteSpace: 'nowrap' }}>
                  {promoLoading ? '...' : 'تفعيل'}
                </button>
              </form>
              {promoMsg && (
                <p style={{ marginTop: 10, color: promoMsg.ok ? 'var(--success)' : 'var(--danger)', fontWeight: 500 }}>
                  {promoMsg.ok ? '✅ ' : '❌ '}{promoMsg.text}
                </p>
              )}
            </div>
          </div>
        )}
      </main>

      {/* Printable Invoice Modal */}
      {selectedTx && (
        <div
          style={{
            position: 'fixed', inset: 0, background: 'rgba(0,0,0,0.45)',
            display: 'flex', alignItems: 'center', justifyContent: 'center', padding: 16, zIndex: 200,
          }}
          onClick={() => setSelectedTx(null)}
        >
          <div className="card" style={{ width: '100%', maxWidth: 480, maxHeight: '85vh', overflowY: 'auto' }} onClick={e => e.stopPropagation()}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 12 }}>
              <h3>🧾 فاتورة #{selectedTx.id}</h3>
              <button className="btn-outline" style={{ padding: '4px 10px' }} onClick={() => setSelectedTx(null)}>إغلاق</button>
            </div>
            <p><strong>النوع:</strong> {selectedTx.type}</p>
            <p><strong>الطرف:</strong> {selectedTx.party}</p>
            <p><strong>التاريخ:</strong> {selectedTx.date}</p>
            {selectedTx.created_by_name && <p><strong>الموظف:</strong> {selectedTx.created_by_name}</p>}
            <p><strong>طريقة الدفع:</strong> {selectedTx.payment_method || 'آجل'}</p>
            <hr style={{ margin: '12px 0', borderColor: 'var(--border)' }} />
            <p><strong>الإجمالي:</strong> {fmtMoney(selectedTx.total)}</p>
            {selectedTx.currency_code && selectedTx.original_total ? (
              <p style={{ color: 'var(--primary)' }}><strong>بالعملة الأصلية:</strong> {selectedTx.original_total} {selectedTx.currency_code}</p>
            ) : null}
            <p><strong>المدفوع:</strong> {fmtMoney(selectedTx.paid)}</p>
            <p style={{ color: toNum(selectedTx.due) > 0 ? 'var(--danger)' : 'var(--success)' }}>
              <strong>المتبقي:</strong> {fmtMoney(selectedTx.due)}
            </p>
            <div style={{ marginTop: 16, display: 'flex', justifyContent: 'flex-end', gap: 8 }}>
              <button className="btn-primary" onClick={() => window.print()}>🖨️ طباعة</button>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}

function KpiCard({ label, value, icon, color }) {
  return (
    <div className="card" style={{ padding: 16, borderRight: `4px solid ${color}` }}>
      <div style={{ fontSize: 13, color: 'var(--text-secondary)', marginBottom: 6 }}>{icon} {label}</div>
      <div style={{ fontSize: 20, fontWeight: 700, color }}>{value}</div>
    </div>
  )
}

function UsageBox({ label, used, limit, hideUsed = false }) {
  const unlimited = limit == null || limit < 0
  const pct = unlimited ? 0 : Math.min(100, Math.round((used / Math.max(1, limit)) * 100))
  return (
    <div style={{ padding: 12, border: '1px solid var(--border)', borderRadius: 10 }}>
      <div style={{ fontSize: 13, color: 'var(--text-secondary)', marginBottom: 4 }}>{label}</div>
      <div style={{ fontWeight: 700, fontSize: 16 }}>
        {unlimited ? 'غير محدود ∞' : hideUsed ? `حتى ${limit}` : `${used} / ${limit}`}
      </div>
      {!unlimited && !hideUsed && (
        <div style={{ marginTop: 8, height: 6, background: '#eee', borderRadius: 99, overflow: 'hidden' }}>
          <div style={{ width: `${pct}%`, height: '100%', background: pct >= 90 ? 'var(--danger)' : 'var(--primary)' }} />
        </div>
      )}
    </div>
  )
}
