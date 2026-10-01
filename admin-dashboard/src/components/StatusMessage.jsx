import { useEffect, useState } from 'react'

export default function StatusMessage({ type = 'success', message, duration = 3000, onDismiss }) {
  const [visible, setVisible] = useState(true)

  useEffect(() => {
    setVisible(true)
    if (duration > 0) {
      const timer = setTimeout(() => {
        setVisible(false)
        if (onDismiss) onDismiss()
      }, duration)
      return () => clearTimeout(timer)
    }
  }, [message, duration, onDismiss])

  if (!message || !visible) return null

  return (
    <div className={`status-msg ${type}`}>
      {type === 'success' && '✅ '}{type === 'error' && '❌ '}{type === 'warning' && '⚠️ '}
      {message}
    </div>
  )
}
