# لوحة تحكم الاشتراكات — Admin Dashboard

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** بناء لوحة تحكم ويب عربية (RTL) لإدارة اشتراكات مستخدمي تطبيق "متجري"، تشمل: إدارة المشتركين، التفعيل اليدوي، الإحصائيات، أكواد الخصم، والإشعارات.

**Architecture:** تطبيق React SPA يتصل مباشرة بـ Supabase الموجود (`https://fazkschktvqzvcvgtmrw.supabase.co`). يضاف جدولان جديدان (`subscriptions`, `promo_codes`) لقاعدة البيانات. الدخول للوحة التحكم بكلمة مرور مدير ثابتة محلياً. الواجهة عربية RTL بالكامل.

**Tech Stack:** React 18 + Vite + Supabase JS Client + Recharts (رسوم بيانية) + CSS Modules (RTL)

---

## Supabase المتاح حالياً

- **URL:** `https://fazkschktvqzvcvgtmrw.supabase.co`
- **Key:** `sb_publishable_GoK1CH8wMRl0euD5edPfyw_30a2a6gq`
- **الجداول الموجودة:** transactions, expenses, products, parties, payments, deliveries, users, audit_log, app_sync
- **التعرف على المستخدم:** حقل `phone` في جدول `users`

## الجداول الجديدة المطلوبة

### subscriptions
```sql
CREATE TABLE subscriptions (
  id UUID DEFAULT gen_random_uuid() PRIMARY KEY,
  user_phone TEXT NOT NULL,
  user_name TEXT DEFAULT '',
  plan TEXT NOT NULL DEFAULT 'free',        -- free / pro / business
  status TEXT NOT NULL DEFAULT 'active',    -- active / expired / cancelled
  payment_method TEXT DEFAULT 'manual',     -- google_play / manual
  start_date DATE NOT NULL DEFAULT CURRENT_DATE,
  end_date DATE,                            -- NULL = lifetime
  amount_paid NUMERIC DEFAULT 0,
  currency TEXT DEFAULT 'ILS',              -- ILS / USD
  google_order_id TEXT,
  promo_code TEXT,
  notes TEXT DEFAULT '',
  created_at TIMESTAMPTZ DEFAULT NOW(),
  updated_at TIMESTAMPTZ DEFAULT NOW()
);
```

### promo_codes
```sql
CREATE TABLE promo_codes (
  id UUID DEFAULT gen_random_uuid() PRIMARY KEY,
  code TEXT UNIQUE NOT NULL,
  discount_percent INTEGER NOT NULL,        -- 10, 20, 50, etc.
  max_uses INTEGER DEFAULT 100,
  used_count INTEGER DEFAULT 0,
  valid_until DATE,
  applicable_plans TEXT DEFAULT 'all',      -- all / pro / business
  is_active BOOLEAN DEFAULT TRUE,
  created_at TIMESTAMPTZ DEFAULT NOW()
);
```

---

## File Structure

```
c:\test2\cig4\admin-dashboard\
├── index.html                    # HTML entry point (RTL, Arabic font)
├── package.json                  # Dependencies
├── vite.config.js                # Vite config
├── src\
│   ├── main.jsx                  # React entry point
│   ├── App.jsx                   # Router + layout
│   ├── supabaseClient.js         # Supabase connection singleton
│   ├── styles\
│   │   └── global.css            # RTL + Arabic global styles
│   ├── components\
│   │   ├── Layout.jsx            # Sidebar + header layout
│   │   ├── Sidebar.jsx           # Navigation sidebar
│   │   ├── StatsCard.jsx         # Reusable stat card
│   │   └── DataTable.jsx         # Reusable Arabic data table
│   ├── pages\
│   │   ├── LoginPage.jsx         # Admin login
│   │   ├── DashboardPage.jsx     # Stats + charts overview
│   │   ├── SubscribersPage.jsx   # List + search + filter subscribers
│   │   ├── ActivatePage.jsx      # Manual subscription activation form
│   │   ├── PromoCodesPage.jsx    # Promo code management
│   │   └── NotificationsPage.jsx # Send bulk messages (placeholder)
│   └── hooks\
│       └── useSubscriptions.js   # Data fetching + caching hook
```

---

## Task 1: مشروع React + Supabase + ملفات الأساس

