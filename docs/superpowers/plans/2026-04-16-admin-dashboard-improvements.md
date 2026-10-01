# Admin Dashboard Improvements — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add 7 improvements to the React admin dashboard: shared components, dark mode, realtime, users page, content page, subscribers pagination, PDF export, browser notifications.

**Architecture:** Incremental file-by-file changes. Shared components built first, then pages. Each task produces a buildable state. No new frameworks — uses existing React 18 + Recharts + Supabase JS + Vite. One new dependency: `html2canvas` for PDF export.

**Tech Stack:** React 18, Vite, Supabase JS (with Realtime channels), Recharts, html2canvas, CSS Variables, Google Fonts (Tajawal)

---

## File Map

| File | Action | Responsibility |
|------|--------|---------------|
| `src/styles/global.css` | Modify | Dark mode CSS variables, confirm dialog styles |
| `src/components/ConfirmDialog.jsx` | Create | Reusable modal confirm dialog |
| `src/components/Pagination.jsx` | Create | Reusable pagination controls |
| `src/components/StatusMessage.jsx` | Create | Auto-dismissing success/error message |
| `src/hooks/useTheme.js` | Create | Dark mode toggle + localStorage persistence |
| `src/hooks/useRealtime.js` | Create | Supabase Realtime subscription hook |
| `src/hooks/useSubscriptions.js` | Modify | Add useUsersDetailed hook |
| `src/utils/browserNotifications.js` | Create | Browser Notification API wrapper |
| `src/utils/pdfExport.js` | Create | html2canvas + jspdf PDF export |
| `src/components/Sidebar.jsx` | Modify | Add users + content links, dark mode toggle |
| `src/components/Layout.jsx` | Modify | Connection indicator, notification permission, theme |
| `src/App.jsx` | Modify | Add UsersPage + ContentPage routes |
| `src/pages/UsersPage.jsx` | Create | User management with stats |
| `src/pages/ContentPage.jsx` | Create | Dynamic content management |
| `src/pages/SubscribersPage.jsx` | Modify | Add pagination, confirm, filters, sorting |
| `src/pages/DashboardPage.jsx` | Modify | Add auto-refresh + PDF export button |
| `src/pages/SupportPage.jsx` | Modify | Add Realtime subscription |
| `src/pages/AnalyticsPage.jsx` | Modify | Add PDF export button |

---

### Task 1: Install dependency + Dark Mode CSS

**Files:**
- Modify: `admin-dashboard/src/styles/global.css`

- [ ] **Step 1: Install html2canvas**

```bash
cd admin-dashboard && npm install html2canvas --save
```

- [ ] **Step 2: Add dark mode CSS variables + shared component styles to global.css**

Append after the existing `@media (max-width: 480px)` block at the end of the file:

