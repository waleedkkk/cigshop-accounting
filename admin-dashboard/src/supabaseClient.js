import { createClient } from '@supabase/supabase-js'

const supabaseUrl = 'https://fazkschktvqzvcvgtmrw.supabase.co'
const supabaseKey = 'sb_publishable_GoK1CH8wMRl0euD5edPfyw_30a2a6gq'

export const supabase = createClient(supabaseUrl, supabaseKey)