**Files:**
- Create: `admin-dashboard\package.json`
- Create: `admin-dashboard\vite.config.js`
- Create: `admin-dashboard\index.html`
- Create: `admin-dashboard\src\main.jsx`
- Create: `admin-dashboard\src\supabaseClient.js`
- Create: `admin-dashboard\src\styles\global.css`

- [ ] **Step 1: إنشاء package.json**

```json
{
  "name": "cigshop-admin",
  "private": true,
  "version": "1.0.0",
  "type": "module",
  "scripts": {
    "dev": "vite",
    "build": "vite build",
    "preview": "vite preview"
  },
  "dependencies": {
    "react": "^18.3.1",
    "react-dom": "^18.3.1",
    "react-router-dom": "^6.23.1",
    "@supabase/supabase-js": "^2.43.4",
    "recharts": "^2.12.7"
  },
  "devDependencies": {
    "@vitejs/plugin-react": "^4.3.0",
    "vite": "^5.2.12"
  }
}
```

- [ ] **Step 2: إنشاء vite.config.js**

```js
import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

export default defineConfig({
  plugins: [react()],
  server: { port: 3000 }
})
```

- [ ] **Step 3: إنشاء index.html**

```html
<!DOCTYPE html>
<html lang="ar" dir="rtl">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>متجري — لوحة التحكم</title>
  <link href="https://fonts.googleapis.com/css2?family=Tajawal:wght@400;500;700&display=swap" rel="stylesheet">
</head>
<body>
  <div id="root"></div>
  <script type="module" src="/src/main.jsx"></script>
</body>
</html>
```

- [ ] **Step 4: إنشاء supabaseClient.js**

```js
import { createClient } from '@supabase/supabase-js'

const supabaseUrl = 'https://fazkschktvqzvcvgtmrw.supabase.co'
const supabaseKey = 'sb_publishable_GoK1CH8wMRl0euD5edPfyw_30a2a6gq'

export const supabase = createClient(supabaseUrl, supabaseKey)
```

- [ ] **Step 5: إنشاء global.css**

```css
* {
  margin: 0;
  padding: 0;
  box-sizing: border-box;
}

body {
  font-family: 'Tajawal', sans-serif;
  direction: rtl;
  background: #f0f2f5;
  color: #1a1a2e;
}

:root {
  --primary: #1b2a4a;
  --primary-light: #2d4373;
  --accent: #f57c00;
  --accent-light: #ffb74d;
  --success: #2e7d32;
  --danger: #c62828;
  --warning: #f9a825;
  --bg: #f0f2f5;
  --card: #ffffff;
  --text: #1a1a2e;
  --text-secondary: #666;
  --border: #e0e0e0;
  --radius: 12px;
}

a { text-decoration: none; color: inherit; }

button {
  font-family: 'Tajawal', sans-serif;
  cursor: pointer;
  border: none;
  border-radius: var(--radius);
  padding: 10px 20px;
  font-size: 14px;
  font-weight: 500;
  transition: all 0.2s;
}

button:hover { opacity: 0.9; }

.btn-primary {
  background: var(--primary);
  color: white;
}

.btn-accent {
  background: var(--accent);
  color: white;
}

.btn-danger {
  background: var(--danger);
  color: white;
}

.btn-outline {
  background: transparent;
  border: 1px solid var(--border);
  color: var(--text);
}

input, select, textarea {
  font-family: 'Tajawal', sans-serif;
  padding: 10px 14px;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  font-size: 14px;
  width: 100%;
  direction: rtl;
}

input:focus, select:focus, textarea:focus {
  outline: none;
  border-color: var(--primary);
  box-shadow: 0 0 0 3px rgba(27, 42, 74, 0.1);
}

table {
  width: 100%;
  border-collapse: collapse;
}

th {
  background: var(--primary);
  color: white;
  padding: 12px 16px;
  text-align: right;
  font-weight: 500;
}

td {
  padding: 12px 16px;
  border-bottom: 1px solid var(--border);
}

tr:hover td {
  background: #f8f9fa;
}

.card {
  background: var(--card);
  border-radius: var(--radius);
  padding: 24px;
  box-shadow: 0 1px 3px rgba(0,0,0,0.08);
}

.badge {
  display: inline-block;
  padding: 4px 12px;
  border-radius: 20px;
  font-size: 12px;
  font-weight: 500;
}

.badge-active { background: #e8f5e9; color: var(--success); }
.badge-expired { background: #fce4ec; color: var(--danger); }
.badge-cancelled { background: #fff3e0; color: var(--accent); }
.badge-free { background: #e3f2fd; color: #1565c0; }
.badge-pro { background: #f3e5f5; color: #7b1fa2; }
.badge-business { background: #fff8e1; color: #f57f17; }
```