```css
/* === DARK MODE === */
[data-theme="dark"] {
  --primary: #90caf9;
  --primary-light: #e3f2fd;
  --accent: #ffb74d;
  --accent-light: #ffe0b2;
  --success: #66bb6a;
  --danger: #ef5350;
  --warning: #fdd835;
  --bg: #121212;
  --card: #1e1e1e;
  --text: #e0e0e0;
  --text-secondary: #999;
  --border: #333;
}

[data-theme="dark"] body { background: #121212; color: #e0e0e0; }
[data-theme="dark"] .sidebar { background: linear-gradient(180deg, #0d1b2a 0%, #1b2a4a 100%); }
[data-theme="dark"] input,
[data-theme="dark"] select,
[data-theme="dark"] textarea { background: #2a2a2a; color: #e0e0e0; border-color: #444; }
[data-theme="dark"] th { background: #1b2a4a; }
[data-theme="dark"] td { border-color: #333; }
[data-theme="dark"] tr:hover td { background: #252525; }
[data-theme="dark"] .search-box { background: #2a2a2a; border-color: #444; }
[data-theme="dark"] .search-box input { color: #e0e0e0; }
[data-theme="dark"] .badge-stat { background: #2a2a2a; }
[data-theme="dark"] .welcome-banner { background: linear-gradient(135deg, #0d1b2a 0%, #1b2a4a 60%, #263850 100%); }
[data-theme="dark"] .hamburger-btn { background: #2a2a2a; border-color: #444; color: #e0e0e0; }

.theme-toggle {
  display: flex; align-items: center; gap: 8px;
  padding: 10px 16px; margin: 8px 12px;
  border-radius: 10px; cursor: pointer;
  background: rgba(255,255,255,0.08);
  color: rgba(255,255,255,0.7);
  font-size: 14px; border: none;
  font-family: 'Tajawal'; transition: all 0.2s;
  width: calc(100% - 24px);
}
.theme-toggle:hover { background: rgba(255,255,255,0.15); color: white; }

/* === CONFIRM DIALOG === */
.dialog-overlay {
  position: fixed; inset: 0;
  background: rgba(0,0,0,0.5);
  display: flex; align-items: center; justify-content: center;
  z-index: 200;
}
.dialog-box {
  background: var(--card); border-radius: var(--radius);
  padding: 24px; min-width: 320px; max-width: 440px;
  box-shadow: 0 8px 32px rgba(0,0,0,0.2);
  text-align: center;
}
.dialog-box h3 { font-size: 18px; margin-bottom: 8px; }
.dialog-box p { color: var(--text-secondary); font-size: 14px; margin-bottom: 20px; }
.dialog-actions { display: flex; gap: 8px; justify-content: center; }

/* === STATUS MESSAGE === */
.status-msg {
  padding: 10px 16px; border-radius: 8px;
  font-size: 13px; font-weight: 500;
  margin-bottom: 16px; animation: fadeIn 0.3s;
}
.status-msg.success { background: #e8f5e9; color: #2e7d32; }
.status-msg.error { background: #fce4ec; color: #c62828; }
.status-msg.warning { background: #fff3e0; color: #e65100; }
[data-theme="dark"] .status-msg.success { background: #1b3a1b; color: #66bb6a; }
[data-theme="dark"] .status-msg.error { background: #3a1b1b; color: #ef5350; }
[data-theme="dark"] .status-msg.warning { background: #3a2e1b; color: #ffb74d; }

@keyframes fadeIn { from { opacity: 0; transform: translateY(-8px); } to { opacity: 1; transform: translateY(0); } }

/* === PAGINATION === */
.pagination {
  display: flex; align-items: center; justify-content: center;
  gap: 4px; margin-top: 16px;
}
.pagination button {
  min-width: 36px; height: 36px; border-radius: 8px;
  background: var(--card); border: 1px solid var(--border);
  color: var(--text); font-family: 'Tajawal'; font-size: 13px;
  cursor: pointer; padding: 0 8px;
}
.pagination button:disabled { opacity: 0.4; cursor: default; }
.pagination button.active { background: var(--primary); color: white; border-color: var(--primary); }
[data-theme="dark"] .pagination button.active { background: #1b2a4a; color: #90caf9; }
.pagination .info { font-size: 12px; color: var(--text-secondary); margin: 0 8px; }

/* === CONNECTION INDICATOR === */
.conn-indicator {
  display: flex; align-items: center; gap: 6px;
  font-size: 11px; color: var(--text-secondary);
}
.conn-dot {
  width: 8px; height: 8px; border-radius: 50%;
}
.conn-dot.online { background: #4caf50; }
.conn-dot.offline { background: #f44336; }

/* === CONTENT EDITOR === */
.content-textarea {
  width: 100%; min-height: 120px; padding: 12px;
  font-family: 'Tajawal'; font-size: 14px; line-height: 1.8;
  border: 1px solid var(--border); border-radius: var(--radius);
  resize: vertical; direction: rtl;
}
```

- [ ] **Step 3: Build and verify**

```bash
cd admin-dashboard && npm run build
```

- [ ] **Step 4: Commit**

```bash
git add admin-dashboard/package.json admin-dashboard/package-lock.json admin-dashboard/src/styles/global.css
git commit -m "style: add dark mode, dialog, pagination, status message CSS"
```

---

### Task 2: Shared Components (ConfirmDialog, Pagination, StatusMessage)

**Files:**
- Create: `admin-dashboard/src/components/ConfirmDialog.jsx`
- Create: `admin-dashboard/src/components/Pagination.jsx`
- Create: `admin-dashboard/src/components/StatusMessage.jsx`

- [ ] **Step 1: Create ConfirmDialog.jsx**

```jsx
import { useEffect } from 'react'

export default function ConfirmDialog({ open, title, message, confirmLabel = 'تأكيد', cancelLabel = 'إلغاء', danger = false, onConfirm, onCancel }) {
  useEffect(() => {
    if (open) {
      const handler = (e) => { if (e.key === 'Escape') onCancel() }
      window.addEventListener('keydown', handler)
      return () => window.removeEventListener('keydown', handler)
    }
  }, [open, onCancel])

  if (!open) return null

  return (
    <div className="dialog-overlay" onClick={onCancel}>
      <div className="dialog-box" onClick={e => e.stopPropagation()}>
        <h3>{title}</h3>
        <p>{message}</p>
        <div className="dialog-actions">
          <button className={danger ? 'btn-danger' : 'btn-primary'} onClick={onConfirm}>{confirmLabel}</button>
          <button className="btn-outline" onClick={onCancel}>{cancelLabel}</button>
        </div>
      </div>
    </div>
  )
}
```

- [ ] **Step 2: Create Pagination.jsx**

