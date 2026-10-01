# Admin Dashboard Expansion — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** توسيع لوحة التحكم بإضافة 6 صفحات: التحليلات، تفاصيل المشترك + bulk actions، الإشعارات، سجل النشاط، الدعم الفني، وإعدادات المنصة.

**Architecture:** React 18 + React Router v6 + Supabase JS. كل صفحة جديدة ملف JSX مستقل. Hooks مشتركة في `useSubscriptions.js`. دالة `logAction()` مشتركة تُسجّل كل عملية في `audit_log`.

**Tech Stack:** React 18, Vite, React Router DOM v6, Supabase JS v2, Recharts

---

## File Structure

```
admin-dashboard/src/
├── pages/
│   ├── AnalyticsPage.jsx          (جديد) التحليلات المتقدمة
│   ├── SubscriberDetailPage.jsx   (جديد) تفاصيل مشترك واحد
│   ├── NotificationsPage.jsx      (جديد) إرسال الإشعارات
│   ├── AuditLogPage.jsx           (جديد) سجل النشاط
│   ├── SupportPage.jsx            (جديد) الدعم الفني
│   ├── PlatformSettingsPage.jsx   (جديد) إعدادات المنصة
│   └── SubscribersPage.jsx        (تعديل) إضافة bulk actions + CSV + رابط تفاصيل
├── hooks/
│   └── useSubscriptions.js        (تعديل) إضافة hooks جديدة
├── utils/
│   └── audit.js                   (جديد) دالة logAction المشتركة
├── components/
│   └── Sidebar.jsx                (تعديل) إضافة 6 روابط جديدة
└── App.jsx                        (تعديل) إضافة 6 مسارات جديدة
```

---

## Task 1: جداول Supabase الجديدة

**Files:**
- لا توجد ملفات — تنفيذ SQL مباشرة في Supabase Dashboard

- [ ] **Step 1: إنشاء جدول audit_log**

في Supabase SQL Editor نفّذ:
```sql
create table if not exists audit_log (
  id uuid default gen_random_uuid() primary key,
  admin text not null default 'admin',
  action text not null,
  target_phone text,
  details jsonb,
  created_at timestamptz default now()
);
```

- [ ] **Step 2: إنشاء جدول notifications**

```sql
create table if not exists notifications (
  id uuid default gen_random_uuid() primary key,
  target_phone text,  -- null = broadcast
  title text not null,
  body text not null,
  sent_by text default 'admin',
  sent_at timestamptz default now(),
  read_at timestamptz
);
```

- [ ] **Step 3: إنشاء جداول الدعم الفني**

```sql
create table if not exists support_tickets (
  id uuid default gen_random_uuid() primary key,
  user_phone text not null,
  category text not null default 'عام',
  subject text not null,
  status text not null default 'مفتوح',
  created_at timestamptz default now(),
  updated_at timestamptz default now()
);

create table if not exists support_messages (
  id uuid default gen_random_uuid() primary key,
  ticket_id uuid references support_tickets(id) on delete cascade,
  sender text not null,  -- 'user' or 'admin'
  body text not null,
  created_at timestamptz default now()
);
```

- [ ] **Step 4: إنشاء جدول platform_settings**

```sql
create table if not exists platform_settings (
  key text primary key,
  value jsonb not null,
  updated_at timestamptz default now()
);

-- قيم افتراضية للأسعار
insert into platform_settings (key, value) values
('prices', '{
  "pro": {"month": 29, "year": 199, "lifetime": 499},
  "business": {"month": 79, "year": 599, "lifetime": 1299}
}'),
('limits', '{
  "free": {"products": 30, "transactions": 50, "users": 1},
  "pro": {"products": 500, "transactions": 1000, "users": 5},
  "business": {"products": -1, "transactions": -1, "users": -1}
}')
on conflict (key) do nothing;
```

- [ ] **Step 5: تأكيد الجداول**

في Supabase → Table Editor تحقق أن الجداول الأربعة موجودة: `audit_log`, `notifications`, `support_tickets`, `support_messages`, `platform_settings`.

---

## Task 2: دالة logAction المشتركة

**Files:**
- Create: `admin-dashboard/src/utils/audit.js`

- [ ] **Step 1: إنشاء ملف audit.js**