- [ ] **Step 6: إنشاء main.jsx**

```jsx
import React from 'react'
import ReactDOM from 'react-dom/client'
import App from './App'
import './styles/global.css'

ReactDOM.createRoot(document.getElementById('root')).render(
  <React.StrictMode>
    <App />
  </React.StrictMode>
)
```

- [ ] **Step 7: تثبيت الحزم وتأكد من التشغيل**

```bash
cd c:\test2\cig4\admin-dashboard
npm install
npm run dev
```

Expected: Vite dev server starts on http://localhost:3000

- [ ] **Step 8: Commit**

```bash
git add admin-dashboard/
git commit -m "feat(admin): scaffold React + Vite + Supabase project with RTL Arabic styles"
```

---

## Task 2: المكونات المشتركة (Layout, Sidebar, StatsCard, DataTable)

**Files:**
- Create: `admin-dashboard\src\components\Layout.jsx`
- Create: `admin-dashboard\src\components\Sidebar.jsx`
- Create: `admin-dashboard\src\components\StatsCard.jsx`
- Create: `admin-dashboard\src\components\DataTable.jsx`

- [ ] **Step 1: إنشاء Sidebar.jsx**

```jsx
import { NavLink } from 'react-router-dom'

const links = [
  { to: '/', label: 'الرئيسية', icon: '📊' },
  { to: '/subscribers', label: 'المشتركين', icon: '👥' },
  { to: '/activate', label: 'تفعيل يدوي', icon: '➕' },
  { to: '/promo-codes', label: 'أكواد الخصم', icon: '🎫' },
]

export default function Sidebar() {
  return (
    <aside style={{
      width: 240,
      background: 'var(--primary)',
      color: 'white',
      minHeight: '100vh',
      padding: '24px 0',
      position: 'fixed',
      right: 0,
      top: 0,
    }}>
      <div style={{ padding: '0 24px', marginBottom: 32 }}>
        <h2 style={{ fontSize: 22, fontWeight: 700 }}>🏪 متجري</h2>
        <p style={{ fontSize: 12, opacity: 0.7, marginTop: 4 }}>لوحة التحكم</p>
      </div>
      <nav>
        {links.map(link => (
          <NavLink
            key={link.to}
            to={link.to}
            style={({ isActive }) => ({
              display: 'flex',
              alignItems: 'center',
              gap: 12,
              padding: '12px 24px',
              color: 'white',
              background: isActive ? 'rgba(255,255,255,0.15)' : 'transparent',
              borderLeft: isActive ? '3px solid var(--accent)' : '3px solid transparent',
              fontSize: 15,
              transition: 'all 0.2s',
            })}
          >
            <span>{link.icon}</span>
            <span>{link.label}</span>
          </NavLink>
        ))}
      </nav>
    </aside>
  )
}
```

- [ ] **Step 2: إنشاء Layout.jsx**

```jsx
import Sidebar from './Sidebar'

export default function Layout({ children }) {
  return (
    <div style={{ display: 'flex' }}>
      <Sidebar />
      <main style={{
        marginRight: 240,
        padding: 32,
        width: 'calc(100% - 240px)',
        minHeight: '100vh',
      }}>
        {children}
      </main>
    </div>
  )
}
```

- [ ] **Step 3: إنشاء StatsCard.jsx**

```jsx
export default function StatsCard({ icon, label, value, sub, color = 'var(--primary)' }) {
  return (
    <div className="card" style={{ display: 'flex', alignItems: 'center', gap: 16 }}>
      <div style={{
        width: 56, height: 56, borderRadius: 12,
        background: color + '15',
        display: 'flex', alignItems: 'center', justifyContent: 'center',
        fontSize: 28,
      }}>
        {icon}
      </div>
      <div>
        <div style={{ fontSize: 13, color: 'var(--text-secondary)' }}>{label}</div>
        <div style={{ fontSize: 26, fontWeight: 700, color }}>{value}</div>
        {sub && <div style={{ fontSize: 12, color: 'var(--text-secondary)', marginTop: 2 }}>{sub}</div>}
      </div>
    </div>
  )
}
```

