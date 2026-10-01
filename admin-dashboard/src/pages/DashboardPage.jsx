import { useSubscriptions, useUsers, useAuditLogRecent, useSupportTickets } from '../hooks/useSubscriptions'
import { AreaChart, Area, LineChart, Line, PieChart, Pie, Cell, XAxis, YAxis, Tooltip, ResponsiveContainer } from 'recharts'
import { useAutoRefresh } from '../hooks/useRealtime'
import { exportToPDF } from '../utils/pdfExport'

function timeAgo(dateStr) {
  const diff = Date.now() - new Date(dateStr).getTime()
  const mins = Math.floor(diff / 60000)
  if (mins < 1) return 'الآن'
  if (mins < 60) return `منذ ${mins} دقيقة`
  const hours = Math.floor(mins / 60)
  if (hours < 24) return `منذ ${hours} ساعة`
  const days = Math.floor(hours / 24)
  return `منذ ${days} يوم`
}

export default function DashboardPage() {
  const { subscriptions, loading, stats, refetch } = useSubscriptions()
  const { users } = useUsers()
  const recentLogs = useAuditLogRecent()
  const { tickets } = useSupportTickets()

  useAutoRefresh(refetch, 30000)

  if (loading) return <div style={{ textAlign: 'center', padding: 60 }}>جاري التحميل...</div>

  const conversionRate = stats.total ? Math.round(((stats.pro + stats.business) / stats.total) * 100) : 0
  const openTickets = tickets.filter(t => t.status === 'open').length

  // Revenue data by month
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

  // Subscriber growth by month
  const growthData = Array.from({ length: 6 }, (_, i) => {
    const d = new Date()
    d.setMonth(d.getMonth() - (5 - i))
    const month = d.toLocaleDateString('ar', { month: 'short' })
    const count = subscriptions
      .filter(s => {
        const sd = new Date(s.created_at)
        return sd.getMonth() === d.getMonth() && sd.getFullYear() === d.getFullYear()
      }).length
    return { month, count }
  })

  // Plan distribution data
  const planData = [
    { name: 'مجانية', value: stats.free, color: '#1565c0' },
    { name: 'احترافية', value: stats.pro, color: '#7b1fa2' },
    { name: 'أعمال', value: stats.business, color: '#f57f17' },
  ]

  // Top subscribers by amount_paid
  const topSubscribers = [...subscriptions]
    .sort((a, b) => (Number(b.amount_paid) || 0) - (Number(a.amount_paid) || 0))
    .slice(0, 5)

  const planLabels = { free: 'مجانية', pro: 'احترافية', business: 'أعمال' }
  
  const getPlanBadgeStyle = (plan) => {
    if (plan === 'pro') return { backgroundColor: '#f3e5f5', color: '#7b1fa2' }
    if (plan === 'business') return { backgroundColor: '#fff8e1', color: '#f57f17' }
    return { backgroundColor: '#e3f2fd', color: '#1565c0' }
  }

  const getActivityDotColor = (action) => {
    if (action.includes('تفعيل') || action.includes('إنشاء')) return '#4caf50'
    if (action.includes('تمديد')) return '#ffb74d'
    if (action.includes('انتهاء') || action.includes('حذف')) return '#f44336'
    return '#2196f3'
  }

  const totalRevenue = stats.revenue
  const revenueChange = stats.revenueThisMonth > 0 ? '+12%' : '0%'

  return (
    <div id="dashboard-content">
      <div style={{ display: 'flex', justifyContent: 'flex-end', marginBottom: 12 }}>
        <button data-no-print className="btn-outline" onClick={() => exportToPDF('dashboard-content', 'dashboard-report')}>
          📄 تصدير PDF
        </button>
      </div>

      {/* Row 1: Welcome Banner */}
      <div className="welcome-banner">
        <h2>مرحباً بك، المدير 👋</h2>
        <p>إليك ملخص أداء تطبيقك</p>
        <div className="banner-stats">
          <div className="banner-stat">
            <div className="label">إجمالي الإيرادات</div>
            <div className="value">₪ {stats.revenue.toLocaleString()}</div>
          </div>
          <div className="banner-stat">
            <div className="label">دخل هذا الشهر</div>
            <div className="value" style={{ color: '#4caf50' }}>₪ {stats.revenueThisMonth.toLocaleString()}</div>
          </div>
          <div className="banner-stat">
            <div className="label">معدل التحويل</div>
            <div className="value" style={{ color: '#ffb74d' }}>{conversionRate}%</div>
          </div>
        </div>
      </div>

      {/* Row 2: Revenue Chart + Plan Donut */}
      <div className="grid-2-1 mt">
        <div className="card">
          <div className="card-header">
            <div>
              <h3>الإيرادات الشهرية</h3>
              <p style={{ fontSize: 12, color: 'var(--text-secondary)', margin: 0 }}>آخر 6 أشهر</p>
            </div>
          </div>
          <div style={{ fontSize: 28, fontWeight: 'bold', margin: '16px 0' }}>
            ₪ {totalRevenue.toLocaleString()}
            <span style={{ fontSize: 14, color: '#4caf50', marginRight: 8 }}>{revenueChange}</span>
          </div>
          <ResponsiveContainer width="100%" height={200}>
            <AreaChart data={last6Months}>
              <defs>
                <linearGradient id="colorRevenue" x1="0" y1="0" x2="0" y2="1">
                  <stop offset="5%" stopColor="#1b2a4a" stopOpacity={0.3}/>
                  <stop offset="95%" stopColor="#1b2a4a" stopOpacity={0}/>
                </linearGradient>
              </defs>
              <XAxis dataKey="month" stroke="#888" />
              <YAxis stroke="#888" />
              <Tooltip formatter={(v) => `₪ ${v.toLocaleString()}`} />
              <Area type="monotone" dataKey="revenue" stroke="#1b2a4a" fill="url(#colorRevenue)" />
            </AreaChart>
          </ResponsiveContainer>
        </div>

        <div className="card">
          <h3 style={{ marginBottom: 16 }}>توزيع الباقات</h3>
          <div className="donut-container">
            <ResponsiveContainer width="100%" height={180}>
              <PieChart>
                <Pie 
                  data={planData} 
                  dataKey="value" 
                  cx="50%" 
                  cy="50%" 
                  innerRadius={60} 
                  outerRadius={80}
                >
                  {planData.map((entry, i) => (
                    <Cell key={i} fill={entry.color} />
                  ))}
                </Pie>
                <Tooltip />
              </PieChart>
            </ResponsiveContainer>
            <div className="donut-center">
              <div style={{ fontSize: 24, fontWeight: 'bold' }}>{stats.total}</div>
              <div style={{ fontSize: 12, color: 'var(--text-secondary)' }}>إجمالي</div>
            </div>
          </div>
          <div className="chart-legend">
            <div className="legend-item">
              <span className="legend-dot" style={{ backgroundColor: '#1565c0' }}></span>
              <span>مجانية ({stats.free})</span>
            </div>
            <div className="legend-item">
              <span className="legend-dot" style={{ backgroundColor: '#7b1fa2' }}></span>
              <span>احترافية ({stats.pro})</span>
            </div>
            <div className="legend-item">
              <span className="legend-dot" style={{ backgroundColor: '#f57f17' }}></span>
              <span>أعمال ({stats.business})</span>
            </div>
          </div>
        </div>
      </div>

      {/* Row 3: 4 Badge Stats */}
      <div className="badge-stats mt">
        <div className="badge-stat">
          <span className="emoji">💎</span>
          <div className="text">
            <div className="val">{stats.pro + stats.business}</div>
            <div className="lbl">مشتركين مدفوع</div>
          </div>
        </div>
        <div className="badge-stat">
          <span className="emoji">👥</span>
          <div className="text">
            <div className="val">{users.length}</div>
            <div className="lbl">إجمالي المستخدمين</div>
          </div>
        </div>
        <div className="badge-stat">
          <span className="emoji">📱</span>
          <div className="text">
            <div className="val">{openTickets}</div>
            <div className="lbl">تذاكر مفتوحة</div>
          </div>
        </div>
        <div className="badge-stat">
          <span className="emoji">📈</span>
          <div className="text">
            <div className="val">{stats.newThisMonth}</div>
            <div className="lbl">جدد هذا الشهر</div>
          </div>
        </div>
      </div>

      {/* Row 4: Growth + Income/Expense + Performance */}
      <div className="grid-3 mt">
        <div className="card">
          <h3 style={{ marginBottom: 16 }}>نمو المشتركين</h3>
          <ResponsiveContainer width="100%" height={150}>
            <AreaChart data={growthData}>
              <defs>
                <linearGradient id="colorGrowth" x1="0" y1="0" x2="0" y2="1">
                  <stop offset="5%" stopColor="#4caf50" stopOpacity={0.3}/>
                  <stop offset="95%" stopColor="#4caf50" stopOpacity={0}/>
                </linearGradient>
              </defs>
              <XAxis dataKey="month" stroke="#888" fontSize={12} />
              <YAxis stroke="#888" fontSize={12} />
              <Tooltip />
              <Area type="monotone" dataKey="count" stroke="#4caf50" fill="url(#colorGrowth)" />
            </AreaChart>
          </ResponsiveContainer>
        </div>

        <div className="card">
          <h3 style={{ marginBottom: 16 }}>الدخل والمصروفات</h3>
          <div style={{ marginBottom: 12 }}>
            <div style={{ fontSize: 12, color: 'var(--text-secondary)' }}>الدخل</div>
            <div style={{ fontSize: 20, fontWeight: 'bold', color: '#4caf50' }}>
              ₪ {stats.revenueThisMonth.toLocaleString()}
            </div>
            <ResponsiveContainer width="100%" height={60}>
              <LineChart data={last6Months}>
                <Line type="monotone" dataKey="revenue" stroke="#4caf50" strokeWidth={2} dot={false} />
              </LineChart>
            </ResponsiveContainer>
          </div>
          <div>
            <div style={{ fontSize: 12, color: 'var(--text-secondary)' }}>المصروفات</div>
            <div style={{ fontSize: 20, fontWeight: 'bold', color: '#f44336' }}>₪ 0</div>
          </div>
        </div>

        <div className="card">
          <h3 style={{ marginBottom: 16 }}>مؤشرات الأداء</h3>
          <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
            <div>
              <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: 12, marginBottom: 4 }}>
                <span>نشط</span>
                <span style={{ fontWeight: 'bold' }}>{stats.active}</span>
              </div>
              <div className="progress-bar">
                <div className="progress-fill" style={{ width: `${stats.total ? (stats.active / stats.total * 100) : 0}%`, backgroundColor: '#4caf50' }}></div>
              </div>
            </div>
            <div>
              <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: 12, marginBottom: 4 }}>
                <span>منتهي</span>
                <span style={{ fontWeight: 'bold' }}>{stats.expired}</span>
              </div>
              <div className="progress-bar">
                <div className="progress-fill" style={{ width: `${stats.total ? (stats.expired / stats.total * 100) : 0}%`, backgroundColor: '#f44336' }}></div>
              </div>
            </div>
            <div>
              <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: 12, marginBottom: 4 }}>
                <span>معدل التحويل</span>
                <span style={{ fontWeight: 'bold' }}>{conversionRate}%</span>
              </div>
              <div className="progress-bar">
                <div className="progress-fill" style={{ width: `${conversionRate}%`, backgroundColor: '#2196f3' }}></div>
              </div>
            </div>
          </div>
        </div>
      </div>

      {/* Row 5: Activity Feed + Top Subscribers */}
      <div className="grid-2 mt">
        <div className="card">
          <h3 style={{ marginBottom: 16 }}>آخر النشاطات</h3>
          <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
            {recentLogs && recentLogs.length > 0 ? (
              recentLogs.slice(0, 8).map(log => (
                <div key={log.id} className="activity-item">
                  <span className="activity-dot" style={{ backgroundColor: getActivityDotColor(log.action) }}></span>
                  <div className="activity-text">
                    <div>{log.action}</div>
                    <div style={{ fontSize: 12, color: 'var(--text-secondary)' }}>
                      {log.admin_name} • {log.target_phone || '—'}
                    </div>
                  </div>
                  <div className="activity-time">{timeAgo(log.created_at)}</div>
                </div>
              ))
            ) : (
              <div style={{ textAlign: 'center', color: 'var(--text-secondary)', padding: 20 }}>
                لا توجد نشاطات حديثة
              </div>
            )}
          </div>
        </div>

        <div className="card">
          <h3 style={{ marginBottom: 16 }}>أعلى المشتركين قيمة</h3>
          <table style={{ width: '100%', fontSize: 14 }}>
            <thead>
              <tr style={{ borderBottom: '1px solid var(--border)', textAlign: 'right' }}>
                <th style={{ padding: '8px 0', fontWeight: 500, color: 'var(--text-secondary)' }}>#</th>
                <th style={{ padding: '8px 0', fontWeight: 500, color: 'var(--text-secondary)' }}>الاسم</th>
                <th style={{ padding: '8px 0', fontWeight: 500, color: 'var(--text-secondary)' }}>الباقة</th>
                <th style={{ padding: '8px 0', fontWeight: 500, color: 'var(--text-secondary)' }}>القيمة</th>
              </tr>
            </thead>
            <tbody>
              {topSubscribers.map((sub, idx) => (
                <tr key={sub.id} style={{ borderBottom: '1px solid var(--border)' }}>
                  <td style={{ padding: '12px 0' }}>{idx + 1}</td>
                  <td style={{ padding: '12px 0' }}>{sub.user_name || '—'}</td>
                  <td style={{ padding: '12px 0' }}>
                    <span style={{
                      padding: '4px 8px',
                      borderRadius: 4,
                      fontSize: 12,
                      fontWeight: 500,
                      ...getPlanBadgeStyle(sub.plan)
                    }}>
                      {planLabels[sub.plan]}
                    </span>
                  </td>
                  <td style={{ padding: '12px 0', fontWeight: 'bold', color: '#4caf50' }}>
                    ₪ {Number(sub.amount_paid || 0).toLocaleString()}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>

      {/* Row 6: Quick Summary */}
      <div className="grid-3 mt">
        <div className="card" style={{ textAlign: 'center' }}>
          <div style={{ fontSize: 32, fontWeight: 'bold', color: '#4caf50' }}>{stats.active}</div>
          <div style={{ fontSize: 14, color: 'var(--text-secondary)', marginTop: 8 }}>نشط</div>
        </div>
        <div className="card" style={{ textAlign: 'center' }}>
          <div style={{ fontSize: 32, fontWeight: 'bold', color: '#f44336' }}>{stats.expired}</div>
          <div style={{ fontSize: 14, color: 'var(--text-secondary)', marginTop: 8 }}>منتهي</div>
        </div>
        <div className="card" style={{ textAlign: 'center' }}>
          <div style={{ fontSize: 32, fontWeight: 'bold', color: '#ffb74d' }}>{stats.cancelled}</div>
          <div style={{ fontSize: 14, color: 'var(--text-secondary)', marginTop: 8 }}>ملغي</div>
        </div>
      </div>
    </div>
  )
}
