import { useState, useEffect, useCallback } from 'react'
import { supabase } from '../supabaseClient'

export function useSubscriptions() {
  const [subscriptions, setSubscriptions] = useState([])
  const [loading, setLoading] = useState(true)

  const fetchAll = useCallback(async () => {
    setLoading(true)
    const { data, error } = await supabase
      .from('subscriptions')
      .select('*')
      .order('created_at', { ascending: false })
    if (!error && data) setSubscriptions(data)
    setLoading(false)
  }, [])

  useEffect(() => { fetchAll() }, [fetchAll])

  const stats = {
    total: subscriptions.length,
    active: subscriptions.filter(s => s.status === 'active').length,
    expired: subscriptions.filter(s => s.status === 'expired').length,
    cancelled: subscriptions.filter(s => s.status === 'cancelled').length,
    free: subscriptions.filter(s => s.plan === 'free').length,
    pro: subscriptions.filter(s => s.plan === 'pro' && s.status === 'active').length,
    business: subscriptions.filter(s => s.plan === 'business' && s.status === 'active').length,
    revenue: subscriptions.reduce((sum, s) => sum + (Number(s.amount_paid) || 0), 0),
    revenueThisMonth: subscriptions
      .filter(s => {
        const d = new Date(s.created_at)
        const now = new Date()
        return d.getMonth() === now.getMonth() && d.getFullYear() === now.getFullYear()
      })
      .reduce((sum, s) => sum + (Number(s.amount_paid) || 0), 0),
    newThisMonth: subscriptions.filter(s => {
      const d = new Date(s.created_at)
      const now = new Date()
      return d.getMonth() === now.getMonth() && d.getFullYear() === now.getFullYear()
    }).length,
  }

  return { subscriptions, loading, stats, refetch: fetchAll }
}

export function useUsers() {
  const [users, setUsers] = useState([])
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    (async () => {
      const { data, error } = await supabase.from('users').select('*')
      if (!error && data) setUsers(data)
      setLoading(false)
    })()
  }, [])

  return { users, loading }
}

export function useUsersDetailed() {
  const [users, setUsers] = useState([])
  const [loading, setLoading] = useState(true)
  const [total, setTotal] = useState(0)

  const fetchPage = useCallback(async ({ page = 1, pageSize = 25, search = '' } = {}) => {
    setLoading(true)
    const from = (page - 1) * pageSize
    const to = from + pageSize - 1

    let query = supabase.from('users').select('*', { count: 'exact' })
    if (search) {
      query = query.or(`phone.ilike.%${search}%,name.ilike.%${search}%`)
    }
    const { data: userData, count, error } = await query
      .range(from, to)

    if (!error && userData) {
      const phones = userData.map(u => u.phone)
      const ownerPhones = userData.map(u => u.owner_phone).filter(p => p && !phones.includes(p))

      const { data: subs } = await supabase
        .from('subscriptions')
        .select('user_phone, plan, status, end_date')
        .in('user_phone', phones)
        .order('created_at', { ascending: false })

      // جلب أسماء المالكين غير الموجودين في الصفحة الحالية
      let ownerMap = {}
      if (ownerPhones.length > 0) {
        const { data: owners } = await supabase
          .from('users')
          .select('phone, name')
          .in('phone', ownerPhones)
        if (owners) owners.forEach(o => { ownerMap[o.phone] = o.name })
      }
      // أضف المالكين الموجودين في الصفحة الحالية
      userData.forEach(u => { ownerMap[u.phone] = u.name })

      const subMap = {}
      if (subs) {
        subs.forEach(s => {
          if (!subMap[s.user_phone]) subMap[s.user_phone] = s
        })
      }

      const enriched = userData.map(u => ({
        ...u,
        subscription: subMap[u.phone] || null,
        owner_name: (u.owner_phone && u.owner_phone !== u.phone) ? (ownerMap[u.owner_phone] || u.owner_phone) : null,
      }))

      setUsers(enriched)
      setTotal(count || 0)
    }
    setLoading(false)
  }, [])

  useEffect(() => { fetchPage() }, [fetchPage])

  return { users, loading, total, fetchPage }
}

export function usePromoCodes() {
  const [codes, setCodes] = useState([])
  const [loading, setLoading] = useState(true)

  const fetchAll = useCallback(async () => {
    setLoading(true)
    const { data, error } = await supabase
      .from('promo_codes')
      .select('*')
      .order('created_at', { ascending: false })
    if (!error && data) setCodes(data)
    setLoading(false)
  }, [])

  useEffect(() => { fetchAll() }, [fetchAll])

  return { codes, loading, refetch: fetchAll }
}

export function useAuditLog() {
  const [logs, setLogs] = useState([])
  const [loading, setLoading] = useState(true)

  const fetchAll = useCallback(async () => {
    setLoading(true)
    const { data, error } = await supabase
      .from('audit_log')
      .select('*')
      .order('created_at', { ascending: false })
      .limit(500)
    if (!error && data) setLogs(data)
    setLoading(false)
  }, [])

  useEffect(() => { fetchAll() }, [fetchAll])
  return { logs, loading, refetch: fetchAll }
}

export function useAuditLogRecent() {
  const [logs, setLogs] = useState([])

  useEffect(() => {
    (async () => {
      const { data } = await supabase
        .from('audit_log')
        .select('*')
        .order('created_at', { ascending: false })
        .limit(10)
      if (data) setLogs(data)
    })()
  }, [])

  return logs
}

export function useNotifications() {
  const [notifications, setNotifications] = useState([])
  const [loading, setLoading] = useState(true)

  const fetchAll = useCallback(async () => {
    setLoading(true)
    const { data, error } = await supabase
      .from('notifications')
      .select('*')
      .order('created_at', { ascending: false })
    if (!error && data) setNotifications(data)
    setLoading(false)
  }, [])

  useEffect(() => { fetchAll() }, [fetchAll])
  return { notifications, loading, refetch: fetchAll }
}

export function useSupportTickets() {
  const [tickets, setTickets] = useState([])
  const [loading, setLoading] = useState(true)

  const fetchAll = useCallback(async () => {
    setLoading(true)
    const { data, error } = await supabase
      .from('support_tickets')
      .select('*')
      .order('created_at', { ascending: false })
    if (!error && data) setTickets(data)
    setLoading(false)
  }, [])

  useEffect(() => { fetchAll() }, [fetchAll])
  return { tickets, loading, refetch: fetchAll }
}

export function usePlatformSettings() {
  const [settings, setSettings] = useState({})
  const [loading, setLoading] = useState(true)

  const fetchAll = useCallback(async () => {
    setLoading(true)
    const { data, error } = await supabase.from('platform_settings').select('*')
    if (!error && data) {
      const map = {}
      data.forEach(row => { 
        try { map[row.key] = typeof row.value === 'string' ? JSON.parse(row.value) : row.value }
        catch { map[row.key] = row.value }
      })
      setSettings(map)
    }
    setLoading(false)
  }, [])

  const updateSetting = async (key, value) => {
    const stored = typeof value === 'object' ? JSON.stringify(value) : value
    const { error } = await supabase.from('platform_settings')
      .upsert({ key, value: stored }, { onConflict: 'key' })
    if (error) console.error('updateSetting error:', error)
    await fetchAll()
  }

  useEffect(() => { fetchAll() }, [fetchAll])
  return { settings, loading, updateSetting, refetch: fetchAll }
}
