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
import FeatureFlagsPage from './pages/FeatureFlagsPage'
import CrashReportsPage from './pages/CrashReportsPage'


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
          <Route path="/feature-flags" element={<FeatureFlagsPage />} />
          <Route path="/crash-reports" element={<CrashReportsPage />} />

        </Routes>
      </Layout>
    </BrowserRouter>
  )
}