```jsx
export default function Pagination({ page, totalPages, total, pageSize, onPageChange }) {
  if (totalPages <= 1) return null

  const start = (page - 1) * pageSize + 1
  const end = Math.min(page * pageSize, total)

  const pages = []
  const maxVisible = 5
  let startPage = Math.max(1, page - Math.floor(maxVisible / 2))
  let endPage = Math.min(totalPages, startPage + maxVisible - 1)
  if (endPage - startPage < maxVisible - 1) startPage = Math.max(1, endPage - maxVisible + 1)
  for (let i = startPage; i <= endPage; i++) pages.push(i)

  return (
    <div className="pagination">
      <button disabled={page <= 1} onClick={() => onPageChange(1)}>«</button>
      <button disabled={page <= 1} onClick={() => onPageChange(page - 1)}>‹</button>
      {pages.map(p => (
        <button key={p} className={p === page ? 'active' : ''} onClick={() => onPageChange(p)}>{p}</button>
      ))}
      <button disabled={page >= totalPages} onClick={() => onPageChange(page + 1)}>›</button>
      <button disabled={page >= totalPages} onClick={() => onPageChange(totalPages)}>»</button>
      <span className="info">عرض {start}-{end} من {total}</span>
    </div>
  )
}
```

- [ ] **Step 3: Create StatusMessage.jsx**

```jsx
import { useEffect, useState } from 'react'

export default function StatusMessage({ type = 'success', message, duration = 3000, onDismiss }) {
  const [visible, setVisible] = useState(true)

  useEffect(() => {
    setVisible(true)
    if (duration > 0) {
      const timer = setTimeout(() => {
        setVisible(false)
        if (onDismiss) onDismiss()
      }, duration)
      return () => clearTimeout(timer)
    }
  }, [message, duration, onDismiss])

  if (!message || !visible) return null

  return (
    <div className={`status-msg ${type}`}>
      {type === 'success' && '✅ '}{type === 'error' && '❌ '}{type === 'warning' && '⚠️ '}
      {message}
    </div>
  )
}
```

- [ ] **Step 4: Build and verify**

```bash
cd admin-dashboard && npm run build
```

- [ ] **Step 5: Commit**

```bash
git add admin-dashboard/src/components/ConfirmDialog.jsx admin-dashboard/src/components/Pagination.jsx admin-dashboard/src/components/StatusMessage.jsx
git commit -m "feat: add shared components (ConfirmDialog, Pagination, StatusMessage)"
```

---

### Task 3: Hooks (useTheme, useRealtime) + Browser Notifications Util

**Files:**
- Create: `admin-dashboard/src/hooks/useTheme.js`
- Create: `admin-dashboard/src/hooks/useRealtime.js`
- Create: `admin-dashboard/src/utils/browserNotifications.js`

- [ ] **Step 1: Create useTheme.js**

```javascript
import { useState, useEffect } from 'react'

export function useTheme() {
  const [theme, setTheme] = useState(() => localStorage.getItem('theme') || 'light')

  useEffect(() => {
    document.documentElement.setAttribute('data-theme', theme)
    localStorage.setItem('theme', theme)
  }, [theme])

  const toggle = () => setTheme(prev => prev === 'light' ? 'dark' : 'light')

  return { theme, toggle }
}
```

- [ ] **Step 2: Create useRealtime.js**

```javascript
import { useEffect } from 'react'
import { supabase } from '../supabaseClient'

export function useRealtime(table, event, callback) {
  useEffect(() => {
    const channel = supabase
      .channel(`realtime-${table}`)
      .on('postgres_changes', { event: event || '*', schema: 'public', table }, (payload) => {
        callback(payload)
      })
      .subscribe()

    return () => { supabase.removeChannel(channel) }
  }, [table, event, callback])
}

export function useAutoRefresh(fetchFn, intervalMs = 30000) {
  useEffect(() => {
    const id = setInterval(fetchFn, intervalMs)
    return () => clearInterval(id)
  }, [fetchFn, intervalMs])
}
```

- [ ] **Step 3: Create browserNotifications.js**

```javascript
export function requestNotificationPermission() {
  if ('Notification' in window && Notification.permission === 'default') {
    Notification.requestPermission()
  }
}

export function sendBrowserNotification(title, body, url) {
  if ('Notification' in window && Notification.permission === 'granted') {
    const n = new Notification(title, {
      body,
      icon: '/favicon.ico',
      dir: 'rtl',
      lang: 'ar',
    })
    if (url) {
      n.onclick = () => { window.focus(); window.location.hash = url }
    }
  }
}
```

- [ ] **Step 4: Build and verify**

```bash
cd admin-dashboard && npm run build
```

- [ ] **Step 5: Commit**

```bash
git add admin-dashboard/src/hooks/useTheme.js admin-dashboard/src/hooks/useRealtime.js admin-dashboard/src/utils/browserNotifications.js
git commit -m "feat: add useTheme, useRealtime hooks + browser notifications util"
```

---

### Task 4: PDF Export Utility

