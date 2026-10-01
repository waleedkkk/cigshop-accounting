import { useState, useEffect } from 'react'
import Sidebar from './Sidebar'
import { useSupportTickets } from '../hooks/useSubscriptions'
import { supabase } from '../supabaseClient'
import { requestNotificationPermission, sendBrowserNotification } from '../utils/browserNotifications'

export default function Layout({ children }) {
  const [sidebarOpen, setSidebarOpen] = useState(false)
  const { tickets, refetch } = useSupportTickets()
  const [crashCount, setCrashCount] = useState(0)

  const openTickets = tickets.filter(t => t.status === 'مفتوح').length

  useEffect(() => {
    requestNotificationPermission()
    const handler = () => { if (window.innerWidth > 768) setSidebarOpen(false) }
    window.addEventListener('resize', handler)
    // Fetch new crash reports count
    supabase.from('crash_reports').select('id', { count: 'exact', head: true }).eq('status', 'new')
      .then(({ count }) => setCrashCount(count || 0))

    // Realtime: new support ticket
    const ticketSub = supabase.channel('layout-support-tickets')
      .on('postgres_changes', { event: 'INSERT', schema: 'public', table: 'support_tickets' }, (payload) => {
        sendBrowserNotification('تذكرة دعم جديدة', payload.new.subject || 'تذكرة جديدة', '/support')
        refetch()
      })
      .subscribe()

    // Realtime: new support message from user
    const msgSub = supabase.channel('layout-support-messages')
      .on('postgres_changes', { event: 'INSERT', schema: 'public', table: 'support_messages' }, (payload) => {
        if (payload.new.sender !== 'admin') {
          sendBrowserNotification('رسالة دعم جديدة', payload.new.body || '', '/support')
          refetch()
        }
      })
      .subscribe()

    // Realtime: new crash report
    const crashSub = supabase.channel('layout-crash-reports')
      .on('postgres_changes', { event: 'INSERT', schema: 'public', table: 'crash_reports' }, () => {
        setCrashCount(prev => prev + 1)
      })
      .subscribe()

    return () => {
      window.removeEventListener('resize', handler)
      supabase.removeChannel(ticketSub)
      supabase.removeChannel(msgSub)
      supabase.removeChannel(crashSub)
    }
  }, [refetch])

  return (
    <div style={{ display: 'flex' }}>
      <Sidebar
        open={sidebarOpen}
        onClose={() => setSidebarOpen(false)}
        badges={{ support: openTickets, crashes: crashCount }}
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
