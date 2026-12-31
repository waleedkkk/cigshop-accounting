import { useEffect, useState } from 'react'
import { BrowserRouter, Routes, Route } from 'react-router-dom'
import { supabase } from './supabaseClient'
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
import FeatureFlagsPage from './pages/FeatureFlagsPage'
import CrashReportsPage from './pages/CrashReportsPage'
import MerchantPortalApp from './pages/portal/MerchantPortalApp'


export default function App() {
  const isPortalRoute = typeof window !== 'undefined' && window.location.pathname.startsWith('/portal')
  if (isPortalRoute) {
    return <MerchantPortalApp />
  }

  return <AdminDashboardApp />
}

function AdminDashboardApp() {
  const [session, setSession] = useState(null)
  const [checkingAuth, setCheckingAuth] = useState(true)

  useEffect(() => {
    let active = true

    const verifyAdminSession = async (currentSession) => {
      if (!currentSession) {
        if (active) {
          setSession(null)
          setCheckingAuth(false)
        }
        return
      }

      try {
        const { data: isAdmin, error } = await supabase.rpc('is_platform_admin')
        if (!active) return
        if (error || isAdmin !== true) {
          await supabase.auth.signOut()
          if (active) setSession(null)
        } else {
          setSession(currentSession)
        }
      } catch {
        if (!active) return
        await supabase.auth.signOut().catch(() => {})
        if (active) setSession(null)
      } finally {
        if (active) setCheckingAuth(false)
      }
    }

    supabase.auth.getSession().then(({ data: { session: initialSession } }) => {
      verifyAdminSession(initialSession)
    })

    const { data: { subscription } } = supabase.auth.onAuthStateChange((_event, nextSession) => {
      if (!nextSession) {
        if (active) {
          setSession(null)
          setCheckingAuth(false)
        }
        return
      }
      setTimeout(() => {
        if (active) verifyAdminSession(nextSession)
      }, 0)
    })

    return () => {
      active = false
      subscription.unsubscribe()
    }
  }, [])

  if (checkingAuth) {
    return (
      <div style={{
        minHeight: '100vh',
        display: 'flex',
        alignItems: 'center',
        justifyContent: 'center',
        color: 'var(--text-secondary)',
        fontSize: 16,
      }}>
        جاري التحقق من الجلسة...
      </div>
    )
  }

  if (!session) {
    return <LoginPage onLogin={(nextSession) => setSession(nextSession)} />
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
          <Route path="/feature-flags" element={<FeatureFlagsPage />} />
          <Route path="/crash-reports" element={<CrashReportsPage />} />

        </Routes>
      </Layout>
    </BrowserRouter>
  )
}