**Files:**
- Create: `admin-dashboard/src/utils/pdfExport.js`

- [ ] **Step 1: Create pdfExport.js**

```javascript
import html2canvas from 'html2canvas'

export async function exportToPDF(elementId, filename = 'report') {
  const element = document.getElementById(elementId)
  if (!element) return

  const btn = element.querySelector('[data-no-print]')
  if (btn) btn.style.display = 'none'

  try {
    const canvas = await html2canvas(element, {
      scale: 2,
      useCORS: true,
      backgroundColor: '#ffffff',
      scrollY: -window.scrollY,
    })

    const imgData = canvas.toDataURL('image/png')
    const imgWidth = 210 // A4 width in mm
    const pageHeight = 297 // A4 height in mm
    const imgHeight = (canvas.height * imgWidth) / canvas.width

    // Dynamic import to reduce initial bundle size
    const { jsPDF } = await import('https://cdnjs.cloudflare.com/ajax/libs/jspdf/2.5.1/jspdf.umd.min.js')
    const pdf = new jsPDF('p', 'mm', 'a4')

    let heightLeft = imgHeight
    let position = 0

    pdf.addImage(imgData, 'PNG', 0, position, imgWidth, imgHeight)
    heightLeft -= pageHeight

    while (heightLeft > 0) {
      position = heightLeft - imgHeight
      pdf.addPage()
      pdf.addImage(imgData, 'PNG', 0, position, imgWidth, imgHeight)
      heightLeft -= pageHeight
    }

    pdf.save(`${filename}-${new Date().toISOString().split('T')[0]}.pdf`)
  } finally {
    if (btn) btn.style.display = ''
  }
}

export async function exportElementAsPNG(elementId, filename = 'screenshot') {
  const element = document.getElementById(elementId)
  if (!element) return

  const canvas = await html2canvas(element, { scale: 2, useCORS: true, backgroundColor: '#ffffff' })
  const link = document.createElement('a')
  link.download = `${filename}-${new Date().toISOString().split('T')[0]}.png`
  link.href = canvas.toDataURL()
  link.click()
}
```

- [ ] **Step 2: Build and verify**

```bash
cd admin-dashboard && npm run build
```

- [ ] **Step 3: Commit**

```bash
git add admin-dashboard/src/utils/pdfExport.js
git commit -m "feat: add PDF/PNG export utility using html2canvas"
```

---

### Task 5: useUsersDetailed Hook

**Files:**
- Modify: `admin-dashboard/src/hooks/useSubscriptions.js`

- [ ] **Step 1: Add useUsersDetailed hook after existing useUsers function (after line 59)**

Insert after the closing `}` of `useUsers()`:

```javascript
export function useUsersDetailed() {
  const [users, setUsers] = useState([])
  const [loading, setLoading] = useState(true)
  const [total, setTotal] = useState(0)

  const fetchPage = useCallback(async ({ page = 1, pageSize = 25, search = '' } = {}) => {
    setLoading(true)
    const from = (page - 1) * pageSize
    const to = from + pageSize - 1

    let query = supabase.from('users').select('*', { count: 'exact' })
    if (search) {
      query = query.or(`phone.ilike.%${search}%,name.ilike.%${search}%`)
    }
    const { data: userData, count, error } = await query
      .order('created_at', { ascending: false })
      .range(from, to)

    if (!error && userData) {
      const phones = userData.map(u => u.phone)
      const { data: subs } = await supabase
        .from('subscriptions')
        .select('user_phone, plan, status, end_date')
        .in('user_phone', phones)
        .order('created_at', { ascending: false })

      const subMap = {}
      if (subs) {
        subs.forEach(s => {
          if (!subMap[s.user_phone]) subMap[s.user_phone] = s
        })
      }

      const enriched = userData.map(u => ({
        ...u,
        subscription: subMap[u.phone] || null,
      }))

      setUsers(enriched)
      setTotal(count || 0)
    }
    setLoading(false)
  }, [])

  useEffect(() => { fetchPage() }, [fetchPage])

  return { users, loading, total, fetchPage }
}
```

- [ ] **Step 2: Build and verify**

```bash
cd admin-dashboard && npm run build
```

- [ ] **Step 3: Commit**

```bash
git add admin-dashboard/src/hooks/useSubscriptions.js
git commit -m "feat: add useUsersDetailed hook with pagination and search"
```

---

### Task 6: Update Sidebar + Layout + App.jsx (routing, theme, indicators)

**Files:**
- Modify: `admin-dashboard/src/components/Sidebar.jsx`
- Modify: `admin-dashboard/src/components/Layout.jsx`
- Modify: `admin-dashboard/src/App.jsx`

- [ ] **Step 1: Update Sidebar.jsx — add users and content links + dark mode toggle**