```js
// admin-dashboard/src/utils/audit.js
import { supabase } from '../supabaseClient'

/**
 * تسجيل عملية في audit_log
 * @param {string} action - نوع العملية: 'تفعيل'|'تمديد'|'حذف'|'تغيير باقة'|'تغيير حالة'|'إشعار'
 * @param {string|null} targetPhone - هاتف المشترك المتأثر
 * @param {object} details - تفاصيل إضافية
 */
export async function logAction(action, targetPhone = null, details = {}) {
  await supabase.from('audit_log').insert({
    admin: 'admin',
    action,
    target_phone: targetPhone,
    details,
    created_at: new Date().toISOString()
  })
}
```

- [ ] **Step 2: Commit**

```bash
cd admin-dashboard
git add src/utils/audit.js
git commit -m "feat: add shared logAction utility for audit log"
```

---

## Task 3: Hooks جديدة في useSubscriptions.js

**Files:**
- Modify: `admin-dashboard/src/hooks/useSubscriptions.js`

- [ ] **Step 1: إضافة useAuditLog hook**

أضف في نهاية الملف:
```js
export function useAuditLog() {
  const [logs, setLogs] = useState([])
  const [loading, setLoading] = useState(true)

  const fetchAll = useCallback(async () => {
    setLoading(true)
    const { data, error } = await supabase
      .from('audit_log')
      .select('*')
      .order('created_at', { ascending: false })
      .limit(500)
    if (!error && data) setLogs(data)
    setLoading(false)
  }, [])

  useEffect(() => { fetchAll() }, [fetchAll])
  return { logs, loading, refetch: fetchAll }
}
```

- [ ] **Step 2: إضافة useNotifications hook**

```js
export function useNotifications() {
  const [notifications, setNotifications] = useState([])
  const [loading, setLoading] = useState(true)

  const fetchAll = useCallback(async () => {
    setLoading(true)
    const { data, error } = await supabase
      .from('notifications')
      .select('*')
      .order('sent_at', { ascending: false })
    if (!error && data) setNotifications(data)
    setLoading(false)
  }, [])

  useEffect(() => { fetchAll() }, [fetchAll])
  return { notifications, loading, refetch: fetchAll }
}
```

- [ ] **Step 3: إضافة useSupportTickets hook**

```js
export function useSupportTickets() {
  const [tickets, setTickets] = useState([])
  const [loading, setLoading] = useState(true)

  const fetchAll = useCallback(async () => {
    setLoading(true)
    const { data, error } = await supabase
      .from('support_tickets')
      .select('*')
      .order('created_at', { ascending: false })
    if (!error && data) setTickets(data)
    setLoading(false)
  }, [])

  useEffect(() => { fetchAll() }, [fetchAll])
  return { tickets, loading, refetch: fetchAll }
}
```

- [ ] **Step 4: إضافة usePlatformSettings hook**

```js
export function usePlatformSettings() {
  const [settings, setSettings] = useState({})
  const [loading, setLoading] = useState(true)

  const fetchAll = useCallback(async () => {
    setLoading(true)
    const { data, error } = await supabase.from('platform_settings').select('*')
    if (!error && data) {
      const map = {}
      data.forEach(row => { map[row.key] = row.value })
      setSettings(map)
    }
    setLoading(false)
  }, [])

  const updateSetting = async (key, value) => {
    await supabase.from('platform_settings')
      .upsert({ key, value, updated_at: new Date().toISOString() })
    await fetchAll()
  }

  useEffect(() => { fetchAll() }, [fetchAll])
  return { settings, loading, updateSetting, refetch: fetchAll }
}
```

- [ ] **Step 5: Commit**

```bash
git add src/hooks/useSubscriptions.js
git commit -m "feat: add useAuditLog, useNotifications, useSupportTickets, usePlatformSettings hooks"
```

---

## Task 4: تحديث Sidebar و App.jsx

**Files:**
- Modify: `admin-dashboard/src/components/Sidebar.jsx`
- Modify: `admin-dashboard/src/App.jsx`

- [ ] **Step 1: تحديث Sidebar.jsx**

