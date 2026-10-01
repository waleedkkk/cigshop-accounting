export default function StatsCard({ icon, label, value, sub, color = 'var(--primary)', change, changeDir }) {
  return (
    <div className="card" style={{ display: 'flex', alignItems: 'center', gap: 16 }}>
      <div style={{
        width: 48, height: 48, borderRadius: 12,
        background: color + '15',
        display: 'flex', alignItems: 'center', justifyContent: 'center',
        fontSize: 22,
      }}>
        {icon}
      </div>
      <div>
        <div style={{ fontSize: 12, color: 'var(--text-secondary)' }}>{label}</div>
        <div style={{ fontSize: 22, fontWeight: 800, color }}>{value}</div>
        {change && (
          <div style={{ fontSize: 11, color: changeDir === 'up' ? 'var(--success)' : 'var(--danger)', marginTop: 2 }}>
            {changeDir === 'up' ? '↑' : '↓'} {change}
          </div>
        )}
        {sub && <div style={{ fontSize: 12, color: 'var(--text-secondary)', marginTop: 2 }}>{sub}</div>}
      </div>
    </div>
  )
}