In Sidebar.jsx, add `{ to: '/users', label: 'المستخدمين', icon: '👤' }` to `mainMenuItems` array (after the analytics entry at index 4), and add `{ to: '/content', label: 'إدارة المحتوى', icon: '📝' }` to `managementItems` array (before the settings entry).

Add `useTheme` import and a dark mode toggle button at the bottom of the sidebar nav:

```jsx
import { NavLink } from 'react-router-dom'
import { useTheme } from '../hooks/useTheme'

const mainMenuItems = [
  { to: '/', label: 'الرئيسية', icon: '📊', end: true },
  { to: '/subscribers', label: 'المشتركين', icon: '👥' },
  { to: '/users', label: 'المستخدمين', icon: '👤' },
  { to: '/activate', label: 'تفعيل يدوي', icon: '➕' },
  { to: '/promo-codes', label: 'أكواد الخصم', icon: '🎫' },
  { to: '/analytics', label: 'التحليلات', icon: '📈' },
]

const managementItems = [
  { to: '/notifications', label: 'الإشعارات', icon: '📢', badgeKey: 'notifications' },
  { to: '/audit-log', label: 'سجل النشاط', icon: '📋' },
  { to: '/support', label: 'الدعم الفني', icon: '💬', badgeKey: 'support' },
  { to: '/content', label: 'إدارة المحتوى', icon: '📝' },
  { to: '/platform-settings', label: 'الإعدادات', icon: '⚙️' },
]

export default function Sidebar({ open = false, onClose = () => {}, badges = {} }) {
  const { theme, toggle } = useTheme()

  const handleLinkClick = () => { if (onClose) onClose() }

  const renderNavItem = (item) => (
    <NavLink
      key={item.to}
      to={item.to}
      end={item.end}
      className={({ isActive }) => `nav-item${isActive ? ' active' : ''}`}
      onClick={handleLinkClick}
    >
      <span className="nav-icon">{item.icon}</span>
      <span>{item.label}</span>
      {item.badgeKey && badges[item.badgeKey] > 0 && (
        <span className="nav-badge">{badges[item.badgeKey]}</span>
      )}
    </NavLink>
  )

  return (
    <>
      <div className={`sidebar-overlay${open ? ' show' : ''}`} onClick={onClose}></div>
      <aside className={`sidebar${open ? ' open' : ''}`}>
        <div className="sidebar-brand">
          <div className="logo">🏪</div>
          <div>
            <h2>متجري</h2>
            <small>لوحة التحكم</small>
          </div>
        </div>
        <nav>
          <div className="nav-section">
            <div className="nav-section-label">القائمة الرئيسية</div>
            {mainMenuItems.map(renderNavItem)}
          </div>
          <div className="nav-section">
            <div className="nav-section-label">الإدارة</div>
            {managementItems.map(renderNavItem)}
          </div>
        </nav>
        <button className="theme-toggle" onClick={toggle}>
          <span>{theme === 'light' ? '🌙' : '☀️'}</span>
          <span>{theme === 'light' ? 'الوضع الليلي' : 'الوضع النهاري'}</span>
        </button>
      </aside>
    </>
  )
}
```

- [ ] **Step 2: Update Layout.jsx — add notification permission request**

```jsx
import { useState, useEffect } from 'react'
import Sidebar from './Sidebar'
import { useSupportTickets } from '../hooks/useSubscriptions'
import { requestNotificationPermission } from '../utils/browserNotifications'

export default function Layout({ children }) {
  const [sidebarOpen, setSidebarOpen] = useState(false)
  const { tickets } = useSupportTickets()

  const openTickets = tickets.filter(t => t.status === 'open').length

  useEffect(() => {
    requestNotificationPermission()
    const handler = () => { if (window.innerWidth > 768) setSidebarOpen(false) }
    window.addEventListener('resize', handler)
    return () => window.removeEventListener('resize', handler)
  }, [])

  return (
    <div style={{ display: 'flex' }}>
      <Sidebar
        open={sidebarOpen}
        onClose={() => setSidebarOpen(false)}
        badges={{ support: openTickets }}
      />
      <main className="main-content" style={{
        marginRight: 240,
        padding: '24px 28px',
        width: 'calc(100% - 240px)',
        minHeight: '100vh',
      }}>
        <button
          className="hamburger-btn"
          onClick={() => setSidebarOpen(true)}
          style={{ marginBottom: 12 }}
        >☰</button>
        {children}
      </main>
    </div>
  )
}
```

- [ ] **Step 3: Update App.jsx — add new routes**

Add imports for `UsersPage` and `ContentPage`, then add routes:

