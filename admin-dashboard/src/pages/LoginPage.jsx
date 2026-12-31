import { useState } from 'react'
import { supabase } from '../supabaseClient'

export default function LoginPage({ onLogin }) {
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)

  const handleSubmit = async (e) => {
    e.preventDefault()
    setError('')
    setLoading(true)
    try {
      const { data, error: signInError } = await supabase.auth.signInWithPassword({
        email: email.trim(),
        password,
      })

      if (signInError || !data?.session) {
        setError('البريد الإلكتروني أو كلمة المرور غير صحيحة')
        return
      }

      const { data: isAdmin, error: roleError } = await supabase.rpc('is_platform_admin')
      if (roleError || isAdmin !== true) {
        await supabase.auth.signOut()
        setError('هذا الحساب لا يملك صلاحية مدير المنصة')
        return
      }

      onLogin?.(data.session)
    } catch {
      await supabase.auth.signOut().catch(() => {})
      setError('حدث خطأ أثناء تسجيل الدخول، يرجى المحاولة مرة أخرى')
    } finally {
      setLoading(false)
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
          type="email"
          placeholder="البريد الإلكتروني"
          value={email}
          onChange={e => { setEmail(e.target.value); setError('') }}
          autoComplete="email"
          required
          style={{ marginBottom: 12, textAlign: 'center', fontSize: 16 }}
          autoFocus
        />

        <input
          type="password"
          placeholder="كلمة المرور"
          value={password}
          onChange={e => { setPassword(e.target.value); setError('') }}
          autoComplete="current-password"
          required
          style={{ marginBottom: 16, textAlign: 'center', fontSize: 16 }}
        />

        {error && (
          <p style={{ color: 'var(--danger)', fontSize: 13, marginBottom: 12 }}>{error}</p>
        )}

        <button type="submit" className="btn-primary" style={{ width: '100%', padding: 12, fontSize: 16 }} disabled={loading}>
          {loading ? '...' : 'دخول'}
        </button>

        <div style={{ marginTop: 18, paddingTop: 14, borderTop: '1px solid var(--border)' }}>
          <a href="/portal" style={{ color: 'var(--primary)', fontSize: 13, fontWeight: 500 }}>
            🏪 دخول بوابة التاجر (أصحاب المتاجر) ←
          </a>
        </div>
      </form>
    </div>
  )
}