- [ ] **Step 4: إنشاء DataTable.jsx**

```jsx
export default function DataTable({ columns, data, actions, emptyMessage = 'لا توجد بيانات' }) {
  if (!data || data.length === 0) {
    return (
      <div className="card" style={{ textAlign: 'center', padding: 48, color: 'var(--text-secondary)' }}>
        {emptyMessage}
      </div>
    )
  }

  return (
    <div className="card" style={{ padding: 0, overflow: 'hidden' }}>
      <table>
        <thead>
          <tr>
            {columns.map(col => (
              <th key={col.key}>{col.label}</th>
            ))}
            {actions && <th>تحكم</th>}
          </tr>
        </thead>
        <tbody>
          {data.map((row, i) => (
            <tr key={row.id || i}>
              {columns.map(col => (
                <td key={col.key}>
                  {col.render ? col.render(row[col.key], row) : row[col.key]}
                </td>
              ))}
              {actions && (
                <td style={{ display: 'flex', gap: 8 }}>
                  {actions(row)}
                </td>
              )}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
```

- [ ] **Step 5: Commit**

```bash
git add admin-dashboard/src/components/
git commit -m "feat(admin): add Layout, Sidebar, StatsCard, DataTable components"
```

---

## Task 3: صفحة الدخول + App Router

**Files:**
- Create: `admin-dashboard\src\pages\LoginPage.jsx`
- Create: `admin-dashboard\src\App.jsx`

- [ ] **Step 1: إنشاء LoginPage.jsx**

```jsx
import { useState } from 'react'

const ADMIN_PASSWORD = 'cigshop2026'

export default function LoginPage({ onLogin }) {
  const [password, setPassword] = useState('')
  const [error, setError] = useState('')

  const handleSubmit = (e) => {
    e.preventDefault()
    if (password === ADMIN_PASSWORD) {
      localStorage.setItem('admin_auth', 'true')
      onLogin()
    } else {
      setError('كلمة المرور غير صحيحة')
    }
  }

  return (
    <div style={{
      minHeight: '100vh',
      display: 'flex',
      alignItems: 'center',
      justifyContent: 'center',
      background: 'linear-gradient(135deg, var(--primary) 0%, var(--primary-light) 100%)',
    }}>
      <form onSubmit={handleSubmit} className="card" style={{ width: 380, textAlign: 'center' }}>
        <div style={{ fontSize: 48, marginBottom: 16 }}>🏪</div>
        <h1 style={{ fontSize: 24, marginBottom: 8 }}>متجري</h1>
        <p style={{ color: 'var(--text-secondary)', marginBottom: 24 }}>لوحة تحكم المدير</p>

        <input
          type="password"
          placeholder="كلمة مرور المدير"
          value={password}
          onChange={e => { setPassword(e.target.value); setError('') }}
          style={{ marginBottom: 16, textAlign: 'center', fontSize: 16 }}
          autoFocus
        />

        {error && (
          <p style={{ color: 'var(--danger)', fontSize: 13, marginBottom: 12 }}>{error}</p>
        )}

        <button type="submit" className="btn-primary" style={{ width: '100%', padding: 12, fontSize: 16 }}>
          دخول
        </button>
      </form>
    </div>
  )
}
```

- [ ] **Step 2: إنشاء App.jsx**

```jsx
import { useState } from 'react'
import { BrowserRouter, Routes, Route } from 'react-router-dom'
import Layout from './components/Layout'
import LoginPage from './pages/LoginPage'
import DashboardPage from './pages/DashboardPage'
import SubscribersPage from './pages/SubscribersPage'
import ActivatePage from './pages/ActivatePage'
import PromoCodesPage from './pages/PromoCodesPage'

export default function App() {
  const [authed, setAuthed] = useState(localStorage.getItem('admin_auth') === 'true')

  if (!authed) {
    return <LoginPage onLogin={() => setAuthed(true)} />
  }

  return (
    <BrowserRouter>
      <Layout>
        <Routes>
          <Route path="/" element={<DashboardPage />} />
          <Route path="/subscribers" element={<SubscribersPage />} />
          <Route path="/activate" element={<ActivatePage />} />
          <Route path="/promo-codes" element={<PromoCodesPage />} />
        </Routes>
      </Layout>
    </BrowserRouter>
  )
}
```

- [ ] **Step 3: Commit**