```jsx
import { useState } from 'react'
import { BrowserRouter, Routes, Route } from 'react-router-dom'
import Layout from './components/Layout'
import LoginPage from './pages/LoginPage'
import DashboardPage from './pages/DashboardPage'
import SubscribersPage from './pages/SubscribersPage'
import ActivatePage from './pages/ActivatePage'
import PromoCodesPage from './pages/PromoCodesPage'
import AnalyticsPage from './pages/AnalyticsPage'
import SubscriberDetailPage from './pages/SubscriberDetailPage'
import NotificationsPage from './pages/NotificationsPage'
import AuditLogPage from './pages/AuditLogPage'
import SupportPage from './pages/SupportPage'
import PlatformSettingsPage from './pages/PlatformSettingsPage'
import UsersPage from './pages/UsersPage'
import ContentPage from './pages/ContentPage'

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
          <Route path="/subscribers/:phone" element={<SubscriberDetailPage />} />
          <Route path="/activate" element={<ActivatePage />} />
          <Route path="/promo-codes" element={<PromoCodesPage />} />
          <Route path="/analytics" element={<AnalyticsPage />} />
          <Route path="/notifications" element={<NotificationsPage />} />
          <Route path="/audit-log" element={<AuditLogPage />} />
          <Route path="/support" element={<SupportPage />} />
          <Route path="/platform-settings" element={<PlatformSettingsPage />} />
          <Route path="/users" element={<UsersPage />} />
          <Route path="/content" element={<ContentPage />} />
        </Routes>
      </Layout>
    </BrowserRouter>
  )
}
```

- [ ] **Step 4: Build and verify**

```bash
cd admin-dashboard && npm run build
```

Note: Build will fail until UsersPage.jsx and ContentPage.jsx exist. Create placeholder files first if needed, or combine with Task 7+8.

- [ ] **Step 5: Commit**

```bash
git add admin-dashboard/src/components/Sidebar.jsx admin-dashboard/src/components/Layout.jsx admin-dashboard/src/App.jsx
git commit -m "feat: add users + content routes, dark mode toggle, notification permission"
```

---

### Task 7: Create UsersPage

**Files:**
- Create: `admin-dashboard/src/pages/UsersPage.jsx`

- [ ] **Step 1: Create UsersPage.jsx**

```jsx
import { useState, useCallback } from 'react'
import { useUsersDetailed } from '../hooks/useSubscriptions'
import Pagination from '../components/Pagination'
import StatusMessage from '../components/StatusMessage'

const PAGE_SIZE = 25

const planLabels = { free: 'مجانية', pro: 'احترافية', business: 'أعمال' }
const planBadge = { free: 'badge-free', pro: 'badge-pro', business: 'badge-business' }
const statusBadge = { active: 'badge-active', expired: 'badge-expired', cancelled: 'badge-cancelled' }

export default function UsersPage() {
  const { users, loading, total, fetchPage } = useUsersDetailed()
  const [page, setPage] = useState(1)
  const [search, setSearch] = useState('')
  const [msg, setMsg] = useState(null)

  const totalPages = Math.ceil(total / PAGE_SIZE)

  const handleSearch = useCallback((val) => {
    setSearch(val)
    setPage(1)
    fetchPage({ page: 1, pageSize: PAGE_SIZE, search: val })
  }, [fetchPage])

  const handlePageChange = useCallback((p) => {
    setPage(p)
    fetchPage({ page: p, pageSize: PAGE_SIZE, search })
  }, [fetchPage, search])

  const formatDate = (d) => d ? new Date(d).toLocaleDateString('ar-SA') : '—'

  return (
    <div>
      <h1 style={{ fontSize: 24, marginBottom: 24 }}>👤 إدارة المستخدمين</h1>

      {msg && <StatusMessage type={msg.type} message={msg.text} onDismiss={() => setMsg(null)} />}

      <div className="card" style={{ marginBottom: 16 }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: 12, flexWrap: 'wrap' }}>
          <input
            type="text"
            placeholder="بحث بالهاتف أو الاسم..."
            value={search}
            onChange={e => handleSearch(e.target.value)}
            style={{ maxWidth: 280 }}
          />
          <span style={{ color: 'var(--text-secondary)', fontSize: 13, marginRight: 'auto' }}>
            {total} مستخدم
          </span>
        </div>
      </div>

      <div className="card">
        {loading ? (
          <p style={{ textAlign: 'center', padding: 40, color: 'var(--text-secondary)' }}>جاري التحميل...</p>
        ) : users.length === 0 ? (
          <p style={{ textAlign: 'center', padding: 40, color: 'var(--text-secondary)' }}>لا يوجد مستخدمين</p>
        ) : (
          <>
            <table>
              <thead>
                <tr>
                  <th>الهاتف</th>
                  <th>الاسم</th>
                  <th>الدور</th>
                  <th>الاشتراك</th>
                  <th>الحالة</th>
                  <th>تاريخ التسجيل</th>
                </tr>
              </thead>
              <tbody>
                {users.map(u => (
                  <tr key={u.phone || u.id}>
                    <td style={{ fontFamily: 'monospace' }}>{u.phone}</td>
                    <td>{u.name || '—'}</td>
                    <td>{u.role || 'SUPER_ADMIN'}</td>
                    <td>
                      {u.subscription ? (
                        <span className={`badge ${planBadge[u.subscription.plan] || ''}`}>
                          {planLabels[u.subscription.plan] || u.subscription.plan}
                        </span>
                      ) : (
                        <span style={{ color: 'var(--text-secondary)', fontSize: 12 }}>بدون اشتراك</span>
                      )}
                    </td>
                    <td>
                      {u.subscription ? (
                        <span className={`badge ${statusBadge[u.subscription.status] || ''}`}>
                          {u.subscription.status === 'active' ? 'نشط' : u.subscription.status === 'expired' ? 'منتهي' : 'ملغي'}
                        </span>
                      ) : '—'}
                    </td>
                    <td>{formatDate(u.created_at)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
            <Pagination page={page} totalPages={totalPages} total={total} pageSize={PAGE_SIZE} onPageChange={handlePageChange} />
          </>
        )}
      </div>
    </div>
  )
}
```

