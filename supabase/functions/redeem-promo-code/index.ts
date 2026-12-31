import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
};

function jsonResponse(body: Record<string, unknown>, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });
}

function parseFlexibleDate(value: string | null | undefined): Date | null {
  if (!value || !value.trim()) return null;
  const s = value.trim();
  const iso = /^(\d{4})-(\d{2})-(\d{2})$/.exec(s);
  if (iso) {
    return new Date(Date.UTC(Number(iso[1]), Number(iso[2]) - 1, Number(iso[3])));
  }
  const dmy = /^(\d{2})\/(\d{2})\/(\d{4})$/.exec(s);
  if (dmy) {
    return new Date(Date.UTC(Number(dmy[3]), Number(dmy[2]) - 1, Number(dmy[1])));
  }
  return null;
}

function formatIso(d: Date): string {
  const yyyy = d.getUTCFullYear();
  const mm = String(d.getUTCMonth() + 1).padStart(2, "0");
  const dd = String(d.getUTCDate()).padStart(2, "0");
  return `${yyyy}-${mm}-${dd}`;
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }
  if (req.method !== "POST") {
    return jsonResponse({ error: "Method not allowed" }, 405);
  }

  const supabaseUrl = Deno.env.get("SUPABASE_URL") ?? "";
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY") ?? "";
  if (!supabaseUrl || !serviceRoleKey || !anonKey) {
    return jsonResponse({ error: "إعدادات الخادم غير مكتملة" }, 500);
  }

  const authHeader = req.headers.get("Authorization") ?? "";
  if (!authHeader.startsWith("Bearer ")) {
    return jsonResponse({ error: "يرجى تسجيل الدخول أولاً" }, 401);
  }

  const callerClient = createClient(supabaseUrl, anonKey, {
    global: { headers: { Authorization: authHeader } },
    auth: { persistSession: false, autoRefreshToken: false },
  });
  const { data: userData, error: userErr } = await callerClient.auth.getUser();
  if (userErr || !userData.user) {
    return jsonResponse({ error: "انتهت الجلسة — يرجى تسجيل الدخول مجدداً" }, 401);
  }

  const appMeta = userData.user.app_metadata ?? {};
  const ownerUid = String(appMeta.tenant_uid ?? userData.user.id);
  const ownerPhone = String(appMeta.owner_phone ?? "").trim();
  const role = String(appMeta.role ?? "").trim();

  if (!ownerPhone) {
    return jsonResponse({ error: "الحساب غير مرتبط بمتجر" }, 403);
  }
  if (role && role !== "سوبر أدمن" && role !== "مدير" && role !== "admin") {
    return jsonResponse({ error: "فقط مالك المتجر أو المدير يمكنه تفعيل أكواد الترقية" }, 403);
  }

  let body: { code?: string };
  try {
    body = await req.json();
  } catch {
    return jsonResponse({ error: "طلب غير صالح" }, 400);
  }

  const code = (body.code ?? "").trim().toUpperCase();
  if (!code) {
    return jsonResponse({ error: "يرجى إدخال كود الترقية أو الخصم" }, 400);
  }

  const adminClient = createClient(supabaseUrl, serviceRoleKey, {
    auth: { persistSession: false, autoRefreshToken: false },
  });

  // Fetch promo code
  const { data: promoRows, error: promoErr } = await adminClient
    .from("promo_codes")
    .select("id, code, discount_percent, max_uses, used_count, is_active, valid_until, applicable_plans, grant_plan, duration_days")
    .eq("code", code)
    .limit(1);

  if (promoErr) {
    return jsonResponse({ error: "تعذر التحقق من الكود" }, 500);
  }
  if (!promoRows || promoRows.length === 0) {
    return jsonResponse({ error: "الكود غير صحيح أو غير موجود" }, 404);
  }

  const promo = promoRows[0];
  if (!promo.is_active) {
    return jsonResponse({ error: "هذا الكود معطّل حالياً" }, 400);
  }

  const today = new Date();
  const todayUtc = new Date(Date.UTC(today.getUTCFullYear(), today.getUTCMonth(), today.getUTCDate()));

  if (promo.valid_until) {
    const expiry = parseFlexibleDate(String(promo.valid_until));
    if (expiry && expiry.getTime() < todayUtc.getTime()) {
      return jsonResponse({ error: "انتهت صلاحية هذا الكود" }, 400);
    }
  }

  if (promo.max_uses != null && promo.used_count >= promo.max_uses) {
    return jsonResponse({ error: "تم استنفاد الحد الأقصى لاستخدام هذا الكود" }, 400);
  }

  // Discount-only code: return discount details without modifying subscription
  const grantPlan = promo.grant_plan ? String(promo.grant_plan).toLowerCase() : null;
  if (!grantPlan) {
    return jsonResponse({
      valid: true,
      mode: "discount",
      code: promo.code,
      discount_percent: promo.discount_percent ?? 0,
      applicable_plans: promo.applicable_plans ?? "all",
      message: `كود خصم صالح بنسبة ${promo.discount_percent ?? 0}%`,
    });
  }

  if (grantPlan !== "pro" && grantPlan !== "business") {
    return jsonResponse({ error: "باقة الكود غير مدعومة" }, 400);
  }

  // Prevent duplicate redemption by the same tenant
  const { data: existingRedemption } = await adminClient
    .from("promo_redemptions")
    .select("id")
    .eq("promo_code_id", promo.id)
    .eq("owner_uid", ownerUid)
    .limit(1);

  if (existingRedemption && existingRedemption.length > 0) {
    return jsonResponse({ error: "لقد قمت باستخدام هذا الكود مسبقاً لهذا المتجر" }, 409);
  }

  const durationDays = Math.max(1, Number(promo.duration_days ?? 30));

  // Record redemption first (unique constraint protects against race conditions)
  const { error: redErr } = await adminClient.from("promo_redemptions").insert({
    promo_code_id: promo.id,
    code: promo.code,
    owner_uid: ownerUid,
    owner_phone: ownerPhone,
    granted_plan: grantPlan,
    duration_days: durationDays,
  });

  if (redErr) {
    if (redErr.message.toLowerCase().includes("duplicate") || redErr.message.toLowerCase().includes("unique")) {
      return jsonResponse({ error: "لقد قمت باستخدام هذا الكود مسبقاً لهذا المتجر" }, 409);
    }
    return jsonResponse({ error: "تعذر تسجيل استخدام الكود" }, 500);
  }

  // Increment promo usage count
  await adminClient
    .from("promo_codes")
    .update({ used_count: (promo.used_count ?? 0) + 1 })
    .eq("id", promo.id);

  // Upgrade or extend tenant subscription
  const { data: subRows } = await adminClient
    .from("subscriptions")
    .select("*")
    .eq("user_phone", ownerPhone)
    .order("created_at", { ascending: false })
    .limit(1);

  const currentSub = subRows && subRows.length > 0 ? subRows[0] : null;
  let anchorDate = todayUtc;

  if (currentSub && currentSub.status === "active" && currentSub.plan !== "free" && currentSub.end_date) {
    const parsedEnd = parseFlexibleDate(String(currentSub.end_date));
    if (parsedEnd && parsedEnd.getTime() > todayUtc.getTime()) {
      anchorDate = parsedEnd;
    }
  }

  const newEndDate = new Date(anchorDate.getTime());
  newEndDate.setUTCDate(newEndDate.getUTCDate() + durationDays);

  const planToApply = currentSub?.plan === "business" && grantPlan === "pro" ? "business" : grantPlan;
  const startStr = currentSub?.start_date && currentSub.plan !== "free" && currentSub.status === "active"
    ? String(currentSub.start_date)
    : formatIso(todayUtc);
  const endStr = formatIso(newEndDate);

  let updatedSub: Record<string, unknown>;
  if (currentSub) {
    const { data: upd, error: updErr } = await adminClient
      .from("subscriptions")
      .update({
        plan: planToApply,
        status: "active",
        payment_method: "promo_code",
        start_date: startStr,
        end_date: endStr,
        promo_code: promo.code,
        notes: `تفعيل/تمديد عبر كود ${promo.code} (+${durationDays} يوم)`,
        owner_uid: ownerUid,
      })
      .eq("id", currentSub.id)
      .select()
      .single();

    if (updErr || !upd) {
      return jsonResponse({ error: "تم تسجيل الكود لكن تعذر تحديث الاشتراك" }, 500);
    }
    updatedSub = upd;
  } else {
    const { data: ins, error: insErr } = await adminClient
      .from("subscriptions")
      .insert({
        user_phone: ownerPhone,
        user_name: String(userData.user.user_metadata?.name ?? ownerPhone),
        plan: planToApply,
        status: "active",
        payment_method: "promo_code",
        start_date: startStr,
        end_date: endStr,
        amount_paid: 0,
        currency: "ILS",
        promo_code: promo.code,
        notes: `تفعيل عبر كود ${promo.code} (+${durationDays} يوم)`,
        owner_uid: ownerUid,
      })
      .select()
      .single();

    if (insErr || !ins) {
      return jsonResponse({ error: "تم تسجيل الكود لكن تعذر إنشاء الاشتراك" }, 500);
    }
    updatedSub = ins;
  }

  return jsonResponse({
    valid: true,
    mode: "upgrade",
    code: promo.code,
    granted_plan: planToApply,
    duration_days: durationDays,
    end_date: endStr,
    subscription: updatedSub,
    message: `تم تفعيل باقة ${planToApply === "business" ? "الأعمال" : "الاحترافية"} لمدة ${durationDays} يوماً حتى ${endStr}`,
  });
});