```bash
git add admin-dashboard/src/App.jsx admin-dashboard/src/pages/LoginPage.jsx
git commit -m "feat(admin): add login page and app router"
```

---

## Task 4: Hook جلب البيانات + صفحة الإحصائيات (Dashboard)

**Files:**
- Create: `admin-dashboard\src\hooks\useSubscriptions.js`
- Create: `admin-dashboard\src\pages\DashboardPage.jsx`

- [ ] **Step 1: إنشاء useSubscriptions.js**

```js
import { useState, useEffect, useCallback } from 'react'
import { supabase } from '../supabaseClient'

export function useSubscriptions() {
  const [subscriptions, setSubscriptions] = useState([])
  const [loading, setLoading] = useState(true)

  const fetchAll = useCallback(async () => {
    setLoading(true)
    const { data, error } = await supabase
      .from('subscriptions')
      .select('*')
      .order('created_at', { ascending: false })
    if (!error && data) setSubscriptions(data)
    setLoading(false)
  }, [])

  useEffect(() => { fetchAll() }, [fetchAll])

  const stats = {
    total: subscriptions.length,
    active: subscriptions.filter(s => s.status === 'active').length,
    expired: subscriptions.filter(s => s.status === 'expired').length,
    cancelled: subscriptions.filter(s => s.status === 'cancelled').length,
    free: subscriptions.filter(s => s.plan === 'free').length,
    pro: subscriptions.filter(s => s.plan === 'pro' && s.status === 'active').length,
    business: subscriptions.filter(s => s.plan === 'business' && s.status === 'active').length,
    revenue: subscriptions.reduce((sum, s) => sum + (Number(s.amount_paid) || 0), 0),
    revenueThisMonth: subscriptions
      .filter(s => {
        const d = new Date(s.created_at)
        const now = new Date()
        return d.getMonth() === now.getMonth() && d.getFullYear() === now.getFullYear()
      })
      .reduce((sum, s) => sum + (Number(s.amount_paid) || 0), 0),
    newThisMonth: subscriptions.filter(s => {
      const d = new Date(s.created_at)
      const now = new Date()
      return d.getMonth() === now.getMonth() && d.getFullYear() === now.getFullYear()
    }).length,
  }

  return { subscriptions, loading, stats, refetch: fetchAll }
}

export function useUsers() {
  const [users, setUsers] = useState([])
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    (async () => {
      const { data, error } = await supabase.from('users').select('*')
      if (!error && data) setUsers(data)
      setLoading(false)
    })()
  }, [])

  return { users, loading }
}

export function usePromoCodes() {
  const [codes, setCodes] = useState([])
  const [loading, setLoading] = useState(true)

  const fetchAll = useCallback(async () => {
    setLoading(true)
    const { data, error } = await supabase
      .from('promo_codes')
      .select('*')
      .order('created_at', { ascending: false })
    if (!error && data) setCodes(data)
    setLoading(false)
  }, [])

  useEffect(() => { fetchAll() }, [fetchAll])

  return { codes, loading, refetch: fetchAll }
}
```

- [ ] **Step 2: إنشاء DashboardPage.jsx**