- [ ] **Step 2: Build and verify**

```bash
cd admin-dashboard && npm run build
```

- [ ] **Step 3: Commit**

```bash
git add admin-dashboard/src/pages/UsersPage.jsx
git commit -m "feat: add UsersPage with pagination and search"
```

---

### Task 8: Create ContentPage

**Files:**
- Create: `admin-dashboard/src/pages/ContentPage.jsx`

- [ ] **Step 1: Create ContentPage.jsx**

```jsx
import { useState, useEffect } from 'react'
import { usePlatformSettings } from '../hooks/useSubscriptions'
import StatusMessage from '../components/StatusMessage'

const contentFields = [
  { key: 'welcome_message', label: 'رسالة الترحيب', desc: 'تظهر للمستخدم الجديد عند أول استخدام' },
  { key: 'terms_of_service', label: 'شروط الاستخدام', desc: 'الشروط والأحكام لاستخدام التطبيق' },
  { key: 'privacy_policy', label: 'سياسة الخصوصية', desc: 'كيف يتم التعامل مع بيانات المستخدم' },
  { key: 'renewal_template', label: 'قالب إشعار التجديد', desc: 'يُستخدم {name} للاسم و{date} للتاريخ' },
  { key: 'offer_template', label: 'قالب إشعار العروض', desc: 'يُستخدم {discount} لنسبة الخصم' },
]

export default function ContentPage() {
  const { settings, loading, updateSetting } = usePlatformSettings()
  const [content, setContent] = useState({})
  const [msg, setMsg] = useState(null)
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    if (settings.content) {
      setContent(settings.content)
    }
  }, [settings.content])

  const handleChange = (key, value) => {
    setContent(prev => ({ ...prev, [key]: value }))
  }

  const handleSave = async () => {
    setSaving(true)
    try {
      await updateSetting('content', content)
      setMsg({ type: 'success', text: 'تم حفظ المحتوى بنجاح' })
    } catch {
      setMsg({ type: 'error', text: 'فشل في حفظ المحتوى' })
    }
    setSaving(false)
  }

  if (loading) return <p style={{ textAlign: 'center', padding: 60 }}>جاري التحميل...</p>

  return (
    <div>
      <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: 24 }}>
        <h1 style={{ fontSize: 24 }}>📝 إدارة المحتوى</h1>
        <button className="btn-primary" onClick={handleSave} disabled={saving}>
          {saving ? 'جاري الحفظ...' : '💾 حفظ التغييرات'}
        </button>
      </div>

      {msg && <StatusMessage type={msg.type} message={msg.text} onDismiss={() => setMsg(null)} />}

      {contentFields.map(field => (
        <div className="card" key={field.key} style={{ marginBottom: 16 }}>
          <div style={{ marginBottom: 8 }}>
            <h3 style={{ fontSize: 16, fontWeight: 700 }}>{field.label}</h3>
            <p style={{ fontSize: 12, color: 'var(--text-secondary)' }}>{field.desc}</p>
          </div>
          <textarea
            className="content-textarea"
            value={content[field.key] || ''}
            onChange={e => handleChange(field.key, e.target.value)}
            placeholder={`أدخل ${field.label}...`}
          />
        </div>
      ))}
    </div>
  )
}
```

- [ ] **Step 2: Build and verify**

```bash
cd admin-dashboard && npm run build
```

- [ ] **Step 3: Commit**

```bash
git add admin-dashboard/src/pages/ContentPage.jsx
git commit -m "feat: add ContentPage for dynamic text management"
```

---

### Task 9: Improve SubscribersPage (pagination, confirm, sorting, status messages)

**Files:**
- Modify: `admin-dashboard/src/pages/SubscribersPage.jsx`

- [ ] **Step 1: Rewrite SubscribersPage.jsx with pagination, confirm dialogs, sortable columns, auto-dismiss messages, and date filters**

