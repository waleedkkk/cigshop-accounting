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