استبدل مصفوفة `links` بـ:
```jsx
const links = [
  { to: '/', label: 'الرئيسية', icon: '📊' },
  { to: '/subscribers', label: 'المشتركين', icon: '👥' },
  { to: '/activate', label: 'تفعيل يدوي', icon: '➕' },
  { to: '/promo-codes', label: 'أكواد الخصم', icon: '🎫' },
  { to: '/analytics', label: 'التحليلات', icon: '📈' },
  { to: '/notifications', label: 'الإشعارات', icon: '📢' },
  { to: '/audit-log', label: 'سجل النشاط', icon: '📋' },
  { to: '/support', label: 'الدعم الفني', icon: '💬' },
  { to: '/platform-settings', label: 'الإعدادات', icon: '⚙️' },
]
```

- [ ] **Step 2: تحديث App.jsx**

```jsx
import AnalyticsPage from './pages/AnalyticsPage'
import SubscriberDetailPage from './pages/SubscriberDetailPage'
import NotificationsPage from './pages/NotificationsPage'
import AuditLogPage from './pages/AuditLogPage'
import SupportPage from './pages/SupportPage'
import PlatformSettingsPage from './pages/PlatformSettingsPage'
// ... داخل <Routes>:
<Route path="/analytics" element={<AnalyticsPage />} />
<Route path="/subscribers/:phone" element={<SubscriberDetailPage />} />
<Route path="/notifications" element={<NotificationsPage />} />
<Route path="/audit-log" element={<AuditLogPage />} />
<Route path="/support" element={<SupportPage />} />
<Route path="/platform-settings" element={<PlatformSettingsPage />} />
```

- [ ] **Step 3: Commit**

```bash
git add src/components/Sidebar.jsx src/App.jsx
git commit -m "feat: add new routes and sidebar links for expanded dashboard"
```

---

## Task 5: تحسينات SubscribersPage (Bulk Actions + CSV + رابط تفاصيل)

**Files:**
- Modify: `admin-dashboard/src/pages/SubscribersPage.jsx`

- [ ] **Step 1: إضافة state للـ bulk selection**

في أعلى الـ component أضف:
```jsx
const [selected, setSelected] = useState(new Set())

const toggleSelect = (id) => setSelected(prev => {
  const next = new Set(prev)
  next.has(id) ? next.delete(id) : next.add(id)
  return next
})

const toggleAll = () => {
  if (selected.size === filtered.length) setSelected(new Set())
  else setSelected(new Set(filtered.map(s => s.id)))
}
```

- [ ] **Step 2: إضافة Bulk Actions bar**

أضف فوق الجدول مباشرة:
```jsx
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
```

- [ ] **Step 3: إضافة دوال Bulk**

```jsx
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
  refetch()
}

const handleBulkStatus = async (newStatus) => {
  for (const id of selected) {
    const sub = subscriptions.find(s => s.id === id)
    await supabase.from('subscriptions').update({ status: newStatus, updated_at: new Date().toISOString() }).eq('id', id)
    await logAction('تغيير حالة', sub?.user_phone, { status: newStatus })
  }
  setSelected(new Set())
  refetch()
}

const handleBulkDelete = async () => {
  if (!confirm(`حذف ${selected.size} مشترك؟`)) return
  for (const id of selected) {
    const sub = subscriptions.find(s => s.id === id)
    await supabase.from('subscriptions').delete().eq('id', id)
    await logAction('حذف', sub?.user_phone, {})
  }
  setSelected(new Set())
  refetch()
}
```

- [ ] **Step 4: إضافة تصدير CSV**

```jsx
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
```

أضف زر CSV في شريط الفلاتر:
```jsx
<button className="btn-outline" onClick={exportCSV} style={{ marginRight: 'auto' }}>📥 تصدير CSV</button>
```

- [ ] **Step 5: إضافة checkbox column ورابط تفاصيل للجدول**

في مصفوفة `columns` أضف في البداية:
```jsx
{
  key: 'id', label: (
    <input type="checkbox"
      checked={selected.size === filtered.length && filtered.length > 0}
      onChange={toggleAll} />
  ),
  render: (v, row) => <input type="checkbox" checked={selected.has(row.id)} onChange={() => toggleSelect(row.id)} />
},
```

في خانة `actions` أضف:
```jsx
<a href={`/subscribers/${row.user_phone}`} className="btn-outline" style={{ padding: '4px 10px', fontSize: 12, textDecoration: 'none' }}>👁️</a>
```

- [ ] **Step 6: إضافة import لـ logAction**

```jsx
import { logAction } from '../utils/audit'
```

- [ ] **Step 7: تحديث handleStatusChange و handlePlanChange و handleDelete لتسجيل في audit_log**