This is a full rewrite of the file. The new version must:

1. Import `Pagination`, `ConfirmDialog`, `StatusMessage` from components
2. Add state: `page`, `sortCol`, `sortDir`, `dateFrom`, `dateTo`, `confirmAction`
3. Client-side pagination (PAGE_SIZE=25) on filtered+sorted data
4. Sortable columns: click header to toggle asc/desc
5. Date range filter: from/to inputs
6. ConfirmDialog before delete and status changes
7. StatusMessage with auto-dismiss
8. Keep all existing functionality (search, status filter, plan filter, bulk ops, CSV export)

The implementer should read the current `SubscribersPage.jsx` first, then rewrite it incorporating:
- `const PAGE_SIZE = 25`
- Sort logic: `filtered.sort((a,b) => ...)` based on `sortCol`/`sortDir`
- Pagination: `paginated = sorted.slice((page-1)*PAGE_SIZE, page*PAGE_SIZE)`
- ConfirmDialog: `confirmAction` state `{ type, data, message }`, render at bottom
- StatusMessage: `msg` state `{ type, text }`, render at top
- Date filter: `dateFrom`/`dateTo` inputs, filter by `created_at`

The implementer should use the existing `useSubscriptions` hook (no server-side pagination needed since data is already loaded client-side).

- [ ] **Step 2: Build and verify**

```bash
cd admin-dashboard && npm run build
```

- [ ] **Step 3: Commit**

```bash
git add admin-dashboard/src/pages/SubscribersPage.jsx
git commit -m "feat: improve SubscribersPage with pagination, sorting, confirm dialogs"
```

---

### Task 10: Add Realtime to SupportPage + Auto-refresh to DashboardPage

**Files:**
- Modify: `admin-dashboard/src/pages/SupportPage.jsx`
- Modify: `admin-dashboard/src/pages/DashboardPage.jsx`

- [ ] **Step 1: Add Realtime subscription to SupportPage**

At top of SupportPage, add imports:
```javascript
import { useRealtime } from '../hooks/useRealtime'
import { sendBrowserNotification } from '../utils/browserNotifications'
```

Inside the component function, after the existing hooks, add:
```javascript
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
}, [refetch, selected])

useRealtime('support_tickets', 'INSERT', handleRealtimeTicket)
useRealtime('support_messages', 'INSERT', handleRealtimeMessage)
```

`fetchMessages` is the existing function that loads messages for the selected ticket. `selected` and `refetch` are existing state/functions in SupportPage.

- [ ] **Step 2: Add auto-refresh to DashboardPage**

At top of DashboardPage, add import:
```javascript
import { useAutoRefresh } from '../hooks/useRealtime'
```

Inside the component, after `const { subscriptions, loading, stats, refetch } = useSubscriptions()`, add:
```javascript
useAutoRefresh(refetch, 30000)
```

This refreshes dashboard data every 30 seconds.

- [ ] **Step 3: Add PDF export button to DashboardPage**

Add import:
```javascript
import { exportToPDF } from '../utils/pdfExport'
```

Wrap the main dashboard content in a div with id:
```jsx
<div id="dashboard-content">
  {/* existing dashboard content */}
</div>
```

Add a button before the welcome banner (data-no-print to hide during capture):
```jsx
<div style={{ display: 'flex', justifyContent: 'flex-end', marginBottom: 12 }}>
  <button data-no-print className="btn-outline" onClick={() => exportToPDF('dashboard-content', 'dashboard-report')}>
    📄 تصدير PDF
  </button>
</div>
```

- [ ] **Step 4: Add PDF export to AnalyticsPage similarly**

Same pattern: wrap content in `id="analytics-content"`, add export button.

- [ ] **Step 5: Build and verify**

```bash
cd admin-dashboard && npm run build
```

- [ ] **Step 6: Commit**

```bash
git add admin-dashboard/src/pages/SupportPage.jsx admin-dashboard/src/pages/DashboardPage.jsx admin-dashboard/src/pages/AnalyticsPage.jsx
git commit -m "feat: add realtime support, auto-refresh dashboard, PDF export"
```

---

### Task 11: Final Build + Verify

- [ ] **Step 1: Production build**

```bash
cd admin-dashboard && npm run build
```

- [ ] **Step 2: Run dev server and test**

```bash
cd admin-dashboard && npm run dev
```

Verify in browser at `http://localhost:3000`:
- Dashboard loads with auto-refresh indicator
- Dark mode toggle works
- `/users` page shows users with pagination
- `/content` page shows content editor
- `/subscribers` has pagination + sorting + confirm dialog
- Support page shows realtime updates
- PDF export buttons work

- [ ] **Step 3: Final commit**

```bash
git add .
git commit -m "feat: complete admin dashboard improvements (7 enhancements)"
```
