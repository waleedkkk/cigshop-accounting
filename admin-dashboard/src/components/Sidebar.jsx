import { NavLink } from 'react-router-dom'
import { useTheme } from '../hooks/useTheme'
import { supabase } from '../supabaseClient'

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
  { to: '/crash-reports', label: 'تقارير الأخطاء', icon: '🐛', badgeKey: 'crashes' },
  { to: '/content', label: 'إدارة المحتوى', icon: '📝' },
  { to: '/feature-flags', label: 'التحكم بالميزات', icon: '🎛️' },
  { to: '/platform-settings', label: 'الإعدادات', icon: '⚙️' },
]

export default function Sidebar({ open = false, onClose = () => {}, badges = {} }) {
  const { theme, toggle } = useTheme()

  const handleLinkClick = () => { if (onClose) onClose() }

  const handleLogout = async () => {
    if (onClose) onClose()
    await supabase.auth.signOut()
  }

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
        <button className="theme-toggle" onClick={handleLogout} type="button">
          <span>🚪</span>
          <span>تسجيل الخروج</span>
        </button>
      </aside>
    </>
  )
}