```jsx
const handleStatusChange = async (id, newStatus) => {
  const sub = subscriptions.find(s => s.id === id)
  await supabase.from('subscriptions').update({ status: newStatus, updated_at: new Date().toISOString() }).eq('id', id)
  await logAction('تغيير حالة', sub?.user_phone, { old: sub?.status, new: newStatus })
  refetch()
}

const handlePlanChange = async (id, newPlan) => {
  const sub = subscriptions.find(s => s.id === id)
  await supabase.from('subscriptions').update({ plan: newPlan, updated_at: new Date().toISOString() }).eq('id', id)
  await logAction('تغيير باقة', sub?.user_phone, { old: sub?.plan, new: newPlan })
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
  refetch()
}

const handleDelete = async (id) => {
  if (!confirm('هل أنت متأكد من حذف هذا الاشتراك؟')) return
  const sub = subscriptions.find(s => s.id === id)
  await supabase.from('subscriptions').delete().eq('id', id)
  await logAction('حذف', sub?.user_phone, {})
  refetch()
}
```

- [ ] **Step 8: Commit**

```bash
git add src/pages/SubscribersPage.jsx src/utils/audit.js
git commit -m "feat: add bulk actions, CSV export, detail link, and audit logging to SubscribersPage"
```

---

## Task 6: SubscriberDetailPage

**Files:**
- Create: `admin-dashboard/src/pages/SubscriberDetailPage.jsx`

- [ ] **Step 1: إنشاء الملف**

```jsx
// admin-dashboard/src/pages/SubscriberDetailPage.jsx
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
    if (!current) return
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
            <select onChange={e => e.target.value && handlePlanChange(e.target.value)} defaultValue="" style={{ padding: '8px 12px', borderRadius: 6, border: '1px solid #ddd' }}>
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
```

- [ ] **Step 2: Commit**

```bash
git add src/pages/SubscriberDetailPage.jsx
git commit -m "feat: add SubscriberDetailPage with history and quick actions"
```

---

## Task 7: AnalyticsPage

**Files:**
- Create: `admin-dashboard/src/pages/AnalyticsPage.jsx`

- [ ] **Step 1: إنشاء الملف**