```jsx
import StatsCard from '../components/StatsCard'
import { useSubscriptions, useUsers } from '../hooks/useSubscriptions'
import { BarChart, Bar, XAxis, YAxis, Tooltip, ResponsiveContainer, PieChart, Pie, Cell } from 'recharts'

export default function DashboardPage() {
  const { subscriptions, loading, stats } = useSubscriptions()
  const { users } = useUsers()

  if (loading) return <p>جاري التحميل...</p>

  const planData = [
    { name: 'مجانية', value: stats.free, color: '#1565c0' },
    { name: 'احترافية', value: stats.pro, color: '#7b1fa2' },
    { name: 'أعمال', value: stats.business, color: '#f57f17' },
  ]

  const last6Months = Array.from({ length: 6 }, (_, i) => {
    const d = new Date()
    d.setMonth(d.getMonth() - (5 - i))
    const month = d.toLocaleDateString('ar', { month: 'short' })
    const revenue = subscriptions
      .filter(s => {
        const sd = new Date(s.created_at)
        return sd.getMonth() === d.getMonth() && sd.getFullYear() === d.getFullYear()
      })
      .reduce((sum, s) => sum + (Number(s.amount_paid) || 0), 0)
    return { month, revenue }
  })

  return (
    <div>
      <h1 style={{ fontSize: 24, marginBottom: 24 }}>📊 لوحة الإحصائيات</h1>

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(4, 1fr)', gap: 16, marginBottom: 32 }}>
        <StatsCard icon="👥" label="إجمالي المستخدمين" value={users.length} color="var(--primary)" />
        <StatsCard icon="💎" label="مشتركين مدفوع" value={stats.pro + stats.business} color="#7b1fa2" />
        <StatsCard icon="💰" label="دخل هذا الشهر" value={`${stats.revenueThisMonth.toLocaleString()} ₪`} color="var(--success)" />
        <StatsCard icon="📈" label="جدد هذا الشهر" value={stats.newThisMonth} color="var(--accent)" />
      </div>

      <div style={{ display: 'grid', gridTemplateColumns: '2fr 1fr', gap: 16 }}>
        <div className="card">
          <h3 style={{ marginBottom: 16 }}>الدخل الشهري (آخر 6 أشهر)</h3>
          <ResponsiveContainer width="100%" height={250}>
            <BarChart data={last6Months}>
              <XAxis dataKey="month" />
              <YAxis />
              <Tooltip formatter={(v) => `${v.toLocaleString()} ₪`} />
              <Bar dataKey="revenue" fill="var(--primary)" radius={[6, 6, 0, 0]} />
            </BarChart>
          </ResponsiveContainer>
        </div>

        <div className="card">
          <h3 style={{ marginBottom: 16 }}>توزيع الباقات</h3>
          <ResponsiveContainer width="100%" height={250}>
            <PieChart>
              <Pie data={planData} dataKey="value" nameKey="name" cx="50%" cy="50%" outerRadius={80} label={({ name, value }) => `${name} (${value})`}>
                {planData.map((entry, i) => (
                  <Cell key={i} fill={entry.color} />
                ))}
              </Pie>
              <Tooltip />
            </PieChart>
          </ResponsiveContainer>
        </div>
      </div>

      <div className="card" style={{ marginTop: 16 }}>
        <h3 style={{ marginBottom: 16 }}>ملخص سريع</h3>
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(3, 1fr)', gap: 16 }}>
          <div>
            <span style={{ color: 'var(--text-secondary)' }}>نشط: </span>
            <strong style={{ color: 'var(--success)' }}>{stats.active}</strong>
          </div>
          <div>
            <span style={{ color: 'var(--text-secondary)' }}>منتهي: </span>
            <strong style={{ color: 'var(--danger)' }}>{stats.expired}</strong>
          </div>
          <div>
            <span style={{ color: 'var(--text-secondary)' }}>ملغي: </span>
            <strong style={{ color: 'var(--accent)' }}>{stats.cancelled}</strong>
          </div>
          <div>
            <span style={{ color: 'var(--text-secondary)' }}>إجمالي الدخل: </span>
            <strong>{stats.revenue.toLocaleString()} ₪</strong>
          </div>
          <div>
            <span style={{ color: 'var(--text-secondary)' }}>معدل التحويل: </span>
            <strong>{stats.total ? Math.round(((stats.pro + stats.business) / stats.total) * 100) : 0}%</strong>
          </div>
        </div>
      </div>
    </div>
  )
}
```

- [ ] **Step 3: Commit**

```bash
git add admin-dashboard/src/hooks/ admin-dashboard/src/pages/DashboardPage.jsx
git commit -m "feat(admin): add dashboard page with stats and charts"
```

---

## Task 5: صفحة إدارة المشتركين

**Files:**
- Create: `admin-dashboard\src\pages\SubscribersPage.jsx`

- [ ] **Step 1: إنشاء SubscribersPage.jsx**

