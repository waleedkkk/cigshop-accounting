import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2";

const PBKDF2_ITERATIONS = 120_000;
const SALT_BYTES = 16;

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

function bytesToHex(bytes: Uint8Array): string {
  return Array.from(bytes, (b) => b.toString(16).padStart(2, "0")).join("");
}

async function hashPasswordV3(plain: string): Promise<string> {
  const salt = crypto.getRandomValues(new Uint8Array(SALT_BYTES));
  const keyMaterial = await crypto.subtle.importKey(
    "raw",
    new TextEncoder().encode(plain),
    "PBKDF2",
    false,
    ["deriveBits"],
  );
  const derived = await crypto.subtle.deriveBits(
    { name: "PBKDF2", salt, iterations: PBKDF2_ITERATIONS, hash: "SHA-256" },
    keyMaterial,
    256,
  );
  return `v3:${PBKDF2_ITERATIONS}:${bytesToHex(salt)}:${bytesToHex(new Uint8Array(derived))}`;
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }
  if (req.method !== "POST") {
    return jsonResponse({ error: "Method not allowed" }, 405);
  }

  const authHeader = req.headers.get("Authorization") ?? "";
  const jwt = authHeader.startsWith("Bearer ") ? authHeader.slice(7).trim() : "";
  if (!jwt) {
    return jsonResponse({ error: "غير مصرح" }, 401);
  }

  const supabaseUrl = Deno.env.get("SUPABASE_URL") ?? "";
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";
  if (!supabaseUrl || !serviceRoleKey) {
    return jsonResponse({ error: "إعدادات الخادم غير مكتملة" }, 500);
  }

  const adminClient = createClient(supabaseUrl, serviceRoleKey, {
    auth: { persistSession: false, autoRefreshToken: false },
  });

  const { data: callerAuth, error: callerAuthErr } = await adminClient.auth.getUser(jwt);
  if (callerAuthErr || !callerAuth.user) {
    return jsonResponse({ error: "جلسة غير صالحة" }, 401);
  }

  // Verify caller is a platform admin
  const { data: adminRow, error: adminErr } = await adminClient
    .from("admin_users")
    .select("user_id")
    .eq("user_id", callerAuth.user.id)
    .maybeSingle();

  if (adminErr || !adminRow) {
    return jsonResponse({ error: "غير مصرح — يتطلب صلاحية مشرف المنصة" }, 403);
  }

  let body: { phone?: string; newPassword?: string };
  try {
    body = await req.json();
  } catch {
    return jsonResponse({ error: "طلب غير صالح" }, 400);
  }

  const phone = (body.phone ?? "").trim();
  const newPassword = body.newPassword ?? "";

  if (!phone) {
    return jsonResponse({ error: "رقم الهاتف مفقود" }, 400);
  }
  if (newPassword.length < 6) {
    return jsonResponse({ error: "كلمة المرور يجب أن تكون 6 أحرف على الأقل" }, 400);
  }

  const { data: userRows, error: userErr } = await adminClient
    .from("users")
    .select("id, owner_phone, phone, auth_uid")
    .eq("phone", phone);

  if (userErr || !userRows || userRows.length === 0) {
    return jsonResponse({ error: "المستخدم غير موجود" }, 404);
  }

  for (const row of userRows) {
    if (row.auth_uid) {
      const { error: authUpdateErr } = await adminClient.auth.admin.updateUserById(
        String(row.auth_uid),
        { password: newPassword },
      );
      if (authUpdateErr) {
        console.error("admin-reset-password auth update failed:", authUpdateErr);
        return jsonResponse({ error: "فشل تحديث كلمة المرور في نظام الدخول" }, 500);
      }
    }
  }

  const passwordHash = await hashPasswordV3(newPassword);
  const { error: dbErr } = await adminClient
    .from("users")
    .update({ password: passwordHash })
    .eq("phone", phone);

  if (dbErr) {
    console.error("admin-reset-password db update failed:", dbErr);
    return jsonResponse({ error: "فشل حفظ تجزئة كلمة المرور" }, 500);
  }

  return jsonResponse({ ok: true });
});