```jsx
// admin-dashboard/src/pages/AnalyticsPage.jsx
import { useSubscriptions } from '../hooks/useSubscriptions'
import { LineChart, Line, XAxis, YAxis, Tooltip, ResponsiveContainer, BarChart, Bar } from 'recharts'

export default function AnalyticsPage() {
  const { subscriptions, loading, stats } = useSubscriptions()
  if (loading) return <p>جاري التحميل...</p>

  // نمو المشتركين آخر 12 شهر
  const growth = Array.from({ length: 12 }, (_, i) => {
    const d = new Date(); d.setMonth(d.getMonth() - (11 - i))
    const month = d.toLocaleDateString('ar', { month: 'short', year: '2-digit' })
    const count = subscriptions.filter(s => {
      const sd = new Date(s.created_at)
      return sd.getMonth() === d.getMonth() && sd.getFullYear() === d.getFullYear()
    }).length
    return { month, count }
  })

  // معدل التراجع: منتهو الاشتراك هذا الشهر / كل نشطين بداية الشهر
  const now = new Date()
  const expiredThisMonth = subscriptions.filter(s => {
    if (s.status !== 'expired' || !s.end_date) return false
    const d = new Date(s.end_date)
    return d.getMonth() === now.getMonth() && d.getFullYear() === now.getFullYear()
  }).length
  const churnRate = stats.active > 0 ? Math.round((expiredThisMonth / (stats.active + expiredThisMonth)) * 100) : 0

  // الإيراد المتوقع: نشطون × متوسط الدفع
  const avgPayment = stats.total > 0 ? stats.revenue / stats.total : 0
  const expectedRevenue = Math.round(stats.active * avgPayment)

  // أعلى 10 مشتركين
  const top10 = [...subscriptions]
    .sort((a, b) => (Number(b.amount_paid) || 0) - (Number(a.amount_paid) || 0))
    .slice(0, 10)

  const exportCSV = () => {
    const headers = ['الهاتف', 'الاسم', 'الباقة', 'الحالة', 'إجمالي المدفوع']
    const rows = subscriptions.map(s => [s.user_phone, s.user_name, s.plan, s.status, s.amount_paid || 0])
    const csv = [headers, ...rows].map(r => r.join(',')).join('\n')
    const blob = new Blob(['\uFEFF' + csv], { type: 'text/csv;charset=utf-8;' })
    const a = document.createElement('a'); a.href = URL.createObjectURL(blob)
    a.download = `analytics-${new Date().toISOString().split('T')[0]}.csv`
    a.click()
  }

  return (
    <div>
      <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: 24 }}>
        <h1 style={{ fontSize: 24 }}>📈 التحليلات المتقدمة</h1>
        <button className="btn-outline" onClick={exportCSV}>📥 تصدير CSV</button>
      </div>

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(3, 1fr)', gap: 16, marginBottom: 24 }}>
        <div className="card" style={{ textAlign: 'center' }}>
          <div style={{ fontSize: 36, fontWeight: 800, color: '#c62828' }}>{churnRate}%</div>
          <div style={{ color: 'var(--text-secondary)', fontSize: 14, marginTop: 4 }}>معدل التراجع هذا الشهر</div>
        </div>
        <div className="card" style={{ textAlign: 'center' }}>
          <div style={{ fontSize: 36, fontWeight: 800, color: '#2e7d32' }}>{expectedRevenue.toLocaleString()} ₪</div>
          <div style={{ color: 'var(--text-secondary)', fontSize: 14, marginTop: 4 }}>الإيراد المتوقع الشهر القادم</div>
        </div>
        <div className="card" style={{ textAlign: 'center' }}>
          <div style={{ fontSize: 36, fontWeight: 800, color: '#7b1fa2' }}>{Math.round(avgPayment).toLocaleString()} ₪</div>
          <div style={{ color: 'var(--text-secondary)', fontSize: 14, marginTop: 4 }}>متوسط الدفع لكل مشترك</div>
        </div>
      </div>

      <div className="card" style={{ marginBottom: 24 }}>
        <h3 style={{ marginBottom: 16 }}>نمو المشتركين (آخر 12 شهر)</h3>
        <ResponsiveContainer width="100%" height={240}>
          <LineChart data={growth}>
            <XAxis dataKey="month" tick={{ fontSize: 11 }} />
            <YAxis allowDecimals={false} />
            <Tooltip formatter={v => [`${v} مشترك`]} />
            <Line type="monotone" dataKey="count" stroke="var(--primary)" strokeWidth={2} dot={{ r: 4 }} />
          </LineChart>
        </ResponsiveContainer>
      </div>

      <div className="card">
        <h3 style={{ marginBottom: 16 }}>أعلى 10 مشتركين بالقيمة</h3>
        <table>
          <thead><tr><th>#</th><th>الهاتف</th><th>الاسم</th><th>الباقة</th><th>إجمالي المدفوع</th></tr></thead>
          <tbody>
            {top10.map((s, i) => (
              <tr key={s.id}>
                <td>{i + 1}</td>
                <td>{s.user_phone}</td>
                <td>{s.user_name || '—'}</td>
                <td>{s.plan}</td>
                <td style={{ fontWeight: 700, color: 'var(--success)' }}>{Number(s.amount_paid || 0).toLocaleString()} {s.currency || '₪'}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  )
}
```

- [ ] **Step 2: Commit**

```bash
git add src/pages/AnalyticsPage.jsx
git commit -m "feat: add AnalyticsPage with growth chart, churn rate, expected revenue, top 10"
```

---

## Task 8: NotificationsPage

**Files:**
- Create: `admin-dashboard/src/pages/NotificationsPage.jsx`

- [ ] **Step 1: إنشاء الملف**

```jsx
// admin-dashboard/src/pages/NotificationsPage.jsx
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
      target_phone: phone, title: title.trim(), body: body.trim(),
      sent_at: new Date().toISOString()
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
                  <td style={{ fontSize: 12 }}>{new Date(n.sent_at).toLocaleString('ar')}</td>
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
```

- [ ] **Step 2: Commit**

```bash
git add src/pages/NotificationsPage.jsx
git commit -m "feat: add NotificationsPage with audience targeting and templates"
```

---

## Task 9: AuditLogPage

**Files:**
- Create: `admin-dashboard/src/pages/AuditLogPage.jsx`

- [ ] **Step 1: إنشاء الملف**

