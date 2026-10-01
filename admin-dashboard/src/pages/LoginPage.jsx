import { useState } from 'react'
import { supabase } from '../supabaseClient'

const ADMIN_PASSWORD_DEFAULT = 'cigshop2026'

export default function LoginPage({ onLogin }) {
  const [password, setPassword] = useState('')
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)

  const handleSubmit = async (e) => {
    e.preventDefault()
    setLoading(true)
    try {
      const { data } = await supabase
        .from('platform_settings')
        .select('value')
        .eq('key', 'admin_password')
        .single()
      const stored = data?.value
        ? (typeof data.value === 'string' && data.value.startsWith('"')
            ? JSON.parse(data.value)
            : data.value)
        : ADMIN_PASSWORD_DEFAULT
      if (password === stored) {
        localStorage.setItem('admin_auth', 'true')
        onLogin()
      } else {
        setError('كلمة المرور غير صحيحة')
      }
    } catch {
      // fallback to default if DB unreachable
      if (password === ADMIN_PASSWORD_DEFAULT) {
        localStorage.setItem('admin_auth', 'true')
        onLogin()
      } else {
        setError('كلمة المرور غير صحيحة')
      }
    }
    setLoading(false)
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

        <button type="submit" className="btn-primary" style={{ width: '100%', padding: 12, fontSize: 16 }} disabled={loading}>
          {loading ? '...' : 'دخول'}
        </button>
      </form>
    </div>
  )
}