```jsx
import { useState } from 'react'
import { supabase } from '../supabaseClient'
import { useSubscriptions } from '../hooks/useSubscriptions'
import DataTable from '../components/DataTable'

const planLabels = { free: '🆓 مجانية', pro: '💎 احترافية', business: '🏢 أعمال' }
const statusLabels = { active: 'نشط', expired: 'منتهي', cancelled: 'ملغي' }
const statusBadge = { active: 'badge-active', expired: 'badge-expired', cancelled: 'badge-cancelled' }

export default function SubscribersPage() {
  const { subscriptions, loading, refetch } = useSubscriptions()
  const [search, setSearch] = useState('')
  const [filterStatus, setFilterStatus] = useState('all')
  const [filterPlan, setFilterPlan] = useState('all')

  const filtered = subscriptions.filter(s => {
    const matchSearch = search === '' ||
      s.user_phone?.includes(search) ||
      s.user_name?.includes(search)
    const matchStatus = filterStatus === 'all' || s.status === filterStatus
    const matchPlan = filterPlan === 'all' || s.plan === filterPlan
    return matchSearch && matchStatus && matchPlan
  })

  const handleStatusChange = async (id, newStatus) => {
    await supabase.from('subscriptions').update({ status: newStatus, updated_at: new Date().toISOString() }).eq('id', id)
    refetch()
  }

  const handlePlanChange = async (id, newPlan) => {
    await supabase.from('subscriptions').update({ plan: newPlan, updated_at: new Date().toISOString() }).eq('id', id)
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
    refetch()
  }

  const handleDelete = async (id) => {
    if (!confirm('هل أنت متأكد من حذف هذا الاشتراك؟')) return
    await supabase.from('subscriptions').delete().eq('id', id)
    refetch()
  }

  const columns = [
    { key: 'user_phone', label: 'الهاتف' },
    { key: 'user_name', label: 'الاسم' },
    {
      key: 'plan', label: 'الباقة',
      render: (v) => <span className={`badge badge-${v}`}>{planLabels[v] || v}</span>
    },
    {
      key: 'status', label: 'الحالة',
      render: (v) => <span className={`badge ${statusBadge[v]}`}>{statusLabels[v] || v}</span>
    },
    {
      key: 'end_date', label: 'الانتهاء',
      render: (v) => v ? new Date(v).toLocaleDateString('ar') : 'مدى الحياة'
    },
    {
      key: 'payment_method', label: 'الدفع',
      render: (v) => v === 'google_play' ? '🟢 Google' : '🔵 يدوي'
    },
    {
      key: 'amount_paid', label: 'المبلغ',
      render: (v, row) => `${Number(v || 0).toLocaleString()} ${row.currency || '₪'}`
    },
  ]

  return (
    <div>
      <h1 style={{ fontSize: 24, marginBottom: 24 }}>👥 إدارة المشتركين</h1>

      <div className="card" style={{ marginBottom: 16, display: 'flex', gap: 12, alignItems: 'center', flexWrap: 'wrap' }}>
        <input
          placeholder="🔍 بحث بالهاتف أو الاسم..."
          value={search}
          onChange={e => setSearch(e.target.value)}
          style={{ maxWidth: 280 }}
        />
        <select value={filterStatus} onChange={e => setFilterStatus(e.target.value)} style={{ maxWidth: 160 }}>
          <option value="all">كل الحالات</option>
          <option value="active">نشط</option>
          <option value="expired">منتهي</option>
          <option value="cancelled">ملغي</option>
        </select>
        <select value={filterPlan} onChange={e => setFilterPlan(e.target.value)} style={{ maxWidth: 160 }}>
          <option value="all">كل الباقات</option>
          <option value="free">مجانية</option>
          <option value="pro">احترافية</option>
          <option value="business">أعمال</option>
        </select>
        <span style={{ color: 'var(--text-secondary)', marginRight: 'auto' }}>
          {filtered.length} نتيجة
        </span>
      </div>

      {loading ? <p>جاري التحميل...</p> : (
        <DataTable
          columns={columns}
          data={filtered}
          emptyMessage="لا يوجد مشتركين"
          actions={(row) => (
            <>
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
      )}
    </div>
  )
}
```

- [ ] **Step 2: Commit**

```bash
git add admin-dashboard/src/pages/SubscribersPage.jsx
git commit -m "feat(admin): add subscribers management page with search, filter, and actions"
```

---

## Task 6: صفحة التفعيل اليدوي

**Files:**
- Create: `admin-dashboard\src\pages\ActivatePage.jsx`

- [ ] **Step 1: إنشاء ActivatePage.jsx**

```jsx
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

    // Apply promo code if exists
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
    }
  }

  const symbol = form.currency === 'USD' ? '$' : '₪'

  return (
    <div>
      <h1 style={{ fontSize: 24, marginBottom: 24 }}>➕ تفعيل اشتراك يدوي</h1>

      <form onSubmit={handleSubmit} className="card" style={{ maxWidth: 520 }}>
        <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
          <div>
            <label style={{ display: 'block', marginBottom: 6, fontWeight: 500 }}>رقم الهاتف *</label>
            <input
              placeholder="059XXXXXXX"
              value={form.user_phone}
              onChange={e => setForm({ ...form, user_phone: e.target.value })}
            />
          </div>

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
            ✅ تفعيل الاشتراك
          </button>
        </div>
      </form>
    </div>
  )
}
```