```jsx
// admin-dashboard/src/pages/AuditLogPage.jsx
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
                    <span style={{ background: ACTION_COLORS[l.action] + '20', color: ACTION_COLORS[l.action] || '#333', padding: '2px 10px', borderRadius: 12, fontSize: 12, fontWeight: 600 }}>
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
```

- [ ] **Step 2: Commit**

```bash
git add src/pages/AuditLogPage.jsx
git commit -m "feat: add AuditLogPage with action and date filtering"
```

---

## Task 10: SupportPage

**Files:**
- Create: `admin-dashboard/src/pages/SupportPage.jsx`

- [ ] **Step 1: إنشاء الملف**

```jsx
// admin-dashboard/src/pages/SupportPage.jsx
import { useState, useEffect } from 'react'
import { supabase } from '../supabaseClient'
import { useSupportTickets } from '../hooks/useSubscriptions'

export default function SupportPage() {
  const { tickets, loading, refetch } = useSupportTickets()
  const [selected, setSelected] = useState(null)
  const [messages, setMessages] = useState([])
  const [reply, setReply] = useState('')
  const [filterStatus, setFilterStatus] = useState('all')
  const [sending, setSending] = useState(false)

  const filtered = tickets.filter(t => filterStatus === 'all' || t.status === filterStatus)

  const openTicket = async (ticket) => {
    setSelected(ticket)
    setReply('')
    const { data } = await supabase.from('support_messages').select('*').eq('ticket_id', ticket.id).order('created_at')
    setMessages(data || [])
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

  const categoryColors = { 'فني': '#1565c0', 'مالي': '#2e7d32', 'عام': '#f57c00' }

  return (
    <div>
      <h1 style={{ fontSize: 24, marginBottom: 24 }}>💬 الدعم الفني</h1>

      <div style={{ display: 'grid', gridTemplateColumns: '340px 1fr', gap: 16, height: 'calc(100vh - 160px)' }}>
        {/* قائمة التذاكر */}
        <div className="card" style={{ padding: 0, overflow: 'hidden', display: 'flex', flexDirection: 'column' }}>
          <div style={{ padding: '12px 16px', borderBottom: '1px solid #f0f0f0', display: 'flex', gap: 8 }}>
            <select value={filterStatus} onChange={e => setFilterStatus(e.target.value)} style={{ flex: 1, fontSize: 13 }}>
              <option value="all">كل التذاكر</option>
              <option value="مفتوح">مفتوح</option>
              <option value="مغلق">مغلق</option>
            </select>
          </div>
          <div style={{ overflowY: 'auto', flex: 1 }}>
            {loading ? <p style={{ padding: 16 }}>جاري التحميل...</p> : filtered.length === 0 ? (
              <p style={{ padding: 16, color: 'var(--text-secondary)', textAlign: 'center' }}>لا توجد تذاكر</p>
            ) : filtered.map(t => (
              <div key={t.id} onClick={() => openTicket(t)}
                style={{ padding: '12px 16px', borderBottom: '1px solid #f5f5f5', cursor: 'pointer', background: selected?.id === t.id ? '#fff3e0' : 'white' }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', marginBottom: 4 }}>
                  <span style={{ fontSize: 13, fontWeight: 600 }}>{t.user_phone}</span>
                  <span style={{ fontSize: 11, color: categoryColors[t.category] || '#666', background: categoryColors[t.category] + '20', padding: '1px 8px', borderRadius: 8 }}>{t.category}</span>
                </div>
                <div style={{ fontSize: 13, marginBottom: 4 }}>{t.subject}</div>
                <div style={{ display: 'flex', justifyContent: 'space-between' }}>
                  <span style={{ fontSize: 11, color: t.status === 'مفتوح' ? '#2e7d32' : '#999' }}>{t.status}</span>
                  <span style={{ fontSize: 11, color: '#999' }}>{new Date(t.created_at).toLocaleDateString('ar')}</span>
                </div>
              </div>
            ))}
          </div>
        </div>

        {/* محادثة التذكرة */}
        {selected ? (
          <div className="card" style={{ padding: 0, display: 'flex', flexDirection: 'column', overflow: 'hidden' }}>
            <div style={{ padding: '12px 16px', borderBottom: '1px solid #f0f0f0', display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
              <div>
                <div style={{ fontWeight: 700 }}>{selected.subject}</div>
                <div style={{ fontSize: 12, color: 'var(--text-secondary)' }}>{selected.user_phone} · {selected.category}</div>
              </div>
              <button className={selected.status === 'مفتوح' ? 'btn-danger' : 'btn-outline'} style={{ fontSize: 12 }} onClick={() => toggleStatus(selected)}>
                {selected.status === 'مفتوح' ? 'إغلاق التذكرة' : 'إعادة فتح'}
              </button>
            </div>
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
```

