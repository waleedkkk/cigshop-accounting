import { useEffect } from 'react'
import { supabase } from '../supabaseClient'

export function useRealtime(table, event, callback) {
  useEffect(() => {
    const channel = supabase
      .channel(`realtime-${table}`)
      .on('postgres_changes', { event: event || '*', schema: 'public', table }, (payload) => {
        callback(payload)
      })
      .subscribe()

    return () => { supabase.removeChannel(channel) }
  }, [table, event, callback])
}

export function useAutoRefresh(fetchFn, intervalMs = 30000) {
  useEffect(() => {
    const id = setInterval(fetchFn, intervalMs)
    return () => clearInterval(id)
  }, [fetchFn, intervalMs])
}
