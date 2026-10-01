import { useSubscriptions } from '../hooks/useSubscriptions'
import { LineChart, Line, XAxis, YAxis, Tooltip, ResponsiveContainer } from 'recharts'
import { exportToPDF } from '../utils/pdfExport'

export default function AnalyticsPage() {
  const { subscriptions, loading, stats } = useSubscriptions()
  if (loading) return <p>جاري التحميل...</p>

  const growth = Array.from({ length: 12 }, (_, i) => {
    const d = new Date(); d.setMonth(d.getMonth() - (11 - i))
    const month = d.toLocaleDateString('ar', { month: 'short', year: '2-digit' })
    const count = subscriptions.filter(s => {
      const sd = new Date(s.created_at)
      return sd.getMonth() === d.getMonth() && sd.getFullYear() === d.getFullYear()
    }).length
    return { month, count }
  })

  const now = new Date()
  const expiredThisMonth = subscriptions.filter(s => {
    if (s.status !== 'expired' || !s.end_date) return false
    const d = new Date(s.end_date)
    return d.getMonth() === now.getMonth() && d.getFullYear() === now.getFullYear()
  }).length
  const churnRate = stats.active > 0 ? Math.round((expiredThisMonth / (stats.active + expiredThisMonth)) * 100) : 0

  const avgPayment = stats.total > 0 ? stats.revenue / stats.total : 0
  const expectedRevenue = Math.round(stats.active * avgPayment)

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
    <div id="analytics-content">
      <div style={{ display: 'flex', justifyContent: 'flex-end', marginBottom: 12 }}>
        <button data-no-print className="btn-outline" onClick={() => exportToPDF('analytics-content', 'analytics-report')}>
          📄 تصدير PDF
        </button>
      </div>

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