- [ ] **Step 2: Commit**

```bash
git add src/pages/SupportPage.jsx
git commit -m "feat: add SupportPage with ticket list and reply interface"
```

---

## Task 11: PlatformSettingsPage

**Files:**
- Create: `admin-dashboard/src/pages/PlatformSettingsPage.jsx`

- [ ] **Step 1: إنشاء الملف**

```jsx
// admin-dashboard/src/pages/PlatformSettingsPage.jsx
import { useState, useEffect } from 'react'
import { usePlatformSettings } from '../hooks/useSubscriptions'
import { supabase } from '../supabaseClient'

export default function PlatformSettingsPage() {
  const { settings, loading, updateSetting } = usePlatformSettings()
  const [prices, setPrices] = useState(null)
  const [limits, setLimits] = useState(null)
  const [newPassword, setNewPassword] = useState('')
  const [msg, setMsg] = useState('')

  useEffect(() => {
    if (settings.prices) setPrices(JSON.parse(JSON.stringify(settings.prices)))
    if (settings.limits) setLimits(JSON.parse(JSON.stringify(settings.limits)))
  }, [settings])

  const savePrices = async () => {
    await updateSetting('prices', prices)
    setMsg('✅ تم حفظ الأسعار')
  }

  const saveLimits = async () => {
    await updateSetting('limits', limits)
    setMsg('✅ تم حفظ الحدود')
  }

  const changePassword = () => {
    if (!newPassword.trim()) { setMsg('⚠️ أدخل كلمة المرور الجديدة'); return }
    localStorage.setItem('admin_password', newPassword.trim())
    setNewPassword('')
    setMsg('✅ تم تغيير كلمة المرور')
  }

  if (loading || !prices || !limits) return <p>جاري التحميل...</p>

  const SectionTitle = ({ children }) => (
    <h3 style={{ marginBottom: 16, paddingBottom: 8, borderBottom: '2px solid #f0f0f0' }}>{children}</h3>
  )

  const NumInput = ({ value, onChange }) => (
    <input type="number" value={value} onChange={e => onChange(Number(e.target.value))}
      style={{ width: 90, padding: '6px 10px', borderRadius: 6, border: '1px solid #ddd', textAlign: 'center' }} />
  )

  return (
    <div>
      <h1 style={{ fontSize: 24, marginBottom: 24 }}>⚙️ إعدادات المنصة</h1>
      {msg && <div style={{ background: '#e8f5e9', border: '1px solid #2e7d32', borderRadius: 8, padding: '10px 16px', marginBottom: 16, color: '#2e7d32' }}>{msg}</div>}

      {/* الأسعار */}
      <div className="card" style={{ marginBottom: 16 }}>
        <SectionTitle>💰 أسعار الباقات</SectionTitle>
        <table style={{ marginBottom: 16 }}>
          <thead><tr><th>الباقة</th><th>شهري (₪)</th><th>سنوي (₪)</th><th>مدى الحياة (₪)</th></tr></thead>
          <tbody>
            {['pro', 'business'].map(plan => (
              <tr key={plan}>
                <td style={{ fontWeight: 700 }}>{plan === 'pro' ? '💎 احترافية' : '🏢 أعمال'}</td>
                <td><NumInput value={prices[plan].month} onChange={v => setPrices(p => ({ ...p, [plan]: { ...p[plan], month: v } }))} /></td>
                <td><NumInput value={prices[plan].year} onChange={v => setPrices(p => ({ ...p, [plan]: { ...p[plan], year: v } }))} /></td>
                <td><NumInput value={prices[plan].lifetime} onChange={v => setPrices(p => ({ ...p, [plan]: { ...p[plan], lifetime: v } }))} /></td>
              </tr>
            ))}
          </tbody>
        </table>
        <button onClick={savePrices} style={{ background: 'var(--accent)', color: 'white', border: 'none', padding: '8px 24px', borderRadius: 8, cursor: 'pointer', fontFamily: 'Tajawal, sans-serif', fontWeight: 700 }}>حفظ الأسعار</button>
      </div>

      {/* حدود الخطط */}
      <div className="card" style={{ marginBottom: 16 }}>
        <SectionTitle>📊 حدود الخطط (-1 = غير محدود)</SectionTitle>
        <table style={{ marginBottom: 16 }}>
          <thead><tr><th>الخطة</th><th>المنتجات</th><th>المعاملات/شهر</th><th>المستخدمين</th></tr></thead>
          <tbody>
            {['free', 'pro', 'business'].map(plan => (
              <tr key={plan}>
                <td style={{ fontWeight: 700 }}>{plan === 'free' ? '🆓 مجانية' : plan === 'pro' ? '💎 احترافية' : '🏢 أعمال'}</td>
                <td><NumInput value={limits[plan].products} onChange={v => setLimits(l => ({ ...l, [plan]: { ...l[plan], products: v } }))} /></td>
                <td><NumInput value={limits[plan].transactions} onChange={v => setLimits(l => ({ ...l, [plan]: { ...l[plan], transactions: v } }))} /></td>
                <td><NumInput value={limits[plan].users} onChange={v => setLimits(l => ({ ...l, [plan]: { ...l[plan], users: v } }))} /></td>
              </tr>
            ))}
          </tbody>
        </table>
        <button onClick={saveLimits} style={{ background: 'var(--accent)', color: 'white', border: 'none', padding: '8px 24px', borderRadius: 8, cursor: 'pointer', fontFamily: 'Tajawal, sans-serif', fontWeight: 700 }}>حفظ الحدود</button>
      </div>

      {/* كلمة المرور */}
      <div className="card">
        <SectionTitle>🔒 كلمة مرور اللوحة</SectionTitle>
        <div style={{ display: 'flex', gap: 8, alignItems: 'center' }}>
          <input type="password" value={newPassword} onChange={e => setNewPassword(e.target.value)}
            placeholder="كلمة المرور الجديدة..." style={{ maxWidth: 280 }} />
          <button onClick={changePassword} style={{ background: 'var(--primary)', color: 'white', border: 'none', padding: '8px 20px', borderRadius: 8, cursor: 'pointer', fontFamily: 'Tajawal, sans-serif', fontWeight: 700 }}>تغيير</button>
        </div>
        <p style={{ fontSize: 12, color: 'var(--text-secondary)', marginTop: 8 }}>⚠️ كلمة المرور محفوظة في المتصفح فقط</p>
      </div>
    </div>
  )
}
```