- [ ] **Step 2: Commit**

```bash
git add admin-dashboard/src/pages/ActivatePage.jsx
git commit -m "feat(admin): add manual subscription activation page with promo code support"
```

---

## Task 7: صفحة أكواد الخصم

**Files:**
- Create: `admin-dashboard\src\pages\PromoCodesPage.jsx`

- [ ] **Step 1: إنشاء PromoCodesPage.jsx**

```jsx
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
```

- [ ] **Step 2: Commit**

```bash
git add admin-dashboard/src/pages/PromoCodesPage.jsx
git commit -m "feat(admin): add promo codes management page"
```

---

## Task 8: إنشاء الجداول في Supabase + اختبار شامل

- [ ] **Step 1: إنشاء جدول subscriptions في Supabase Dashboard**

اذهب إلى https://supabase.com/dashboard → SQL Editor → نفذ:

```sql
CREATE TABLE IF NOT EXISTS subscriptions (
  id UUID DEFAULT gen_random_uuid() PRIMARY KEY,
  user_phone TEXT NOT NULL,
  user_name TEXT DEFAULT '',
  plan TEXT NOT NULL DEFAULT 'free',
  status TEXT NOT NULL DEFAULT 'active',
  payment_method TEXT DEFAULT 'manual',
  start_date DATE NOT NULL DEFAULT CURRENT_DATE,
  end_date DATE,
  amount_paid NUMERIC DEFAULT 0,
  currency TEXT DEFAULT 'ILS',
  google_order_id TEXT,
  promo_code TEXT,
  notes TEXT DEFAULT '',
  created_at TIMESTAMPTZ DEFAULT NOW(),
  updated_at TIMESTAMPTZ DEFAULT NOW()
);

ALTER TABLE subscriptions ENABLE ROW LEVEL SECURITY;
CREATE POLICY "Allow all for anon" ON subscriptions FOR ALL USING (true) WITH CHECK (true);
```

- [ ] **Step 2: إنشاء جدول promo_codes في Supabase Dashboard**

```sql
CREATE TABLE IF NOT EXISTS promo_codes (
  id UUID DEFAULT gen_random_uuid() PRIMARY KEY,
  code TEXT UNIQUE NOT NULL,
  discount_percent INTEGER NOT NULL,
  max_uses INTEGER DEFAULT 100,
  used_count INTEGER DEFAULT 0,
  valid_until DATE,
  applicable_plans TEXT DEFAULT 'all',
  is_active BOOLEAN DEFAULT TRUE,
  created_at TIMESTAMPTZ DEFAULT NOW()
);

ALTER TABLE promo_codes ENABLE ROW LEVEL SECURITY;
CREATE POLICY "Allow all for anon" ON promo_codes FOR ALL USING (true) WITH CHECK (true);
```

- [ ] **Step 3: تشغيل لوحة التحكم والاختبار**

```bash
cd c:\test2\cig4\admin-dashboard
npm run dev
```

اختبار:
1. افتح http://localhost:3000 → ادخل كلمة المرور `cigshop2026`
2. صفحة الإحصائيات تظهر (فارغة مبدئياً)
3. اذهب لـ "تفعيل يدوي" → أضف اشتراك تجريبي
4. ارجع لـ "المشتركين" → تأكد يظهر
5. "أكواد الخصم" → أنشئ كود → استخدمه في التفعيل

- [ ] **Step 4: Commit final**

```bash
git add admin-dashboard/
git commit -m "feat(admin): complete admin dashboard with subscriptions, promo codes, and stats"
```

---

## ملاحظات التنفيذ

1. **كلمة مرور المدير** (`cigshop2026`) يمكن تغييرها لاحقاً لتكون من Supabase
2. **RLS Policies** مفتوحة حالياً — يُنصح بتقييدها لاحقاً
3. **صفحة الإشعارات** (NotificationsPage) متروكة كمرحلة لاحقة — تحتاج خدمة Push Notifications
4. **الاستضافة** يمكن نشرها على Vercel أو Netlify مجاناً بأمر `npm run build`