- [ ] **Step 2: تحديث LoginPage لاستخدام كلمة المرور الديناميكية**

في `admin-dashboard/src/pages/LoginPage.jsx` ابحث عن المقارنة بكلمة المرور الصلبة واستبدلها:
```jsx
// ابحث عن:
if (password === 'cigshop2026') {
// استبدل بـ:
const storedPassword = localStorage.getItem('admin_password') || 'cigshop2026'
if (password === storedPassword) {
```

- [ ] **Step 3: Commit**

```bash
git add src/pages/PlatformSettingsPage.jsx src/pages/LoginPage.jsx
git commit -m "feat: add PlatformSettingsPage with prices, limits, and password management"
```

---

## Task 12: بناء ونشر

**Files:**
- No new files

- [ ] **Step 1: تثبيت dependencies وبناء**

```bash
cd admin-dashboard
npm install
npm run build
```

Expected: `dist/` folder created successfully

- [ ] **Step 2: اختبار يدوي - التحقق من كل صفحة**

```bash
npm run dev
```

افتح `http://localhost:3000` وتحقق من:
- [ ] الشريط الجانبي يظهر 9 روابط
- [ ] `/analytics` تظهر البيانات والرسوم البيانية
- [ ] `/subscribers` يظهر checkbox وزر CSV
- [ ] النقر على 👁️ يفتح `/subscribers/:phone`
- [ ] `/notifications` إرسال إشعار ويظهر في السجل
- [ ] `/audit-log` تظهر العمليات المسجلة
- [ ] `/support` تظهر قائمة التذاكر
- [ ] `/platform-settings` تعديل سعر وحفظه

- [ ] **Step 3: Final commit**

```bash
git add -A
git commit -m "feat: complete admin dashboard expansion - analytics, bulk actions, notifications, audit log, support, platform settings"
```
